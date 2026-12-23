package com.perflyst.twire.adblock

import android.widget.TextView
import androidx.core.view.isVisible
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.MutableLiveData
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.hls.HlsManifest
import androidx.media3.ui.PlayerView
import com.perflyst.twire.R
import com.perflyst.twire.service.Settings.streamPlayerAdBlock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber

/** What to do about ads in live streams */
enum class AdBlock {
    /** Look for a copy of the stream without ads, and hide the ads as long as there is none */
    VAFT,

    /** Let a server in another country open the stream */
    PROXY,
    OFF
}

/**
 * Keeps ads out of live streams in the way of the "vaft" script of TwitchAdSolutions
 * (https://github.com/pixeltris/TwitchAdSolutions): when an ad starts, it opens the stream a few
 * more times and goes on with the first copy that has no ads. Until then the ad is covered and
 * silent.
 *
 * Works on the player itself, so also in the mini player and in the background. Everything here
 * happens on the main thread.
 */
@UnstableApi
class AdBlocker(private val player: Player) : Player.Listener {
    private val scope: CoroutineScope = MainScope()
    private var channel: String? = null
    private var playlist = AdDetector.nothing
    private var watching: Job? = null
    private var search: Job? = null
    private var nextSearch = 0L

    init {
        player.addListener(this)
    }

    fun release() {
        uncover()
        player.removeListener(this)
        scope.cancel()
    }

    private val session: StreamSessions.Session?
        get() {
            if (streamPlayerAdBlock != AdBlock.VAFT) return null
            return currentUrl?.let { StreamSessions.find(it) }
        }

