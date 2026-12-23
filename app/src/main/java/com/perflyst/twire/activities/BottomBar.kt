package com.perflyst.twire.activities

import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import com.perflyst.twire.R
import com.perflyst.twire.activities.main.MainFragment
import com.perflyst.twire.activities.main.MyChannelsFragment
import com.perflyst.twire.activities.main.MyStreamsFragment
import com.perflyst.twire.activities.main.TopStreamsFragment
import com.perflyst.twire.activities.settings.SettingsAppearanceFragment
import com.perflyst.twire.activities.settings.SettingsFragment
import com.perflyst.twire.activities.settings.SettingsGeneralFragment
import com.perflyst.twire.activities.settings.SettingsStreamPlayerFragment
import com.perflyst.twire.activities.settings.SettingsTwitchChatFragment
import com.perflyst.twire.activities.stream.VideoFragment
import com.perflyst.twire.databinding.ViewBottomNavBinding
import com.perflyst.twire.misc.navigate
import com.perflyst.twire.service.Service
import com.perflyst.twire.service.Settings.isSetup

/**
 * The bar at the bottom of every page, except where the user is watching something
 */
class BottomBar(private val activity: StartUpActivity, private val nav: ViewBottomNavBinding) {
    private enum class Tab { HOME, SEARCH, CHANNELS, SETTINGS }

    private var page: Fragment? = null

    val isVisible: Boolean get() = nav.root.isVisible

    init {
        nav.navHome.setOnClickListener {
            openMain(MyStreamsFragment::class.java, TopStreamsFragment::class.java)
        }
        nav.navSearch.setOnClickListener { open(SearchFragment::class.java) }
        nav.navChannels.setOnClickListener { openMain(MyChannelsFragment::class.java) }
        nav.navSettings.setOnClickListener { open(SettingsFragment::class.java) }
    }

    /**
     * Goes to a main screen, or refreshes it if it is already open
     *
     * @param alternatives other screens that belong to the same button
     */
    private fun openMain(
        target: Class<out MainFragment<*>>,
        vararg alternatives: Class<out MainFragment<*>>
    ) {
        val targets = listOf(target, *alternatives)
        val current = page
        if (current is MainFragment<*> && targets.any { it.isInstance(current) }) {
            current.scrollToTopAndRefresh()
            return
        }

        val fragments = activity.supportFragmentManager
        if (fragments.isStateSaved) return

        // Often it is still there below the other pages, just as the user left it
        val main = activity.singleStack.lastOrNull()?.first
        if (fragments.backStackEntryCount > 0 && main in targets) {
            fragments.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
        } else {
            activity.navigate(target, single = true)
        }
    }

    /**
     * Opens a page on top of the main screen, in place of the pages that are there now
     */
    private fun open(target: Class<out Fragment>) {
        if (target.isInstance(page)) return

        val fragments = activity.supportFragmentManager
        if (fragments.isStateSaved) return
        if (fragments.backStackEntryCount > 0) {
            fragments.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
        }
        activity.navigate(target)
    }

    fun onPageChanged(page: Fragment) {
        this.page = page

        // Pages that belong to no tab, like a channel, keep the tab they were opened from
        val tab = when (page) {
            is MyStreamsFragment, is TopStreamsFragment -> Tab.HOME
            is SearchFragment -> Tab.SEARCH
            is MyChannelsFragment -> Tab.CHANNELS
            is SettingsFragment, is SettingsGeneralFragment, is SettingsAppearanceFragment,
            is SettingsStreamPlayerFragment, is SettingsTwitchChatFragment -> Tab.SETTINGS

            else -> return
        }
        mark(nav.navHomeIcon, nav.navHomeLabel, tab == Tab.HOME)
        mark(nav.navSearchIcon, nav.navSearchLabel, tab == Tab.SEARCH)
        mark(nav.navChannelsIcon, nav.navChannelsLabel, tab == Tab.CHANNELS)
        mark(nav.navSettingsIcon, nav.navSettingsLabel, tab == Tab.SETTINGS)
    }

    private fun mark(icon: ImageView, label: TextView, selected: Boolean) {
        val accent =
            Service.getColorAttribute(R.attr.accentTextColor, R.color.violet_400, activity)
        val normal = Service.getColorAttribute(R.attr.textColor, R.color.black_text, activity)

        if (selected) icon.setColorFilter(accent) else icon.clearColorFilter()
        label.setTextColor(if (selected) accent else normal)
    }

    /**
     * @param hasRoom false while something else needs the space, like the keyboard
     * @return whether the bar was shown or hidden by this
     */
    fun updateVisibility(hasRoom: Boolean): Boolean {
        val page = page
        val belongsHere = isSetup && page != null && page !is VideoFragment<*>
        val visible = belongsHere && hasRoom
        if (visible == nav.root.isVisible) return false

        nav.root.isVisible = visible
        return true
    }

    /** Keeps the buttons clear of the system's own navigation */
    fun setPadding(left: Int, right: Int, bottom: Int) = nav.root.setPadding(left, 0, right, bottom)
}
