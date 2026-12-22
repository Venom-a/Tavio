package com.perflyst.twire.views.recyclerviews

import android.content.Context
import android.content.res.Configuration
import android.util.AttributeSet
import android.view.View
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

/**
 * Created by Sebastian Rask on 30-03-2016.
 */
class ChatRecyclerView : RecyclerView {
    private var amountScrolled = 0

    private var chatPaused: TextView? = null
    private var lastScrolled = false

    constructor(context: Context) : super(context) {
        setScrolledListener()
    }

    constructor(context: Context, attrs: AttributeSet?) : super(context, attrs) {
        setScrolledListener()
    }

    constructor(context: Context, attrs: AttributeSet?, defStyle: Int) : super(
        context,
        attrs,
        defStyle
    ) {
        setScrolledListener()
    }

    val isScrolled: Boolean
        get() = amountScrolled > 1 && (adapter?.itemCount ?: 0) > 0

    fun setChatPaused(chatPaused: TextView) {
        this.chatPaused = chatPaused
        chatPaused.setOnClickListener { v: View? ->
            // There is nothing to scroll to while the chat is still empty
            val lastPosition = (this.adapter?.itemCount ?: 0) - 1
            if (lastPosition >= 0) smoothScrollToPosition(lastPosition)
        }
        // The label starts out invisible, and must not catch taps until it is shown
        chatPaused.isClickable = false
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)

        val lastPosition = (adapter?.itemCount ?: 0) - 1
        if (!this.isScrolled && lastPosition >= 0 && newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            scrollToPosition(lastPosition)
        }
    }

    private fun setScrolledListener() {
        val chatRecyclerView = this
        this.addOnScrollListener(object : OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                super.onScrolled(recyclerView, dx, dy)
                val layoutManager = layoutManager as LinearLayoutManager?
                amountScrolled =
                    layoutManager!!.getItemCount() - layoutManager.findLastCompletelyVisibleItemPosition() - 1

                if (chatPaused == null) return

                val scrolled: Boolean = chatRecyclerView.isScrolled
                if (scrolled != lastScrolled) {
                    chatPaused!!.animate().alpha((if (scrolled) 1 else 0).toFloat()).start()
                    chatPaused!!.isClickable = scrolled
                    lastScrolled = scrolled
                }
            }
        })
    }
}
