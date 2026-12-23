package com.perflyst.twire.adapters

import android.annotation.SuppressLint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.MarginLayoutParams
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.GridLayoutManager
import com.bumptech.glide.Glide
import com.bumptech.glide.signature.ObjectKey
import com.perflyst.twire.R
import com.perflyst.twire.activities.ChannelFragment
import com.perflyst.twire.activities.stream.LiveStreamFragment
import com.perflyst.twire.activities.stream.LiveStreamFragment.Companion.createLiveStreamIntent
import com.perflyst.twire.adapters.MainActivityAdapter.ElementsViewHolder
import com.perflyst.twire.misc.Utils
import com.perflyst.twire.misc.navigate
import com.perflyst.twire.model.ChannelInfo
import com.perflyst.twire.model.ChannelRow
import com.perflyst.twire.model.ChannelStatus
import com.perflyst.twire.model.StreamInfo
import com.perflyst.twire.service.Service
import com.perflyst.twire.views.TagRow
import com.perflyst.twire.views.recyclerviews.AutoSpanRecyclerView
import java.util.concurrent.TimeUnit

/** Each kind of row only has some of these views */
class ChannelRowViewHolder(v: View) : ElementsViewHolder(v) {
    val headerTitle: TextView? = v.findViewById(R.id.row_header_title)
    val headerSort: View? = v.findViewById(R.id.row_header_sort)
    val preview: ImageView? = v.findViewById(R.id.row_preview)
    val avatar: ImageView? = v.findViewById(R.id.row_avatar)
    val channel: View? = v.findViewById(R.id.row_channel)
    val name: TextView? = v.findViewById(R.id.row_name)
    val viewers: TextView? = v.findViewById(R.id.row_viewers)
    val viewersText: TextView? = v.findViewById(R.id.row_viewers_text)
    val title: TextView? = v.findViewById(R.id.row_title)
    val game: TextView? = v.findViewById(R.id.row_game)
    val tags: TagRow? = v.findViewById(R.id.row_tags)
    val newVideos: TextView? = v.findViewById(R.id.row_new_videos)
    val followers: TextView? = v.findViewById(R.id.row_followers)

    override val previewView: ImageView get() = checkNotNull(preview ?: avatar)

    override val elementWrapper: View get() = itemView
}

/**
 * Shows live channels with a thumbnail of their stream, and offline ones with their picture
 *
 * @param isSearch Whether these are search results, instead of the channels the user follows
 * @param onSort   Called with the button for sorting the live channels
 */
