package com.perflyst.twire.chat

import com.perflyst.twire.model.ChatMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChatHistoryTest {
    private fun message(id: String?, text: String = "text $id", name: String = "someone") =
        ChatMessage(text, name, null, ArrayList(), emptyMap(), false).also { it.id = id }

    private fun missing(
        history: List<ChatMessage>,
        before: List<ChatMessage> = emptyList(),
        since: List<ChatMessage> = emptyList()
    ) = ChatHistory.findMissing(history, before, since).map { it.id }

    private val history = listOf("1", "2", "3", "4").map { message(it) }

    @Test
    fun `an empty chat gets everything`() {
        assertEquals(listOf("1", "2", "3", "4"), missing(history))
    }

    @Test
    fun `new messages that arrived in the meantime are not repeated`() {
        assertEquals(listOf("1", "2", "3"), missing(history, since = listOf(message("4"), message("5"))))
    }

    @Test
    fun `after a break only what came since then is added`() {
        assertEquals(listOf("3", "4"), missing(history, before = listOf(message("0"), message("2"))))
        // "1" is older than what the chat shows, even though it isn't there anymore
        assertEquals(listOf("3"), missing(history, listOf(message("2")), listOf(message("4"))))
        // A long break
        assertEquals(listOf("1", "2", "3", "4"), missing(history, before = listOf(message("0"))))
    }

    @Test
    fun `what the user wrote is not repeated`() {
        val written = message(null, "hello", "Me")
        assertEquals(
            listOf("1"),
            missing(listOf(message("1"), message("2", "hello", "me")), before = listOf(written))
        )
    }

    @Test
    fun `the lines of the service can be read`() {
        // Some tags have no "=", and the last word can come without a colon
        val line = IrcMessageReader.read(
            ChatHistory.parse(
                "@color;id=de25;subscriber=0;badges;emotes=25:0-4;historical=1;display-name=Someone;" +
                        "badge-info;flags;room-id=1;user-id=2 :someone!someone@someone.tmi.twitch.tv PRIVMSG #channel Kappa"
            )!!
        )!!
        assertEquals("de25", line.id)
        assertEquals("Someone", line.name)
        assertEquals("Kappa", line.text)
        assertEquals(IrcMessageReader.defaultColor("Someone"), line.color)
    }

    @Test
    fun `a broken line is skipped`() {
        assertNull(ChatHistory.parse("")?.let { IrcMessageReader.read(it) })
        assertNull(ChatHistory.parse("nonsense")?.let { IrcMessageReader.read(it) })
    }
}
