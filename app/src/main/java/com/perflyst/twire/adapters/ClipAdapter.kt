package com.perflyst.twire.adapters

import android.content.Context
import android.text.format.DateUtils
import android.view.View
import android.view.ViewGroup.MarginLayoutParams
import android.widget.ImageView
import android.widget.RelativeLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.github.twitch4j.helix.domain.Clip
import com.perflyst.twire.R
import com.perflyst.twire.activities.stream.ClipFragment
import com.perflyst.twire.activities.stream.ClipFragment.Companion.createClipIntent
import com.perflyst.twire.adapters.MainActivityAdapter.ElementsViewHolder
import com.perflyst.twire.misc.Utils
import com.perflyst.twire.misc.navigate
import com.perflyst.twire.service.Service
import com.perflyst.twire.service.Settings.appearanceStreamStyle
import com.perflyst.twire.utils.Execute
import com.perflyst.twire.views.recyclerviews.AutoSpanRecyclerView
import kotlin.math.roundToLong

/**
 * Created by Sebastian Rask on 16-06-2016.
 */
class ClipViewHolder(v: View) : ElementsViewHolder(v) {
    val vPreviewImage: ImageView = v.findViewById(R.id.image_stream_preview)
    val vDisplayName: TextView = v.findViewById(R.id.displayName)
    val vTitle: TextView = v.findViewById(R.id.stream_title)
    val vGame: TextView = v.findViewById(R.id.stream_game_and_viewers)
    val vTimeStamp: TextView = v.findViewById(R.id.timestamp)
    private val vCard: View = v.findViewById(R.id.card_view_vod_stream)

    override val previewView: ImageView get() = vPreviewImage

    override val elementWrapper: View get() = vCard
}

class ClipAdapter(recyclerView: AutoSpanRecyclerView, private val fragment: Fragment) :
    MainActivityAdapter<Clip, ClipViewHolder>(
        recyclerView,
        fragment.requireContext()
    ) {
    private val topMargin: Int
    private val bottomMargin: Int
    private var rightMargin: Int
    private var leftMargin: Int
    private var showName = true

    init {
        rightMargin = context.resources.getDimension(R.dimen.stream_card_right_margin).toInt()
        bottomMargin = context.resources.getDimension(R.dimen.stream_card_bottom_margin).toInt()
        topMargin = context.resources.getDimension(R.dimen.stream_card_top_margin).toInt()
        leftMargin = context.resources.getDimension(R.dimen.stream_card_left_margin).toInt()
    }

    override fun getElementsViewHolder(view: View): ClipViewHolder {
        return ClipViewHolder(view)
    }

    override fun handleElementOnClick(view: View) {
        val itemPosition = recyclerView.getChildAdapterPosition(view)
        val item = elements[itemPosition]!!
        if (fragment is ClipFragment) {
            fragment.startNewClip(item)
        } else {
            val intent = createClipIntent(
                item, Service.getStreamerInfoFromUserId(item.broadcasterId),
                context
            )

            intent.putExtra(context.getString(R.string.stream_preview_url), item.thumbnailUrl)

            fragment.parentFragmentManager.setFragmentResultListener(
                "fragmentFinished",
                fragment.viewLifecycleOwner
            ) { key, bundle ->
                notifyItemChanged(itemPosition)
                fragment.parentFragmentManager.clearFragmentResultListener("fragmentFinished")
            }

            fragment.navigate(ClipFragment::class.java, intent.extras)
        }
    }

    override fun setViewLayoutParams(view: View, position: Int) {
        val spanCount = recyclerView.spanCount

        // If this card ISN'T the end of a row - Half the right margin
        rightMargin =
            if ((position + 1) % spanCount != 0) context.resources.getDimension(R.dimen.stream_card_margin_half)
                .toInt() else context.resources.getDimension(R.dimen.stream_card_right_margin)
                .toInt()

        // If the previous card ISN'T the end of a row, this card ISN'T be the start of a row - Half the left margin
        leftMargin =
            if (position % spanCount != 0) context.resources.getDimension(R.dimen.stream_card_margin_half)
                .toInt() else context.resources.getDimension(R.dimen.stream_card_left_margin)
                .toInt()


        // Set the correct margin of the card
        val marginParams = MarginLayoutParams(view.layoutParams)

        if (position < spanCount) { // Give extra top margin to cards in the first row to make sure it doesn't get overlapped by the toolbar
            marginParams.setMargins(leftMargin, topMarginFirst, rightMargin, bottomMargin)
        } else {
            marginParams.setMargins(leftMargin, topMargin, rightMargin, bottomMargin)
        }

        view.layoutParams = RelativeLayout.LayoutParams(marginParams)
    }

    override fun setViewData(element: Clip, viewHolder: ClipViewHolder) {
        val createdAt = element.createdAtInstant.toEpochMilli()
        if (element.gameId.isNotEmpty()) {
            Execute.background({ Service.gameNameCache[element.gameId] }, { name ->
                if (name.isPresent && viewHolder.boundElement === element)
                    viewHolder.vGame.text = Utils.getVideoDetails(
                        context, name.get(), element.viewCount, createdAt
                    )
            })
        }
        viewHolder.vTitle.text = element.title
        viewHolder.vGame.text =
            Utils.getVideoDetails(context, null, element.viewCount, createdAt)
        viewHolder.vPreviewImage.visibility = View.VISIBLE
        viewHolder.vDisplayName.text = element.broadcasterName
        viewHolder.vTimeStamp.text = DateUtils.formatElapsedTime(element.duration.roundToLong())
        if (!showName) {
            viewHolder.vDisplayName.visibility = View.GONE
        }
    }

    override val layoutResource: Int get() = R.layout.cell_vod

    override val cornerRadiusResource: Int get() = R.dimen.stream_card_corner_radius

    override val topMarginResource: Int get() = R.dimen.stream_card_first_top_margin

    override fun calculateCardWidth(): Int {
        return recyclerView.elementWidth
    }

    override fun compareTo(element: Clip, other: Clip): Int {
        return 0
    }

    override fun getPreviewTemplate(element: Clip): String {
        return element.thumbnailUrl
    }

    override fun getPlaceHolder(element: Clip, context: Context?): Int {
        return R.drawable.preview_stream
    }

    override fun initElementStyle(): String {
        return appearanceStreamStyle
    }

    override fun setExpandedStyle(viewHolder: ClipViewHolder) {
        /*
        viewHolder.vTitle.setVisibility(View.VISIBLE);
        viewHolder.vGame.setVisibility(View.VISIBLE);
        viewHolder.sharedPadding.setVisibility(View.VISIBLE);
*/
    }

    override fun setNormalStyle(viewHolder: ClipViewHolder) {
        /*
        viewHolder.vTitle.setVisibility(View.GONE);
        viewHolder.vGame.setVisibility(View.VISIBLE);
        viewHolder.sharedPadding.setVisibility(View.VISIBLE);
*/
    }

    override fun setCollapsedStyle(viewHolder: ClipViewHolder) {
        /*
        viewHolder.vTitle.setVisibility(View.GONE);
        viewHolder.vGame.setVisibility(View.GONE);
        viewHolder.sharedPadding.setVisibility(View.GONE);
*/
    }

    fun setShowName(showName: Boolean) {
        this.showName = showName
    }
}
