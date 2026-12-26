package com.perflyst.twire.fragments

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Activity
import android.app.PictureInPictureParams
import android.content.ComponentName
import android.content.DialogInterface
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.provider.Settings
import android.support.v4.media.MediaMetadataCompat
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.util.DisplayMetrics
import android.util.Rational
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.MotionEvent
import android.view.OrientationEventListener
import android.view.RoundedCorner
import android.view.View
import android.view.View.OnTouchListener
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.Animation
import android.view.animation.RotateAnimation
import android.widget.CheckedTextView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RelativeLayout
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaItem.LiveConfiguration
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Player.PositionInfo
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerControlView
import androidx.media3.ui.PlayerView
import androidx.media3.ui.PlayerView.ControllerVisibilityListener
import com.bumptech.glide.Glide
import com.bumptech.glide.signature.ObjectKey
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.snackbar.Snackbar
import com.google.common.util.concurrent.FutureCallback
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.perflyst.twire.PlaybackService
import com.perflyst.twire.R
import com.perflyst.twire.activities.PlayingVideo
import com.perflyst.twire.activities.StartUpActivity
import com.perflyst.twire.activities.stream.VideoFragment
import com.perflyst.twire.adblock.AdBlock
import com.perflyst.twire.adblock.AdBlocker
import com.perflyst.twire.adblock.StreamSessions
import com.perflyst.twire.chat.ChatManager
import com.perflyst.twire.databinding.FragmentStreamBinding
import com.perflyst.twire.databinding.QualityItemBinding
import com.perflyst.twire.databinding.StreamSettingsBinding
import com.perflyst.twire.misc.ResizeHeightAnimation
import com.perflyst.twire.misc.ResizeWidthAnimation
import com.perflyst.twire.misc.Utils
import com.perflyst.twire.misc.popBackStack
import com.perflyst.twire.model.Quality
import com.perflyst.twire.model.SleepTimer
import com.perflyst.twire.model.SleepTimer.SleepTimerDelegate
import com.perflyst.twire.model.UserInfo
import com.perflyst.twire.service.DialogService
import com.perflyst.twire.service.Service
import com.perflyst.twire.service.Settings.chatLandscapeWidth
import com.perflyst.twire.service.Settings.isChatInLandscapeEnabled
import com.perflyst.twire.service.Settings.isChatLandscapeSwipeable
import com.perflyst.twire.service.Settings.playbackSpeed
import com.perflyst.twire.service.Settings.prefStreamQuality
import com.perflyst.twire.service.Settings.streamPlayerAutoContinuePlaybackOnReturn
import com.perflyst.twire.service.Settings.streamPlayerLockedPlayback
import com.perflyst.twire.service.Settings.streamPlayerAdBlock
import com.perflyst.twire.service.Settings.streamPlayerProxy
import com.perflyst.twire.service.Settings.streamPlayerRuntime
import com.perflyst.twire.service.Settings.streamPlayerShowNavigationBar
import com.perflyst.twire.service.Settings.streamPlayerShowViewerCount
import com.perflyst.twire.service.Settings.streamPlayerType
import com.perflyst.twire.tasks.GetStreamURL
import com.perflyst.twire.tasks.GetStreamViewersTask
import com.perflyst.twire.utils.Constants
import com.perflyst.twire.utils.Execute
import com.rey.material.widget.ProgressView
import dev.chrisbanes.insetter.Insetter
import dev.chrisbanes.insetter.ViewState
import timber.log.Timber
import java.util.concurrent.Callable
import java.util.concurrent.TimeUnit
import java.util.function.Consumer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

