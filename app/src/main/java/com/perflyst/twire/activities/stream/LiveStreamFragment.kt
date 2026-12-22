package com.perflyst.twire.activities.stream

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Rect
import android.os.Bundle
import android.view.View
import android.view.ViewTreeObserver.OnGlobalLayoutListener
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.transition.Fade
import androidx.transition.Slide
import com.bumptech.glide.Glide
import com.perflyst.twire.R
import com.perflyst.twire.activities.ChannelFragment
import com.perflyst.twire.adapters.MentionAdapter
import com.perflyst.twire.adapters.MentionAdapter.MentionAdapterDelegate
import com.perflyst.twire.databinding.ActivityStreamBinding
import com.perflyst.twire.misc.FollowHandler
import com.perflyst.twire.misc.Utils
import com.perflyst.twire.misc.navigate
import com.perflyst.twire.model.ChannelInfo
import com.perflyst.twire.model.StreamInfo
import com.perflyst.twire.model.UserInfo
import com.perflyst.twire.service.Service
import com.perflyst.twire.utils.Execute
import timber.log.Timber

/**
 * Created by Sebastian Rask on 18-06-2016.
 */
class LiveStreamFragment : VideoFragment<ActivityStreamBinding>(ActivityStreamBinding::inflate) {
    private lateinit var mMentionRecyclerView: RecyclerView
    private lateinit var mMentionAdapter: MentionAdapter
    private lateinit var mMentionContainer: View
    private val streamInfoVisibilityListener =
        OnGlobalLayoutListener { updateStreamInfoVisibility() }

    override val videoContainerResource: Int get() = R.id.video_fragment_container

    override val streamArguments: Bundle
        get() {
            val intent = requireArguments()
            val mUserInfo =
                intent.getParcelable<UserInfo?>(getString(R.string.intent_key_streamer_info))
            val currentViewers =
                intent.getInt(getString(R.string.intent_key_stream_viewers), -1)
            val currentStartTime =
                intent.getLong(getString(R.string.intent_key_stream_start_time), 0)
            val title = intent.getString(getString(R.string.stream_fragment_title))
            val previewUrl = intent.getString(getString(R.string.stream_preview_url))
            val sharedTransition =
                intent.getBoolean(getString(R.string.stream_shared_transition), false)

            val args = Bundle()
            args.putParcelable(getString(R.string.stream_fragment_streamerInfo), mUserInfo)
            args.putInt(getString(R.string.stream_fragment_viewers), currentViewers)
            args.putLong(getString(R.string.stream_fragment_start_time), currentStartTime)
            args.putBoolean(getString(R.string.stream_fragment_autoplay), true)
            args.putString(getString(R.string.stream_fragment_title), title)
            args.putString(getString(R.string.stream_preview_url), previewUrl)
            args.putBoolean(getString(R.string.stream_shared_transition), sharedTransition)
            return args
        }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // The binding is recreated on every onCreateView, so these have to be rebound even when
        // the fragment is being restored from saved state.
        mMentionContainer = binding.mentionContainer
        mMentionContainer.visibility = View.GONE
        mMentionRecyclerView = binding.mentionRecyclerview
        setupMentionSuggestionRecyclerView()

