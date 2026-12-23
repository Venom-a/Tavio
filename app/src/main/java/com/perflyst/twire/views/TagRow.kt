package com.perflyst.twire.views

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import com.perflyst.twire.databinding.ViewStreamTagBinding

/**
 * Shows the tags of a stream on a single line, and leaves out the ones that don't fit anymore
 */
class TagRow(context: Context, attrs: AttributeSet?) : ViewGroup(context, attrs) {
    private var fittingTags = 0

    fun setTags(tags: List<String>) {
        removeAllViews()
        for (tag in tags) {
            ViewStreamTagBinding.inflate(LayoutInflater.from(context), this, true).root.text = tag
        }
        isVisible = tags.isNotEmpty()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val available = MeasureSpec.getSize(widthMeasureSpec)
        val unlimited = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        var used = 0
        var height = 0
        fittingTags = 0

        for (i in 0..<childCount) {
            val tag = getChildAt(i)
            tag.measure(unlimited, unlimited)
            // A single long tag is cut off, as nothing would be left otherwise
            if (i == 0 && tag.measuredWidth > available) {
                tag.measure(
                    MeasureSpec.makeMeasureSpec(available, MeasureSpec.AT_MOST), unlimited
                )
            }
            if (used + tag.measuredWidth > available) break

            used += tag.measuredWidth + spaceAfter(tag)
            height = maxOf(height, tag.measuredHeight)
            fittingTags++
        }

        setMeasuredDimension(available, resolveSize(height, heightMeasureSpec))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val isRtl = layoutDirection == LAYOUT_DIRECTION_RTL
        var start = 0

        for (i in 0..<childCount) {
            val tag = getChildAt(i)
            if (i >= fittingTags) {
                tag.layout(0, 0, 0, 0)
                continue
            }

            val left = if (isRtl) width - start - tag.measuredWidth else start
            tag.layout(left, 0, left + tag.measuredWidth, tag.measuredHeight)
            start += tag.measuredWidth + spaceAfter(tag)
        }
    }

    private fun spaceAfter(tag: View) = (tag.layoutParams as MarginLayoutParams).marginEnd

    override fun generateLayoutParams(attrs: AttributeSet) = MarginLayoutParams(context, attrs)

    override fun generateDefaultLayoutParams() =
        MarginLayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)

    override fun generateLayoutParams(p: LayoutParams) = MarginLayoutParams(p)

    override fun checkLayoutParams(p: LayoutParams) = p is MarginLayoutParams
}
