package com.perflyst.twire.activities.stream

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.core.view.isVisible
import androidx.fragment.app.setFragmentResult
import com.perflyst.twire.R
import com.perflyst.twire.databinding.ActivityVodBinding
import com.perflyst.twire.databinding.ViewStreamInfoBinding
import com.perflyst.twire.model.VideoOnDemand

class VODFragment : VideoFragment<ActivityVodBinding>(ActivityVodBinding::inflate) {
    private var mVod: VideoOnDemand? = null
        get() {
            if (field == null) field =
                requireArguments().getParcelable(getString(R.string.intent_vod))
            return field
        }

    override val infoBar: ViewStreamInfoBinding get() = binding.streamInfo

    override val videoContainerResource: Int get() = R.id.video_fragment_container

    override val streamArguments: Bundle
        get() {
            val args = Bundle()
            args.putParcelable(getString(R.string.stream_fragment_streamerInfo), mVod!!.channelInfo)
            args.putString(getString(R.string.stream_fragment_vod_id), mVod!!.videoId)
            args.putString(getString(R.string.stream_fragment_title), mVod!!.videoTitle)
            return args
        }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // Only clips list other videos below the player, here that space is for the chat
        binding.additionalVodsContainer.isVisible = false

        setVodData()
    }

    override fun onDestroy() {
        super.onDestroy()
        setFragmentResult("fragmentFinished", Bundle.EMPTY)
    }

    private fun setVodData() {
        val vod = mVod ?: return
        val details = listOf(vod.gameTitle, getString(R.string.vod_views, vod.views))
        showInfo(
            vod.channelInfo,
            vod.videoTitle,
            details.filterNot { it.isNullOrBlank() }.joinToString(" • ")
        )
    }

    companion object {
        @JvmStatic
        fun createVODIntent(video: VideoOnDemand?, context: Context): Intent {
            val intent = Intent(context, VODFragment::class.java)
            intent.putExtra(context.getString(R.string.intent_vod), video)
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

            return intent
        }
    }
}
