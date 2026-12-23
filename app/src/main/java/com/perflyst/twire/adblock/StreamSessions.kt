package com.perflyst.twire.adblock

import androidx.media3.common.MediaItem
import com.perflyst.twire.model.Quality
import com.perflyst.twire.service.Service
import com.perflyst.twire.tasks.GetStreamURL
import okhttp3.Request

/**
 * Remembers how each live stream was opened. Twitch decides about ads every time a stream is
 * opened, so opening it once more can bring new ads, and going on with an earlier one doesn't.
 */
object StreamSessions {
    /** Twitch still knows a stream that nobody has watched for this long */
    private const val MAX_IDLE_MS = 3 * 60 * 1000L
    private const val MAX_REMEMBERED = 12
    private const val PLAYLIST_START = "#EXTM3U"

    /** A live stream that was opened on Twitch */
    class Session internal constructor(
        val channel: String,
        val playerType: String?,
        val qualities: MutableMap<String, Quality>,
        internal val overview: String
    ) {
        @Volatile
        private var lastUsed = System.currentTimeMillis()

        internal val isFresh get() = System.currentTimeMillis() - lastUsed in 0..MAX_IDLE_MS

        internal fun markUsed() {
            lastUsed = System.currentTimeMillis()
        }

        internal fun qualityOf(url: String): String? =
            qualities.entries.firstOrNull { it.value.url == url }?.key

        internal fun urlOf(quality: String): String =
            (qualities[quality] ?: qualities.getValue(GetStreamURL.QUALITY_AUTO)).url

        /** Checks the newest bit of the stream. Takes a request, so not for the UI thread. */
        internal fun load(quality: String): AdDetector.Playlist? {
            // "Auto" is only a list of the others
            val url = qualities[quality]?.takeIf { quality != GetStreamURL.QUALITY_AUTO }?.url
                ?: qualities.entries.firstOrNull { it.key != GetStreamURL.QUALITY_AUTO }?.value?.url
                ?: return null
            val request = Request.Builder()
                .url(url)
                .header("Referer", "https://player.twitch.tv")
                .header("Origin", "https://player.twitch.tv")
                .build()
            val text = Service.makeRequest(request)?.body ?: return null
            if (!text.startsWith(PLAYLIST_START)) return null

            markUsed()
            return AdDetector.parse(text).takeIf { it.parts.isNotEmpty() }
        }
    }

    private val current = HashMap<String, Session>()
    private val remembered = ArrayDeque<Session>()

    /**
     * Gets the addresses of a live stream. Goes on with the earlier session if there is one, for
     * example when the user comes back to a stream. Takes requests, so not for the UI thread.
     */
    fun start(channel: String, playerType: String?): MutableMap<String, Quality> {
        val earlier = synchronized(this) { current[channel] }
        if (earlier != null && earlier.isFresh && earlier.load(GetStreamURL.QUALITY_AUTO) != null) {
            return earlier.qualities
        }

        val task = GetStreamURL(channel, null, playerType, "", false)
        val qualities = task.call()
        session(channel, playerType, task, qualities)?.let(::use)
        return qualities
    }

    /** Opens the stream once more, without using it yet */
    internal fun open(channel: String, playerType: String): Session? {
        val task = GetStreamURL(channel, null, playerType, "", false)
        return session(channel, playerType, task, task.call())
    }

    private fun session(
        channel: String, playerType: String?, task: GetStreamURL, qualities: MutableMap<String, Quality>
    ): Session? {
        val overview = task.overview?.takeIf { it.startsWith(PLAYLIST_START) } ?: return null
        if (!qualities.containsKey(GetStreamURL.QUALITY_AUTO)) return null
        return Session(channel, playerType, qualities, overview)
    }

    @Synchronized
    internal fun use(session: Session) {
        session.markUsed()
        current[session.channel] = session
        remembered.addLast(session)
        if (remembered.size > MAX_REMEMBERED) {
            val oldest = remembered.removeFirst()
            if (current[oldest.channel] === oldest) current.remove(oldest.channel)
        }
    }

    /** It stopped working, so open the stream again the next time */
    @Synchronized
    internal fun forget(session: Session) {
        if (current[session.channel] === session) current.remove(session.channel)
        remembered.remove(session)
    }

    @Synchronized
    internal fun find(url: String): Session? =
        remembered.lastOrNull { it.qualityOf(url) != null }

    /**
     * The list of qualities that Twitch sent when the stream was opened. Loading it again would
     * open the stream once more.
     */
    internal fun overview(url: String): String? =
        find(url)?.takeIf { it.isFresh && it.qualityOf(url) == GetStreamURL.QUALITY_AUTO }?.overview

    /** The ad blocker may have gone on with another session since these addresses were loaded */
    fun newest(qualities: MutableMap<String, Quality>): MutableMap<String, Quality> {
        val url = qualities[GetStreamURL.QUALITY_AUTO]?.url ?: return qualities
        val session = find(url) ?: return qualities
        return synchronized(this) { current[session.channel] }?.qualities ?: qualities
    }

    fun newest(item: MediaItem): MediaItem {
        val url = item.localConfiguration?.uri?.toString() ?: return item
        val session = find(url) ?: return item
        val newest = synchronized(this) { current[session.channel] } ?: return item
        if (newest === session) return item
        return item.buildUpon().setUri(newest.urlOf(session.qualityOf(url)!!)).build()
    }
}
