package com.perflyst.twire.activities.main

import com.perflyst.twire.R
import com.perflyst.twire.TwireApplication
import com.perflyst.twire.adapters.MainActivityAdapter
import com.perflyst.twire.adapters.StreamsAdapter
import com.perflyst.twire.misc.Utils
import com.perflyst.twire.model.StreamInfo
import com.perflyst.twire.service.Settings.generalFilterTopStreamsByLanguage
import com.perflyst.twire.tasks.withAvatars
import com.perflyst.twire.views.recyclerviews.AutoSpanRecyclerView
import com.perflyst.twire.views.recyclerviews.auto_span_behaviours.AutoSpanBehaviour
import com.perflyst.twire.views.recyclerviews.auto_span_behaviours.StreamAutoSpanBehaviour
import timber.log.Timber

class TopStreamsFragment : LazyMainFragment<StreamInfo>() {
    override val activityIconRes: Int get() = R.drawable.ic_group

    override val activityTitleRes: Int get() = R.string.top_streams_activity_title

    override fun constructSpanBehaviour(): AutoSpanBehaviour {
        return StreamAutoSpanBehaviour()
    }

    override fun constructAdapter(recyclerView: AutoSpanRecyclerView): MainActivityAdapter<StreamInfo, *> {
        return StreamsAdapter(recyclerView, requireActivity())
    }

    override fun addToAdapter(streamsToAdd: MutableList<StreamInfo>) {
        mAdapter.addList(streamsToAdd)
        Timber.i("Adding Top Streams: %s", streamsToAdd.size)
    }

    override val visualElements: MutableList<StreamInfo>
        get() {
            maxElementsToFetch = 12
            val now = System.currentTimeMillis()
            return (1..12).map {
                StreamInfo(com.perflyst.twire.model.UserInfo("s$it", "stream$it", "Stream $it"), "Strategy", 12480 - it * 700, "https://dummyimage.com/640x360/" + listOf("5b2a86","0f5e7a","8a3b12","1c6b45")[it % 4] + "/fff.png&text=Stream+$it", now - 11000000, "Sample title number $it")
            }.toMutableList()
        }
}
