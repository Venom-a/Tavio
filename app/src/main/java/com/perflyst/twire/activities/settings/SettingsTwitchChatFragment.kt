package com.perflyst.twire.activities.settings

import android.os.Bundle
import android.view.MenuItem
import android.view.View
import com.afollestad.materialdialogs.DialogAction
import com.afollestad.materialdialogs.MaterialDialog
import com.perflyst.twire.R
import com.perflyst.twire.databinding.ActivitySettingsTwitchChatBinding
import com.perflyst.twire.fragments.BindingFragment
import com.perflyst.twire.misc.Utils
import com.perflyst.twire.misc.popBackStack
import com.perflyst.twire.misc.setupToolbar
import com.perflyst.twire.service.DialogService
import com.perflyst.twire.service.Settings.chatAccountConnect
import com.perflyst.twire.service.Settings.chatEmoteBTTV
import com.perflyst.twire.service.Settings.chatEmoteFFZ
import com.perflyst.twire.service.Settings.chatEmoteSEVENTV
import com.perflyst.twire.service.Settings.chatEnableSSL
import com.perflyst.twire.service.Settings.chatLandscapeWidth
import com.perflyst.twire.service.Settings.emoteSize
import com.perflyst.twire.service.Settings.isChatInLandscapeEnabled
import com.perflyst.twire.service.Settings.isChatLandscapeSwipeable
import com.perflyst.twire.service.Settings.messageSize
import com.rey.material.widget.Slider

class SettingsTwitchChatFragment :
    BindingFragment<ActivitySettingsTwitchChatBinding>(ActivitySettingsTwitchChatBinding::inflate) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        setupToolbar(binding.settingsPlayerToolbar, R.string.settings_chat_name)

        updateSummaries()

        binding.emoteSizeButton.setOnClickListener { view: View? ->
            this.onClickEmoteSize()
        }
        binding.messageSizeButton.setOnClickListener { view: View? ->
            this.onClickMessageSize()
        }
        binding.chatLandscapeEnableTitle.setOnClickListener { view: View? ->
            this.onClickChatLandscapeEnable()
        }
        binding.chatLandscapeSwipeTitle.setOnClickListener { view: View? ->
            this.onClickChatLandscapeSwipeable()
        }
        binding.landscapeWidthButton.setOnClickListener { view: View? ->
            this.onClickChatLandScapeWidth()
        }
        binding.chatEnableSsl.setOnClickListener { view: View? ->
            this.onClickChatEnableSSL()
        }
        binding.chatEnableAccountConnect.setOnClickListener { view: View? ->
            this.onClickChatAccountConnect()
        }
        binding.chatEnableEmoteBttv.setOnClickListener { view: View? ->
            this.onClickChatEmoteBTTV()
        }
        binding.chatEnableEmoteFfz.setOnClickListener { view: View? ->
            this.onClickChatEmoteFFZ()
        }
        binding.chatEnableEmoteSeventv.setOnClickListener { view: View? ->
            this.onClickChatEmoteSEVENTV()
        }
    }

    private fun updateSummaries() {
        val sizes = resources.getStringArray(R.array.ChatSize)
        binding.chatEmoteSizeSummary.text = sizes[emoteSize - 1]
        binding.messageSizeSummary.text = sizes[messageSize - 1]
        Utils.setPercent(
            binding.chatLandscapeSummary, (chatLandscapeWidth / 100f).toDouble()
        )

        binding.chatLandscapeEnableTitle.isChecked = isChatInLandscapeEnabled
        binding.chatLandscapeSwipeTitle.isChecked = isChatLandscapeSwipeable
        binding.chatEnableEmoteBttv.isChecked = chatEmoteBTTV
        binding.chatEnableEmoteFfz.isChecked = chatEmoteFFZ
        binding.chatEnableEmoteSeventv.isChecked = chatEmoteSEVENTV
        binding.chatEnableAccountConnect.isChecked = chatAccountConnect
        binding.chatEnableSsl.isChecked = chatEnableSSL
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        popBackStack()
        return super.onOptionsItemSelected(item)
    }

    fun onClickEmoteSize() {
        val dialog = DialogService.getChooseChatSizeDialog(
            requireActivity(),
            R.string.chat_emote_size,
            R.array.ChatSize,
            emoteSize
        ) { dialog1: MaterialDialog?, itemView: View?, which: Int, text: CharSequence? ->
            emoteSize = which + 1
            updateSummaries()
            true
        }
        dialog.show()
    }

    fun onClickMessageSize() {
        val dialog = DialogService.getChooseChatSizeDialog(
            requireActivity(),
            R.string.chat_message_size,
            R.array.ChatSize,
            messageSize
        ) { dialog1: MaterialDialog?, itemView: View?, which: Int, text: CharSequence? ->
            messageSize = which + 1
            updateSummaries()
            true
        }
        dialog.show()
    }

    fun onClickChatLandscapeEnable() {
        isChatInLandscapeEnabled = !isChatInLandscapeEnabled
        updateSummaries()
    }

    fun onClickChatLandscapeSwipeable() {
        isChatLandscapeSwipeable = !isChatLandscapeSwipeable
        updateSummaries()
    }

    fun onClickChatEnableSSL() {
        chatEnableSSL = !chatEnableSSL
        updateSummaries()
    }


    fun onClickChatEmoteBTTV() {
        chatEmoteBTTV = !chatEmoteBTTV
        updateSummaries()
    }

    fun onClickChatEmoteFFZ() {
        chatEmoteFFZ = !chatEmoteFFZ
        updateSummaries()
    }

    fun onClickChatEmoteSEVENTV() {
        chatEmoteSEVENTV = !chatEmoteSEVENTV
        updateSummaries()
    }

    fun onClickChatAccountConnect() {
        chatAccountConnect = !chatAccountConnect
        updateSummaries()
    }

    fun onClickChatLandScapeWidth() {
        val landscapeWidth = chatLandscapeWidth

        DialogService.getSliderDialog(
            requireActivity(),
            { dialog: MaterialDialog?, which: DialogAction? ->
                chatLandscapeWidth = landscapeWidth
                updateSummaries()
            },
            { view: Slider?, fromUser: Boolean, oldPos: Float, newPos: Float, oldValue: Int, newValue: Int ->
                chatLandscapeWidth = newValue
                updateSummaries()
            },
            landscapeWidth,
            10,
            60,
            getString(R.string.chat_landscape_width_dialog)
        ).show()
    }
}
