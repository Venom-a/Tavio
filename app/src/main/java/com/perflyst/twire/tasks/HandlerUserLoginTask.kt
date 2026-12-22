package com.perflyst.twire.tasks

import com.perflyst.twire.TwireApplication
import com.perflyst.twire.activities.setup.LoginFragment
import com.perflyst.twire.service.Settings.generalTwitchDisplayName
import com.perflyst.twire.service.Settings.generalTwitchName
import com.perflyst.twire.service.Settings.generalTwitchUserBio
import com.perflyst.twire.service.Settings.generalTwitchUserCreatedDate
import com.perflyst.twire.service.Settings.generalTwitchUserID
import com.perflyst.twire.service.Settings.generalTwitchUserIsPartner
import com.perflyst.twire.service.Settings.generalTwitchUserLogo
import com.perflyst.twire.service.Settings.generalTwitchUserType
import com.perflyst.twire.service.Settings.generalTwitchUserUpdatedDate
import com.perflyst.twire.service.Settings.isLoggedIn
import com.perflyst.twire.utils.Execute
import java.lang.ref.WeakReference
import timber.log.Timber

/**
 * Created by SebastianRask on 03-11-2015.
 */
class HandlerUserLoginTask(mLoginActivity: LoginFragment?) : Runnable {
    private val mLoginActivity: WeakReference<LoginFragment?> =
        WeakReference<LoginFragment?>(mLoginActivity)

    override fun run() {
        isLoggedIn = true
        generalTwitchDisplayName = "Tester"
        generalTwitchName = "tester"
        generalTwitchUserID = "s1"
        Execute.ui { mLoginActivity.get()?.takeIf { it.isAdded }?.handleLoginSuccess() }
    }
}
