package com.perflyst.twire.chat

import com.github.twitch4j.chat.events.channel.IRCMessageEvent
import com.github.twitch4j.chat.util.MessageParser
import com.perflyst.twire.model.ChatMessage
import com.perflyst.twire.service.Service
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.json.JSONObject
import timber.log.Timber

/**
 * The messages that were sent before the user opened the chat. Twitch only sends new ones, so these
 * come from https://recent-messages.robotty.de/, which other chat apps use as well.
 */
internal object ChatHistory {
    private const val LIMIT = 100

    /**
     * The service leaves out the colon in front of a message of a single word. That is allowed, but
     * the parser then takes the message for something else.
     */
    private val missingColon = Regex("^((?:@\\S+ )?:\\S+ [A-Z]+ #\\S+) (?=[^:])")

    /**
     * @return The last messages of the chat, from old to new. Empty if they can't be loaded.
     */
    fun load(channelLogin: String): List<IRCMessageEvent> {
        val url = "https://recent-messages.robotty.de/api/v2/recent-messages/".toHttpUrl().newBuilder()
            .addPathSegment(channelLogin.lowercase())
            .addQueryParameter("limit", LIMIT.toString())
            .addQueryParameter("hide_moderation_messages", "true")
            .addQueryParameter("hide_moderated_messages", "true")
            .addQueryParameter("redacted_messages", "omit")
            .build()
        val request = Request.Builder().url(url).header("User-Agent", "Tavio").build()

        return try {
            val lines = JSONObject(Service.makeRequest(request)?.body ?: return emptyList())
                .optJSONArray("messages") ?: return emptyList()
            (0 until lines.length()).mapNotNull { parse(lines.getString(it)) }
        } catch (e: Exception) {
            // The chat works without them
            Timber.e(e, "Failed to load the earlier messages")
            emptyList()
        }
    }

    fun parse(line: String): IRCMessageEvent? = try {
        MessageParser.parse(
            missingColon.replaceFirst(line, "$1 :"), emptyMap(), emptyMap(), emptyList()
        )
    } catch (e: Exception) {
        Timber.e(e, "Failed to read an earlier message")
        null
    }

    /**
     * Finds what the chat doesn't show yet. It can already have messages: from before the user left
     * the app for a moment, and new ones that arrived while the earlier ones were loading.
     *
     * @param before What the chat showed before it connected
     * @param since  What it received since then
     * @return The messages that belong between those two
     */
    fun findMissing(
        history: List<ChatMessage>, before: List<ChatMessage>, since: List<ChatMessage>
    ): List<ChatMessage> {
        val idsBefore = before.mapNotNullTo(HashSet()) { it.id }
        val idsSince = since.mapNotNullTo(HashSet()) { it.id }
        // What the user wrote is shown right away, when Twitch hasn't given it an id yet
        val written = (before + since).filter { it.id == null }
            .mapTo(HashSet()) { it.name.lowercase() to it.message }

        return history.drop(history.indexOfLast { it.id in idsBefore } + 1).filter {
            it.id !in idsSince && (it.name.lowercase() to it.message) !in written
        }
    }
}
