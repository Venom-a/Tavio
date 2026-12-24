package com.perflyst.twire.model

import com.perflyst.twire.chat.ChatManager
import java.util.Locale

/** The message that another one replies to */
data class ChatReply(
    @JvmField val id: String?,
    @JvmField val name: String,
    @JvmField val message: String
) {
    /**
     * @return The position of the message that is replied to, or -1 if it isn't there
     */
    fun findOriginal(messages: List<ChatMessage>): Int {
        val position = messages.indexOfLast { it.id != null && it.id == id }
        if (position >= 0) return position

        // Twitch gives no id for the messages that were sent from here
        return messages.indexOfLast {
            it.id == null && it.name.equals(name, ignoreCase = true) &&
                    (it.message == message ||
                            "@${it.reply?.name} ${it.message}".equals(message, ignoreCase = true))
        }
    }
}

data class ChatMessage(
    @JvmField val message: String,
    @JvmField val name: String,
    @JvmField val color: String?,
    @JvmField val badges: MutableList<Badge?>,
    @JvmField val emotes: Map<Int, Emote>,
    @JvmField var isHighlight: Boolean
) {
    var id: String? = null

    @JvmField
    var systemMessage: String = ""

    @JvmField
    var reply: ChatReply? = null

    init {
        ChatManager.ffzBadgeMap?.let { ffzBadgeMap ->
            // Load any special FFZ badges the user has
            for (badge in ffzBadgeMap[name.lowercase(Locale.getDefault())]) {
                if (badge.replaces != null) {
                    for (i in badges.indices) {
                        if (badges[i] != null && badges[i]!!.name == badge.replaces) {
                            badges[i] = badge
                            break
                        }
                    }
                } else {
                    badges.add(badge)
                }
            }
        }
    }

    companion object {
        @JvmStatic
        fun getEmotesFromMessage(message: String, emoteMap: Map<String, Emote>): Map<Int, Emote> {
            var position = 0
            val foundEmotes: MutableMap<Int, Emote> = HashMap()
            for (word in message.split(" ".toRegex()).dropLastWhile { it.isEmpty() }
                .toTypedArray()) {
                val emote = emoteMap[word]
                if (emote != null) {
                    foundEmotes[position] = emote
                }
                position += word.length + 1
            }

            return foundEmotes
        }
    }
}
