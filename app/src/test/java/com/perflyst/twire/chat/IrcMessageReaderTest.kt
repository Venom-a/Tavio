package com.perflyst.twire.chat

import com.github.twitch4j.chat.events.channel.IRCMessageEvent
import com.github.twitch4j.chat.util.MessageParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class IrcMessageReaderTest {
    // The same parser that the app's chat connection uses
    private fun event(raw: String): IRCMessageEvent =
        MessageParser.parse(raw, emptyMap(), emptyMap(), emptyList())!!

    private fun message(login: String, text: String, tags: String = "color=;display-name=$login") =
        event("@$tags;id=abc-1;room-id=1;user-id=2 :$login!$login@$login.tmi.twitch.tv PRIVMSG #channel :$text")

    private fun notice(tags: String, text: String? = null) =
        event("@$tags;id=abc-2;room-id=1;user-id=2 :tmi.twitch.tv USERNOTICE #channel" + if (text == null) "" else " :$text")

    @Test
    fun `messages of people without a color are shown whatever their name is`() {
        val names = listOf(
            "juppyy_", "ysr8lol", "racecarraccoon", "hodgie135", // These went missing
            "lil_khan_", "billy_thekid39", "meister_browser", "billybobjr0481", "joe_hillman_"
        ) + (1..5000).map { "viewer$it" }

        for (name in names) {
            val line = IrcMessageReader.read(message(name, "hello"))
            assertNotNull(name, line)
            assertEquals(name, line!!.name)
            assertEquals("hello", line.text)
        }
    }

    @Test
    fun `people without a color get the same one as on the website`() {
        assertEquals("#9ACD32", IrcMessageReader.defaultColor("billy_thekid39"))
        assertEquals("#1E90FF", IrcMessageReader.defaultColor("Meister_Browser"))
    }

    @Test
    fun `a chosen color and the spelling of the name are kept`() {
        val line = IrcMessageReader.read(message("someone", "hi", "color=#12AB34;display-name=SomeOne"))!!
        assertEquals("#12AB34", line.color)
        assertEquals("SomeOne", line.name)
        assertEquals("abc-1", line.id)
    }

    @Test
    fun `names in another script fall back to the login`() {
        assertEquals("wang", IrcMessageReader.read(message("wang", "hi", "color=;display-name=王"))!!.name)
    }

    @Test
    fun `me messages and cheers are shown`() {
        assertEquals("waves", IrcMessageReader.read(message("someone", "\u0001ACTION waves\u0001"))!!.text)
        assertEquals(
            "Cheer100 nice",
            IrcMessageReader.read(message("someone", "Cheer100 nice", "bits=100;color=;display-name=someone"))!!.text
        )
    }

    @Test
    fun `a reply is shown with the message it answers`() {
        val tags = "color=;display-name=kram;reply-parent-msg-id=xyz;reply-parent-user-login=ebrin123;" +
                "reply-parent-display-name=Ebrin123;reply-parent-msg-body=buddy\\su'd\\sbe\\ssurprised\\:\\sreally"
        val line = IrcMessageReader.read(message("kram", "@Ebrin123 Kappa hi", tags))!!

        assertEquals("Ebrin123", line.reply!!.name)
        assertEquals("buddy u'd be surprised; really", line.reply!!.message)
        assertEquals("Kappa hi", line.text)

        // Twitch counts from the start of the original text
        val emotes = IrcMessageReader.findTwitchEmotes("25:10-14", line.text, line.replyMention)
        assertEquals(setOf(0), emotes.keys)
        assertEquals("Kappa", emotes[0]!!.keyword)
    }

    @Test
    fun `a mention stays when the message is not a reply or has nothing else`() {
        val normal = IrcMessageReader.read(message("kram", "@Ebrin123 hi"))!!
        assertEquals("@Ebrin123 hi", normal.text)
        assertNull(normal.reply)

        val tags = "color=;display-name=kram;reply-parent-msg-id=xyz;reply-parent-user-login=ebrin123;" +
                "reply-parent-display-name=Ebrin123;reply-parent-msg-body=hi"
        assertEquals("@Ebrin123 ", IrcMessageReader.read(message("kram", "@Ebrin123 ", tags))!!.text)
    }

    @Test
    fun `subscriptions raids and announcements are shown`() {
        val sub = IrcMessageReader.read(
            notice("login=someone;display-name=SomeOne;color=;msg-id=resub;system-msg=SomeOne\\shas\\ssubscribed\\sfor\\s5\\smonths!", "love it")
        )!!
        assertEquals("SomeOne has subscribed for 5 months!", sub.systemMessage)
        assertEquals("love it", sub.text)
        assertEquals("SomeOne", sub.name)

        val raid = IrcMessageReader.read(
            notice("login=someone;display-name=SomeOne;color=;msg-id=raid;system-msg=12\\sraiders\\sfrom\\sSomeOne\\shave\\sjoined!")
        )!!
        assertEquals("12 raiders from SomeOne have joined!", raid.systemMessage)
        assertEquals("", raid.text)

        assertEquals(
            "read the rules",
            IrcMessageReader.read(notice("login=mod;display-name=mod;color=;msg-id=announcement;system-msg=", "read the rules"))!!.text
        )
    }

    @Test
    fun `a gift to the community is announced once`() {
        assertNotNull(IrcMessageReader.read(notice("login=a;display-name=a;msg-id=submysterygift;system-msg=a\\sis\\sgifting\\s50")))
        assertNull(IrcMessageReader.read(notice("login=a;display-name=a;msg-id=subgift;msg-param-community-gift-id=9;system-msg=a\\sgifted\\sb")))
        assertNotNull(IrcMessageReader.read(notice("login=a;display-name=a;msg-id=subgift;system-msg=a\\sgifted\\sb")))
    }

    @Test
    fun `other lines are not messages`() {
        assertNull(IrcMessageReader.read(event("@room-id=1 :tmi.twitch.tv ROOMSTATE #channel")))
        assertNull(IrcMessageReader.read(event(":a!a@a.tmi.twitch.tv JOIN #channel")))
    }

    @Test
    fun `emotes are found after an emoji and bad positions are ignored`() {
        val text = "\uD83D\uDE02 Kappa hi Kappa"
        val emotes = IrcMessageReader.findTwitchEmotes("25:2-6,11-15/emotesv2_ab:40-44", text)
        assertEquals(setOf(3, 12), emotes.keys)
        assertEquals("Kappa", emotes[3]!!.keyword)
        assertEquals("Kappa", text.substring(12, 12 + emotes[12]!!.keyword.length))
        assertEquals(emptyMap<Int, Any>(), IrcMessageReader.findTwitchEmotes("", "hello"))
    }
}
