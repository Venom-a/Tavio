package com.perflyst.twire.activities.main

import android.view.View
import androidx.appcompat.view.ContextThemeWrapper
import androidx.appcompat.widget.PopupMenu
import com.perflyst.twire.R
import com.perflyst.twire.adapters.ChannelRowsAdapter
import com.perflyst.twire.adapters.MainActivityAdapter
import com.perflyst.twire.model.ChannelInfo
import com.perflyst.twire.model.ChannelRow
import com.perflyst.twire.model.ChannelStatus
import com.perflyst.twire.service.Settings
import com.perflyst.twire.service.TempStorage
import com.perflyst.twire.tasks.GetChannelStatusTask
import com.perflyst.twire.tasks.GetFollowsFromDB
import com.perflyst.twire.views.recyclerviews.AutoSpanRecyclerView
import com.perflyst.twire.views.recyclerviews.auto_span_behaviours.AutoSpanBehaviour
import com.perflyst.twire.views.recyclerviews.auto_span_behaviours.VODAutoSpanBehaviour

/**
 * Shows the channels the user follows. The live ones come first, then the offline ones.
 */
class MyChannelsFragment : LazyMainFragment<ChannelRow>() {
    /** Null if it isn't known who is live */
    @Volatile
    private var channels: List<ChannelStatus>? = null

    override fun constructAdapter(recyclerView: AutoSpanRecyclerView): MainActivityAdapter<ChannelRow, *> {
        return ChannelRowsAdapter(mRecyclerView, this, isSearch = false, onSort = this::showSortMenu)
    }

    override val activityIconRes: Int get() = R.drawable.ic_person

    override val activityTitleRes: Int get() = R.string.my_channels_activity_title

    override fun constructSpanBehaviour(): AutoSpanBehaviour {
        return VODAutoSpanBehaviour()
    }

    override fun addToAdapter(aObjectList: MutableList<ChannelRow>) {
        mAdapter.addList(aObjectList)
    }

    override val visualElements: MutableList<ChannelRow>
        get() {
            val follows: List<ChannelInfo> = if (TempStorage.hasLoadedStreamers()) {
                ArrayList(TempStorage.loadedStreamers)
            } else {
                ArrayList(GetFollowsFromDB(requireActivity()).call().values)
            }

            val statuses =
                if (follows.isEmpty()) emptyList() else GetChannelStatusTask(follows).call()
            channels = statuses

            val rows = if (statuses != null) {
                createRows(statuses)
            } else {
                // Twitch couldn't be reached, but the channels themselves are stored on the device
                follows.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.displayName })
                    .mapTo(ArrayList<ChannelRow>()) { ChannelRow.Channel(ChannelStatus(it)) }
            }

            maxElementsToFetch = rows.size
            return rows
        }

    private fun createRows(channels: List<ChannelStatus>): MutableList<ChannelRow> {
        val (live, offline) = channels.partition { it.stream != null }
        val sortedLive = when (Settings.followedChannelsSort) {
            SORT_FEWEST_VIEWERS -> live.sortedBy { it.stream!!.currentViewers }
            SORT_NEWEST -> live.sortedByDescending { it.stream!!.startedAt }
            else -> live.sortedByDescending { it.stream!!.currentViewers }
        }
        val sortedOffline = offline.sortedWith(
            compareByDescending<ChannelStatus> { it.newVideos }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.channel.displayName }
        )

        val rows = ArrayList<ChannelRow>()
        if (sortedLive.isNotEmpty()) {
            rows.add(ChannelRow.Header(R.string.followed_live, isSortable = true))
            sortedLive.mapTo(rows) { ChannelRow.Channel(it) }
        }
        if (sortedOffline.isNotEmpty()) {
            rows.add(ChannelRow.Header(R.string.followed_offline, isSortable = false))
            sortedOffline.mapTo(rows) { ChannelRow.Channel(it) }
        }
        return rows
    }

    private fun showSortMenu(button: View) {
        val theme = if (Settings.isDarkTheme) {
            androidx.appcompat.R.style.ThemeOverlay_AppCompat_Dark
        } else {
            androidx.appcompat.R.style.ThemeOverlay_AppCompat_Light
        }

        PopupMenu(ContextThemeWrapper(requireContext(), theme), button).apply {
            menu.add(0, SORT_MOST_VIEWERS, 0, R.string.followed_sort_most_viewers)
            menu.add(0, SORT_FEWEST_VIEWERS, 1, R.string.followed_sort_fewest_viewers)
            menu.add(0, SORT_NEWEST, 2, R.string.followed_sort_newest)
            menu.setGroupCheckable(0, true, true)
            menu.findItem(Settings.followedChannelsSort)?.isChecked = true

            setOnMenuItemClickListener { item ->
                Settings.followedChannelsSort = item.itemId
                channels?.let { (mAdapter as ChannelRowsAdapter).replaceAll(createRows(it)) }
                true
            }
            show()
        }
    }

    private companion object {
        const val SORT_MOST_VIEWERS = 0
        const val SORT_FEWEST_VIEWERS = 1
        const val SORT_NEWEST = 2
    }
}
