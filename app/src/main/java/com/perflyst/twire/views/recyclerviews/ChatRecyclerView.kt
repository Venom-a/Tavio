package com.perflyst.twire.views.recyclerviews

import android.content.Context
import android.content.res.Configuration
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.LinearSmoothScroller
import androidx.recyclerview.widget.RecyclerView

/**
 * Created by Sebastian Rask on 30-03-2016.
 */
class ChatRecyclerView : RecyclerView {
    private var amountScrolled = 0

    private var chatPaused: TextView? = null
    private var lastScrolled = false

    /** Whether a finger is on the chat */
    var isTouched = false
        private set

    /** Called when the finger has left the chat */
    var onTouchEnd: (() -> Unit)? = null

    /** Whether the rest of the current touch is ignored */
    private var ignoresTouch = false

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

    /**
     * Scrolls to a message and puts it in the middle, unless all of it is in view already
     */
    fun showMessage(position: Int) {
        val layoutManager = layoutManager as LinearLayoutManager
        val visible = layoutManager.findFirstCompletelyVisibleItemPosition()..
                layoutManager.findLastCompletelyVisibleItemPosition()
        if (position in visible) return

        val scroller = object : LinearSmoothScroller(context) {
            override fun calculateDtToFit(
                viewStart: Int, viewEnd: Int, boxStart: Int, boxEnd: Int, snapPreference: Int
            ) = (boxStart + boxEnd) / 2 - (viewStart + viewEnd) / 2
        }
        scroller.targetPosition = position
        layoutManager.startSmoothScroll(scroller)
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            isTouched = true
            ignoresTouch = false
        }

        val isHandled = ignoresTouch || super.dispatchTouchEvent(event)

        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            isTouched = false
            onTouchEnd?.invoke()
        }
        return isHandled
    }

    /**
     * Ends the current touch for the chat, whatever the finger still does
     */
    fun endTouch() {
        if (!isTouched || ignoresTouch) return
        ignoresTouch = true
        parent?.requestDisallowInterceptTouchEvent(true)

        val now = SystemClock.uptimeMillis()
        val cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0f, 0f, 0)
        super.dispatchTouchEvent(cancel)
        cancel.recycle()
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
