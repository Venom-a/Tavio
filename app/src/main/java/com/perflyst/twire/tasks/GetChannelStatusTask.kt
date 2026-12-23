package com.perflyst.twire.tasks

import com.perflyst.twire.misc.Utils
import com.perflyst.twire.model.ChannelInfo
import com.perflyst.twire.model.ChannelStatus
import com.perflyst.twire.model.StreamInfo
import com.perflyst.twire.model.UserInfo
import com.perflyst.twire.service.Service
import com.perflyst.twire.service.Settings
import org.json.JSONException
import org.json.JSONObject
import timber.log.Timber
import java.time.Instant
import java.time.format.DateTimeParseException
import java.util.concurrent.Callable
import java.util.concurrent.TimeUnit

/**
 * Finds out which of the channels are live, which are verified and which have new videos. Doesn't
 * need the user to be logged in. Returns null if Twitch couldn't be reached.
 */
class GetChannelStatusTask(private val channels: List<ChannelInfo>) :
    Callable<List<ChannelStatus>?> {
    override fun call(): List<ChannelStatus>? = channels.chunked(MAX_CHANNELS).flatMap { chunk ->
        val data = Service.graphQL(QUERY, mapOf("ids" to chunk.map { it.userId })) ?: return null
        val users = data.optJSONArray("users") ?: return null
        // Channels that were closed or banned are missing from the answer
        val usersById = (0..<users.length())
            .mapNotNull { users.optJSONObject(it) }
            .associateBy { it.optString("id") }

        chunk.map { channel ->
            val user = usersById[channel.userId] ?: return@map ChannelStatus(channel)
            try {
                read(channel, user)
            } catch (e: JSONException) {
                Timber.e(e, "Failed to read a channel")
                ChannelStatus(channel)
            } catch (e: DateTimeParseException) {
                Timber.e(e, "Failed to read a date of a channel")
                ChannelStatus(channel)
            }
        }
    }

    private fun read(channel: ChannelInfo, user: JSONObject): ChannelStatus {
        // The channel's own page shows this one, and search results come without a picture
        Utils.safeUrl(user.stringOrNull("profileImageURL"))?.let { channel.logoURL = it }
        if (channel.streamDescription.isNullOrBlank()) {
            channel.streamDescription = user.stringOrNull("description")
        }

        val followers = user.optJSONObject("followers")
        return ChannelStatus(
            channel,
            isVerified = user.optJSONObject("roles")?.optBoolean("isPartner") == true,
            stream = user.optJSONObject("stream")?.let { readStream(channel, it) },
            newVideos = countNewVideos(channel, user),
            followers = followers?.optInt("totalCount")
        )
    }

    private fun readStream(channel: ChannelInfo, stream: JSONObject): StreamInfo {
        val tags = stream.optJSONArray("freeformTags")
        return StreamInfo(
            UserInfo(channel.userId, channel.login, channel.displayName),
            stream.optJSONObject("game")?.stringOrNull("displayName"),
            stream.optInt("viewersCount"),
            stream.stringOrNull("previewImageURL"),
            Instant.parse(stream.getString("createdAt")).toEpochMilli(),
            stream.stringOrNull("title"),
            tags = (0..<(tags?.length() ?: 0))
                .mapNotNull { tags!!.optJSONObject(it)?.stringOrNull("name") }
        )
    }

    private fun countNewVideos(channel: ChannelInfo, user: JSONObject): Int {
        val videos = user.optJSONObject("videos")?.optJSONArray("edges") ?: return 0
        // Channels the user never or rarely opens would otherwise count every video they have
        val since = maxOf(
            Settings.getChannelVisit(channel.userId),
            System.currentTimeMillis() - TimeUnit.DAYS.toMillis(MAX_AGE_DAYS)
        )

        return (0..<videos.length()).count {
            val published =
                videos.getJSONObject(it).getJSONObject("node").stringOrNull("publishedAt")
            published != null && Instant.parse(published).toEpochMilli() > since
        }
    }

    private fun JSONObject.stringOrNull(name: String): String? =
        if (isNull(name)) null else getString(name).ifBlank { null }

    companion object {
        private const val MAX_CHANNELS = 100
        private const val MAX_AGE_DAYS = 7L

        private const val QUERY =
            "query(\$ids: [ID!]) { users(ids: \$ids) { id description profileImageURL(width: 300) " +
                    "roles { isPartner } followers { totalCount } stream { title viewersCount createdAt " +
                    "previewImageURL(width: 320, height: 180) game { displayName } " +
                    "freeformTags { name } } " +
                    "videos(first: 15, sort: TIME) { edges { node { publishedAt } } } } }"
    }
}
