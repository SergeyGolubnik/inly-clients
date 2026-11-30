//
//  llm.mjs
//  SovaAI · общий модуль скриптов текстов магазина и переводов (релиз 2.1, Ф1, plans/2026-10-19-release-2.1.md)
//
//  Что делает: один запрос «промпт → JSON по схеме»; Codex по подписке или отдельно разрешённый DeepSeek:
//    • codex (по умолчанию, владелец 20.10.2026: «терминальный по подписке») — терминальный Codex из ChatGPT.app
//      (`codex exec`, вход по подписке ChatGPT, ответ по `--output-schema`), деньги API не тратятся;
//    • api — Responses API по ключу OPENAI_API_KEY из `.env` папки backend (`--env-dir`, как translate-bench.mjs);
//      ключ нигде не печатается. **Закрыт (владелец 20.10.2026: «API ChatGPT не используй при работе, только по
//      подписке»)** — работает только при SOVA_ALLOW_OPENAI_API=1, которую ставят лишь по прямому слову владельца.
//  Модель по умолчанию — `gpt-6-astra` (старшая по списку моделей ключа сервера, выяснено 20.10.2026).
//  DeepSeek разрешён владельцем 21.10 отдельно для инструментов агента; ключ — окружение или локальный файл.
//

import { spawn } from "node:child_process";
import { mkdtempSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";

/// Модель по умолчанию — старшая по ключу сервера и в Codex (20.10.2026).
export const DEFAULT_MODEL = "gpt-6-astra";
/// Модель DeepSeek для объёмных текстовых задач; официальная документация проверена 21.10.2026.
export const DEEPSEEK_MODEL = "deepseek-flash";
/// Модель выбирается после движка: идентификатор Codex не отправляется в DeepSeek.
export const defaultModel = (engine) => engine === "deepseek" ? DEEPSEEK_MODEL : DEFAULT_MODEL;
/// Терминальный Codex, встроенный в ChatGPT.app (переопределяется CODEX_BIN).
export const CODEX_BIN = process.env.CODEX_BIN ?? "/Applications/ChatGPT.app/Contents/Resources/codex-cli/bin/codex";
/// Сколько ждём один ответ, мс.
const TIMEOUT_MS = 15 * 60 * 1000;
/// Изолированный файл секрета проекта; не зависит от cwd и backend.
const DEEPSEEK_ENV_FILE = new URL("../../.env.deepseek.local", import.meta.url);

/// Ошибка провайдера с безопасным текстом и признаком допустимого повтора.
function deepseekError(message, retryable = false) {
  return Object.assign(new Error(`DeepSeek: ${message}`), { retryable });
}

/// Только DEEPSEEK_API_KEY: окружение имеет приоритет; другие переменные файла не загружаются.
function deepseekKey() {
  if (process.env.DEEPSEEK_API_KEY?.trim()) return process.env.DEEPSEEK_API_KEY.trim();
  let source;
  try { source = readFileSync(DEEPSEEK_ENV_FILE, "utf8"); }
  catch (error) {
    if (error.code === "ENOENT") throw deepseekError("нет DEEPSEEK_API_KEY в окружении или .env.deepseek.local");
    throw deepseekError("не удалось прочитать локальный файл ключа");
  }
  const match = source.match(/^\s*(?:export\s+)?DEEPSEEK_API_KEY\s*=\s*(.*?)\s*$/m);
  const raw = match?.[1] ?? "";
  const key = /^["']/.test(raw) ? raw.match(/^["'](.*)["']$/)?.[1] : raw.replace(/\s+#.*$/, "");
  if (!key?.trim()) throw deepseekError("нет DEEPSEEK_API_KEY в окружении или .env.deepseek.local");
  return key.trim();
}

/// HTTP без текста серверных/сетевых ошибок: они могут содержать ключ или входные данные.
async function deepseekRequest(path, payload) {
  const key = deepseekKey();
  let res;
  try {
    res = await fetch(`https://api.deepseek.com${path}`, {
      method: payload ? "POST" : "GET",
      headers: { Authorization: `Bearer ${key}`, "Content-Type": "application/json" },
      ...(payload ? { body: JSON.stringify(payload) } : {}),
      signal: AbortSignal.timeout(TIMEOUT_MS),
    });
  } catch { throw deepseekError("сеть или таймаут; результат запроса неизвестен"); }
  if (!res.ok) throw deepseekError(`HTTP ${res.status}`, res.status === 429 || res.status >= 500);
  try { return await res.json(); }
  catch { throw deepseekError("некорректный JSON ответа"); }
}

/// Официальный Responses API: JSON Schema, без tools, без доступа модели к файлам/командам.
async function viaDeepseek({ prompt, schema, model, effort }) {
  const body = await deepseekRequest("/responses", {
    model, input: prompt, reasoning: { effort },
    text: { format: { type: "json_schema", name: "result", schema } },
  });
  if (body.status !== "completed" || body.error) throw deepseekError("ответ не завершён; результат не принят");
  const text = body.output?.filter((item) => item.type === "message")
    .flatMap((item) => item.content ?? []).filter((part) => part.type === "output_text")
    .map((part) => part.text).join("");
  if (!text) throw deepseekError("нет текста ответа");
  try { return { json: JSON.parse(text), usage: body.usage ?? null }; }
  catch { throw deepseekError("текст ответа не является JSON"); }
}

/// Неизвестный движок не должен молча запускать Codex.
function checkEngine(engine) {
  if (!["codex", "api", "deepseek"].includes(engine)) throw new Error("неизвестный engine: используйте codex, deepseek или api");
}

/// Ключ OpenAI из `.env` папки backend (через loadEnv сервера, без печати); без разрешения владельца — отказ.
async function apiKey(envDir) {
  if (process.env.SOVA_ALLOW_OPENAI_API !== "1") {
    throw new Error("путь api закрыт: владелец 20.10 — ChatGPT только по подписке (--engine codex); API — только по его прямому слову");
  }
  const { loadEnv } = await import(new URL("../../backend/server.mjs", import.meta.url));
  const key = loadEnv(envDir).OPENAI_API_KEY;
  if (!key) throw new Error("нет OPENAI_API_KEY: укажите --env-dir <папка backend с .env>");
  return key;
}

/// Запрос через `codex exec`: промпт аргументом, схема — файлом, ответ — из `-o`; stdin закрыт (иначе ждёт ввода).
function viaCodex({ prompt, schema, model, effort }) {
  const dir = mkdtempSync(join(tmpdir(), "sova-llm-"));
  const schemaFile = join(dir, "schema.json");
  const outFile = join(dir, "out.json");
  writeFileSync(schemaFile, JSON.stringify(schema));
  const args = ["exec", "-m", model, "-c", `model_reasoning_effort="${effort}"`, "-s", "read-only",
    "--skip-git-repo-check", "--ephemeral", "--output-schema", schemaFile, "-o", outFile, prompt];
  return new Promise((resolve, reject) => {
    const child = spawn(CODEX_BIN, args, { cwd: dir, stdio: ["ignore", "ignore", "pipe"] });
    let stderr = "";
    child.stderr.on("data", (d) => { stderr = (stderr + d).slice(-2000); });
    const timer = setTimeout(() => child.kill("SIGTERM"), TIMEOUT_MS);
    child.on("close", (code) => {
      clearTimeout(timer);
      try {
        if (code !== 0) throw new Error(`codex exec: код ${code}: ${stderr.trim().split("\n").slice(-3).join(" | ")}`);
        resolve({ json: JSON.parse(readFileSync(outFile, "utf8")), usage: null });
      } catch (e) { reject(e); } finally { rmSync(dir, { recursive: true, force: true }); }
    });
  });
}

/// Запрос через Responses API со строгой JSON-схемой; возвращает JSON и расход токенов.
async function viaApi({ prompt, schema, model, effort, envDir }) {
  const res = await fetch("https://api.openai.com/v1/responses", {
    method: "POST",
    headers: { Authorization: `Bearer ${await apiKey(envDir)}`, "Content-Type": "application/json" },
    body: JSON.stringify({ model, reasoning: { effort }, input: prompt,
      text: { format: { type: "json_schema", name: "result", schema, strict: true } } }),
    signal: AbortSignal.timeout(TIMEOUT_MS),
  });
  const body = await res.json();
  if (!res.ok) throw new Error(`OpenAI ${res.status}: ${body.error?.message ?? "ошибка"}`);
  const text = body.output?.flatMap((o) => o.content ?? []).find((c) => c.type === "output_text")?.text;
  return { json: JSON.parse(text), usage: body.usage ?? null };
}

/// Один запрос «промпт → JSON»; DeepSeek повторяет только HTTP 429/5xx, всего до двух попыток.
export async function runJSON({ prompt, schema, engine = "codex", model, effort = "medium", envDir }) {
  checkEngine(engine);
  model ??= defaultModel(engine);
  const call = engine === "api" ? viaApi : engine === "deepseek" ? viaDeepseek : viaCodex;
  try { return await call({ prompt, schema, model, effort, envDir }); }
  catch (e) {
    if (e.message.startsWith("путь api закрыт")) throw e;
    if (engine === "deepseek" && !e.retryable) throw e;
    console.error(`  повтор после сбоя: ${e.message}`);
    return call({ prompt, schema, model, effort, envDir });
  }
}

/// Список моделей: DeepSeek — GET /models; api — GET /v1/models; codex — локальный кэш моделей.
export async function listModels({ engine = "codex", envDir }) {
  checkEngine(engine);
  if (engine === "deepseek") {
    const body = await deepseekRequest("/models");
    if (!Array.isArray(body.data) || body.data.some((m) => typeof m.id !== "string")) throw deepseekError("некорректный список моделей");
    return body.data.map((m) => m.id).sort();
  }
  if (engine === "api") {
    const res = await fetch("https://api.openai.com/v1/models", { headers: { Authorization: `Bearer ${await apiKey(envDir)}` } });
    const body = await res.json();
    if (!res.ok) throw new Error(`OpenAI ${res.status}: ${body.error?.message ?? "ошибка"}`);
    return body.data.map((m) => m.id).sort();
  }
  const cache = JSON.parse(readFileSync(join(process.env.HOME, ".codex/models_cache.json"), "utf8"));
  return (cache.models ?? []).map((m) => m.slug ?? m.id);
}

/// Параллельная обработка списка не больше чем в `jobs` потоков; порядок результатов — как у входа.
export async function pool(items, jobs, fn) {
  const results = new Array(items.length);
  let next = 0;
  const worker = async () => { while (next < items.length) { const i = next++; results[i] = await fn(items[i], i); } };
  await Promise.all(Array.from({ length: Math.min(jobs, items.length) }, worker));
  return results;
}

/// Значение флага `--имя значение` из argv или запасное.
export const option = (args, name, fallback) => { const i = args.indexOf(`--${name}`); return i >= 0 ? args[i + 1] : fallback; };
