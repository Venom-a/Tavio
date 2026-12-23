package com.perflyst.twire.activities

import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StyleSpan
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.widget.PopupMenu
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.viewbinding.ViewBinding
import androidx.viewpager2.adapter.FragmentStateAdapter
import com.bumptech.glide.Glide
import com.github.twitch4j.helix.domain.Clip
import com.github.twitch4j.helix.domain.Video
import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayout.OnTabSelectedListener
import com.google.android.material.tabs.TabLayoutMediator
import com.perflyst.twire.R
import com.perflyst.twire.TwireApplication
import com.perflyst.twire.activities.main.LazyFetchingFragment
import com.perflyst.twire.activities.stream.LiveStreamFragment
import com.perflyst.twire.activities.stream.LiveStreamFragment.Companion.createLiveStreamIntent
import com.perflyst.twire.adapters.ClipAdapter
import com.perflyst.twire.adapters.VODAdapter
import com.perflyst.twire.databinding.ActivityStreamerInfoBinding
import com.perflyst.twire.databinding.FragmentChannelVodsBinding
import com.perflyst.twire.databinding.ViewSocialLinkBinding
import com.perflyst.twire.fragments.BindingFragment
import com.perflyst.twire.fragments.ChatFragment.Companion.getInstance
import com.perflyst.twire.misc.LazyFetchingOnScrollListener
import com.perflyst.twire.misc.Utils
import com.perflyst.twire.misc.navigate
import com.perflyst.twire.misc.openUrl
import com.perflyst.twire.misc.popBackStack
import com.perflyst.twire.model.ChannelInfo
import com.perflyst.twire.model.ChannelPage
import com.perflyst.twire.model.SocialLink
import com.perflyst.twire.model.StreamInfo
import com.perflyst.twire.model.UserInfo
import com.perflyst.twire.model.VideoOnDemand
import com.perflyst.twire.service.Service
import com.perflyst.twire.service.Settings.isDarkTheme
import com.perflyst.twire.service.Settings.setChannelVisited
import com.perflyst.twire.tasks.GetChannelPageTask
import com.perflyst.twire.tasks.getVideoGames
import com.perflyst.twire.utils.Execute
import com.perflyst.twire.views.recyclerviews.AutoSpanRecyclerView
import com.perflyst.twire.views.recyclerviews.auto_span_behaviours.VODAutoSpanBehaviour
import com.rey.material.widget.ProgressView
import java.util.Locale
import timber.log.Timber

