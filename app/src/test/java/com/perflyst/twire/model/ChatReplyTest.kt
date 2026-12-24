package com.perflyst.twire.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ChatReplyTest {
    private fun message(id: String?, text: String, name: String = "Someone") =
        ChatMessage(text, name, null, ArrayList(), emptyMap(), false).also { it.id = id }

    @Test
    fun `the original is found by its id`() {
        val messages = listOf(message("1", "gg"), message("2", "gg"), message("3", "gg"))
        assertEquals(1, ChatReply("2", "Someone", "gg").findOriginal(messages))
    }

    @Test
    fun `another message with the same text is not taken for the original`() {
        val messages = listOf(message("1", "gg"), message(null, "gg", "Me"))
        assertEquals(-1, ChatReply("0", "Someone", "gg").findOriginal(messages))
        assertEquals(-1, ChatReply(null, "Someone", "gg").findOriginal(messages))
        assertEquals(-1, ChatReply("0", "Someone", "gg").findOriginal(emptyList()))
    }

    @Test
    fun `what the user wrote is found without an id`() {
        val reply = message(null, "thanks", "Me").also { it.reply = ChatReply("1", "Someone", "gg") }
        val messages = listOf(message("1", "gg"), message(null, "hello", "Me"), reply)

        assertEquals(1, ChatReply("8", "me", "hello").findOriginal(messages))
        // Twitch puts the name in front of a message that was a reply itself
        assertEquals(2, ChatReply("9", "me", "@someone thanks").findOriginal(messages))
    }
}
