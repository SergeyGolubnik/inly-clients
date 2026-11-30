/*
 * Contact.kt
 * Inly Android · Models · Общение
 *
 * Что делает: описывает контакт так, как его присылает сервер (`GET /v1/contacts`, погашение приглашения): id пары,
 * «был в сети», последний звонок, «без звука», версия фото, блок и «удалил свои данные».
 * Зачем: вкладка «Чаты» и карточка контакта строятся из неизменяемой модели, а не из JSON. Имени у контакта на
 * сервере нет: метку задаёт сам пользователь, и она живёт только на этом телефоне (ADR-0034 iOS).
 * Связи: создают DTO сервера (:services, ContactDto); хранит и отдаёт CommunicationService; метки — ContactLabels.
 * Аналог на iOS — ContactRecord.swift.
 */

package chat.inly.messenger.models.communication

/**
 * Контакт по данным сервера.
 *
 * @property id идентификатор пары устройств; по нему хранится метка на телефоне.
 * @property peerLastSeenAt когда собеседник был в сети, секунды Unix, с точностью до дня; `null` — не известно.
 * @property lastCallAt последний звонок, секунды Unix; `null` — звонков не было.
 * @property muted сообщения от собеседника приходят без пуша.
 * @property avatarVersion версия фото собеседника; `null` — фото нет.
 * @property blocked блок в любую сторону.
 * @property deleted собеседник удалил свои данные.
 * @property createdAt когда контакт появился, секунды Unix.
 */
public data class Contact(
    val id: String,
    val peerLastSeenAt: Long? = null,
    val lastCallAt: Long? = null,
    val muted: Boolean = false,
    val avatarVersion: Int? = null,
    val blocked: Boolean = false,
    val deleted: Boolean = false,
    val createdAt: Long? = null,
)
