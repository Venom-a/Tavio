package com.perflyst.twire.activities

import android.annotation.SuppressLint
import android.app.PictureInPictureParams
import android.content.pm.PackageManager
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.annotation.RequiresApi
import androidx.core.content.getSystemService
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import com.bumptech.glide.Glide
import com.google.common.util.concurrent.ListenableFuture
import com.perflyst.twire.R
import com.perflyst.twire.adblock.AdBlocker
import com.perflyst.twire.databinding.ViewMiniPlayerBinding
import com.perflyst.twire.misc.navigate
import com.perflyst.twire.model.Quality
import com.perflyst.twire.service.Settings.streamPlayerAutoContinuePlaybackOnReturn
import com.perflyst.twire.service.Settings.streamPlayerLockedPlayback
import timber.log.Timber
import kotlin.math.abs

/**
 * A video that was started on its own page, with everything needed to continue it somewhere else
 */
@OptIn(UnstableApi::class)
class PlayingVideo(
    /** The same for two pages that show the same video or stream */
    val key: String,
    val page: Class<out Fragment>,
    val pageArguments: Bundle,
    val player: MediaController,
    val playerFuture: ListenableFuture<MediaController>,
    val mediaItem: MediaItem,
    val qualities: MutableMap<String, Quality>,
    val audioOnly: Boolean
) {
    fun stop() {
        // The player is shared, so the next video must not start muted
        AdBlocker.setVolume(player, 1f)
        player.clearMediaItems()
        MediaController.releaseFuture(playerFuture)
    }
}

/**
 * Keeps the video of the mini player when the activity is recreated, like after a theme change
 */
class MiniPlayerState : ViewModel() {
    var video: PlayingVideo? = null

    override fun onCleared() {
        video?.stop()
        video = null
    }
}

private const val BUTTONS_VISIBLE_MS = 3000L
private const val BUTTONS_FADE_MS = 150L

/**
 * The small video that keeps playing in the corner after the user leaves its page
 */