@OptIn(UnstableApi::class)
class PlayerFragment : BindingFragment<FragmentStreamBinding>(FragmentStreamBinding::inflate),
    Player.Listener {
    private val fetchViewCountHandler = Handler()
    private val vodHandler = Handler()
    private val qualityOptions = HashMap<String, CheckedTextView>()
    private val fetchViewCountDelay = 1000 * 60 // A minute

    @JvmField
    var playerFragmentCallback: PlayerFragmentListener? = null

    @JvmField
    var chatOnlyViewVisible: Boolean = false
    private var castingViewVisible = false

    // just use audioViewVisible as boolean
    private var isAudioOnlyModeEnabled = false
    private var autoPlay = true
    private var hasPaused = false
    private var landscapeChatVisible = false
    private var mUserInfo: UserInfo? = null
    private var vodId: String? = null
    private var title: String? = null
    private var startTime: Long = 0
    private var sleepTimer: SleepTimer? = null
    private var qualityURLs: MutableMap<String, Quality>? = null
        get() = field?.let { StreamSessions.newest(it) }
    private var isLandscape = false
    private var fetchViewCountRunnable: Runnable? = null
    private lateinit var mVideoView: PlayerView
    private var player: MediaController? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var currentMediaItem: MediaItem? = null
        get() = field?.let { StreamSessions.newest(it) }
    private lateinit var mToolbar: Toolbar
    private lateinit var mTitleText: TextView
    private lateinit var mVideoInterface: ConstraintLayout
    private lateinit var mControlToolbar: RelativeLayout
    private lateinit var mVideoWrapper: ConstraintLayout
    private lateinit var mPlayPauseWrapper: ConstraintLayout
    private lateinit var mPauseIcon: ImageView
    private lateinit var mPlayIcon: ImageView
    private lateinit var mFullScreenButton: ImageView
    private lateinit var mPreview: ImageView
    private lateinit var mShowChatButton: ImageView
    private lateinit var castingTextView: TextView
    private lateinit var mCurrentViewersView: TextView
    private lateinit var mRuntime: TextView
    private lateinit var mActivity: AppCompatActivity
    private var snackbar: Snackbar? = null
    private lateinit var mBufferingView: ProgressView
    private lateinit var mQualityBottomSheet: BottomSheetDialog
    private lateinit var mAudioOnlySelector: CheckedTextView
    private lateinit var mMuteSelector: CheckedTextView
    private lateinit var mChatOnlySelector: CheckedTextView
    private lateinit var rootView: ViewGroup
    private lateinit var mQualityWrapper: LinearLayout
    private lateinit var mQualityList: LinearLayout
    private lateinit var mOverlay: View
    private lateinit var controlView: PlayerControlView

    /**
     * Whether to show the controls for a moment once the video starts loading. The PlayerView only
     * does so itself if the player was paused, but it can still be playing from the last video.
     */
    private var showControlsOnStart = false
    private lateinit var orientationListener: OrientationEventListener

    private val vodRunnable: Runnable = object : Runnable {
        override fun run() {
            if (player == null) return

            ChatManager.instance?.updateVodProgress(player!!.getCurrentPosition(), false)

            if (player!!.isPlaying()) vodHandler.postDelayed(this, 1000)
        }
    }

    private var originalCtrlToolbarPadding = 0
    private var originalMainToolbarPadding = 0
    private var videoHeightBeforeChatOnly = 0
    private var triesForNextBest = 0
    private var pictureInPictureEnabled = false // Tracks if PIP is enabled including the animation.

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setHasOptionsMenu(true)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val args = arguments
        setHasOptionsMenu(true)

        if (args != null) {
            mUserInfo =
                args.getParcelable(getString(R.string.stream_fragment_streamerInfo))
            vodId = args.getString(getString(R.string.stream_fragment_vod_id))
            autoPlay = args.getBoolean(getString(R.string.stream_fragment_autoplay))
            title = args.getString(getString(R.string.stream_fragment_title))
        }

        view.requestLayout()

        // If the user has been in FULL SCREEN mode and presses the back button, we want to change the orientation to portrait.
        // As soon as the orientation has change we don't want to force the user to will be in portrait, so we "release" the request.
        if (requireActivity().getRequestedOrientation() == ActivityInfo.SCREEN_ORIENTATION_PORTRAIT) {
            requireActivity().setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED)
        }

        if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            isLandscape = true
        }

        //  If no streamer info is available we cant show the stream.
        if (mUserInfo == null) {
            return popBackStack()
        }

        rootView = view as ViewGroup
        mVideoView = binding.VideoView
        mVideoInterface = mVideoView.findViewById(R.id.video_interface)
        mToolbar = mVideoView.findViewById(R.id.main_toolbar)
        mTitleText = mVideoView.findViewById(R.id.toolbar_title)
        mControlToolbar = mVideoView.findViewById(R.id.control_toolbar_wrapper)
        mVideoWrapper = binding.videoWrapper
        mPlayPauseWrapper = mVideoView.findViewById(R.id.play_pause_wrapper)
        mPlayIcon = mVideoView.findViewById(R.id.ic_play)
        mPauseIcon = mVideoView.findViewById(R.id.ic_pause)
        mPreview = mVideoView.findViewById(R.id.preview)
        mFullScreenButton = mVideoView.findViewById(R.id.fullscreen_icon)
        mShowChatButton = mVideoView.findViewById(R.id.show_chat_button)
        castingTextView = mVideoView.findViewById(R.id.chromecast_text)
        mBufferingView = mVideoView.findViewById(R.id.exo_buffering)
        mCurrentViewersView = mVideoView.findViewById(R.id.txtViewViewers)
        mRuntime = mVideoView.findViewById(R.id.txtViewRuntime)
        mActivity = activity as AppCompatActivity
        mOverlay = mVideoView.overlayFrameLayout!!

        landscapeChatVisible = isChatInLandscapeEnabled
        AdBlocker.coverAds(mVideoView, viewLifecycleOwner)

        setupToolbar()
        setupSpinner()
        setupLandscapeChat()
        setupShowChatButton()

        if (savedInstanceState == null) loadPreview()

        setVideoViewLayout()

        mFullScreenButton.setOnClickListener { v: View? -> toggleFullscreen() }
        mPlayPauseWrapper.setOnClickListener { v: View? ->
            player?.let { it.playWhenReady = !it.playWhenReady }
        }

        onPlayerReady.clear() // These were meant for the previous view
        isAudioOnlyModeEnabled = savedInstanceState?.getBoolean("audioOnly") ?: false
        val continues = continueFromMiniPlayer()
        showControlsOnStart = !continues
        if (!continues) {
            initializePlayer {
                if (autoPlay || vodId != null) {
                    startStreamWithQuality(wantedQuality)
                }
            }
        }

        controlView =
            mVideoView.findViewById(androidx.media3.ui.R.id.exo_controller)

        controlView.setShowFastForwardButton(vodId != null)
        controlView.setShowRewindButton(vodId != null)

        controlView.setShowTimeoutMs(SHOW_TIMEOUT)
        controlView.isAnimationEnabled = false

        mVideoView.setControllerVisibilityListener(ControllerVisibilityListener { visibility: Int ->
            if (visibility == View.VISIBLE) {
                showVideoInterface()
            } else {
                hideVideoInterface()
            }
            playerFragmentCallback?.onControlsVisibilityChanged(visibility == View.VISIBLE)
        })
        playerFragmentCallback?.onControlsVisibilityChanged(mVideoView.isControllerFullyVisible)

        // Use ExoPlayer's overlay frame to intercept click events and pass them along
        mOverlay.setOnClickListener { view: View? -> mVideoView.performClick() }

        if (vodId == null) {
            val mTimeController = mVideoView.findViewById<View>(R.id.time_controller)
            mTimeController.visibility = View.INVISIBLE

            if (!streamPlayerRuntime) {
                mRuntime.visibility = View.GONE
            } else {
                startTime = args!!.getLong(getString(R.string.stream_fragment_start_time))
                controlView.setProgressUpdateListener { position: Long, bufferedPosition: Long ->
                    mRuntime.text = Utils.getOnlineSince(startTime)
                }
            }


            if (args != null && args.containsKey(getString(R.string.stream_fragment_viewers)) && streamPlayerShowViewerCount) {
                Utils.setNumber(
                    mCurrentViewersView,
                    args.getInt(getString(R.string.stream_fragment_viewers)).toLong()
                )
                startFetchingViewers()
            } else {
                mCurrentViewersView.visibility = View.GONE
            }
        } else {
            mCurrentViewersView.visibility = View.GONE
            mRuntime.visibility = View.GONE

            mVideoView.findViewById<View?>(R.id.exo_position)
                .setOnClickListener { v: View? -> showSeekDialog() }
        }

        // Enabled after the user toggles the fullscreen mode
        // Unlocks the orientation of the screen after the user rotates to the new orientation
        orientationListener = object : OrientationEventListener(activity) {
            override fun onOrientationChanged(orientation: Int) {
                val estimatedOrientation = if (close(
                        orientation,
                        0,
                        180,
                        360
                    )
                ) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else if (close(
                        orientation,
                        90,
                        270
                    )
                ) ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                val requestedOrientation = requireActivity().getRequestedOrientation()
                if (estimatedOrientation == requestedOrientation) {
                    requireActivity().setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED)
                    orientationListener.disable()
                }
            }

            fun close(current: Int, vararg targets: Int): Boolean {
                for (target in targets) {
                    if (abs((current - target).toDouble()) < 15) return true
                }

                return false
            }
        }

        // Apply the insets to the root view in portrait
        // But use the rounded corners for the controls in landscape
        Insetter.builder()
            .setOnApplyInsetsListener { v: View?, windowInsets: WindowInsetsCompat?, initialState: ViewState? ->
                val insets = windowInsets!!.getInsets(WindowInsetsCompat.Type.statusBars())
                val isLandscape =
                    resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                if (isLandscape) {
                    // Fit the whole video above the keyboard while the user is typing. The chat
                    // does the same, and also leaves older versions of Android as they are.
                    val keyboard =
                        if (Build.VERSION.SDK_INT >= 30)
                            windowInsets.getInsets(WindowInsetsCompat.Type.ime()).bottom
                        else 0
                    v!!.setPadding(0, 0, 0, keyboard)

                    // set control padding
                    var left = 0
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        left = calculatePadding(RoundedCorner.POSITION_TOP_LEFT)
                        rightInset = calculatePadding(RoundedCorner.POSITION_TOP_RIGHT)
                    }
                    mVideoInterface.setPadding(left, 0, rightInset, 0)
                } else {
                    v!!.setPadding(insets.left, insets.top, insets.right, insets.bottom)
                    mVideoInterface.setPadding(0, 0, 0, 0)
                }
            }.applyToView(view)

        if (isAudioOnlyModeEnabled) showAudioOnlyView()
    }

    @RequiresApi(api = Build.VERSION_CODES.S)
    fun calculatePadding(position: Int): Int {
        val rootInsets = rootView.getRootWindowInsets()
        val corner = rootInsets.getRoundedCorner(position) ?: return 0
        val radius = corner.radius
        return (radius - radius / sqrt(2.0) - resources.getDimension(R.dimen.toolbar_icon_padding)).toInt()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)

        outState.putBoolean("chatOnlyViewVisible", chatOnlyViewVisible)
        outState.putBoolean("audioOnly", isAudioOnlyModeEnabled)
    }

    override fun onViewStateRestored(savedInstanceState: Bundle?) {
        super.onViewStateRestored(savedInstanceState)

        if (savedInstanceState != null) {
            setChatOnlyView(savedInstanceState.getBoolean("chatOnlyViewVisible", false))
        }
    }

    /** What to do once the connection to the player is there */
    private val onPlayerReady = ArrayList<Runnable>()

    private fun initializePlayer(callback: Runnable) {
        if (chatOnlyViewVisible) return

        if (player != null) {
            callback.run()
            return
        }

        // One connection is enough, even if several parts of the page are waiting for it. The
        // service can't stop while there is a connection left that nobody closes.
        onPlayerReady.add(callback)
        if (controllerFuture != null) return

        // The mini player can hold on to the connection for longer than this page or its activity
        val context = requireContext().applicationContext
        val sessionToken =
            SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture = future
        Futures.addCallback(
            future,
            object : FutureCallback<MediaController> {
                override fun onSuccess(result: MediaController) {
                    // The user already left the stream
                    if (view == null || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                        controllerFuture = null
                        onPlayerReady.clear()
                        result.release()
                        return
                    }

                    // The user only wants the chat since then
                    if (chatOnlyViewVisible) {
                        controllerFuture = null
                        onPlayerReady.clear()
                        result.clearMediaItems()
                        result.release()
                        return
                    }

                    attachPlayer(result)
                    restoreMediaItem(result)

                    val callbacks = ArrayList(onPlayerReady)
                    onPlayerReady.clear()
                    callbacks.forEach { it.run() }
                }

                override fun onFailure(t: Throwable) {
                    Timber.e(t, "Failed to create MediaController")
                    controllerFuture = null
                    onPlayerReady.clear()
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    private fun attachPlayer(controller: MediaController) {
        player = controller
        controller.addListener(this)
        mVideoView.setPlayer(controller)
        mMuteSelector.isChecked = AdBlocker.getVolume(controller) == 0f

        if (vodId != null) {
            controller.setPlaybackSpeed(playbackSpeed)
            PlaybackService.sendSkipSilenceUpdate(controller)
        }
        updatePIPParameters()
    }

    /**
     * Puts back what this page was playing, as the player may have been stopped or used by another
     * page since then
     */
    private fun restoreMediaItem(controller: MediaController) {
        val item = currentMediaItem ?: return
        // The sound kept playing in the background, so don't interrupt it
        if (this.isAudioOnlyModeEnabled && controller.playWhenReady && controller.mediaItemCount > 0 &&
            (controller.playbackState == Player.STATE_READY || controller.playbackState == Player.STATE_BUFFERING)
        ) return

        val vodId = vodId
        if (vodId == null) {
            controller.setMediaItem(item, false)
        } else if (controller.currentMediaItem?.mediaId != vodId) {
            controller.setMediaItem(
                item, com.perflyst.twire.service.Settings.getVodProgress(vodId) * 1000L
            )
        }
        controller.prepare()
    }

    /** Is the same for every page that plays this stream or video */
    private val videoKey: String
        get() = if (vodId == null) "live:${mUserInfo!!.userId}" else "video:$vodId"

    /**
     * Takes the video back from the mini player if it is the one of this page
     *
     * @return false if this page has to load the video itself
     */
    private fun continueFromMiniPlayer(): Boolean {
        val video = (activity as? StartUpActivity)?.miniPlayer?.take(videoKey) ?: return false

        controllerFuture = video.playerFuture
        currentMediaItem = video.mediaItem
        qualityURLs = video.qualities
        hasPaused = false // It never stopped, so there is nothing to continue on return
        isAudioOnlyModeEnabled = video.audioOnly
        attachPlayer(video.player)

        mPreview.setVisibility(View.INVISIBLE)
        updateQualitySelections(video.qualities)
        showQualities()
        updateSelectedQuality(prefStreamQuality)
        if (video.player.playWhenReady) showPauseIcon() else showPlayIcon()
        requireView().keepScreenOn = video.player.playWhenReady
        if (video.player.playbackState == Player.STATE_IDLE) video.player.prepare()
        if (vodId != null) vodRunnable.run()
        return true
    }

    /**
     * Lets the video continue in the corner of the app, while the user looks at other pages
     *
     * @return false if there is nothing to continue
     */
    fun moveToMiniPlayer(): Boolean {
        val player = player ?: return false
        val future = controllerFuture ?: return false
        val mediaItem = currentMediaItem ?: return false
        val qualities = qualityURLs ?: return false
        val page = parentFragment ?: return false
        val miniPlayer = (activity as? StartUpActivity)?.miniPlayer ?: return false
        if (!player.playWhenReady || chatOnlyViewVisible || castingViewVisible) return false

        player.removeListener(this)
        vodHandler.removeCallbacks(vodRunnable)
        mVideoView.setPlayer(null)
        mVideoView.setVisibility(View.INVISIBLE)
        this.player = null
        controllerFuture = null

        miniPlayer.show(
            PlayingVideo(
                videoKey, page.javaClass, page.requireArguments(), player, future, mediaItem, qualities,
                this.isAudioOnlyModeEnabled
            )
        )
        return true
    }

    /** Lets go of the player and also ends what it is playing */
    private fun stopPlayer() {
        player?.let {
            it.clearMediaItems()
            // The player is shared, so the next video must not start muted
            AdBlocker.setVolume(it, 1f)
        }
        releasePlayer()
    }

    /** Lets go of the player, which can keep playing in the background */
    private fun releasePlayer() {
        if (player == null) return
        MediaController.releaseFuture(controllerFuture!!)
        controllerFuture = null
        player!!.removeListener(this)
        player = null
        updatePIPParameters()
    }

    /** Without a picture there is nothing to show in a small window: the sound plays on by itself */
    val canEnterPictureInPicture: Boolean
        get() = player?.playWhenReady == true && !this.isAudioOnlyModeEnabled

    /* Player.Listener implementation */
    override fun onEvents(player: Player, events: Player.Events) {
        // Don't change the "keep screen on" state when chat only is enabled.
        if (!events.containsAny(
                Player.EVENT_PLAY_WHEN_READY_CHANGED,
                Player.EVENT_PLAYBACK_STATE_CHANGED
            ) || chatOnlyViewVisible
        ) return

        val playbackState = player.playbackState
        val view = view ?: return
        view.keepScreenOn =
            player.playWhenReady && (playbackState == Player.STATE_READY || playbackState == Player.STATE_BUFFERING)
    }

    override fun onPlayerError(exception: PlaybackException) {
        Timber.e(exception, "Something went wrong playing the stream")

        playbackFailed()
    }

    override fun onPlayWhenReadyChanged(isPlaying: Boolean, ignored: Int) {
        if (isPlaying) {
            showPauseIcon()

            if (!this.isAudioOnlyModeEnabled && vodId == null && player != null) {
                player!!.seekToDefaultPosition() // Go forward to live
            }
        } else {
            showPlayIcon()
        }

        updatePIPParameters()
    }

    override fun onSurfaceSizeChanged(width: Int, height: Int) {
        updatePIPParameters()
    }

    override fun onPositionDiscontinuity(
        oldPosition: PositionInfo,
        newPosition: PositionInfo,
        reason: Int
    ) {
        if (vodId == null || reason != Player.DISCONTINUITY_REASON_SEEK) return

        val oldMs = oldPosition.positionMs
        val newMs = newPosition.positionMs
        // A seek is when we've gone backwards or we go more than 10 seconds forward.
        val seek = oldMs > newMs || newMs - oldMs > 10000
        if (seek) playerFragmentCallback!!.onSeek()
        ChatManager.instance?.updateVodProgress(newMs, seek)
    }

    override fun onRenderedFirstFrame() {
        mPreview.setVisibility(View.INVISIBLE)
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        vodHandler.removeCallbacks(vodRunnable)
        if (vodId != null && isPlaying) vodRunnable.run()
    }

    fun updatePIPParameters() {
        // Once this page is gone, these settings belong to whatever is shown instead
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || view == null) return

        val videoRect = Rect()
        mVideoView.videoSurfaceView!!.getGlobalVisibleRect(videoRect)

        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .setSourceRectHint(videoRect)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(canEnterPictureInPicture)
        }

        mActivity.setPictureInPictureParams(builder.build())
    }

    fun backPressed() {
        // Without a page to go back to the app closes, and the mini player with it
        val canGoBack = requireActivity().supportFragmentManager.backStackEntryCount > 0
        if (canGoBack && moveToMiniPlayer()) return

        mVideoView.setVisibility(View.INVISIBLE)
        stopPlayer()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)

        isLandscape = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE
        mFullScreenButton.setImageResource(if (isLandscape) R.drawable.ic_fullscreen_exit else R.drawable.ic_fullscreen)

        checkShowChatButtonVisibility()
        updateTitleVisibility()
        updateUI()
    }

    override fun onStart() {
        super.onStart()
        if (Util.SDK_INT > 23) {
            initializePlayer {}
        }
    }

    override fun onResume() {
        super.onResume()

        pipDisabling = false

        val init = {
            if (this.isAudioOnlyModeEnabled && !this.isAudioOnlyModeEnabled) {
                disableAudioOnlyView()
                startStreamWithQuality(prefStreamQuality)
            } else if (!castingViewVisible && !this.isAudioOnlyModeEnabled && hasPaused && streamPlayerAutoContinuePlaybackOnReturn) {
                startStreamWithQuality(prefStreamQuality)
            }
        }

        if (Util.SDK_INT <= 23 || player == null) {
            initializePlayer(init)
        } else {
            init()
        }

        originalMainToolbarPadding = mToolbar.getPaddingRight()
        originalCtrlToolbarPadding = mControlToolbar.getPaddingRight()

        registerAudioOnlyDelegate()

        if (!chatOnlyViewVisible) {
            showVideoInterface()
            updateUI()
        }
    }

    override fun onPause() {
        super.onPause()

        Timber.d("Player Fragment paused")
        if (pictureInPictureEnabled) return

        hasPaused = true

        mQualityBottomSheet.dismiss()

        ChatManager.instance?.setPreviousProgress()
    }

    override fun onStop() {
        Timber.d("Player Fragment Stopped")
        super.onStop()

        if (!castingViewVisible && !this.isAudioOnlyModeEnabled && player != null && !streamPlayerLockedPlayback) {
            player!!.pause()
        }

        if (Util.SDK_INT > 23) {
            releasePlayer()
        }
    }

    override fun onDestroy() {
        Timber.d("Destroying")
        if (fetchViewCountRunnable != null) {
            fetchViewCountHandler.removeCallbacks(fetchViewCountRunnable!!)
        }

        releasePlayer()

        super.onDestroy()
    }

    /**
     * Starts fetching current viewers for the current stream
     */
    private fun startFetchingViewers() {
        fetchViewCountRunnable = object : Runnable {
            override fun run() {
                val task = GetStreamViewersTask(mUserInfo!!.userId)
                Execute.background(task) { currentViewers: Int? ->
                    try {
                        Timber.d("Fetching viewers")

                        if (currentViewers != null) Utils.setNumber(
                            mCurrentViewersView,
                            currentViewers.toLong()
                        )
                    } catch (e: Exception) {
                        Timber.e(e)
                    }
                }

                // Stop when the user leaves the stream
                if (view != null) {
                    fetchViewCountHandler.postDelayed(this, fetchViewCountDelay.toLong())
                }
            }
        }


        fetchViewCountHandler.post(fetchViewCountRunnable!!)
    }

    /**
     * Sets up the show chat button.
     * Sets the correct visibility and the onclicklistener
     */
    private fun setupShowChatButton() {
        checkShowChatButtonVisibility()
        mShowChatButton.setOnClickListener { view: View? ->
            setLandscapeChat(
                !landscapeChatVisible
            )
        }
    }

    /**
     * Sets the correct visibility of the show chat button.
     * If the screen is in landscape it is show, else it is shown
     */
    private fun checkShowChatButtonVisibility() {
        if (isLandscape && isChatInLandscapeEnabled) {
            mShowChatButton.setVisibility(View.VISIBLE)
        } else {
            mShowChatButton.setVisibility(View.GONE)
        }
    }

    private fun shareButtonClicked() {
        // https://stackoverflow.com/questions/17167701/how-to-activate-share-button-in-android-app
        val sharingIntent = Intent(Intent.ACTION_SEND)
        sharingIntent.setType("text/plain")

        val shareBody = if (vodId == null) {
            "https://twitch.tv/${mUserInfo!!.login}"
        } else {
            "https://www.twitch.tv/${mUserInfo!!.login}/video/$vodId"
        }

        sharingIntent.putExtra(Intent.EXTRA_TEXT, shareBody)
        startActivity(Intent.createChooser(sharingIntent, "Share via"))
    }

    private fun sleepButtonClicked() {
        if (sleepTimer == null) {
            sleepTimer = SleepTimer(object : SleepTimerDelegate {
                override fun onTimesUp() {
                    // Pause the current player
                    if (player != null) {
                        player?.pause()
                    } else {
                        // App is minimized or the video is in the mini player - connect to
                        // PlaybackService to pause
                        pausePlaybackService()
                    }
                }

                override fun onStart(message: String) {
                    showSnackbar(message)
                }

                override fun onStop(message: String) {
                    showSnackbar(message)
                }
            }, requireContext())
        }

        sleepTimer!!.show(requireActivity())
    }

    /**
     * Connects to the PlaybackService and pauses playback.
     * Used when this page is no longer connected to the player, like when the app is minimized.
     */
    fun pausePlaybackService() {
        if (!::mActivity.isInitialized) return
        val context = mActivity.applicationContext
        val sessionToken = SessionToken(
            context,
            ComponentName(context, PlaybackService::class.java)
        )
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        Futures.addCallback(
            future,
            object : FutureCallback<MediaController> {
                override fun onSuccess(controller: MediaController?) {
                    controller?.pause()
                    MediaController.releaseFuture(future)
                }

                override fun onFailure(t: Throwable) {
                    Timber.e(t, "SleepTimer: Failed to connect to PlaybackService")
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    private fun playbackButtonClicked() {
        DialogService.getPlaybackDialog(requireActivity(), player!!).show()
    }

    private fun showSeekDialog() {
        DialogService.getSeekDialog(requireActivity(), player!!).show()
    }

    override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
        super.onCreateOptionsMenu(menu, inflater)
        inflater.inflate(R.menu.menu_stream, menu)
        menu.findItem(R.id.menu_item_playback).isVisible = vodId != null
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (!this.isVideoInterfaceShowing) {
            mVideoWrapper.performClick()
            return true
        }

        val itemId = item.itemId
        when (itemId) {
            R.id.menu_item_options -> {
                mQualityBottomSheet.show()
                return true
            }

            R.id.menu_item_share -> {
                shareButtonClicked()
                return true
            }

            R.id.menu_item_playback -> {
                playbackButtonClicked()
                return true
            }

            android.R.id.home -> { // Call the super method as we also want the user to go all the way back to last mActivity if the user is in full screen mode
                if (!isVideoInterfaceShowing) {
                    return false
                }

                if (!chatOnlyViewVisible) backPressed()
                (parentFragment as VideoFragment<*>).finish()

                return true
            }

            else -> return super.onOptionsItemSelected(item)
        }
    }

    private fun setupLandscapeChat() {
        if (!isChatLandscapeSwipeable || !isChatInLandscapeEnabled) {
            return
        }

        val width: Int = getScreenRect(activity).height()
        val streamFragment = this
        val touchListener: OnTouchListener = object : OnTouchListener {
            private var downPosition = width
            private var widthOnDown = width

            override fun onTouch(view: View?, event: MotionEvent): Boolean {
                if (!isLandscape) {
                    return false
                }

                val x = event.rawX.toInt()
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        // If the user taps while the wrapper is in the resizing animation, cancel it.
                        mVideoWrapper.clearAnimation()

                        val lParams =
                            mVideoWrapper.layoutParams as ConstraintLayout.LayoutParams
                        if (lParams.width > 0) widthOnDown = lParams.width

                        downPosition = event.rawX.toInt()
                    }

                    MotionEvent.ACTION_UP -> {
                        val upPosition = event.rawX.toInt()
                        val deltaPosition = upPosition - downPosition

                        if (abs(deltaPosition.toDouble()) < 20) {
                            setLandscapeChat(landscapeChatVisible)
                            return false
                        }

                        setLandscapeChat(upPosition < downPosition)
                    }

                    MotionEvent.ACTION_MOVE -> {
                        val layoutParams =
                            mVideoWrapper.layoutParams as ConstraintLayout.LayoutParams
                        val newWidth: Int = if (x > downPosition) { // Swiping right
                            widthOnDown + x - downPosition
                        } else { // Swiping left
                            widthOnDown - (downPosition - x)
                        }

                        layoutParams.width = max(
                            min(newWidth.toDouble(), width.toDouble()),
                            (width - streamFragment.landscapeChatTargetWidth).toDouble()
                        ).toInt()

                        mVideoWrapper.setLayoutParams(layoutParams)
                    }
                }
                rootView.invalidate()
                return false
            }
        }

        mOverlay.setOnTouchListener(touchListener)
    }

    private fun setLandscapeChat(visible: Boolean) {
        landscapeChatVisible = visible

        val width: Int = getScreenRect(activity).height()
        val resizeWidthAnimation = ResizeWidthAnimation(
            mVideoWrapper,
            if (visible) width - this.landscapeChatTargetWidth else width
        )
        resizeWidthAnimation.setDuration(250)
        mVideoWrapper.startAnimation(resizeWidthAnimation)
        mShowChatButton.animate().rotation(if (visible) 180f else 0f).start()

        val animator =
            ValueAnimator.ofInt(mVideoInterface.getPaddingRight(), if (visible) 0 else rightInset)
                .setDuration(250)
        animator.addUpdateListener { animator: ValueAnimator ->
            mVideoInterface.setPadding(
                mVideoInterface.getPaddingLeft(), 0, (animator.getAnimatedValue() as Int?)!!, 0
            )
        }
        animator.start()
    }

    private val landscapeChatTargetWidth: Int
        get() = (getScreenRect(activity)
            .height() * (chatLandscapeWidth / 100.0)).toInt()

    private fun initCastingView() {
        castingViewVisible = true
        //auto.setVisibility(View.GONE); // Auto does not work on chromecast
        mVideoView.setVisibility(View.INVISIBLE)
        mBufferingView.visibility = View.GONE
        castingTextView.visibility = View.VISIBLE
        //castingTextView.setText(R.string.stream_chromecast_connecting);
        showVideoInterface()
    }

    private fun disableCastingView() {
        castingViewVisible = false
        //auto.setVisibility(View.VISIBLE);
        mVideoView.setVisibility(View.VISIBLE)
        Service.bringToBack(mPreview)
        mBufferingView.visibility = View.VISIBLE
        castingTextView.visibility = View.INVISIBLE
        showVideoInterface()
    }

    /**
     * Shows the thumbnail of the stream until the video starts
     */
    private fun loadPreview() {
        val args = arguments
        if (args != null && args.containsKey(getString(R.string.stream_preview_url))) {
            val imageUrl = args.getString(getString(R.string.stream_preview_url))

            if (imageUrl == null || imageUrl.isEmpty()) {
                return
            }

            Glide.with(requireContext())
                .asBitmap()
                .load(imageUrl)
                .signature(ObjectKey(System.currentTimeMillis() / TimeUnit.MINUTES.toMillis(5))) // Refresh preview images every 5 minutes
                .into(mPreview)
        }
    }

    /**
     * Call to make sure the UI is shown correctly
     */
    private fun updateUI() {
        setAndroidUiMode()
        keepControlIconsInView()
        setVideoViewLayout()
    }

    /**
     * Sets the System UI visibility so that the status- and navigation bar automatically hides if the app is current in landscape.
     * But they will automatically show when the user swipes the screen.
     */
    private fun setAndroidUiMode() {
        if (activity == null) {
            return
        }

        val window = requireActivity().window
        val windowInsetsController = WindowCompat.getInsetsController(window, rootView)

        WindowCompat.setDecorFitsSystemWindows(window, !isLandscape)

        windowInsetsController.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (isLandscape) windowInsetsController.hide(WindowInsetsCompat.Type.systemBars())
        else windowInsetsController.show(WindowInsetsCompat.Type.systemBars())
    }

    private fun setVideoViewLayout() {
        val layoutParams = rootView.layoutParams
        layoutParams.height =
            if (isLandscape) ViewGroup.LayoutParams.MATCH_PARENT else ViewGroup.LayoutParams.WRAP_CONTENT

        val layoutWrapper = mVideoWrapper.layoutParams as ConstraintLayout.LayoutParams
        val landscapeLayout = isLandscape && !pictureInPictureEnabled
        if (landscapeLayout) {
            layoutWrapper.width =
                if (!landscapeChatVisible) ConstraintLayout.LayoutParams.MATCH_CONSTRAINT else getScreenRect(
                    activity
                ).height() - this.landscapeChatTargetWidth
            layoutWrapper.height = ConstraintLayout.LayoutParams.MATCH_CONSTRAINT
        } else {
            layoutWrapper.width = ConstraintLayout.LayoutParams.MATCH_CONSTRAINT
            layoutWrapper.height = ConstraintLayout.LayoutParams.WRAP_CONTENT
        }
        mVideoWrapper.setLayoutParams(layoutWrapper)

        mVideoView.setResizeMode(if (isLandscape) AspectRatioFrameLayout.RESIZE_MODE_FIT else AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH)

        (mVideoView.layoutParams as ConstraintLayout.LayoutParams).dimensionRatio =
            if (landscapeLayout) null else "16:9"
    }

    val isVideoInterfaceShowing: Boolean
        /**
         * Checks if the video interface is fully showing
         */
        get() = mVideoInterface.alpha == 1f

    /** Starts the time until the controls hide again from the beginning, if they are visible */
    fun keepControlsVisible() {
        if (view != null && mVideoView.isControllerFullyVisible) mVideoView.showController()
    }

    /**
     * Hides the video control interface with animations
     */
    private fun hideVideoInterface() {
        if (!this.isAudioOnlyModeEnabled && !chatOnlyViewVisible) {
            mVideoInterface.animate().alpha(0f)
                .setInterpolator(AccelerateDecelerateInterpolator())
                .setListener(object : AnimatorListenerAdapter() {
                    // ExoPlayer will hide the UI immediately
                    // Set it visible again for the animation
                    override fun onAnimationStart(animation: Animator) {
                        controlView.visibility = View.VISIBLE
                    }

                    override fun onAnimationEnd(animation: Animator) {
                        controlView.visibility = View.INVISIBLE
                    }
                }).start()
        }
    }

    /**
     * Shows the video control interface with animations
     */
    private fun showVideoInterface() {
        mVideoInterface.animate().alpha(1f).setInterpolator(AccelerateDecelerateInterpolator())
            .setListener(null).start()
    }

    /**
     * Keeps the rightmost icons on the toolbars in view when the device is in landscape.
     * Otherwise the icons would be covered my the navigationbar
     */
    private fun keepControlIconsInView() {
        if (streamPlayerShowNavigationBar) {
            var ctrlPadding = originalCtrlToolbarPadding
            var mainPadding = originalMainToolbarPadding
            val delta = this.navigationBarHeight

            if (isLandscape && !resources.getBoolean(R.bool.isTablet)) {
                ctrlPadding += delta
                mainPadding += delta
            }

            mShowChatButton.setPadding(0, 0, ctrlPadding, 0)
            mToolbar.setPadding(0, 0, mainPadding, 0)
            mControlToolbar.setPadding(0, 0, ctrlPadding, 0)
        }
    }

    private val navigationBarHeight: Int
        /**
         * Returns the height of the navigation bar.
         * If the device doesn't have a navigation bar (Such as Samsung Galaxy devices) the height is 0
         */
        get() {
            val resources = getResources()
            val resourceId =
                resources.getIdentifier("navigation_bar_height", "dimen", "android")
            if (resourceId > 0) {
                return resources.getDimensionPixelSize(resourceId)
            }
            return 0
        }

    /**
     * If the device isn't currently in fullscreen a request is sent to turn the device into landscape.
     * Otherwise if the device is in fullscreen then is releases the lock by requesting for portrait
     */
    fun toggleFullscreen() {
        requireActivity().setRequestedOrientation(if (isLandscape) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE)

        // If the user is using auto-rotation, we'll need to unlock the orientation once the device is rotated.
        if (Settings.System.getInt(
                requireContext().contentResolver,
                Settings.System.ACCELEROMETER_ROTATION,
                0
            ) == 1
        ) {
            orientationListener.enable()
        }
    }

    /**
     * Tries playing stream with a quality.
     * If the given quality doesn't exist for the stream the try the next best quality option.
     * If no Quality URLS have yet been created then try to start stream with an aync task.
     */
    private fun startStreamWithQuality(quality: String?) {
        if (qualityURLs == null) {
            startStreamWithTask()
        } else {
            if (qualityURLs!!.containsKey(quality)) {
                if (chatOnlyViewVisible) {
                    return
                }

                playUrl(qualityURLs!![quality]!!.url)
                if (!this.isAudioOnlyModeEnabled) showQualities()
                updateSelectedQuality(quality)
                showPauseIcon()
                Timber.d("Starting Stream With a quality on $quality for ${mUserInfo!!.displayName}")
                Timber.d("URLS: %s", qualityURLs!!.keys)
            } else if (!qualityURLs!!.isEmpty()) {
                Timber.d("Quality unavailable for this stream -  $quality. Trying next best")
                tryNextBestQuality(quality)
            }
        }
    }

    /**
     * Starts an Async task that fetches all available Stream URLs for a stream,
     * then tries to start stream with the latest user defined quality setting.
     * If no URLs are available for the stream, the user is notified.
     */
    private fun startStreamWithTask() {
        val callback = Consumer { url: MutableMap<String, Quality>? ->
            // The user already left the stream
            if (view == null) return@Consumer

            try {
                if (!url!!.isEmpty()) {
                    updateQualitySelections(url)
                    qualityURLs = url

                    startStreamWithQuality(wantedQuality)
                } else {
                    playbackFailed()
                }
            } catch (e: IllegalStateException) {
                Timber.e(e)
            } catch (e: NullPointerException) {
                Timber.e(e)
            }
        }

        val types = resources.getStringArray(R.array.PlayerType)

        val isClip = requireArguments().containsKey(Constants.KEY_CLIP)
        val playerType = types[streamPlayerType]
        val task = if (vodId == null && streamPlayerAdBlock == AdBlock.VAFT) {
            Callable { StreamSessions.start(mUserInfo!!.login, playerType) }
        } else {
            val proxy = if (streamPlayerAdBlock == AdBlock.PROXY) streamPlayerProxy else ""
            GetStreamURL(mUserInfo!!.login, vodId, playerType, proxy, isClip)
        }
        Execute.background(task, callback)
    }

    /**
     * Stops the buffering and notifies the user that the stream could not be played
     */
    private fun playbackFailed() {
        if (context == null || view == null) return

        showSnackbar(
            getString(if (vodId == null) R.string.stream_playback_failed else R.string.vod_playback_failed),
            getString(R.string.retry)
        ) { v: View? -> startStreamWithTask() }
    }

    private fun showSnackbar(
        message: String,
        actionText: String? = null,
        action: View.OnClickListener? = null
    ) {
        if (activity != null && !isDetached) {
            val mainView = (parentFragment as VideoFragment<*>).mainContentLayout

            if ((snackbar == null || !snackbar!!.isShown) && mainView != null) {
                snackbar = Snackbar.make(mainView, message, 4000)
                if (actionText != null) snackbar!!.setAction(actionText, action)
                snackbar!!.show()
            }
        }
    }

    private fun tryNextBestQuality(quality: String?) {
        if (triesForNextBest < qualityURLs!!.size - 1) { // Subtract 1 as we don't count AUDIO ONLY as a quality
            triesForNextBest++
            val qualityList: MutableList<String> = ArrayList(qualityURLs!!.keys)
            val next = qualityList.indexOf(quality) + 1
            if (next >= qualityList.size - 1) {
                startStreamWithQuality(GetStreamURL.QUALITY_SOURCE)
            } else {
                startStreamWithQuality(qualityList[next])
            }
        } else {
            playbackFailed()
        }
    }

    /**
     * Sets the URL to the VideoView and ChromeCast and starts playback.
     */
    private fun playUrl(url: String?) {
        val extras = Bundle()
        if (vodId == null) {
            extras.putLong(MediaMetadataCompat.METADATA_KEY_DURATION, -1)
        }

        // Grab the preview image from the intent and give it to the media metadata
        val intent = requireParentFragment().requireArguments()
        val uriString = intent.getString(getString(R.string.stream_preview_url))

        val mediaItem = MediaItem.Builder()
            .setLiveConfiguration(LiveConfiguration.Builder().setTargetOffsetMs(1000).build())
            .setUri(url)
            .setMediaId((if (vodId == null) "" else vodId)!!)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(mUserInfo!!.displayName)
                    .setExtras(extras)
                    .setArtworkUri(uriString?.toUri())
                    .build()
            )
            .build()

        if (vodId != null) {
            var startPosition = com.perflyst.twire.service.Settings.getVodProgress(vodId!!) * 1000L
            // Don't lose the position if we're playing the same VOD
            if (player!!.currentMediaItem?.mediaId == vodId) {
                startPosition = player!!.getCurrentPosition()
            }

            player!!.setMediaItem(mediaItem, startPosition)
        } else {
            player!!.setMediaItem(mediaItem, false)
        }
        currentMediaItem = mediaItem
        player!!.prepare()

        player!!.play()

        if (showControlsOnStart) {
            showControlsOnStart = false
            mVideoView.showController()
        }
    }

    private fun playWithExternalPlayer() {
        // The settings can be opened before the stream is loaded
        val uri = currentMediaItem?.localConfiguration?.uri
        if (uri == null) {
            Toast.makeText(context, R.string.error_external_playback_failed, Toast.LENGTH_LONG)
                .show()
            return
        }

        val intent = Intent(Intent.ACTION_VIEW)
        intent.setDataAndType(uri, "video/*")
        startActivity(Intent.createChooser(intent, getString(R.string.stream_external_play_using)))
    }

    private fun registerAudioOnlyDelegate() {
    }

    private fun updateSelectedQuality(quality: String?) {
        //TODO: Bad design
        if (quality == null) {
            checkQualityView(null)
        } else {
            checkQualityView(qualityOptions[quality])
        }
    }

    /**
     * Puts the check mark next to the selected quality only
     */
    private fun checkQualityView(selected: CheckedTextView?) {
        for (v in qualityOptions.values) {
            v.isChecked = v == selected
        }
    }

    /**
     * Adds the available qualities for a stream to the spinner menu
     */
    private fun updateQualitySelections(availableQualities: MutableMap<String, Quality>) {
        mQualityList.removeAllViews()
        qualityOptions.clear()

        for (entry in availableQualities.entries) {
            val quality: Quality = entry.value
            val qualityKey: String = entry.key
            if (qualityKey == QUALITY_AUDIO_ONLY) continue

            val textView = QualityItemBinding.inflate(layoutInflater, mQualityList, false).root
            textView.text =
                if (quality.name == "Auto") getString(R.string.quality_auto) else quality.name

            setQualityOnClick(textView, qualityKey)
            qualityOptions[qualityKey] = textView
            mQualityList.addView(textView)
        }
    }

    /**
     * Sets an OnClickListener on a select quality view (From bottom dialog).
     * The Listener starts the stream with a new quality setting and moves the check mark in the bottom dialog
     */
    private fun setQualityOnClick(qualityView: CheckedTextView, quality: String) {
        qualityView.setOnClickListener { v: View? ->
            // don´t set audio only mode as default
            if (quality != QUALITY_AUDIO_ONLY) {
                prefStreamQuality = quality
            }
            // don`t allow to change the Quality when using audio only Mode
            if (!this.isAudioOnlyModeEnabled) {
                startStreamWithQuality(quality)
                checkQualityView(qualityView)
                mQualityBottomSheet.dismiss()
            }
        }
    }

    /**
     * Setups the Quality Select spinner.
     * Automatically hides the text of the selected Quality
     */
    private fun setupSpinner() {
        val streamSettingsBinding = StreamSettingsBinding.inflate(layoutInflater)
        mQualityBottomSheet = BottomSheetDialog(requireContext())
        mQualityBottomSheet.setContentView(streamSettingsBinding.root)

        // The dialog's own background would show behind the round corners
        val sheet = streamSettingsBinding.root.parent as View
        sheet.setBackgroundColor(Color.TRANSPARENT)

        val behavior = BottomSheetBehavior.from(sheet)
        // Shows all the options at once, in either orientation
        val screen = resources.displayMetrics
        behavior.peekHeight = maxOf(screen.widthPixels, screen.heightPixels)

        mQualityBottomSheet.setOnDismissListener { dialogInterface: DialogInterface? ->
            behavior.setState(
                BottomSheetBehavior.STATE_COLLAPSED
            )
        }

        mQualityWrapper = streamSettingsBinding.qualityWrapper
        mQualityList = streamSettingsBinding.qualityList
        mAudioOnlySelector = streamSettingsBinding.audioOnlySelector
        mMuteSelector = streamSettingsBinding.muteSelector
        mChatOnlySelector = streamSettingsBinding.chatOnlySelector
        val optionsTitle = streamSettingsBinding.optionsText

        optionsTitle.visibility = View.VISIBLE

        if (vodId == null) {
            mChatOnlySelector.setVisibility(View.VISIBLE)
        }

        mAudioOnlySelector.setVisibility(View.VISIBLE)
        mAudioOnlySelector.setOnClickListener { view: View? ->
            mQualityBottomSheet.dismiss()
            audioOnlyClicked()
        }

        mMuteSelector.setVisibility(View.VISIBLE)
        mMuteSelector.setOnClickListener { view: View? ->
            mQualityBottomSheet.dismiss()
            muteClicked()
        }

        mChatOnlySelector.setOnClickListener { view: View? ->
            mQualityBottomSheet.dismiss()
            setChatOnlyView(!chatOnlyViewVisible)
        }

        streamSettingsBinding.sleepTimerButton.setOnClickListener {
            mQualityBottomSheet.dismiss()
            sleepButtonClicked()
        }

        streamSettingsBinding.externalPlayerButton.setOnClickListener {
            mQualityBottomSheet.dismiss()
            playWithExternalPlayer()
        }
    }

    /** The quality to load, now that the picture may not be wanted */
    private val wantedQuality: String?
        get() = if (this.isAudioOnlyModeEnabled) QUALITY_AUDIO_ONLY else prefStreamQuality

    /**
     * Shows the preview in place of the video. The controls stay, as they are the way out of this mode.
     */
    private fun showAudioOnlyView() {
        mAudioOnlySelector.isChecked = true
        mVideoView.videoSurfaceView?.visibility = View.INVISIBLE
        mPreview.visibility = View.VISIBLE
        castingTextView.visibility = View.VISIBLE
        castingTextView.setText(R.string.stream_audio_only_active)

        updateSelectedQuality(null)
        hideQualities()

        mVideoView.controllerShowTimeoutMs = 0 // Never hide them by themselves
        mVideoView.showController()
        showVideoInterface()
        updatePIPParameters()
    }

    /** The preview is hidden again as soon as there is a picture */
    private fun disableAudioOnlyView() {
        if (this.isAudioOnlyModeEnabled) {
            this.isAudioOnlyModeEnabled = false
            mAudioOnlySelector.isChecked = false
            mVideoView.videoSurfaceView?.visibility = View.VISIBLE
            mBufferingView.visibility = View.VISIBLE
            castingTextView.visibility = View.INVISIBLE

            showQualities()
            mVideoView.controllerShowTimeoutMs = PlayerControlView.DEFAULT_SHOW_TIMEOUT_MS
            showVideoInterface()
            updatePIPParameters()
        }
    }

    private fun audioOnlyClicked() {
        if (this.isAudioOnlyModeEnabled) {
            stopAudioOnly()
            return
        }

        this.isAudioOnlyModeEnabled = true
        if (chatOnlyViewVisible) {
            setChatOnlyView(false) // This starts the sound as well
        } else {
            initializePlayer { startStreamWithQuality(wantedQuality) }
        }
        showAudioOnlyView()
    }

    private fun muteClicked() {
        val player = player ?: return
        mMuteSelector.isChecked = !mMuteSelector.isChecked
        AdBlocker.setVolume(player, if (mMuteSelector.isChecked) 0f else 1f)
    }

    private fun stopAudioOnly() {
        disableAudioOnlyView()

        // start stream with last quality
        releasePlayer()
        initializePlayer {
            updateSelectedQuality(prefStreamQuality)
            startStreamWithQuality(prefStreamQuality)

            // resume the stream
            player!!.play()
        }
    }

    private fun setChatOnlyView(enabled: Boolean) {
        if (chatOnlyViewVisible == enabled) return

        chatOnlyViewVisible = enabled

        mChatOnlySelector.isChecked = chatOnlyViewVisible
        if (chatOnlyViewVisible) initChatOnlyView()
        else disableChatOnlyView()

        updateTitleVisibility()

        controlView.setShowTimeoutMs(if (chatOnlyViewVisible) -1 else SHOW_TIMEOUT)
        controlView.show()

        requireView().keepScreenOn = chatOnlyViewVisible
    }

    private fun initChatOnlyView() {
        if (isLandscape) {
            toggleFullscreen()
        }

        requireActivity().setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT)

        videoHeightBeforeChatOnly = mVideoWrapper.height
        val heightAnimation = ResizeHeightAnimation(
            mVideoWrapper,
            resources.getDimension(R.dimen.main_toolbar_height).toInt()
        )
        heightAnimation.interpolator = AccelerateDecelerateInterpolator()
        heightAnimation.setDuration(240)
        mVideoWrapper.startAnimation(heightAnimation)

        mPlayPauseWrapper.visibility = View.GONE
        mControlToolbar.visibility = View.GONE
        mToolbar.setBackgroundColor(
            Service.getColorAttribute(
                androidx.appcompat.R.attr.colorPrimary,
                R.color.primary,
                requireContext()
            )
        )

        // Only the chat is left, so nothing should play here, in the mini player or in the background
        disableAudioOnlyView()
        stopPlayer()
        mMuteSelector.isVisible = false

        updateSelectedQuality(null)
        hideQualities()
    }

    private fun disableChatOnlyView() {
        requireActivity().setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED)

        val heightAnimation = ResizeHeightAnimation(mVideoWrapper, videoHeightBeforeChatOnly)
        heightAnimation.interpolator = AccelerateDecelerateInterpolator()
        heightAnimation.setDuration(240)
        heightAnimation.fillAfter = false
        mVideoWrapper.startAnimation(heightAnimation)

        mControlToolbar.visibility = View.VISIBLE
        mPlayPauseWrapper.visibility = View.VISIBLE
        mToolbar.setBackgroundColor(
            Service.getColorAttribute(
                R.attr.streamToolbarColor,
                R.color.black_transparent,
                requireActivity()
            )
        )

        mMuteSelector.isVisible = true

        if (!castingViewVisible) {
            initializePlayer {
                startStreamWithQuality(wantedQuality)
            }
        }
    }

    override fun onPictureInPictureModeChanged(enabled: Boolean) {
        mVideoInterface.visibility = if (enabled) View.INVISIBLE else View.VISIBLE
        pictureInPictureEnabled = enabled

        if (!enabled) pipDisabling = true
    }

    /**
     * Setups the toolbar by giving it a bit of extra right padding (To make sure the icons are 16dp from right)
     * Also adds the main toolbar as the support actionbar
     */
    private fun setupToolbar() {
        mToolbar.setPadding(0, 0, Service.dpToPixels(requireActivity(), 5f), 0)
        setHasOptionsMenu(true)
        mActivity.setSupportActionBar(mToolbar)
        mToolbar.bringToFront()

        val actionBar = mActivity.supportActionBar ?: return

        val builder = SpannableStringBuilder()
        builder.append(mUserInfo!!.displayName)
        if (title != null) {
            val secondaryColor =
                ContextCompat.getColor(requireContext(), R.color.white_text_secondary)
            Utils.appendSpan(
                builder,
                "\n$title",
                ForegroundColorSpan(secondaryColor),
                RelativeSizeSpan(0.75f)
            )
        }
        mTitleText.text = builder
        updateTitleVisibility()
        actionBar.title = ""
        actionBar.setDisplayHomeAsUpEnabled(true)
    }

    /**
     * In portrait there is a bar below the video that says the same, see VideoFragment
     */
    private fun updateTitleVisibility() {
        mTitleText.isVisible = isLandscape || chatOnlyViewVisible
    }

    /**
     * Rotates the Play Pause wrapper with an Rotation Animation.
     */
    private fun rotatePlayPauseWrapper() {
        val rotate = RotateAnimation(
            mPlayPauseWrapper.rotation,
            360f, Animation.RELATIVE_TO_SELF, 0.5f,
            Animation.RELATIVE_TO_SELF, 0.5f
        )
        val playPauseAnimationDuration = 500
        rotate.setDuration(playPauseAnimationDuration.toLong())
        rotate.interpolator = AccelerateDecelerateInterpolator()
        mPlayPauseWrapper.startAnimation(rotate)
    }

    private fun showPauseIcon() {
        if (mPauseIcon.alpha == 0f) {
            rotatePlayPauseWrapper()
            mPauseIcon.animate().alpha(1f).start()
            mPlayIcon.animate().alpha(0f).start()
        }
    }

    private fun showPlayIcon() {
        if (mPauseIcon.alpha != 0f) {
            rotatePlayPauseWrapper()
            mPauseIcon.animate().alpha(0f).start()
            mPlayIcon.animate().alpha(1f).start()
        }
    }

    private fun showQualities() {
        mQualityWrapper.visibility = View.VISIBLE
    }

    private fun hideQualities() {
        mQualityWrapper.visibility = View.GONE
    }

    interface PlayerFragmentListener {
        fun onSeek()

        fun refreshLayout()

        fun onControlsVisibilityChanged(visible: Boolean) {}
    }

    companion object {
        private const val SHOW_TIMEOUT = 3000
        private const val QUALITY_AUDIO_ONLY = "audio_only"

        private var rightInset = 0
        private var pipDisabling = false // Tracks the PIP disabling animation.

        @JvmStatic
        fun newInstance(args: Bundle?): PlayerFragment {
            val fragment = PlayerFragment()
            fragment.setArguments(args)
            return fragment
        }

        /**
         * Gets a Rect representing the usable area of the screen
         *
         * @return A Rect representing the usable area of the screen
         */
        @JvmStatic
        fun getScreenRect(activity: Activity?): Rect {
            if (activity != null) {
                val display = activity.windowManager.defaultDisplay
                val metrics = DisplayMetrics()

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && activity.isInMultiWindowMode && !activity.isInPictureInPictureMode && !pipDisabling) {
                    display.getMetrics(metrics)
                } else {
                    display.getRealMetrics(metrics)
                }

                val width: Int = metrics.widthPixels
                val height: Int = metrics.heightPixels

                return Rect(
                    0,
                    0,
                    min(width.toDouble(), height.toDouble()).toInt(),
                    max(width.toDouble(), height.toDouble()).toInt()
                )
            }

            return Rect()
        }
    }
}