    private val currentUrl get() = player.currentMediaItem?.localConfiguration?.uri?.toString()

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        playlist = AdDetector.nothing
        search?.cancel()
        // Going on with another copy of the same stream happens under the cover
        val newChannel = session?.channel
        if (newChannel == null || newChannel != channel) {
            uncover()
            nextSearch = 0
        }
        channel = newChannel
    }

    /** Also called each time the player has loaded the next bit of the stream */
    override fun onTimelineChanged(timeline: Timeline, reason: Int) {
        val session = session
        if (session == null) {
            playlist = AdDetector.nothing
            search?.cancel()
            uncover()
            return
        }

        val loaded = (player.currentManifest as? HlsManifest)?.mediaPlaylist ?: return
        session.markUsed()
        playlist = AdDetector.read(
            loaded.segments.map { AdDetector.Segment(it.title, it.durationUs / 1000) },
            loaded.tags,
            if (loaded.hasProgramDateTime) loaded.startTimeUs / 1000 else 0
        )

        if (playlist.endsWithAd) findCopyWithoutAds(session) else search?.cancel()
        if (playlist.hasAds) watchPosition()
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_IDLE || playbackState == Player.STATE_ENDED) uncover()
    }

    override fun onPlayerError(error: PlaybackException) {
        session?.let { StreamSessions.forget(it) }
    }

    override fun onVolumeChanged(volume: Float) {
        if (!isCovered || volume == 0f) return
        // For after the ad
        userVolume = volume
        player.volume = 0f
    }

    /** The player is a few seconds behind what it has loaded, so an ad isn't on screen right away */
    private fun watchPosition() {
        if (watching?.isActive == true) return

        watching = scope.launch {
            while (isActive) {
                if (playlist.isAdAt(player.currentPosition)) {
                    cover(playlist.adTimeLeftMs(player.currentPosition))
                } else if (playlist.parts.isNotEmpty() && player.playbackState == Player.STATE_READY) {
                    uncover()
                }
                if (!isCovered && !playlist.hasAds) break
                delay(200)
            }
        }
    }

    private fun cover(timeLeftMs: Long?) {
        if (!isCovered) {
            isCovered = true
            userVolume = player.volume
            player.volume = 0f
        }
        val seconds = if (timeLeftMs == null) UNKNOWN else ((timeLeftMs + 999) / 1000).toInt()
        if (secondsLeft.value != seconds) secondsLeft.value = seconds
    }

    private fun uncover() {
        if (!isCovered) return
        isCovered = false
        player.volume = userVolume
        secondsLeft.value = null
    }

    private fun findCopyWithoutAds(session: StreamSessions.Session) {
        val now = System.currentTimeMillis()
        if (search?.isActive == true || now < nextSearch) return
        nextSearch = now + SEARCH_INTERVAL_MS
        val quality = currentUrl?.let { session.qualityOf(it) } ?: return

        search = scope.launch {
            val copies = coroutineScope {
                playerTypes.filter { it != session.playerType }
                    .map { async(Dispatchers.IO) { tryOrNull { StreamSessions.open(session.channel, it) } } }
                    .awaitAll().filterNotNull()
            }

            // Every copy can start with ads of its own, but they often end sooner
            val copy = withTimeoutOrNull(MAX_SEARCH_MS) { firstWithoutAds(copies, quality) }
                ?: return@launch
            val timeLeft = playlist.adTimeLeftMs(player.currentPosition)
            if (timeLeft != null && timeLeft < WORTH_LOADING_MS) return@launch

            Timber.d("Going on with a copy of the stream without ads (%s)", copy.playerType)
            val item = player.currentMediaItem ?: return@launch
            StreamSessions.use(copy)
            player.setMediaItem(item.buildUpon().setUri(copy.urlOf(quality)).build())
            player.prepare()
        }
    }

    private suspend fun firstWithoutAds(
        copies: List<StreamSessions.Session>, quality: String
    ): StreamSessions.Session? = coroutineScope {
        var left = copies
        while (left.isNotEmpty()) {
            val loaded = left.map { async(Dispatchers.IO) { it to tryOrNull { it.load(quality) } } }.awaitAll()
            loaded.firstOrNull { it.second?.endsWithoutAds(CLEAN_PARTS) == true }
                ?.let { return@coroutineScope it.first }
            left = loaded.filter { it.second != null }.map { it.first }
            delay(CHECK_INTERVAL_MS)
        }
        null
    }

    /** An answer that makes no sense must not stop the stream that is playing */
    private fun <T> tryOrNull(load: () -> T?): T? = try {
        load()
    } catch (e: Exception) {
        Timber.e(e, "Failed to load a copy of the stream")
        null
    }

    companion object {
        /** Twitch can treat these differently. They all have the full quality. */
        private val playerTypes = listOf("site", "popout", "mobile_web")
        private const val CLEAN_PARTS = 3
        private const val CHECK_INTERVAL_MS = 2_000L
        private const val SEARCH_INTERVAL_MS = 20_000L
        private const val MAX_SEARCH_MS = 180_000L
        private const val WORTH_LOADING_MS = 5_000L
        private const val UNKNOWN = 0

        private var isCovered = false
        private var userVolume = 1f

        /** How long the current ad still takes. [UNKNOWN] if Twitch didn't say, null without an ad. */
        private val secondsLeft = MutableLiveData<Int?>(null)

        /** The volume that the user chose, which is not the real one during an ad */
        fun getVolume(player: Player): Float = if (isCovered) userVolume else player.volume

        fun setVolume(player: Player, volume: Float) {
            if (isCovered) userVolume = volume else player.volume = volume
        }

        /** Shows how long the ad takes, in place of the ad */
        fun coverAds(view: PlayerView, owner: LifecycleOwner) {
            val cover = view.findViewById<TextView>(R.id.ad_cover) ?: return
            secondsLeft.observe(owner) { seconds ->
                cover.isVisible = seconds != null
                if (seconds == null) return@observe
                cover.text = if (seconds == UNKNOWN) view.context.getString(R.string.ad_hidden)
                else view.context.getString(R.string.ad_hidden_seconds, seconds)
            }
        }
    }
}
