//
//  aso.mjs
//  SovaAI · общее для текстов магазина 2.1 (Ф1, plans/2026-10-19-release-2.1.md): языки локалей, описание
//  приложения для промптов, пределы полей App Store и проверки без модели (длина, ключевые слова, доп. страницы).
//  Используют Scripts/l10n-backcheck.mjs и Scripts/aso-localize.mjs.
//

/// Названия языков локалей — для промпта.
export const LANG_NAMES = {
  "ar-SA": "Arabic", ar: "Arabic", ca: "Catalan", cs: "Czech", da: "Danish", "de-DE": "German", de: "German", el: "Greek",
  "en-AU": "English (Australia)", "en-CA": "English (Canada)", "en-GB": "English (UK)", "en-US": "English (US)",
  "es-ES": "Spanish (Spain)", "es-MX": "Spanish (Mexico)", es: "Spanish", fi: "Finnish", "fr-CA": "French (Canada)",
  "fr-FR": "French (France)", fr: "French", he: "Hebrew", hi: "Hindi", hr: "Croatian", hu: "Hungarian", id: "Indonesian",
  it: "Italian", ja: "Japanese", ko: "Korean", ms: "Malay", "nl-NL": "Dutch", nl: "Dutch", no: "Norwegian Bokmål",
  pl: "Polish", "pt-BR": "Portuguese (Brazil)", "pt-PT": "Portuguese (Portugal)", ro: "Romanian", ru: "Russian",
  sk: "Slovak", sl: "Slovenian", sv: "Swedish", th: "Thai", tr: "Turkish", uk: "Ukrainian", vi: "Vietnamese",
  "zh-Hans": "Chinese (Simplified)", "zh-Hant": "Chinese (Traditional)",
};

/// Что за приложение — общий контекст промпта (без цен, Ray-Ban и OpenAI — правила владельца).
export const APP_ABOUT = `The iOS app SovaAI (App Store name "Voice Assistant AI: Sova") is for people who talk instead of typing:
a voice AI assistant (hands-free, any headset, in the car), a live interpreter for face-to-face conversations,
calls with live two-way translation (call anyone by a link — no app needed on their side; also video calls),
chats where everyone writes and sends voice messages in their own language and the other side gets them translated,
and asking the AI about a photo. Pay-as-you-go balance, no subscription. Store texts never mention prices, minutes,
Ray-Ban/glasses or OpenAI.`;

/// Пределы длины полей магазина (символы).
export const LIMITS = { name: 30, subtitle: 30, keywords: 100, promo: 170, whatsNew: 4000, page: 100 };

/// Длина строки в символах (кодовых точках), как считает App Store Connect.
export const len = (s) => [...s].length;

/// Слова строки для сравнения (нижний регистр, разделители — пробелы и знаки).
const tokens = (s) => s.toLowerCase().split(/[\s,.:;!?&·—–\-]+/).filter(Boolean);

/// Проверки поля магазина без модели: длина; у ключевых слов — пробелы, дубли, слова названия и подзаголовка;
/// у доп. страниц — только слова поля ключевых слов локали и без пересечений с другими страницами. Список бед.
export function localProblems(kind, text, t, nameWords) {
  const out = [];
  const limit = LIMITS[kind.startsWith("page") ? "page" : kind];
  if (!text.trim() && !kind.startsWith("page")) out.push("пусто");
  if (len(text) > limit) out.push(`длина ${len(text)} > ${limit}`);
  if (kind === "subtitle") {
    const inName = tokens(text).filter((w) => nameWords.has(w));
    if (inName.length) out.push(`слово названия в подзаголовке: ${inName.join(", ")}`);
  }
  if (kind !== "keywords" && !kind.startsWith("page")) return out;
  if (/,\s|\s,/.test(text)) out.push("пробел у запятой");
  const words = text.toLowerCase().split(",").map((w) => w.trim()).filter(Boolean);
  const dup = words.filter((w, i) => words.indexOf(w) !== i);
  if (dup.length) out.push(`повтор: ${[...new Set(dup)].join(", ")}`);
  const named = words.filter((w) => tokens(w).some((p) => nameWords.has(p)));
  if (named.length) out.push(`слово названия: ${named.join(", ")}`);
  if (kind === "keywords") {
    const sub = new Set(tokens(t.subtitle ?? ""));
    const inSub = words.filter((w) => sub.has(w));
    if (inSub.length) out.push(`слово подзаголовка: ${inSub.join(", ")}`);
  } else {
    const field = new Set((t.keywords ?? "").toLowerCase().split(",").map((w) => w.trim()));
    const foreign = words.filter((w) => !field.has(w));
    if (foreign.length) out.push(`нет в поле ключевых слов: ${foreign.join(", ")}`);
    const others = Object.entries(t.pages ?? {}).filter(([p]) => `page:${p}` !== kind)
      .flatMap(([, v]) => v.toLowerCase().split(",").map((w) => w.trim())).filter(Boolean);
    const shared = words.filter((w) => others.includes(w));
    if (shared.length) out.push(`есть на другой странице: ${shared.join(", ")}`);
  }
  return out;
}

/// Слова названия приложения локали (их не повторяем в ключевых словах).
export function nameWordsOf(t, data) {
  return new Set(tokens(t.name ?? data.name));
}

/// Все проверки без модели для текстов одной локали: { поле: [беды] }.
export function localeProblems(t, data) {
  const nameWords = nameWordsOf(t, data);
  const out = {};
  if (t.name) out.name = localProblems("name", t.name, t, nameWords);
  for (const kind of ["subtitle", "keywords", "promo", "whatsNew"]) out[kind] = localProblems(kind, t[kind] ?? "", t, nameWords);
  for (const [page, text] of Object.entries(t.pages ?? {})) out[`page:${page}`] = localProblems(`page:${page}`, text, t, nameWords);
  return out;
}