        setupStreamInfo()
        view.viewTreeObserver.addOnGlobalLayoutListener(streamInfoVisibilityListener)
    }

    override fun onDestroyView() {
        requireView().viewTreeObserver.removeOnGlobalLayoutListener(streamInfoVisibilityListener)
        super.onDestroyView()
    }

    override fun updateOrientation() {
        super.updateOrientation()
        updateStreamInfoVisibility()
    }

    /**
     * The info bar is only shown in portrait, and makes room for the chat while the user is typing
     */
    private fun updateStreamInfoVisibility() {
        val root = view ?: return
        val isPortrait =
            resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
        val isTyping = ViewCompat.getRootWindowInsets(root)
            ?.isVisible(WindowInsetsCompat.Type.ime()) == true
        val shouldShow = isPortrait && !isTyping

        val streamInfo = binding.streamInfo.root
        if (streamInfo.isVisible != shouldShow) streamInfo.isVisible = shouldShow
    }

    /**
     * Fills the bar between the player and the chat with who is streaming and what they are playing
     */
    private fun setupStreamInfo() {
        val args = requireArguments()
        val userInfo =
            args.getParcelable<UserInfo?>(getString(R.string.intent_key_streamer_info)) ?: return
        val title = args.getString(getString(R.string.stream_fragment_title))
        val game = args.getString(getString(R.string.intent_key_stream_game))

        val streamInfo = binding.streamInfo
        streamInfo.streamInfoName.text = userInfo.displayName
        streamInfo.streamInfoTitle.text = title
        streamInfo.streamInfoTitle.isVisible = !title.isNullOrBlank()
        streamInfo.streamInfoGame.text = game
        streamInfo.streamInfoGame.isVisible = !game.isNullOrBlank()

        streamInfo.root.setOnClickListener {
            val channelArgs = Bundle()
            channelArgs.putParcelable(getString(R.string.channel_info_intent_object), userInfo)
            navigate(
                ChannelFragment::class.java,
                channelArgs,
                enterAnim = Slide(),
                exitAnim = Fade()
            )
        }

        Execute.background({
            try {
                Service.getStreamerInfoFromUserId(userInfo.userId)
            } catch (e: Exception) {
                Timber.e(e, "Failed to fetch the streamer's info")
                null
            }
        }, { channelInfo: ChannelInfo? ->
            // The user may have left the stream in the meantime
            if (channelInfo == null || view == null) return@background

            Glide.with(this)
                .load(channelInfo.logoURL?.toString())
                .placeholder(R.drawable.ic_profile_template_300p)
                .into(streamInfo.streamInfoAvatar)
            setupFollowButton(streamInfo.streamInfoFollow, channelInfo)
        })
    }

    private fun setupFollowButton(button: TextView, channelInfo: ChannelInfo) {
        button.visibility = View.VISIBLE
        val followHandler = FollowHandler(channelInfo, requireContext()) {
            button.visibility = View.GONE
        }
        updateFollowButton(button, followHandler.isStreamerFollowed())

        button.setOnClickListener {
            val isFollowed = followHandler.isStreamerFollowed()
            if (isFollowed) followHandler.unfollowStreamer() else followHandler.followStreamer()
            updateFollowButton(button, !isFollowed)
        }
    }

    private fun updateFollowButton(button: TextView, isFollowed: Boolean) {
        button.setText(if (isFollowed) R.string.stream_following else R.string.stream_follow)
        button.setBackgroundResource(
            if (isFollowed) R.drawable.bg_button_following else R.drawable.bg_button_follow
        )
        button.setTextColor(
            if (isFollowed) Service.getColorAttribute(
                R.attr.textColor,
                R.color.black_text,
                requireContext()
            ) else ContextCompat.getColor(requireContext(), R.color.white)
        )
    }

    override fun onStop() {
        super.onStop()
        Timber.d("Live stream activity stopped")
    }

    override fun onBackPressed(): Boolean {
        setSuggestions(ArrayList(), null)
        return super.onBackPressed()
    }

    fun setSuggestions(suggestions: MutableList<String>, inputRect: Rect?) {
        mMentionAdapter.setSuggestions(suggestions)

        if (inputRect == null) {
            return
        }

        mMentionContainer.visibility = if (suggestions.isEmpty()) View.GONE else View.VISIBLE

        mMentionContainer.getViewTreeObserver()
            .addOnGlobalLayoutListener(object : OnGlobalLayoutListener {
                override fun onGlobalLayout() {
                    mMentionContainer.getViewTreeObserver().removeOnGlobalLayoutListener(this)
                    //ToDo: Check height of container and adjust if necessary
                    resources.getDimension(R.dimen.chat_mention_suggestions_max_height)
                    val currentHeight = mMentionContainer.height.toFloat()

                    /*
                if (maxHeight < currentHeight) {
                    mMentionContainer.setLayoutParams(new RelativeLayout.LayoutParams(
                            mMentionContainer.getLayoutParams().width,
                            (int) maxHeight
                    ));

                    currentHeight = maxHeight;
                }
*/
                    // inputRect is in screen coordinates while `y` is parent-relative. Those
                    // match under edge-to-edge, but not below API 35 in portrait where the decor
                    // applies the insets itself.
                    val parentLocation = IntArray(2)
                    (mMentionContainer.parent as View).getLocationOnScreen(parentLocation)

                    // No `- inputRect.height()`: the container should stop at the top edge of the
                    // input bar, not one input height above it.
                    mMentionContainer.y =
                        (inputRect.top - parentLocation[1] - currentHeight.toInt()).toFloat()
                }
            })
    }

    private fun setupMentionSuggestionRecyclerView() {
        mMentionAdapter = MentionAdapter(MentionAdapterDelegate { suggestion: String? ->
            this@LiveStreamFragment.setSuggestions(ArrayList(), null)
            mChatFragment.insertMentionSuggestion(suggestion!!)
        })
        mMentionRecyclerView.setLayoutManager(LinearLayoutManager(requireContext()))
        mMentionRecyclerView.setAdapter(mMentionAdapter)
    }

    companion object {
        @JvmStatic
        fun createLiveStreamIntent(
            stream: StreamInfo,
            sharedTransition: Boolean,
            context: Context
        ): Intent {
            val liveStreamIntent = Intent(context, LiveStreamFragment::class.java)
            liveStreamIntent.putExtra(
                context.getString(R.string.intent_key_streamer_info),
                stream.userInfo
            )
            liveStreamIntent.putExtra(
                context.getString(R.string.intent_key_stream_viewers),
                stream.currentViewers
            )
            liveStreamIntent.putExtra(
                context.getString(R.string.intent_key_stream_start_time),
                stream.startedAt
            )
            liveStreamIntent.putExtra(
                context.getString(R.string.stream_preview_url),
                Utils.getPreviewUrl(stream.previewTemplate)
            )
            liveStreamIntent.putExtra(
                context.getString(R.string.stream_shared_transition),
                sharedTransition
            )
            liveStreamIntent.putExtra(
                context.getString(R.string.stream_fragment_title),
                stream.title
            )
            liveStreamIntent.putExtra(
                context.getString(R.string.intent_key_stream_game),
                stream.game
            )
            return liveStreamIntent
        }
    }
}


