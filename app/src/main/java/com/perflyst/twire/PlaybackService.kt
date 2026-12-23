package com.perflyst.twire

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Player.PositionInfo
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.SilenceSkippingAudioProcessor
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSession.ConnectionResult
import androidx.media3.session.MediaSession.ConnectionResult.AcceptedResultBuilder
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.perflyst.twire.adblock.AdBlocker
import com.perflyst.twire.adblock.SessionDataSource
import com.perflyst.twire.lowlatency.LLHlsPlaylistParserFactory
import com.perflyst.twire.service.Settings.setVodProgress
import com.perflyst.twire.service.Settings.skipSilence

@UnstableApi
class PlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private lateinit var adBlocker: AdBlocker

    override fun onCreate() {
        super.onCreate()
        val player: ExoPlayer = ExoPlayer.Builder(this, createRenderersFactory(), mediaSourceFactory)
            .setSeekParameters(SeekParameters.CLOSEST_SYNC)
            .setSeekBackIncrementMs(10000)
            .setSeekForwardIncrementMs(10000)
            .setHandleAudioBecomingNoisy(true)
            .build()
        mediaSession = MediaSession.Builder(this, player)
            .setCallback(MediaSessionCallback(player)).build()
        adBlocker = AdBlocker(player)

        player.addListener(object : Player.Listener {
            override fun onPositionDiscontinuity(
                oldPosition: PositionInfo,
                newPosition: PositionInfo,
                reason: Int
            ) {
                if (oldPosition.mediaItem === newPosition.mediaItem || oldPosition.mediaItem == null || oldPosition.mediaItem!!.mediaId.isEmpty()) return

                setVodProgress(oldPosition.mediaItem!!.mediaId, oldPosition.positionMs)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                // These are choices for recordings, and would make a live stream stutter
                if (mediaItem != null && mediaItem.mediaId.isEmpty()) {
                    player.setPlaybackSpeed(1f)
                    player.skipSilenceEnabled = false
                }
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                val media = player.currentMediaItem
                if (media != null) {
                    if (media.mediaId.isEmpty()) {
                        player.seekToDefaultPosition() // Go forward to live
                    } else if (!playWhenReady) {
                        setVodProgress(media.mediaId, player.currentPosition)
                    }
                }
            }
        })
    }

    /**
     * The same as the default, but with a silence skipper that leaves room around speech
     */
    private fun createRenderersFactory() = object : DefaultRenderersFactory(this) {
        override fun buildAudioSink(
            context: Context,
            enableFloatOutput: Boolean,
            enableAudioTrackPlaybackParams: Boolean
        ): AudioSink {
            val silenceSkipper = SilenceSkippingAudioProcessor(
                SILENCE_BUFFER_US * STEREO_BYTES_PER_FRAME,
                0f, // Remove everything between the two halves of the buffer
                SILENCE_BUFFER_US * STEREO_BYTES_PER_FRAME,
                100, // Don't fade the halves, as they can contain soft starts and ends of words
                SilenceSkippingAudioProcessor.DEFAULT_SILENCE_THRESHOLD_LEVEL
            )

            return DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .setAudioProcessorChain(
                    DefaultAudioSink.DefaultAudioProcessorChain(
                        emptyArray(), silenceSkipper, SonicAudioProcessor()
                    )
                )
                .build()
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession!!.player
        if (!player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        adBlocker.release()
        mediaSession!!.player.clearMediaItems()
        mediaSession!!.player.release()
        mediaSession!!.release()
        mediaSession = null
        super.onDestroy()
    }

    class MediaSessionCallback(private val player: ExoPlayer) : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): ConnectionResult {
            val sessionCommands = ConnectionResult.DEFAULT_SESSION_COMMANDS
                .buildUpon()
                .add(SessionCommand(UPDATE_SKIP_SILENCE, Bundle.EMPTY))
                .build()

            val playerCommands = ConnectionResult.DEFAULT_PLAYER_COMMANDS
                .buildUpon()
                .removeAll(Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_NEXT)
                .build()

            return AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .setAvailablePlayerCommands(playerCommands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction == UPDATE_SKIP_SILENCE) {
                player.skipSilenceEnabled = skipSilence
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }

            return super.onCustomCommand(session, controller, customCommand, args)
        }

        companion object {
            const val UPDATE_SKIP_SILENCE: String = "UPDATE_SKIP_SILENCE"
        }
    }

    companion object {
        /**
         * Pauses up to this long are left alone. Longer ones are shortened to it: half is kept after
         * the last sound, and half before the next one.
         */
        private const val SILENCE_BUFFER_US = 2_000_000L

        /**
         * Media3 uses the number of frames in the minimum silence as a number of bytes, which makes
         * it this many times too short for 16 bit stereo. Mono pauses are kept twice as long.
         */
        private const val STEREO_BYTES_PER_FRAME = 4

        private val dataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("Tavio")
            .setDefaultRequestProperties(object : HashMap<String, String>() {
                init {
                    put("Referer", "https://player.twitch.tv")
                    put("Origin", "https://player.twitch.tv")
                }
            })

        private val mediaSourceFactory: MediaSource.Factory = object : MediaSource.Factory {
            override fun setDrmSessionManagerProvider(drmSessionManagerProvider: DrmSessionManagerProvider): MediaSource.Factory {
                return this
            }

            override fun setLoadErrorHandlingPolicy(loadErrorHandlingPolicy: LoadErrorHandlingPolicy): MediaSource.Factory {
                return this
            }

            override fun getSupportedTypes(): IntArray {
                return intArrayOf(
                    C.CONTENT_TYPE_HLS,
                    C.CONTENT_TYPE_OTHER
                )
            }

            override fun createMediaSource(mediaItem: MediaItem): MediaSource {
                checkNotNull(mediaItem.localConfiguration)

                val type: @C.ContentType Int = Util.inferContentTypeForUriAndMimeType(
                    mediaItem.localConfiguration!!.uri,
                    mediaItem.localConfiguration!!.mimeType
                )

                if (type == C.CONTENT_TYPE_HLS) {
                    return HlsMediaSource.Factory(SessionDataSource.Factory(dataSourceFactory))
                        .setPlaylistParserFactory(LLHlsPlaylistParserFactory())
                        .createMediaSource(mediaItem)
                }

                return DefaultMediaSourceFactory(dataSourceFactory).createMediaSource(mediaItem)
            }
        }

        fun sendSkipSilenceUpdate(mediaController: MediaController) {
            mediaController.sendCustomCommand(
                SessionCommand(
                    MediaSessionCallback.UPDATE_SKIP_SILENCE,
                    Bundle.EMPTY
                ), Bundle.EMPTY
            )
        }
    }
}