class ChannelRowsAdapter(
    recyclerView: AutoSpanRecyclerView,
    private val fragment: Fragment,
    private val isSearch: Boolean,
    private val onSort: (View) -> Unit = {}
) : MainActivityAdapter<ChannelRow, ChannelRowViewHolder>(recyclerView, fragment.requireContext()) {
    init {
        setSortElements(false)

        // On wide screens the channels are next to each other, but a header has its own line
        val manager = recyclerView.manager
        manager.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
            override fun getSpanSize(position: Int): Int =
                if (elements.getOrNull(position) is ChannelRow.Header) manager.spanCount else 1
        }
    }

    /** Shows these rows in place of the current ones */
    @SuppressLint("NotifyDataSetChanged") // Almost every row moves
    fun replaceAll(rows: List<ChannelRow>) {
        elements = rows.toMutableList()
        notifyDataSetChanged()
    }

    /** The layout is what makes one kind of row different from another */
    override fun getItemViewType(position: Int): Int = when (val row = elements[position]) {
        is ChannelRow.Header -> R.layout.cell_channel_row_header
        is ChannelRow.Channel -> when {
            row.status.stream == null ->
                if (isSearch) R.layout.cell_channel_result_offline else R.layout.cell_channel_row_offline

            isSearch -> R.layout.cell_channel_result_live
            else -> R.layout.cell_channel_row_live
        }
    }

    override fun onCreateViewHolder(viewGroup: ViewGroup, i: Int): ChannelRowViewHolder {
        val view = LayoutInflater.from(viewGroup.context).inflate(i, viewGroup, false)
        val holder = ChannelRowViewHolder(view)

        holder.headerSort?.setOnClickListener(onSort)
        if (holder.headerTitle == null) view.setOnClickListener {
            val status = statusOf(holder) ?: return@setOnClickListener
            if (status.stream != null) openStream(status.stream) else openChannel(status.channel)
        }
        holder.channel?.setOnClickListener {
            statusOf(holder)?.let { openChannel(it.channel) }
        }
        return holder
    }

    private fun statusOf(holder: ChannelRowViewHolder): ChannelStatus? =
        (holder.boundElement as? ChannelRow.Channel)?.status

    private fun openStream(stream: StreamInfo) = fragment.navigate(
        LiveStreamFragment::class.java,
        createLiveStreamIntent(stream, context).extras
    )

    private fun openChannel(channel: ChannelInfo) = fragment.navigate(
        ChannelFragment::class.java,
        bundleOf(context.getString(R.string.channel_info_intent_object) to channel)
    )

    override fun onBindViewHolder(viewHolder: ChannelRowViewHolder, position: Int) {
        val row = elements[position]
        viewHolder.boundElement = row
        setViewData(row, viewHolder)
        setViewLayoutParams(viewHolder.itemView, position)
        // A row that is used again may still be faded out from the last refresh
        viewHolder.itemView.clearAnimation()
        animateInsert(position, viewHolder.itemView)
    }

    override fun setViewData(element: ChannelRow, viewHolder: ChannelRowViewHolder) {
        when (element) {
            is ChannelRow.Header -> {
                viewHolder.headerTitle?.setText(element.title)
                viewHolder.headerSort?.isVisible = element.isSortable
            }

            is ChannelRow.Channel -> showChannel(element.status, viewHolder)
        }
    }

    private fun showChannel(status: ChannelStatus, holder: ChannelRowViewHolder) {
        holder.name?.let {
            it.text = status.channel.displayName
            showVerified(it, status.isVerified)
        }
        holder.avatar?.let {
            Glide.with(fragment)
                .load(status.avatarUrl)
                .placeholder(R.drawable.ic_profile_template_300p)
                .into(it)
        }

        holder.newVideos?.isVisible = status.newVideos > 0
        holder.newVideos?.text = context.resources.getQuantityString(
            R.plurals.followed_new_videos, status.newVideos, status.newVideos
        )
        holder.followers?.isVisible = status.followers != null
        holder.followers?.text = context.getString(
            R.string.channel_followers, Utils.compactNumber(status.followers ?: 0)
        )

        status.stream?.let { showStream(it, holder) }
    }

    private fun showStream(stream: StreamInfo, holder: ChannelRowViewHolder) {
        val viewers = Utils.compactNumber(stream.currentViewers)
        holder.viewers?.text = viewers
        holder.viewers?.contentDescription =
            context.getString(R.string.my_streams_cell_current_viewers, stream.currentViewers)
        // The translations format the whole number, so put the short one in its place
        holder.viewersText?.text =
            context.getString(R.string.my_streams_cell_current_viewers).replace("%,d", viewers)

        holder.title?.text = stream.title
        holder.title?.isVisible = !stream.title.isNullOrBlank()
        holder.game?.text = stream.game
        holder.game?.isVisible = !stream.game.isNullOrBlank()
        holder.tags?.setTags(stream.tags)

        holder.preview?.let {
            Glide.with(fragment)
                .load(stream.previewTemplate)
                .placeholder(R.drawable.template_stream)
                // The picture behind the address changes, so get it again every 5 minutes
                .signature(ObjectKey(System.currentTimeMillis() / TimeUnit.MINUTES.toMillis(5)))
                .into(it)
        }
    }

    private fun showVerified(name: TextView, isVerified: Boolean) {
        val badge = if (isVerified) {
            AppCompatResources.getDrawable(context, R.drawable.ic_verified)?.mutate()
        } else null
        val size = Service.dpToPixels(context, 16f)
        badge?.setBounds(0, 0, size, size)
        badge?.setTint(
            Service.getColorAttribute(R.attr.accentTextColor, R.color.violet_400, context)
        )
        name.setCompoundDrawablesRelative(null, null, badge, null)
    }

    override fun setViewLayoutParams(view: View, position: Int) {
        // Keep the first line clear of the toolbar that is on top of the list
        val inFirstLine = position == 0 ||
                (elements[0] !is ChannelRow.Header && position < recyclerView.spanCount)
        view.updateLayoutParams<MarginLayoutParams> {
            topMargin = if (inFirstLine) topMarginFirst else 0
        }
    }

    override val topMarginResource: Int get() = R.dimen.subscription_card_first_top_margin

    override fun getPreviewTemplate(element: ChannelRow): String? =
        (element as? ChannelRow.Channel)?.status?.let { it.stream?.previewTemplate ?: it.avatarUrl }

    /* The parts of the cards that these rows don't have */

    override fun getElementsViewHolder(view: View) = ChannelRowViewHolder(view)

    override fun handleElementOnClick(view: View) {
    }

    override val layoutResource: Int get() = R.layout.cell_channel_row_offline

    override val cornerRadiusResource: Int get() = R.dimen.subscription_card_corner_radius

    override fun calculateCardWidth(): Int = 0

    /** Only used for search results: live channels go above the offline ones, in the order found */
    override fun compareTo(element: ChannelRow, other: ChannelRow): Int =
        isLive(element).compareTo(isLive(other))

    private fun isLive(row: ChannelRow) = row is ChannelRow.Channel && row.status.stream != null

    override fun getPlaceHolder(element: ChannelRow, context: android.content.Context?): Int =
        R.drawable.ic_profile_template_300p

    override fun initElementStyle(): String = ""

    override fun setExpandedStyle(viewHolder: ChannelRowViewHolder) {
    }

    override fun setNormalStyle(viewHolder: ChannelRowViewHolder) {
    }

    override fun setCollapsedStyle(viewHolder: ChannelRowViewHolder) {
    }
}
