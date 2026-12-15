package me.rerere.rikkahub.data.model

/**
 * Rokka: the user's nickname for an assistant. A locked assistant uses its own name, every other
 * one (or none, outside a chat) uses the global nickname.
 */
fun Assistant?.userNicknameOr(global: String): String = this?.lockedUserNickname ?: global
