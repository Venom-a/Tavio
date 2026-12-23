package com.perflyst.twire.activities.settings

import android.os.Bundle
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import com.afollestad.materialdialogs.DialogAction
import com.afollestad.materialdialogs.MaterialDialog
import com.bumptech.glide.Glide
import com.perflyst.twire.R
import com.perflyst.twire.databinding.ActivitySettingsBinding
import com.perflyst.twire.databinding.CellSettingsCategoryBinding
import com.perflyst.twire.fragments.BindingFragment
import com.perflyst.twire.misc.navigate
import com.perflyst.twire.misc.navigateToLogin
import com.perflyst.twire.misc.openDonatePage
import com.perflyst.twire.misc.popBackStack
import com.perflyst.twire.misc.setupToolbar
import com.perflyst.twire.model.SettingsCategory
import com.perflyst.twire.service.DialogService
import com.perflyst.twire.service.Settings.generalTwitchDisplayName
import com.perflyst.twire.service.Settings.generalTwitchUserLogo
import com.perflyst.twire.service.Settings.isLoggedIn

class SettingsFragment : BindingFragment<ActivitySettingsBinding>(ActivitySettingsBinding::inflate) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        setupToolbar(binding.settingsToolbar, R.string.settings_activity_title)

        showAccount()
        binding.settingsAccount.setOnClickListener { onClickAccount() }

        addCategories(
            binding.settingsCategories,
            SettingsCategory(
                R.string.settings_general_name,
                R.string.settings_general_summary,
                R.drawable.ic_settings,
                SettingsGeneralFragment::class.java
            ),
            SettingsCategory(
                R.string.settings_chat_name,
                R.string.settings_chat_name_summary,
                R.drawable.ic_chat,
                SettingsTwitchChatFragment::class.java
            ),
            SettingsCategory(
                R.string.settings_stream_player_name,
                R.string.settings_stream_player_summary,
                R.drawable.ic_theaters,
                SettingsStreamPlayerFragment::class.java
            ),
            SettingsCategory(
                R.string.settings_appearance_name,
                R.string.settings_appearance_summary,
                R.drawable.ic_palette,
                SettingsAppearanceFragment::class.java
            )
        )
        addCategories(
            binding.settingsSupport,
            SettingsCategory(
                R.string.donate_title,
                R.string.donate_summary,
                R.drawable.ic_donate,
                null
            )
        )
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        // Up/back is the only option available :)
        popBackStack()

        return super.onOptionsItemSelected(item)
    }

    private fun addCategories(card: ViewGroup, vararg categories: SettingsCategory) {
        for (category in categories) {
            val row = CellSettingsCategoryBinding.inflate(layoutInflater, card, true)
            row.txtCategoryTitle.setText(category.titleRes)
            row.txtCategorySummary.setText(category.summaryRes)
            row.imgCategoryIcon.setImageResource(category.iconRes)
            row.root.setOnClickListener {
                val page = category.fragment
                if (page == null) openDonatePage() else navigate(page)
            }
        }
    }

    private fun showAccount() {
        binding.settingsAccountName.text =
            if (isLoggedIn) generalTwitchDisplayName else getString(R.string.gen_not_logged_in)
        Glide.with(this)
            .load(if (isLoggedIn) generalTwitchUserLogo.ifEmpty { null } else null)
            .placeholder(R.drawable.ic_profile_template_300p)
            .fallback(R.drawable.ic_profile_template_300p)
            .error(R.drawable.ic_profile_template_300p)
            .into(binding.settingsAccountPicture)
    }

    private fun onClickAccount() {
        if (!isLoggedIn) {
            navigateToLogin()
            return
        }

        val dialog = DialogService.getSettingsLoginOrLogoutDialog(
            requireActivity(), generalTwitchDisplayName
        )
        dialog.builder.onPositive { _: MaterialDialog?, _: DialogAction? -> navigateToLogin() }
        dialog.builder.onNegative { _: MaterialDialog?, _: DialogAction? ->
            isLoggedIn = false
            showAccount()
        }
        dialog.show()
    }
}
