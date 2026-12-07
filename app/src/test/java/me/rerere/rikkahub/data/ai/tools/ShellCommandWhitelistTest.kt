package me.rerere.rikkahub.data.ai.tools

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShellCommandWhitelistTest {
    @Test
    fun exactEntryMatchesOnlyTheSameCommand() {
        val entries = listOf("git status")
        assertTrue(ShellCommandWhitelist.matches("git status", entries))
        assertTrue(ShellCommandWhitelist.matches("  git status  ", entries))
        assertFalse(ShellCommandWhitelist.matches("git status --short", entries))
        assertFalse(ShellCommandWhitelist.matches("git  status", entries))
        assertFalse(ShellCommandWhitelist.matches("git status; rm -rf ~", entries))
    }

    @Test
    fun prefixEntryMatchesCommandWithAnyArguments() {
        val entries = listOf("git status*")
        assertTrue(ShellCommandWhitelist.matches("git status", entries))
        assertTrue(ShellCommandWhitelist.matches("git status --short", entries))
        // 前缀是按字面比较的, 中间的空白不同就不匹配
        assertFalse(ShellCommandWhitelist.matches("git   status", entries))
        assertTrue(ShellCommandWhitelist.matches("git -C /tmp status", listOf("git*")))
    }

    @Test
    fun prefixEntryStopsAtAWordBoundary() {
        val entries = listOf("ls*")
        assertTrue(ShellCommandWhitelist.matches("ls -la /workspace", entries))
        assertFalse(ShellCommandWhitelist.matches("lsof", entries))
        assertFalse(ShellCommandWhitelist.matches("lsblk", entries))
        assertFalse(ShellCommandWhitelist.matches("git status", listOf("git st*")))
    }

    @Test
    fun prefixEntryDoesNotMatchCompoundCommands() {
        val entries = listOf("ls*", "echo*")
        assertFalse(ShellCommandWhitelist.matches("ls; rm -rf ~", entries))
        assertFalse(ShellCommandWhitelist.matches("ls && rm -rf ~", entries))
        assertFalse(ShellCommandWhitelist.matches("ls || rm -rf ~", entries))
        assertFalse(ShellCommandWhitelist.matches("ls | sh", entries))
        assertFalse(ShellCommandWhitelist.matches("ls &\nrm -rf ~", entries))
        assertFalse(ShellCommandWhitelist.matches("ls\nrm -rf ~", entries))
        assertFalse(ShellCommandWhitelist.matches("echo pwned > ~/.bashrc", entries))
        assertFalse(ShellCommandWhitelist.matches("ls <(rm -rf ~)", entries))
        assertFalse(ShellCommandWhitelist.matches("(ls)", entries))
        assertFalse(ShellCommandWhitelist.matches("echo $(rm -rf ~)", entries))
        assertFalse(ShellCommandWhitelist.matches("echo `rm -rf ~`", entries))
        // 双引号里的命令替换同样会执行
        assertFalse(ShellCommandWhitelist.matches("echo \"$(rm -rf ~)\"", entries))
        assertFalse(ShellCommandWhitelist.matches("echo \"`rm -rf ~`\"", entries))
    }

    @Test
    fun quotedOperatorsStaySimpleCommands() {
        val entries = listOf("git commit*")
        assertTrue(ShellCommandWhitelist.matches("git commit -m \"a; b | c && d > e\"", entries))
        assertTrue(ShellCommandWhitelist.matches("git commit -m 'it`s $(fine)'", entries))
        assertTrue(ShellCommandWhitelist.matches("git commit -m \"path\\\\name;ok\"", entries))
        assertTrue(ShellCommandWhitelist.matches("git commit -m $'a;b'", entries))
    }

    @Test
    fun exactEntryNeedsNoGuard() {
        assertTrue(ShellCommandWhitelist.matches("ls; echo ok", listOf("ls; echo ok")))
    }

    @Test
    fun blankAndInvalidEntriesNeverMatch() {
        val entries = listOf("", "   ", "*", "**")
        assertFalse(ShellCommandWhitelist.matches("", entries))
        assertFalse(ShellCommandWhitelist.matches("ls", entries))
        assertFalse(ShellCommandWhitelist.matches("ls", emptyList()))
    }

    @Test
    fun normalizesEntries() {
        assertEquals("git status", ShellCommandWhitelist.normalizeEntry("  git status \n"))
        assertEquals(null, ShellCommandWhitelist.normalizeEntry("  "))
        assertEquals(null, ShellCommandWhitelist.normalizeEntry("*"))
        assertEquals(true, ShellCommandWhitelist.isPrefixEntry("git*"))
        assertEquals(false, ShellCommandWhitelist.isPrefixEntry("git"))
    }

    @Test
    fun readsCommandFromToolArguments() {
        val entries = listOf("ls*")
        val arguments = buildJsonObject {
            put("command", "ls -la")
            put("description", "List files")
        }
        assertTrue(isShellCommandWhitelisted(arguments, entries))

        assertFalse(isShellCommandWhitelisted(buildJsonObject { put("command", "ls; rm x") }, entries))
        assertFalse(isShellCommandWhitelisted(buildJsonObject { put("description", "ls") }, entries))
        assertFalse(isShellCommandWhitelisted(JsonPrimitive("ls"), entries))
    }
}