class ChannelFragment :
    BindingFragment<ActivityStreamerInfoBinding>(ActivityStreamerInfoBinding::inflate) {
    private lateinit var info: ChannelInfo

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.channelBack.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }

        val key = getString(R.string.channel_info_intent_object)
        val userInfo: UserInfo? = arguments?.getParcelable(key)
        if (userInfo == null) {
            popBackStack()
            return
        }

        // From now on, only videos that are added later count as new
        setChannelVisited(userInfo.userId)

        binding.twitchName.text = userInfo.displayName
        binding.channelMore.setOnClickListener { showMenu(it, userInfo) }
        binding.channelLive.setOnClickListener { openLiveStream(userInfo) }
        loadChannelPage(userInfo)

        if (userInfo is ChannelInfo) {
            showChannel(userInfo)
            return
        }

        // Pages like the stream only know the basics about the channel, so get the rest first
        Execute.background({
            Service.getStreamerInfoFromUserId(userInfo.userId)
        }, { channelInfo: ChannelInfo? ->
            // The user may have gone back in the meantime, and then there is no page to fill
            if (this.view !== view) return@background

            if (channelInfo != null) arguments?.putParcelable(key, channelInfo)
            showChannel(channelInfo ?: ChannelInfo(userInfo, null, -1, null, null, null))
        })
    }

    private fun showChannel(channelInfo: ChannelInfo) {
        info = channelInfo
        val currentView = view

        showDescription(info.streamDescription)
        info.getFollowers({ followers: Int? ->
            if (view === currentView && followers != null && followers >= 0) {
                showFollowers(followers)
            }
        }, -1)
        setUpTabs()
        loadStreamerImage()
    }

    /**
     * Fills in the banner, the badges and the social links. The page works without them.
     */
    private fun loadChannelPage(userInfo: UserInfo) {
        val currentView = view
        Execute.background(GetChannelPageTask(userInfo.userId)) { page: ChannelPage? ->
            if (page == null || view !== currentView) return@background

            if (page.bannerUrl != null) {
                Glide.with(this).load(page.bannerUrl).into(binding.channelBanner)
            }
            // Channels from the search results come without a description
            if (!binding.channelDescription.isVisible) showDescription(page.description)
            binding.channelVerified.isVisible = page.isVerified
            binding.channelLive.isVisible = page.isLive
            showSocialLinks(page.socialLinks)
        }
    }

    private fun openLiveStream(userInfo: UserInfo) {
        val currentView = view
        val liveButton = binding.channelLive
        liveButton.isEnabled = false // Tapping it again would open the stream twice

        Execute.background({
            try {
                Result.success(
                    TwireApplication.helix.getStreams(
                        null,
                        null,
                        null,
                        1,
                        null,
                        null,
                        listOf(userInfo.userId),
                        null
                    ).execute().streams.firstOrNull()?.let(::StreamInfo)
                )
            } catch (e: Exception) {
                Timber.e(e, "Failed to load the live stream")
                Result.failure(e)
            }
        }, { result: Result<StreamInfo?> ->
            // The user went to another page in the meantime
            if (view !== currentView) return@background

            liveButton.isEnabled = true
            val stream = result.getOrNull()
            if (stream != null) {
                navigate(
                    LiveStreamFragment::class.java,
                    createLiveStreamIntent(stream, requireContext()).extras
                )
                return@background
            }

            if (result.isSuccess) liveButton.isVisible = false
            val message =
                if (result.isSuccess) R.string.channel_live_ended else R.string.channel_live_failed
            Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
        })
    }

    private fun showDescription(description: String?) {
        // Channels saved by older versions can have the text "null" as their description
        val hasDescription = !description.isNullOrBlank() && description != "null"
        binding.channelDescription.isVisible = hasDescription
        if (hasDescription) binding.channelDescription.text = description
    }

    private fun showFollowers(followers: Int) {
        val number = Utils.compactNumber(followers)
        val text = SpannableString(getString(R.string.channel_followers, number))
        val start = text.indexOf(number)
        if (start >= 0) {
            text.setSpan(
                StyleSpan(Typeface.BOLD),
                start,
                start + number.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        binding.txtFollowers.text = text
    }

    private fun showSocialLinks(links: List<SocialLink>) {
        binding.channelSocialsScroll.isVisible = links.isNotEmpty()
        binding.channelSocials.removeAllViews()

        for (link in links) {
            val linkView =
                ViewSocialLinkBinding.inflate(layoutInflater, binding.channelSocials, true).root
            val icon = when (link.name.lowercase(Locale.ROOT)) {
                "twitter", "x" -> R.drawable.ic_social_x
                "youtube" -> R.drawable.ic_social_youtube
                "tiktok" -> R.drawable.ic_social_tiktok
                "instagram" -> R.drawable.ic_social_instagram
                else -> R.drawable.ic_link
            }
            linkView.text = link.title
            linkView.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0)
            linkView.setOnClickListener { openUrl(link.url) }
        }
    }

    private fun showMenu(anchor: View, userInfo: UserInfo) {
        val theme = if (isDarkTheme) {
            androidx.appcompat.R.style.ThemeOverlay_AppCompat_Dark
        } else {
            androidx.appcompat.R.style.ThemeOverlay_AppCompat_Light
        }

        PopupMenu(ContextThemeWrapper(requireContext(), theme), anchor).apply {
            inflate(R.menu.menu_streamer_info)
            setOnMenuItemClickListener {
                val sharingIntent = Intent(Intent.ACTION_SEND)
                    .setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, "https://twitch.tv/${userInfo.login}")
                startActivity(Intent.createChooser(sharingIntent, getString(R.string.menu_share)))
                true
            }
            show()
        }
    }

    private fun setUpTabs() {
        binding.streamerInfoViewPager2.setAdapter(ChannelStateAdapter(this))

        val tabTitles = intArrayOf(
            R.string.streamerInfo_broadcasts_tab,
            R.string.streamerInfo_highlights_tab,
            R.string.streamerInfo_clips_tab,
            R.string.streamerInfo_chat_tab
        )
        TabLayoutMediator(
            binding.streamerInfoTabLayout,
            binding.streamerInfoViewPager2
        ) { tab: TabLayout.Tab, position: Int -> tab.setText(tabTitles[position]) }.attach()

        val appBar = binding.appbar
        binding.streamerInfoTabLayout.addOnTabSelectedListener(object : OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                // The chat's input is at the bottom, which the header would push off the screen
                if (tab.position == CHAT_TAB) appBar.setExpanded(false, true)
            }

            override fun onTabUnselected(tab: TabLayout.Tab?) {
            }

            override fun onTabReselected(tab: TabLayout.Tab?) {
            }
        })
    }

    private fun loadStreamerImage() {
        Glide.with(this)
            .load(info.logoURL?.toString())
            .into(binding.profileImageView)
    }

    abstract class ChannelFragment<T : ViewBinding>(inflate: (LayoutInflater, ViewGroup?, Boolean) -> T) :
        BindingFragment<T>(inflate) {
        var mErrorEmote: TextView? = null
        var mErrorText: TextView? = null

        fun findErrorView(rootView: View) {
            mErrorEmote = rootView.findViewById(R.id.emote_error_view)
            mErrorText = rootView.findViewById(R.id.error_view)
        }

        protected open fun showError() {
            mErrorEmote!!.visibility = View.VISIBLE
            mErrorText!!.visibility = View.VISIBLE
            mErrorEmote!!.text = Service.errorEmote
        }
    }

    class VodFragment :
        ChannelFragment<FragmentChannelVodsBinding>(FragmentChannelVodsBinding::inflate),
        LazyFetchingFragment<VideoOnDemand> {
        private lateinit var mRecyclerView: AutoSpanRecyclerView
        private lateinit var mAdapter: VODAdapter
        private var channelInfo: ChannelInfo? = null
        private var broadcasts = false
        private var showError = false
        override var limit = 20
        override var maxElementsToFetch = 500
        private lateinit var progressView: ProgressView

        override fun showError() {
            super.showError()
            mErrorText!!.text = getString(
                R.string.no_elements_added_notice,
                getString(R.string.vods)
            )
        }

        override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
            super.onViewCreated(view, savedInstanceState)

            val args = arguments
            if (args != null) {
                channelInfo = args.getParcelable(FRAGMENT_VODS_STREAMER_INFO_ARG)
                broadcasts = args.getBoolean(FRAGMENT_VODS_BROAD_CASTS_ONLY_ARG)
            }

            mRecyclerView = binding.recyclerviewVods
            progressView = binding.circleProgress

            findErrorView(view)
            if (showError) {
                showError()
            }

            mRecyclerView.setBehaviour(VODAutoSpanBehaviour())
            mAdapter = VODAdapter(mRecyclerView, this)
            cursor = "" // The list is empty again after coming back from a video
            mAdapter.setShowName(false)
            progressView.start()

            mAdapter.topMarginFirst =
                resources.getDimension(R.dimen.search_new_adapter_top_margin).toInt()
            mAdapter.setSortElements(false)
            mAdapter.disableInsertAnimation()
            val lazyFetchingOnScrollListener = LazyFetchingOnScrollListener<VideoOnDemand>(this)
            mRecyclerView.addOnScrollListener(lazyFetchingOnScrollListener)
            mRecyclerView.setAdapter(mAdapter)
            mRecyclerView.setItemAnimator(null)
            mRecyclerView.setHasFixedSize(true)

            lazyFetchingOnScrollListener.checkForNewElements(mRecyclerView)
        }

        override var cursor: String? = ""

        override fun addToAdapter(aObjectList: MutableList<VideoOnDemand>) {
            mAdapter.addList(aObjectList)
        }

        override fun startRefreshing() {
        }

        override fun stopRefreshing() {
        }

        override fun startProgress() {
        }

        override fun stopProgress() {
            progressView.stop()
        }

        override fun notifyUserNoElementsAdded() {
            if (mAdapter.itemCount > 0) return

            Execute.ui {
                if (isAdded && mErrorEmote != null && mErrorText != null) {
                    showError()
                    showError = true
                }
            }
        }

        override val visualElements: MutableList<VideoOnDemand>
            get() {
                val result: MutableList<VideoOnDemand> = ArrayList()
                val page = cursor ?: return result // The last page was already loaded

                val response = TwireApplication.helix.getVideos(
                    null,
                    null,
                    channelInfo!!.userId,
                    null,
                    null,
                    null,
                    null,
                    if (broadcasts) Video.Type.ARCHIVE else Video.Type.HIGHLIGHT,
                    null,
                    page,
                    null
                ).execute()
                val games = getVideoGames(response.videos.map { it.id })
                for (video in response.videos) {
                    val vod = VideoOnDemand(video, games[video.id].orEmpty())
                    vod.channelInfo = channelInfo
                    vod.isBroadcast = broadcasts
                    result.add(vod)
                }

                cursor = response.pagination.cursor

                return result
            }

        companion object {
            @JvmStatic
            fun newInstance(broadcastsOnly: Boolean, channelInfo: ChannelInfo?): VodFragment {
                val fragment = VodFragment()
                val args = Bundle()
                args.putParcelable(FRAGMENT_VODS_STREAMER_INFO_ARG, channelInfo)
                args.putBoolean(FRAGMENT_VODS_BROAD_CASTS_ONLY_ARG, broadcastsOnly)
                fragment.setArguments(args)
                return fragment
            }
        }
    }


    class ClipFragment :
        ChannelFragment<FragmentChannelVodsBinding>(FragmentChannelVodsBinding::inflate),
        LazyFetchingFragment<Clip> {
        private lateinit var mRecyclerView: AutoSpanRecyclerView
        private lateinit var mAdapter: ClipAdapter
        private var channelInfo: ChannelInfo? = null
        private var showError = false
        override var limit = 20
        override var maxElementsToFetch = 500
        private lateinit var progressView: ProgressView

        override fun showError() {
            super.showError()
            mErrorText!!.text = getString(
                R.string.no_elements_added_notice,
                getString(R.string.streamerInfo_clips_tab).lowercase(
                    Locale.getDefault()
                )
            )
        }

        override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
            super.onViewCreated(view, savedInstanceState)
            val args = arguments
            if (args != null) {
                channelInfo = args.getParcelable(FRAGMENT_VODS_STREAMER_INFO_ARG)
            }

            mRecyclerView = binding.recyclerviewVods
            progressView = binding.circleProgress

            findErrorView(view)
            if (showError) {
                showError()
            }

            mRecyclerView.setBehaviour(VODAutoSpanBehaviour())
            mAdapter = ClipAdapter(mRecyclerView, this)
            cursor = "" // The list is empty again after coming back from a clip
            mAdapter.setShowName(false)
            progressView.start()

            mAdapter.topMarginFirst =
                resources.getDimension(R.dimen.search_new_adapter_top_margin).toInt()
            mAdapter.setSortElements(false)
            mAdapter.disableInsertAnimation()
            val lazyFetchingOnScrollListener = LazyFetchingOnScrollListener<Clip>(this)
            mRecyclerView.addOnScrollListener(lazyFetchingOnScrollListener)
            mRecyclerView.setAdapter(mAdapter)
            mRecyclerView.setItemAnimator(null)
            mRecyclerView.setHasFixedSize(true)

            lazyFetchingOnScrollListener.checkForNewElements(mRecyclerView)
        }

        override var cursor: String? = ""

        override fun addToAdapter(aObjectList: MutableList<Clip>) {
            mAdapter.addList(aObjectList)
        }

        override fun startRefreshing() {
        }

        override fun stopRefreshing() {
        }

        override fun startProgress() {
        }

        override fun stopProgress() {
            progressView.stop()
        }

        override fun notifyUserNoElementsAdded() {
            if (mAdapter.itemCount > 0) return

            Execute.ui {
                if (isAdded && mErrorEmote != null && mErrorText != null) {
                    showError()
                    showError = true
                }
            }
        }

        override val visualElements: MutableList<Clip>
            get() {
                val page = cursor ?: return ArrayList() // The last page was already loaded
                val response = TwireApplication.helix.getClips(
                    null,
                    channelInfo!!.userId,
                    null,
                    null,
                    page,
                    null,
                    limit,
                    null,
                    null,
                    null
                ).execute()
                cursor = response.pagination.cursor

                return response.data
            }

        companion object {
            fun newInstance(channelInfo: ChannelInfo?): ClipFragment {
                val fragment = ClipFragment()
                val args = Bundle()
                args.putParcelable(FRAGMENT_VODS_STREAMER_INFO_ARG, channelInfo)
                fragment.setArguments(args)
                return fragment
            }
        }
    }

    private inner class ChannelStateAdapter(fragment: Fragment) : FragmentStateAdapter(fragment) {
        override fun createFragment(position: Int): Fragment = when (position) {
            0 -> VodFragment.newInstance(true, info)
            1 -> VodFragment.newInstance(false, info)
            2 -> ClipFragment.newInstance(info)
            else -> getInstance(Bundle().apply {
                putParcelable(getString(R.string.stream_fragment_streamerInfo), info)
            })
        }

        override fun getItemCount(): Int = CHAT_TAB + 1
    }

    companion object {
        private const val CHAT_TAB = 3
        private const val FRAGMENT_VODS_BROAD_CASTS_ONLY_ARG = "vodsBroadcastsOnlyArg"
        private const val FRAGMENT_VODS_STREAMER_INFO_ARG = "streamerNameArg"
    }
}
