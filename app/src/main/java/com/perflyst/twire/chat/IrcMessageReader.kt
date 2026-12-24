package com.perflyst.twire.chat

import com.github.twitch4j.chat.events.channel.IRCMessageEvent
import com.perflyst.twire.model.ChatReply
import com.perflyst.twire.model.Emote
import java.util.regex.Pattern

/**
 * Turns a line received from Twitch chat into what should be shown for it. Kept apart from
 * [ChatManager] so it can be tested without a connection.
 */
internal object IrcMessageReader {
    private const val ACTION_PREFIX = "\u0001ACTION "

    private val emotePattern: Pattern = Pattern.compile("([^:/]+):((?:\\d+-\\d+,?)+)")

    // The colors, in this order, that Twitch gives to people who never picked one themselves
    private val defaultColors = listOf(
        "#FF0000", "#0000FF", "#008000", "#B22222", "#FF7F50",
        "#9ACD32", "#FF4500", "#2E8B57", "#DAA520", "#D2691E",
        "#5F9EA0", "#1E90FF", "#FF69B4", "#8A2BE2", "#00FF7F"
    )

    class Line(
        val id: String?,
        val name: String,
        val color: String,
        val text: String,
        /** Text from Twitch itself, like "X subscribed for 5 months". Empty for normal messages. */
        val systemMessage: String,
        /** The message that this one replies to */
        val reply: ChatReply? = null,
        /** The "@name " that Twitch puts in front of a reply. It isn't a part of [text]. */
        val replyMention: String = ""
    )

    /**
     * @return The content to show, or null if this line isn't something that appears in the chat
     */
    fun read(event: IRCMessageEvent): Line? {
        // PRIVMSG is everything people write, including /me messages and cheers. USERNOTICE is
        // everything Twitch announces, including subscriptions, gifts, raids and announcements.
        val isNotice = event.commandType == "USERNOTICE"
        if (!isNotice && event.commandType != "PRIVMSG") return null

        // A gift to the whole community is announced once, and then again for every single receiver
        if (tag(event, "msg-id") == "subgift" && tag(event, "msg-param-community-gift-id").isNotEmpty()) {
            return null
        }

        val text = event.message.orElse("").let {
            if (it.startsWith(ACTION_PREFIX)) it.removePrefix(ACTION_PREFIX).removeSuffix("\u0001") else it
        }
        val systemMessage = if (isNotice) tag(event, "system-msg") else ""
        if (text.isEmpty() && systemMessage.isEmpty()) return null

        val login = event.userName ?: ""
        val displayName = tag(event, "display-name")
        // Some names are shown in another script. The login is what is needed to mention those people.
        val name = if (displayName.equals(login, ignoreCase = true)) displayName else login

        val reply = readReply(event)
        val replyMention = if (reply == null) "" else findReplyMention(event, text)

        return Line(
            tag(event, "id").ifEmpty { null },
            name,
            tag(event, "color").ifEmpty { defaultColor(name) },
            text.removePrefix(replyMention),
            systemMessage,
            reply,
            replyMention
        )
    }

    private fun readReply(event: IRCMessageEvent): ChatReply? {
        val id = tag(event, "reply-parent-msg-id")
        if (id.isEmpty()) return null

        val name = tag(event, "reply-parent-display-name")
            .ifEmpty { tag(event, "reply-parent-user-login") }
        return ChatReply(id, name, tag(event, "reply-parent-msg-body"))
    }

    private fun findReplyMention(event: IRCMessageEvent, text: String): String {
        for (tag in listOf("reply-parent-display-name", "reply-parent-user-login")) {
            val mention = "@${tag(event, tag)} "
            // Without anything behind it, the mention is all there is to show
            if (mention.length > 2 && text.length > mention.length &&
                text.startsWith(mention, ignoreCase = true)
            ) return text.take(mention.length)
        }
        return ""
    }

    private fun tag(event: IRCMessageEvent, name: String): String = event.getTagValue(name).orElse("")

    /**
     * Picks the same color as the Twitch website for someone who never picked one
     */
    fun defaultColor(name: String): String {
        if (name.isEmpty()) return defaultColors[0]
        return defaultColors[(name.first().code + name.last().code) % defaultColors.size]
    }

    /**
     * Finds the Twitch emotes in a message
     *
     * @param emotesTag The emote ids and their positions as sent by Twitch, like "25:0-4,12-16/1902:6-10"
     * @param removed   What was taken off the start of the text. Twitch's positions still include it.
     * @return The emotes by the index in [text] where they start
     */
    fun findTwitchEmotes(
        emotesTag: String, text: String, removed: String = ""
    ): MutableMap<Int, Emote> {
        val emotes: MutableMap<Int, Emote> = HashMap()
        val codePoints = text.codePointCount(0, text.length)
        val offset = removed.codePointCount(0, removed.length)
        val matcher = emotePattern.matcher(emotesTag)

        while (matcher.find()) {
            for (range in matcher.group(2)!!.split(",").filter { it.isNotEmpty() }) {
                val (first, last) = range.split("-").map { it.toInt() - offset }
                if (first < 0 || first > last || last >= codePoints) continue

                // Twitch counts characters, but an emoji takes up two places in a string
                val start = text.offsetByCodePoints(0, first)
                val end = text.offsetByCodePoints(start, last - first + 1)
                emotes[start] = Emote.Twitch(text.substring(start, end), matcher.group(1)!!)
            }
        }

        return emotes
    }
}
