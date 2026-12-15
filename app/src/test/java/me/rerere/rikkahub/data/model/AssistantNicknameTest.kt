package me.rerere.rikkahub.data.model

import org.junit.Assert.assertEquals
import org.junit.Test

class AssistantNicknameTest {
    @Test
    fun lockedAssistantUsesItsOwnNickname() {
        val assistant = Assistant(lockedUserNickname = "Ada")
        assertEquals("Ada", assistant.userNicknameOr("Global"))
    }

    @Test
    fun unlockedAssistantUsesGlobalNickname() {
        assertEquals("Global", Assistant().userNicknameOr("Global"))
    }

    @Test
    fun withoutAssistantUsesGlobalNickname() {
        assertEquals("Global", (null as Assistant?).userNicknameOr("Global"))
    }
}
