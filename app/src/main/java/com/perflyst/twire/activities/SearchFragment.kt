package com.perflyst.twire.activities

import android.content.Context.INPUT_METHOD_SERVICE
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.viewpager2.adapter.FragmentStateAdapter
import com.github.twitch4j.helix.domain.HelixPagination
import com.github.twitch4j.helix.domain.StreamList
import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayoutMediator
import com.perflyst.twire.R
import com.perflyst.twire.TwireApplication
import com.perflyst.twire.activities.main.LazyFetchingFragment
import com.perflyst.twire.adapters.ChannelRowsAdapter
import com.perflyst.twire.adapters.GamesAdapter
import com.perflyst.twire.adapters.MainActivityAdapter
import com.perflyst.twire.adapters.StreamsAdapter
import com.perflyst.twire.databinding.ActivitySearchBinding
import com.perflyst.twire.databinding.FragmentSearchBinding
import com.perflyst.twire.fragments.BindingFragment
import com.perflyst.twire.misc.LazyFetchingOnScrollListener
import com.perflyst.twire.misc.Utils
import com.perflyst.twire.misc.navigateToLogin
import com.perflyst.twire.misc.popBackStack
import com.perflyst.twire.model.ChannelInfo
import com.perflyst.twire.model.ChannelRow
import com.perflyst.twire.model.ChannelStatus
import com.perflyst.twire.model.Game
import com.perflyst.twire.model.StreamInfo
import com.perflyst.twire.service.Settings.generalFilterTopStreamsByLanguage
import com.perflyst.twire.service.Settings.isLoggedIn
import com.perflyst.twire.tasks.GetChannelStatusTask
import com.perflyst.twire.tasks.withAvatars
import com.perflyst.twire.views.recyclerviews.AutoSpanRecyclerView
import com.perflyst.twire.views.recyclerviews.auto_span_behaviours.AutoSpanBehaviour
import com.perflyst.twire.views.recyclerviews.auto_span_behaviours.GameAutoSpanBehaviour
import com.perflyst.twire.views.recyclerviews.auto_span_behaviours.StreamAutoSpanBehaviour
import com.perflyst.twire.views.recyclerviews.auto_span_behaviours.VODAutoSpanBehaviour
import com.rey.material.widget.ProgressView
import timber.log.Timber

class SearchFragment : BindingFragment<ActivitySearchBinding>(ActivitySearchBinding::inflate) {
    var query: String? = null
        private set

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        setUpTabs()

