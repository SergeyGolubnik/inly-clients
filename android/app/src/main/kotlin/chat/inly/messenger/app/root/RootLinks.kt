/*
 * RootLinks.kt
 * Inly Android · App · Корень
 *
 * Что делает: объединяет два источника «куда открыть приложение»: касание пуша сервера и ссылку приглашения из интента.
 * Зачем: RootViewModel остаётся в пределе длины списка параметров (detekt); оба источника — просьба перейти на экран,
 * которую корень гасит после перехода.
 * Связи: создаёт InlyViewModelFactory; читает и гасит RootViewModel; PushTaps и IncomingLinks — :services.
 */

package chat.inly.messenger.app.root

import chat.inly.messenger.services.communication.IncomingLinks
import chat.inly.messenger.services.push.PushTaps

/**
 * Источники просьб перейти на экран.
 *
 * @property pushTaps переходы по ссылке приложения: место перехода.
 * @property invites код ссылки приглашения из интента.
 */
internal class RootLinks(val pushTaps: PushTaps, val invites: IncomingLinks)
