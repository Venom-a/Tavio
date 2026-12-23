package com.perflyst.twire.activities.settings

import android.os.Bundle
import android.view.MenuItem
import android.view.View
import com.afollestad.materialdialogs.MaterialDialog
import androidx.core.view.isVisible
import com.perflyst.twire.adblock.AdBlock
import com.perflyst.twire.R
import com.perflyst.twire.databinding.ActivitySettingsStreamPlayerBinding
import com.perflyst.twire.fragments.BindingFragment
import com.perflyst.twire.misc.popBackStack
import com.perflyst.twire.misc.setupToolbar
import com.perflyst.twire.service.DialogService
import com.perflyst.twire.service.Settings.streamPlayerAutoContinuePlaybackOnReturn
import com.perflyst.twire.service.Settings.streamPlayerLockedPlayback
import com.perflyst.twire.service.Settings.streamPlayerAdBlock
import com.perflyst.twire.service.Settings.streamPlayerProxy
import com.perflyst.twire.service.Settings.streamPlayerRuntime
import com.perflyst.twire.service.Settings.streamPlayerShowNavigationBar
import com.perflyst.twire.service.Settings.streamPlayerShowViewerCount
import com.perflyst.twire.service.Settings.streamPlayerType

class SettingsStreamPlayerFragment :
    BindingFragment<ActivitySettingsStreamPlayerBinding>(ActivitySettingsStreamPlayerBinding::inflate) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        setupToolbar(binding.settingsPlayerToolbar, R.string.settings_stream_player_name)

        updateSummaries()

        binding.playerShowViewercountTitle.setOnClickListener { v: View? ->
            this.onClickShowViewerCount()
        }
        binding.playerShowRuntime.setOnClickListener { v: View? ->
            this.onClickShowRuntime()
        }
        binding.playerShowNavigationTitle.setOnClickListener { v: View? ->
            this.onClickShowNavigationBar()
        }
        binding.playerAutoContinuePlaybackTitle.setOnClickListener { v: View? ->
            this.onClickAutoPlayback()
        }
        binding.playerLockedPlaybackTitle.setOnClickListener { v: View? ->
            this.onClickLockedPlayback()
        }
        binding.playerTypeButton.setOnClickListener { view: View? ->
            this.onClickPlayerType(
            )
        }
        binding.playerAdBlockButton.setOnClickListener { onClickAdBlock() }
        binding.playerProxyButton.setOnClickListener { view: View? ->
            this.onClickPlayerProxy(
            )
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        popBackStack()
        return super.onOptionsItemSelected(item)
    }

    private fun updateSummaries() {
        val types = resources.getStringArray(R.array.PlayerType)
        binding.playerTypeSummary.text = types[streamPlayerType]
        binding.playerAdBlockSummary.setText(
            when (streamPlayerAdBlock) {
                AdBlock.VAFT -> R.string.ad_block_vaft_summary
                AdBlock.PROXY -> R.string.ad_block_proxy_summary
                AdBlock.OFF -> R.string.ad_block_off_summary
            }
        )
        binding.playerProxyButton.isVisible = streamPlayerAdBlock == AdBlock.PROXY
        binding.playerProxySummary.text = convertProxyOption(streamPlayerProxy)
        binding.playerShowViewercountTitle.isChecked = streamPlayerShowViewerCount
        binding.playerShowRuntime.isChecked = streamPlayerRuntime
        binding.playerShowNavigationTitle.isChecked = streamPlayerShowNavigationBar
        binding.playerAutoContinuePlaybackTitle.isChecked =
            streamPlayerAutoContinuePlaybackOnReturn
        binding.playerLockedPlaybackTitle.isChecked = streamPlayerLockedPlayback
    }

    fun onClickShowNavigationBar() {
        streamPlayerShowNavigationBar = !streamPlayerShowNavigationBar
        updateSummaries()
    }

    fun onClickShowViewerCount() {
        streamPlayerShowViewerCount = !streamPlayerShowViewerCount
        updateSummaries()
    }

    fun onClickShowRuntime() {
        streamPlayerRuntime = !streamPlayerRuntime
        updateSummaries()
    }

    fun onClickAutoPlayback() {
        streamPlayerAutoContinuePlaybackOnReturn = !streamPlayerAutoContinuePlaybackOnReturn
        updateSummaries()
    }

    fun onClickLockedPlayback() {
        streamPlayerLockedPlayback = !streamPlayerLockedPlayback
        updateSummaries()
    }

    fun onClickPlayerType() {
        val dialog = DialogService.getChoosePlayerTypeDialog(
            requireActivity(),
            R.string.player_type,
            R.array.PlayerType,
            streamPlayerType
        ) { dialog1: MaterialDialog?, itemView: View?, which: Int, text: CharSequence? ->
            streamPlayerType = which
            updateSummaries()
            true
        }
        dialog.show()
    }

    private fun onClickAdBlock() {
        DialogService.getBaseThemedDialog(requireActivity())
            .title(R.string.ad_block)
            .items(
                AdBlock.entries.map {
                    getString(
                        when (it) {
                            AdBlock.VAFT -> R.string.ad_block_vaft
                            AdBlock.PROXY -> R.string.player_proxy
                            AdBlock.OFF -> R.string.ad_block_off
                        }
                    )
                }
            )
            .itemsCallbackSingleChoice(streamPlayerAdBlock.ordinal) { _, _, which, _ ->
                streamPlayerAdBlock = AdBlock.entries[which]
                if (streamPlayerAdBlock == AdBlock.PROXY && streamPlayerProxy.isEmpty()) {
                    streamPlayerProxy = resources.getStringArray(R.array.PlayerProxies).first()
                }
                updateSummaries()
                true
            }
            .show()
    }

    private fun convertProxyOption(option: String): String {
        return if (option == "custom") getString(R.string.player_proxy_custom)
        else option
    }

    fun onClickPlayerProxy() {
        val proxies = listOf(*resources.getStringArray(R.array.PlayerProxies))
        var selectedIndex = proxies.indexOf(streamPlayerProxy)
        // Since the custom proxy is not in the presets, we need to select the custom option
        if (selectedIndex == -1) {
            selectedIndex = proxies.size - 1
        }

        DialogService.getBaseThemedDialog(requireActivity())
            .title(R.string.player_proxy)
            .items(proxies.map(this::convertProxyOption))
            .itemsCallbackSingleChoice(
                selectedIndex
            ) { dialog: MaterialDialog?, itemView: View?, which: Int, text: CharSequence? ->
                if (which == proxies.size - 1) {
                    DialogService.getBaseThemedDialog(requireActivity())
                        .title(R.string.player_proxy_custom)
                        .input(
                            "https://example.com",
                            streamPlayerProxy,
                            false
                        ) { dialog1: MaterialDialog?, input: CharSequence? ->
                            streamPlayerProxy = input.toString()
                            updateSummaries()
                        }
                        .show()
                } else {
                    streamPlayerProxy = proxies[which]!!
                    updateSummaries()
                }
                true
            }
            .show()
    }
}
