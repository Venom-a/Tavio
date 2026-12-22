package com.perflyst.twire.activities.main

import com.perflyst.twire.R
import com.perflyst.twire.adapters.ChannelsAdapter
import com.perflyst.twire.adapters.MainActivityAdapter
import com.perflyst.twire.model.ChannelInfo
import com.perflyst.twire.service.TempStorage
import com.perflyst.twire.tasks.GetFollowsFromDB
import com.perflyst.twire.views.recyclerviews.AutoSpanRecyclerView
import com.perflyst.twire.views.recyclerviews.auto_span_behaviours.AutoSpanBehaviour
import com.perflyst.twire.views.recyclerviews.auto_span_behaviours.ChannelAutoSpanBehaviour

/**
 * Activity that shows the user's Twitch Follows.
 * If there are no follows in TempStorage when the activity is created, then the activity initiates an AsyncTask that connects to Twitch, that loads and adds the follows to this activity
 */
class MyChannelsFragment : LazyMainFragment<ChannelInfo>() {
    override fun constructAdapter(recyclerView: AutoSpanRecyclerView): MainActivityAdapter<ChannelInfo, *> {
        return ChannelsAdapter(mRecyclerView, requireContext(), this)
    }

    override val activityIconRes: Int get() = R.drawable.ic_person

    override val activityTitleRes: Int get() = R.string.my_channels_activity_title

    override fun constructSpanBehaviour(): AutoSpanBehaviour {
        return ChannelAutoSpanBehaviour()
    }

    override fun addToAdapter(aObjectList: MutableList<ChannelInfo>) {
        mAdapter.addList(aObjectList)
    }

    override val visualElements: MutableList<ChannelInfo>
        get() {
            val channels = (1..60).map {
                val host = if (it % 7 == 0) "https://broken.invalid/" else "https://dummyimage.com/300x300/"
                ChannelInfo(com.perflyst.twire.model.UserInfo("s$it", "channel$it", "Channel " + "%02d".format(it)), "About $it", it, java.net.URL(host + listOf("5b2a86","0f5e7a","8a3b12","1c6b45","7a1f4b")[it % 5] + "/fff.png&text=" + "%02d".format(it)), null, null)
            }.toMutableList()

            maxElementsToFetch = channels.size
            return channels
        }
}
