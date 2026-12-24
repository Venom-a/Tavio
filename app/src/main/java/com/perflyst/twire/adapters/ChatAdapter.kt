package com.perflyst.twire.adapters

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.method.LinkMovementMethod
import android.text.style.ClickableSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.util.Patterns
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.content.ContextCompat
import androidx.core.graphics.toColorInt
import androidx.core.net.toUri
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.perflyst.twire.R
import com.perflyst.twire.adapters.ChatAdapter.ContactViewHolder
import com.perflyst.twire.chat.ChatHistory
import com.perflyst.twire.databinding.ChatMessageBinding
import com.perflyst.twire.misc.GlideImageSpan
import com.perflyst.twire.misc.Utils
import com.perflyst.twire.model.ChatMessage
import com.perflyst.twire.model.ChatReply
import com.perflyst.twire.service.Service
import com.perflyst.twire.service.Settings.emoteSize
import com.perflyst.twire.service.Settings.isDarkTheme
import com.perflyst.twire.service.Settings.messageSize
import com.perflyst.twire.views.recyclerviews.ChatRecyclerView
import timber.log.Timber
import java.util.Locale

/**
 * Created by SebastianRask on 03-03-2016.
 */
class ChatAdapter(
    private val mRecyclerView: ChatRecyclerView,
    private val context: Activity,
    private val mCallback: ChatAdapterCallback
) : RecyclerView.Adapter<ContactViewHolder?>() {
    private val messages: MutableList<ChatMessage> = ArrayList()
    private val isNightTheme: Boolean = isDarkTheme
    private val textSize: Float

    /** The message whose menu is open */
    private var selectedMessage: ChatMessage? = null

    /** The message that was just scrolled to from a reply */
    private var originalMessage: ChatMessage? = null
    private val forgetOriginal = Runnable {
        highlightOriginal(null)
        followChat()
    }

    /** Whether the chat was at its newest message when the menu opened */
    private var followedChat = false

    init {
        textSize =
            context.resources.getDimension(R.dimen.chat_message_text_size) * this.textScale
        mRecyclerView.onTouchEnd = ::followChat
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ContactViewHolder {
        val itemView = ChatMessageBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )

        return ContactViewHolder(itemView)
    }

    override fun onBindViewHolder(holder: ContactViewHolder, position: Int) {
        try {
            val message = messages[position]

            val builder = SpannableStringBuilder()
            if (!message.systemMessage.isEmpty()) {
                Utils.appendSpan(builder, message.systemMessage, ForegroundColorSpan(Color.GRAY))
            }

            if (!message.message.isEmpty()) {
                if (!message.systemMessage.isEmpty()) builder.append('\n')

                for (badge in message.badges) {
                    if (badge == null) {
                        continue
                    }

                    val badgeSpan = GlideImageSpan(
                        context,
                        badge.getUrl(2),
                        holder.message,
                        36,
                        1f / CHAT_IMAGE_ZOOM,
                        badge.color
                    )
                    Utils.appendSpan(builder, "  ", badgeSpan).append(" ")
                }

                val nameColor = getNameColor(message.color)
                Utils.appendSpan(
                    builder,
                    message.name,
                    ForegroundColorSpan(nameColor),
                    StyleSpan(Typeface.BOLD)
                )

                val preLength = builder.length
                val beforeMessage = ": "
                val messageWithPre = beforeMessage + message.message
                Utils.appendSpan(
                    builder, messageWithPre, ForegroundColorSpan(
                        this.messageColor
                    )
                )

                checkForLink(builder.toString(), builder)

                for (entry in message.emotes.entries) {
                    val emotePosition = entry.key
                    val emote = entry.value
                    val fromPosition = emotePosition + preLength
                    val toPosition = emotePosition + emote.keyword.length - 1 + preLength

                    val emoteSize = emoteSize
                    val emotePixels = if (emoteSize == 1) 28 else if (emoteSize == 2) 56 else 112

                    val emoteSpan = GlideImageSpan(
                        context,
                        emote.getEmoteUrl(emoteSize, isNightTheme),
                        holder.message,
                        emotePixels,
                        emote.getBestAvailableSize(emoteSize).toFloat() / emoteSize / CHAT_IMAGE_ZOOM
                    )

                    builder.setSpan(
                        emoteSpan,
                        fromPosition + beforeMessage.length,
                        toPosition + 1 + beforeMessage.length,
                        Spanned.SPAN_INCLUSIVE_INCLUSIVE
                    )
                }
            }

            updateBackground(holder, message)

            val reply = message.reply
            holder.reply.isVisible = reply != null
            if (reply != null) {
                holder.reply.setTextSize(TypedValue.COMPLEX_UNIT_PX, textSize * REPLY_TEXT_SCALE)
                holder.reply.text =
                    context.getString(R.string.chat_replying_to, reply.name, reply.message)
                holder.reply.setOnClickListener { showOriginal(reply) }
            }

            holder.message.setTextSize(TypedValue.COMPLEX_UNIT_PX, textSize)
            holder.message.text = builder
            holder.message.movementMethod = LinkMovementMethod.getInstance()
            val onLongClick = View.OnLongClickListener {
                val isHandled = mCallback.onMessageLongClicked(holder.itemView, message)
                // Letting go must not open a link in the message, nor may the chat still be dragged
                if (isHandled) mRecyclerView.endTouch()
                isHandled
            }
            holder.message.setOnLongClickListener(onLongClick)
            holder.reply.setOnLongClickListener(onLongClick)
        } catch (e: Exception) {
            //In case twitch doesn't comply to their own API.
            Timber.e(e, "Failed to show Message")
        }
    }

    override fun onBindViewHolder(
        holder: ContactViewHolder,
        position: Int,
        payloads: MutableList<Any>
    ) {
        if (payloads.isNotEmpty() && payloads.all { it === SELECTION_CHANGED }) {
            updateBackground(holder, messages[position])
        } else {
            super.onBindViewHolder(holder, position, payloads)
        }
    }

    private fun updateBackground(holder: ContactViewHolder, message: ChatMessage) {
        val view = holder.itemView
        when {
            message === selectedMessage || message === originalMessage -> view.setBackgroundColor(
                ContextCompat.getColor(context, R.color.chat_message_selected)
            )

            message.isHighlight -> view.setBackgroundColor(
                Service.getColorAttribute(
                    androidx.appcompat.R.attr.colorAccent,
                    R.color.accent,
                    context
                )
            )

            message.systemMessage.isNotEmpty() ->
                view.setBackgroundResource(R.drawable.system_message)

            else -> view.setBackgroundResource(0)
        }
    }

    /**
     * Highlights the message whose menu is open, or none.
     * The chat stands still meanwhile, so that the message stays next to its menu.
     */
    fun select(message: ChatMessage?) {
        val previous = selectedMessage
        if (previous === message) return

        if (previous == null) followedChat = !mRecyclerView.isScrolled
        selectedMessage = message
        notifySelectionChanged(previous)
        notifySelectionChanged(message)

        if (message == null && followedChat && messages.isNotEmpty()) {
            checkSize()
            mRecyclerView.scrollToPosition(messages.size - 1)
        }
    }

    /**
     * Scrolls to the message that a reply answers, and highlights it for a moment
     */
    private fun showOriginal(reply: ChatReply) {
        val position = reply.findOriginal(messages)
        if (position < 0) {
            Toast.makeText(context, R.string.chat_reply_original_missing, Toast.LENGTH_SHORT).show()
            return
        }

        highlightOriginal(messages[position])
        mRecyclerView.removeCallbacks(forgetOriginal)
        mRecyclerView.postDelayed(forgetOriginal, ORIGINAL_HIGHLIGHT_MILLIS)
        mRecyclerView.showMessage(position)
    }

    private fun highlightOriginal(message: ChatMessage?) {
        val previous = originalMessage
        originalMessage = message
        notifySelectionChanged(previous)
        notifySelectionChanged(message)
    }

    private fun notifySelectionChanged(message: ChatMessage?) {
        val position = messages.indexOfFirst { it === message }
        if (position >= 0) notifyItemChanged(position, SELECTION_CHANGED)
    }

    fun getNamesThatMatches(match: String, suggestions: MutableList<String>) {
        for (message in messages) {
            val name = message.name
            if (name.lowercase(Locale.getDefault())
                    .matches(("^$match\\w+").toRegex()) && !suggestions.contains(name)
            ) {
                suggestions.add(name)
            }
        }

        suggestions.sort()
    }

    private fun checkForLink(message: String, spanBuilder: SpannableStringBuilder) {
        val linkMatcher = Patterns.WEB_URL.matcher(message)
        while (linkMatcher.find()) {
            var url = linkMatcher.group(0)

            if (!url!!.matches("^https?://.+".toRegex())) url = "http://$url"

            val finalUrl = url
            val clickableSpan: ClickableSpan = object : ClickableSpan() {
                override fun onClick(view: View) {
                    val mTabs = CustomTabsIntent.Builder()
                    mTabs.setStartAnimations(
                        context,
                        R.anim.slide_in_bottom_anim,
                        R.anim.fade_out_semi_anim
                    )
                    mTabs.setExitAnimations(
                        context,
                        R.anim.fade_in_semi_anim,
                        R.anim.slide_out_bottom_anim
                    )
                    mTabs.build().launchUrl(context, finalUrl.toUri())

                    mRecyclerView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                }
            }

            spanBuilder.setSpan(
                clickableSpan,
                linkMatcher.start(),
                linkMatcher.end(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
    }

    private val textScale: Float
        get() {
            val settingsSize = messageSize
            when (settingsSize) {
                1 -> return 0.9f
                2 -> return 1.1f
                3 -> return 1.2f
            }
            return 1f
        }

    override fun getItemCount(): Int {
        return messages.size
    }

    private fun getNameColor(colorFromAPI: String?): Int {
        val parsedColor = runCatching { colorFromAPI?.toColorInt() }
            .onFailure { Timber.e(it, "Failed to parse color: \"$colorFromAPI\"") }
            .getOrNull()

        val blackText = "#000000"
        if (parsedColor == null || colorFromAPI == blackText) {
            return if (isNightTheme) {
                ContextCompat.getColor(context, R.color.violet_400)
            } else {
                ContextCompat.getColor(context, R.color.violet_600)
            }
        }

        val whiteText = "#FFFFFF"
        if (colorFromAPI == whiteText && !isNightTheme) {
            return ContextCompat.getColor(context, R.color.violet_600)
        }

        return parsedColor
    }

    private val messageColor: Int
        get() {
            return if (isNightTheme) {
                ContextCompat.getColor(context, R.color.white_text)
            } else {
                ContextCompat.getColor(context, R.color.black_text)
            }
        }

    /**
     * Whether the chat moves along with new messages.
     * It stands still under a finger, or a message would move away before its menu opens,
     * and while it shows the message that a reply answers.
     */
    private val isFollowing: Boolean
        get() = selectedMessage == null && originalMessage == null &&
                !mRecyclerView.isTouched && !mRecyclerView.isScrolled

    /** Shows the messages that arrived while the chat stood still */
    private fun followChat() {
        if (!isFollowing || messages.isEmpty()) return
        // Scrolling to a message would stop a swipe that is still moving the chat
        if (mRecyclerView.scrollState != RecyclerView.SCROLL_STATE_IDLE) return

        checkSize()
        mRecyclerView.scrollToPosition(messages.size - 1)
    }

    /**
     * Add a message and make sure it is in view
     */
    fun add(message: ChatMessage) {
        messages.add(message)

        notifyItemInserted(messages.size - 1)
        if (isFollowing) {
            checkSize()
            mRecyclerView.scrollToPosition(messages.size - 1)
        }
        Timber.v("Adding Message %s", message.message)
    }

    val lastMessage: ChatMessage?
        get() = messages.lastOrNull()

    /**
     * Adds messages from before the chat connected
     *
     * @param after The last message that was shown when it started to connect, if any
     */
    fun addHistory(history: List<ChatMessage>, after: ChatMessage?) {
        // When it is no longer there, everything that is left came later
        val position = messages.indexOfLast { it === after } + 1
        val missing = ChatHistory.findMissing(
            history, messages.subList(0, position), messages.subList(position, messages.size)
        )
        if (missing.isEmpty()) return

        val wasFollowing = isFollowing
        messages.addAll(position, missing)
        notifyItemRangeInserted(position, missing.size)
        if (wasFollowing) {
            checkSize()
            mRecyclerView.scrollToPosition(messages.size - 1)
        }
    }

    fun clear() {
        val size = messages.size
        messages.clear()
        notifyItemRangeRemoved(0, size)
    }

    fun clear(target: String?) {
        for (i in messages.indices.reversed()) {
            val message = messages[i]
            if (message.id != target) {
                continue
            }

            messages.removeAt(i)
            notifyItemRemoved(i)
        }
    }

    /**
     * Checks if the data structure contains more items that the specified max amount, if so. Remove the first item in the structure.
     * Notifies observers that item has been removed
     */
    private fun checkSize() {
        val maxMessages = 150
        if (messages.size > maxMessages) {
            val messagesOverLimit = messages.size - maxMessages
            repeat(messagesOverLimit) {
                messages.removeAt(0)
                notifyItemRemoved(0)
            }
        }
    }

    interface ChatAdapterCallback {
        /** Returns whether there was something to choose for the message */
        fun onMessageLongClicked(messageView: View, message: ChatMessage): Boolean
    }

    class ContactViewHolder(binding: ChatMessageBinding) :
        BindingViewHolder<ChatMessageBinding>(binding) {
        val message: TextView = binding.txtMessage
        val reply: TextView = binding.txtReply
    }

    companion object {
        /** How much larger badges and emotes are drawn than the pictures Twitch provides */
        private const val CHAT_IMAGE_ZOOM = 1.25f

        private const val REPLY_TEXT_SCALE = 0.9f

        private const val ORIGINAL_HIGHLIGHT_MILLIS = 2500L

        /** Tells that only the highlight of a message has to be redrawn */
        private val SELECTION_CHANGED = Any()
    }
}