@OptIn(UnstableApi::class)
class MiniPlayer(
    private val activity: StartUpActivity,
    private val binding: ViewMiniPlayerBinding,
    private val state: MiniPlayerState
) : Player.Listener {
    private var fillsWindow = false
    private var pausedInBackground = false
    private var insetRight = 0
    private var insetBottom = 0

    private val isPlaying: Boolean get() = state.video?.player?.playWhenReady == true

    private val isAudioOnly: Boolean get() = state.video?.audioOnly == true

    private val hideButtons = Runnable {
        val buttons = binding.miniPlayerButtons
        buttons.animate().alpha(0f).setDuration(BUTTONS_FADE_MS)
            .withEndAction { buttons.isVisible = false }
    }

    /** Without a picture there is nothing to show in a small window: the sound plays on by itself */
    private val canEnterPictureInPicture: Boolean get() = isPlaying && !isAudioOnly

    /** Whether the sound goes on after leaving the app, without anything on the screen */
    val playsInBackground: Boolean get() = isPlaying && isAudioOnly

    init {
        binding.miniPlayerOpen.setOnClickListener { open() }
        binding.miniPlayerControls.setOnClickListener { onTapped() }
        binding.miniPlayerClose.setOnClickListener { close() }
        binding.miniPlayerPlayPause.setOnClickListener {
            togglePlayback()
            showButtons() // Counts as a new tap, so they stay a bit longer
        }
        setupDragging()
        AdBlocker.coverAds(binding.miniPlayerVideo, activity)
        // The small window of the system grows out of this one, so it has to know where it is
        binding.root.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updatePipParams() }

        if (state.video != null) attach()
    }

    fun show(video: PlayingVideo) {
        close()
        state.video = video
        binding.root.translationX = 0f
        binding.root.translationY = 0f
        attach()
    }

    private fun attach() {
        val player = state.video?.player ?: return
        player.addListener(this)
        binding.miniPlayerVideo.player = player
        binding.root.isVisible = true
        resetButtons()
        showPreview()
        updateControls()
        updatePipParams()
    }

    /** There is no picture when only the sound plays, so show the preview of the stream instead */
    private fun showPreview() {
        val video = state.video ?: return
        binding.miniPlayerPreview.isVisible = video.audioOnly
        binding.miniPlayerAudioOnly.isVisible = video.audioOnly
        if (video.audioOnly) {
            Glide.with(activity).load(video.mediaItem.mediaMetadata.artworkUri)
                .into(binding.miniPlayerPreview)
        }
    }

    /** Lets go of the video without stopping it */
    fun detach() {
        binding.root.removeCallbacks(hideButtons)
        state.video?.player?.removeListener(this)
        binding.miniPlayerVideo.player = null
    }

    /**
     * Gives the video back to its page, which can then continue it without loading it again.
     * Any other video is stopped, because only one can play at a time.
     */
    fun take(key: String): PlayingVideo? {
        val video = state.video ?: return null
        if (video.key != key) {
            close()
            return null
        }

        detach()
        state.video = null
        binding.root.isVisible = false
        updatePipParams()
        return video
    }

    fun close() {
        val video = state.video ?: return
        detach()
        state.video = null
        binding.root.isVisible = false
        updatePipParams()
        video.stop()
    }

    /* Buttons */

    private fun onTapped() {
        when {
            // Nobody can see them come and go, so there the tap does what it is announced to do
            usesScreenReader -> open()
            binding.miniPlayerButtons.isVisible -> {
                binding.root.removeCallbacks(hideButtons)
                hideButtons.run()
            }

            else -> showButtons()
        }
    }

    private fun showButtons() {
        val buttons = binding.miniPlayerButtons
        buttons.animate().cancel()
        if (!buttons.isVisible) buttons.alpha = 0f
        buttons.isVisible = true
        buttons.animate().alpha(1f).setDuration(BUTTONS_FADE_MS).withEndAction(null)

        binding.root.removeCallbacks(hideButtons)
        if (!usesScreenReader) binding.root.postDelayed(hideButtons, BUTTONS_VISIBLE_MS)
    }

    /** Back to only the video. With a screen reader the buttons stay, or it couldn't find them. */
    private fun resetButtons() {
        val buttons = binding.miniPlayerButtons
        binding.root.removeCallbacks(hideButtons)
        buttons.animate().cancel()
        buttons.alpha = 1f
        buttons.isVisible = usesScreenReader
    }

    private val usesScreenReader: Boolean
        get() = activity.getSystemService<AccessibilityManager>()?.isTouchExplorationEnabled == true

    private fun open() {
        val video = state.video ?: return
        activity.navigate(video.page, Bundle(video.pageArguments))
    }

    private fun togglePlayback() {
        val player = state.video?.player ?: return
        if (isActive(player)) {
            player.pause()
            return
        }

        // Start again after an error, or from the beginning after the end
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        if (player.playbackState == Player.STATE_ENDED) player.seekToDefaultPosition()
        player.play()
    }

    private fun isActive(player: Player) = player.playWhenReady &&
            (player.playbackState == Player.STATE_READY || player.playbackState == Player.STATE_BUFFERING)

    override fun onEvents(player: Player, events: Player.Events) {
        if (events.containsAny(
                Player.EVENT_PLAY_WHEN_READY_CHANGED,
                Player.EVENT_PLAYBACK_STATE_CHANGED
            )
        ) {
            updateControls()
            updatePipParams()
        }
    }

    override fun onPlayerError(error: PlaybackException) {
        Timber.e(error, "The mini player stopped")
    }

    private fun updateControls() {
        val player = state.video?.player ?: return
        val active = isActive(player)
        val button = binding.miniPlayerPlayPause
        button.setImageResource(if (active) R.drawable.ic_pause else R.drawable.ic_play_arrow)
        button.contentDescription =
            activity.getString(if (active) R.string.pause else R.string.play)
        binding.miniPlayerLoading.isVisible =
            active && player.playbackState == Player.STATE_BUFFERING
        binding.root.keepScreenOn = active && !isAudioOnly
    }

    /* Position */

    fun setInsets(right: Int, bottom: Int) {
        if (right == insetRight && bottom == insetBottom) return
        insetRight = right
        insetBottom = bottom
        updateLayout()
    }

    /** The screen has another shape after rotating, so start from the corner again */
    fun resetPosition() = updateLayout()

    private fun updateLayout() {
        val resources = activity.resources
        val params = binding.root.layoutParams as FrameLayout.LayoutParams
        if (fillsWindow) {
            params.width = ViewGroup.LayoutParams.MATCH_PARENT
            params.height = ViewGroup.LayoutParams.MATCH_PARENT
            params.setMargins(0, 0, 0, 0)
            params.marginEnd = 0
        } else {
            val margin = resources.getDimensionPixelSize(R.dimen.mini_player_margin)
            params.width = resources.getDimensionPixelSize(R.dimen.mini_player_width)
            params.height = resources.getDimensionPixelSize(R.dimen.mini_player_height)
            params.gravity = Gravity.BOTTOM or Gravity.END
            params.setMargins(margin, margin, margin + insetRight, margin + insetBottom)
            params.marginEnd = margin + insetRight
        }
        binding.root.radius =
            if (fillsWindow) 0f else resources.getDimension(R.dimen.mini_player_corner_radius)
        binding.root.translationX = 0f
        binding.root.translationY = 0f
        binding.root.layoutParams = params
    }

    /** It can cover something the user needs, so let them move it out of the way */
    @SuppressLint("ClickableViewAccessibility") // Taps are still handled by the click listener
    private fun setupDragging() {
        val card = binding.root
        val touchSlop = ViewConfiguration.get(activity).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        var startX = 0f
        var startY = 0f
        var dragging = false

        binding.miniPlayerControls.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = card.translationX
                    startY = card.translationY
                    dragging = false
                }

                MotionEvent.ACTION_MOVE -> {
                    val moveX = event.rawX - downX
                    val moveY = event.rawY - downY
                    if (!dragging && maxOf(abs(moveX), abs(moveY)) > touchSlop) {
                        dragging = true
                        view.isPressed = false
                    }
                    if (dragging) {
                        val parent = card.parent as View
                        card.translationX = within(
                            startX + moveX, -card.left, parent.width - card.right
                        )
                        card.translationY = within(
                            startY + moveY, -card.top, parent.height - card.bottom
                        )
                    }
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (dragging) updatePipParams()
            }
            // Once it moves this is no longer a tap
            dragging
        }
    }

    private fun within(value: Float, min: Int, max: Int): Float =
        value.coerceIn(min.toFloat(), maxOf(min, max).toFloat())

    /* Leaving the app */

    fun onStart() {
        if (pausedInBackground && streamPlayerAutoContinuePlaybackOnReturn) {
            state.video?.player?.play()
        }
        pausedInBackground = false
    }

    fun onStop() {
        if (isPlaying && !isAudioOnly && !streamPlayerLockedPlayback) {
            state.video?.player?.pause()
            pausedInBackground = true
        }
    }

    /**
     * Shrinks the app to a small window with only the video, which stays on top of other apps
     *
     * @return false if no picture is playing, or the device can't do it
     */
    fun enterPictureInPicture(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !canEnterPictureInPicture || !supportsPip) {
            return false
        }

        return try {
            activity.enterPictureInPictureMode(pipParams())
        } catch (e: IllegalStateException) {
            Timber.e(e, "Failed to enter picture in picture")
            false
        }
    }

    fun onPictureInPictureChanged(enabled: Boolean) {
        if (state.video == null && !fillsWindow) return

        fillsWindow = enabled
        binding.miniPlayerControls.isVisible = !enabled
        resetButtons()
        updateLayout()
    }

    private val supportsPip: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                activity.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    @RequiresApi(Build.VERSION_CODES.O)
    private fun pipParams(): PictureInPictureParams {
        val builder = PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9))
        val position = Rect()
        if (!fillsWindow && binding.root.getGlobalVisibleRect(position)) {
            builder.setSourceRectHint(position)
        }
        // From Android 12 on, the system does the rest when the user goes to the home screen
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(canEnterPictureInPicture)
        }
        return builder.build()
    }

    private var hadVideo = false

    private fun updatePipParams() {
        // Without a video here, these settings belong to the page the user is watching on
        val hasVideo = state.video != null
        if (!hasVideo && !hadVideo) return
        hadVideo = hasVideo

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && supportsPip) {
            activity.setPictureInPictureParams(pipParams())
        }
    }
}