        binding.editTextSearch.addTextChangedListener(object : TextWatcher {
            override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) {
                Timber.d("Text changed. Resetting fragments")
                val newQuery = Utils.safeEncode(s.toString())
                query = newQuery
                childFragmentManager.fragments
                    .filterIsInstance<ResultsFragment<*>>()
                    .forEach { it.reset(newQuery) }
            }

            override fun afterTextChanged(s: Editable?) {
            }

            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {
            }
        })
        binding.loginPrompt.root.isVisible = !isLoggedIn
        binding.loginPrompt.loginPromptButton.setOnClickListener { navigateToLogin() }
        binding.icBackArrow.setOnClickListener { v: View? -> popBackStack() }
    }

    private fun setUpTabs() {
        val mViewPager2 = binding.searchViewPager2

        // Set up the ViewPager2 with the sections adapter.
        mViewPager2.setAdapter(SearchStateAdapter(this))

        val tabLayout = binding.searchTabLayout
        TabLayoutMediator(
            tabLayout,
            mViewPager2
        ) { tab: TabLayout.Tab?, position: Int ->
            when (position) {
                POSITION_STREAMS -> tab!!.setText(R.string.streams_tab)
                POSITION_CHANNELS -> tab!!.setText(R.string.streamers_tab)
                POSITION_GAMES -> tab!!.setText(R.string.games_tab)
                else -> tab!!.setText(R.string.streams_tab)
            }
        }.attach()
    }

    class ResultsGamesFragment : ResultsFragment<Game>() {
        override fun onCreateView(
            inflater: LayoutInflater,
            container: ViewGroup?,
            savedInstanceState: Bundle?
        ): View? {
            return super.onCreateView(inflater, container, savedInstanceState)
        }

        override fun constructBehaviour(): AutoSpanBehaviour {
            return GameAutoSpanBehaviour()
        }

        override fun constructAdapter(): MainActivityAdapter<Game, *> {
            return GamesAdapter(mRecyclerView, requireContext(), requireActivity())
        }

        override fun notifyUserNoElementsAdded() {
        }

        override fun loadResults(query: String, cursor: String?): Page<Game> {
            val search =
                TwireApplication.helix.searchCategories(null, query, limit, cursor).execute()
            return Page(search.results.orEmpty().map(::Game), search.pagination)
        }

        override fun loadTop(cursor: String?): Page<Game> {
            val top =
                TwireApplication.helix.getTopGames(null, cursor, null, limit.toString()).execute()
            return Page(top.games.map(::Game), top.pagination)
        }

        companion object {
            fun newInstance(): ResultsGamesFragment {
                return ResultsGamesFragment()
            }
        }
    }

    class ResultsStreamsFragment : ResultsFragment<StreamInfo>() {
        override fun constructBehaviour(): AutoSpanBehaviour {
            return StreamAutoSpanBehaviour()
        }

        override fun constructAdapter(): MainActivityAdapter<StreamInfo, *> {
            return StreamsAdapter(mRecyclerView, requireActivity())
        }

        override fun notifyUserNoElementsAdded() {
        }

        override fun loadResults(query: String, cursor: String?): Page<StreamInfo> {
            val search =
                TwireApplication.helix.searchChannels(null, query, limit, cursor, true).execute()
            if (search.results.isEmpty()) return Page(emptyList(), search.pagination)

            val streams = TwireApplication.helix.getStreams(
                null,
                null,
                null,
                limit,
                null,
                null,
                search.results.map { it.id }.toList(),
                null
            ).execute().streams
            return Page(streams.map(::StreamInfo).withAvatars(), search.pagination)
        }

        override fun loadTop(cursor: String?): Page<StreamInfo> {
            val top = getTopStreams(cursor, limit)
            return Page(top.streams.map(::StreamInfo).withAvatars(), top.pagination)
        }

        companion object {
            fun newInstance(): ResultsStreamsFragment {
                return ResultsStreamsFragment()
            }
        }
    }

    class ResultsChannelsFragment : ResultsFragment<ChannelRow>() {
        // Puts the live channels first
        override val isSorted = true

        override fun constructBehaviour(): AutoSpanBehaviour {
            return VODAutoSpanBehaviour()
        }

        override fun constructAdapter(): MainActivityAdapter<ChannelRow, *> {
            return ChannelRowsAdapter(mRecyclerView, this, isSearch = true)
        }

        override fun notifyUserNoElementsAdded() {
        }

        override fun loadResults(query: String, cursor: String?): Page<ChannelRow> {
            val search =
                TwireApplication.helix.searchChannels(null, query, limit, cursor, false).execute()
            return Page(withStatus(search.results.map(::ChannelInfo)), search.pagination)
        }

        /**
         * Twitch has no list of its biggest channels, so this takes the 100 most watched ones at
         * the moment, and puts those with the most followers first
         */
        override fun loadTop(cursor: String?): Page<ChannelRow> {
            val channels = getTopStreams(null, 100).streams.map {
                ChannelInfo(StreamInfo(it).userInfo, null, -1, null, null, null)
            }
            return Page(withStatus(channels) { it.followers ?: 0 }, null)
        }

        private fun withStatus(
            channels: List<ChannelInfo>, highestFirst: ((ChannelStatus) -> Int)? = null
        ): List<ChannelRow> {
            if (channels.isEmpty()) return emptyList()

            val statuses = GetChannelStatusTask(channels).call() ?: channels.map(::ChannelStatus)
            val sorted =
                if (highestFirst == null) statuses else statuses.sortedByDescending(highestFirst)
            return sorted.map { ChannelRow.Channel(it) }
        }

        companion object {
            fun newInstance(): ResultsChannelsFragment {
                return ResultsChannelsFragment()
            }
        }
    }

    /** A part of the results, and where the next part starts */
    class Page<E>(val elements: List<E>, pagination: HelixPagination?) {
        val nextCursor: String? = pagination?.cursor?.ifEmpty { null }
    }

    abstract class ResultsFragment<E> :
        BindingFragment<FragmentSearchBinding>(FragmentSearchBinding::inflate),
        LazyFetchingFragment<E> {
        protected lateinit var mAdapter: MainActivityAdapter<E, *>
        protected lateinit var mRecyclerView: AutoSpanRecyclerView
        protected lateinit var mProgressView: ProgressView
        private var query: String? = null

        /** Whether the adapter puts the results in order, instead of keeping the one from Twitch */
        protected open val isSorted = false

        /** Changes with every reset, so that a part that arrives late can be recognized */
        private var resets = 0
        private var lazyFetchingOnScrollListener: LazyFetchingOnScrollListener<E>? = null
        override var limit = 20
        override var maxElementsToFetch = MAX_ELEMENTS
        override var cursor: String? = null

        override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
            super.onViewCreated(view, savedInstanceState)

            mRecyclerView = binding.spanRecyclerview
            mProgressView = binding.circleProgress

            lazyFetchingOnScrollListener = LazyFetchingOnScrollListener(this)

            setupRecyclerViewAndAdapter()
            checkForQuery()

            // this let keyboard only close when there is a blank page.
            // on swipe or clicking on buttons (stream,games..) won't make keyboard close
            mRecyclerView.setOnTouchListener { v: View?, event: MotionEvent? ->
                val imm = requireActivity().getSystemService(
                    INPUT_METHOD_SERVICE
                ) as InputMethodManager
                imm.hideSoftInputFromWindow(v!!.windowToken, 0)
                false
            }
        }

        private fun setupRecyclerViewAndAdapter() {
            mRecyclerView.setBehaviour(constructBehaviour())
            mRecyclerView.addOnScrollListener(lazyFetchingOnScrollListener!!)
            mRecyclerView.setItemAnimator(null)
            mRecyclerView.setHasFixedSize(true)

            mAdapter = constructAdapter()
            mAdapter.topMarginFirst =
                resources.getDimension(R.dimen.search_new_adapter_top_margin).toInt()
            mAdapter.setSortElements(isSorted)
            mAdapter.parentFragment = this

            mRecyclerView.setAdapter(mAdapter)
        }

        private fun checkForQuery() {
            check(parentFragment is SearchFragment) { "This fragment can only be used with SearchActivity" }

            reset((parentFragment as SearchFragment).query)
        }

        open fun reset(searchQuery: String?) {
            // The pager only creates a tab once it is opened. Until then there is nothing to reset,
            // and checkForQuery() picks up the current search when the tab's view is created.
            if (view == null) return

            synchronized(this) {
                resets++
                query = searchQuery
                cursor = null
                maxElementsToFetch = MAX_ELEMENTS
            }
            mAdapter.clearNoAnimation()
            mRecyclerView.scrollToPosition(0)
            startProgress()
            startRefreshing()
            lazyFetchingOnScrollListener!!.resetAndFetch(mRecyclerView)
            mProgressView.start()
        }

        /** Shows what is popular until the user starts to search */
        override val visualElements: MutableList<E>
            get() {
                val (current, query, cursor) = synchronized(this) { Triple(resets, query, cursor) }
                val page = when {
                    !query.isNullOrEmpty() -> loadResults(query, cursor)
                    // Twitch refuses these without a login, which the page already asks for
                    !isLoggedIn -> return mutableListOf()
                    else -> loadTop(cursor)
                }

                synchronized(this) {
                    if (current == resets) {
                        this.cursor = page.nextCursor
                        // Without a cursor, the next part would be the first one again
                        if (page.nextCursor == null) maxElementsToFetch = 0
                    }
                }
                return page.elements.toMutableList()
            }

        protected abstract fun loadResults(query: String, cursor: String?): Page<E>

        protected abstract fun loadTop(cursor: String?): Page<E>

        override fun stopProgress() {
            mProgressView.stop()
        }

        override fun startProgress() {
        }

        override fun stopRefreshing() {
        }

        override fun startRefreshing() {
        }

        override fun addToAdapter(aObjectList: MutableList<E>) {
            mAdapter.addList(aObjectList)
        }

        abstract fun constructBehaviour(): AutoSpanBehaviour?

        abstract fun constructAdapter(): MainActivityAdapter<E, *>
    }

    private inner class SearchStateAdapter(fa: Fragment) : FragmentStateAdapter(fa) {
        override fun createFragment(position: Int): Fragment {
            return when (position) {
                POSITION_CHANNELS -> ResultsChannelsFragment.newInstance()
                POSITION_GAMES -> ResultsGamesFragment.newInstance()
                else -> ResultsStreamsFragment.newInstance()
            }
        }

        override fun getItemCount(): Int {
            return TOTAL_COUNT
        }
    }

    companion object {
        private const val POSITION_STREAMS = 0
        private const val POSITION_CHANNELS = 1
        private const val POSITION_GAMES = 2
        private const val TOTAL_COUNT = 3
        private const val MAX_ELEMENTS = 500

        private fun getTopStreams(cursor: String?, limit: Int): StreamList {
            val languages =
                if (generalFilterTopStreamsByLanguage) listOf(Utils.systemLanguage) else listOf()
            return TwireApplication.helix
                .getStreams(null, cursor, null, limit, null, languages, null, null)
                .execute()
        }
    }
}
