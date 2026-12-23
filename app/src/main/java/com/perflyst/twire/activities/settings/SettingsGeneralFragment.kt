package com.perflyst.twire.activities.settings

import android.os.Bundle
import android.util.Patterns
import android.view.MenuItem
import android.view.View
import android.widget.Toast
import androidx.core.view.isVisible
import com.afollestad.materialdialogs.DialogAction
import com.afollestad.materialdialogs.MaterialDialog
import com.perflyst.twire.R
import com.perflyst.twire.databinding.ActivitySettingsGeneralBinding
import com.perflyst.twire.fragments.BindingFragment
import com.perflyst.twire.misc.popBackStack
import com.perflyst.twire.misc.setupToolbar
import com.perflyst.twire.service.DialogService
import com.perflyst.twire.service.ReportErrors
import com.perflyst.twire.service.Settings.generalFilterTopStreamsByLanguage
import com.perflyst.twire.service.Settings.generalUseImageProxy
import com.perflyst.twire.service.Settings.imageProxyUrl
import com.perflyst.twire.service.Settings.isLoggedIn
import com.perflyst.twire.service.Settings.reportErrors
import com.perflyst.twire.service.Settings.startPage
import com.perflyst.twire.service.SubscriptionsDbHelper
import timber.log.Timber

class SettingsGeneralFragment :
    BindingFragment<ActivitySettingsGeneralBinding>(ActivitySettingsGeneralBinding::inflate) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        setupToolbar(binding.settingsGeneralToolbar, R.string.settings_general_name)

        binding.imageProxyUrlInput.setText(imageProxyUrl)
        updateSummaries()

        binding.startPageButton.setOnClickListener { v: View? ->
            this.onClickStartPage()
        }
        binding.languageFilterTitle.setOnClickListener { v: View? ->
            this.onClickFiltersStreamsByLanguageEnable()
        }
        binding.generalImageProxy.setOnClickListener { v: View? ->
            this.onClickImageProxy()
        }
        binding.imageProxyUrlButton.setOnClickListener { v: View? ->
            this.onClickImageProxyUrl()
        }
        binding.wipeFollowsButton.setOnClickListener { v: View? ->
            this.onClickWipeFollows()
        }
        binding.exportFollowsButton.setOnClickListener { v: View? ->
            this.onExport()
        }
        binding.importFollowsButton.setOnClickListener { v: View? ->
            this.onImport()
        }
        binding.errorReportButton.setOnClickListener { view: View? ->
            DialogService.getChooseDialog(
                requireActivity(),
                (R.string.report_error_title),
                R.array.ErrorReportOptions,
                reportErrors.ordinal
            ) { dialog: MaterialDialog?, view: View?, which: Int, text: CharSequence? ->
                reportErrors = ReportErrors.entries[which]
                updateSummaries()
                false
            }.show()
        }
    }


    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        popBackStack()
        return super.onOptionsItemSelected(item)
    }

    private fun updateSummaries() {
        binding.startPageSubText.text = startPage
        binding.languageFilterTitle.isChecked = generalFilterTopStreamsByLanguage
        binding.generalImageProxy.isChecked = generalUseImageProxy
        // The address only matters while the proxy is used
        binding.imageProxyUrl.isVisible = generalUseImageProxy
        binding.errorReportSubText.setText(reportErrors.stringRes)
    }

    fun onClickStartPage() {
        val dialog = DialogService.getChooseStartUpPageDialog(
            requireActivity(),
            startPage
        ) { dialog1: MaterialDialog?, view: View?, which: Int, text: CharSequence? ->
            startPage = text.toString()
            updateSummaries()
            true
        }

        dialog.show()
    }

    fun onClickFiltersStreamsByLanguageEnable() {
        generalFilterTopStreamsByLanguage = !generalFilterTopStreamsByLanguage
        updateSummaries()
    }

    // Database Stuff below
    fun onClickWipeFollows() {
        val dialog = DialogService.getSettingsWipeFollowsDialog(requireActivity())
        dialog.builder
            .onPositive { dialog1: MaterialDialog?, which: DialogAction? ->
                val helper = SubscriptionsDbHelper(requireContext())
                helper.onWipe(helper.writableDatabase, isLoggedIn)
                val infoToast = Toast.makeText(
                    requireContext(),
                    getString(R.string.gen_toast_wipe_database),
                    Toast.LENGTH_SHORT
                )
                infoToast.show()
            }.show()
    }

    // Export/Import for Follows
    fun onExport() {
        val dialog = DialogService.getSettingsExportFollowsDialog(requireActivity())
        dialog.builder
            .onPositive { dialog1: MaterialDialog?, which: DialogAction? ->
                val helper = SubscriptionsDbHelper(requireContext())
                val exported = helper.onExport(helper.writableDatabase)
                val infoToast = Toast.makeText(
                    requireContext(),
                    String.format(getString(R.string.gen_toast_export_database), exported),
                    Toast.LENGTH_SHORT
                )
                infoToast.show()
            }.show()
    }

    fun onImport() {
        val dialog = DialogService.getSettingsImportFollowsDialog(requireActivity())
        dialog.builder
            .onPositive { dialog1: MaterialDialog?, which: DialogAction? ->
                val helper = SubscriptionsDbHelper(requireContext())
                val imported = helper.onImport(helper.writableDatabase)
                val infoToast = Toast.makeText(
                    requireContext(),
                    String.format(getString(R.string.gen_toast_import_database), imported),
                    Toast.LENGTH_SHORT
                )
                infoToast.show()
            }.show()
    }

    fun onClickImageProxy() {
        generalUseImageProxy = !generalUseImageProxy
        updateSummaries()
    }

    fun onClickImageProxyUrl() {
        val proxyUrl = binding.imageProxyUrlInput.text.toString()

        // app/src/main/java/com/perflyst/twire/activities/DeepLinkActivity.java 115
        val matcher = Patterns.WEB_URL.matcher(proxyUrl)
        if (matcher.find()) {
            imageProxyUrl = proxyUrl
            Timber.d("Setting as Image Proxy: %s", proxyUrl)
            updateSummaries()
        } else {
            Timber.d("Url looks wrong%s", proxyUrl)
        }
    }
}
