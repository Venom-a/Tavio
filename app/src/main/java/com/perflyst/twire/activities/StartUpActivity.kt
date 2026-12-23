package com.perflyst.twire.activities

import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.annotation.RequiresApi
import androidx.core.graphics.Insets
import androidx.core.os.bundleOf
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.perflyst.twire.R
import com.perflyst.twire.activities.setup.LoginFragment
import com.perflyst.twire.databinding.ActivityStartUpBinding
import com.perflyst.twire.misc.navigate
import com.perflyst.twire.service.Service
import com.perflyst.twire.service.Settings.isLoggedIn
import com.perflyst.twire.service.Settings.isNotificationsDisabled
import com.perflyst.twire.service.Settings.isSetup
import com.perflyst.twire.tasks.ValidateOauthTokenTask
import com.perflyst.twire.utils.Execute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.util.Stack

open class StartUpActivity : ThemeActivity() {
    companion object {
        private const val SINGLE_STACK_KEY = "single_stack"
        private const val SINGLE_STACK_SIZE_KEY = "single_stack_size"
        private const val SINGLE_STACK_CLASS_KEY_PREFIX = "single_stack_class_"
        private const val SINGLE_STACK_ARGS_KEY_PREFIX = "single_stack_args_"
    }

    val singleStack = Stack<Pair<Class<out Fragment>, Bundle?>>()

    private lateinit var binding: ActivityStartUpBinding
    private lateinit var bottomBar: BottomBar
    lateinit var miniPlayer: MiniPlayer
        private set
    private var isPictureInPicture = false

    protected open suspend fun resolveStartupIntent(): Intent? {
        val fragmentClass: Class<out Fragment> = if (isSetup) {
            Service.getStartPageClass(baseContext)
        } else {
            LoginFragment::class.java
        }
        return Intent(this, fragmentClass)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityStartUpBinding.inflate(layoutInflater)
        setContentView(binding.root)
        bottomBar = BottomBar(this, binding.bottomNav)
        miniPlayer = MiniPlayer(
            this, binding.miniPlayer, ViewModelProvider(this)[MiniPlayerState::class.java]
        )
        setupPageFrame()

        if (isSetup) {
            if (isLoggedIn) {
                validateToken()
            }

            if (!isNotificationsDisabled) {
                Service.startNotifications(baseContext)
            }
        }

        if (savedInstanceState == null) {
            lifecycleScope.launch {
                val intent = withContext(Dispatchers.IO) { resolveStartupIntent() }
                if (intent != null) {
                    val fragmentClass = Class.forName(intent.component!!.className) as Class<out Fragment>
                    navigate(fragmentClass, intent.extras, single = true, backStack = false)
                }
            }
        }

        val callback = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (singleStack.size > 1) {
                    singleStack.pop()
                    val data = singleStack.peek()
                    navigate(data.first, data.second, backStack = false)
                } else if (miniPlayer.playsInBackground) {
                    moveTaskToBack(true) // Closing the app would end the sound
                } else if (!miniPlayer.enterPictureInPicture()) {
                    finish()
                }
            }
        }

        onBackPressedDispatcher.addCallback(this, callback)

        supportFragmentManager.addOnBackStackChangedListener {
            callback.isEnabled = supportFragmentManager.backStackEntryCount == 0
        }

        if (savedInstanceState != null) {
            restoreSingleStack(savedInstanceState)
        }
    }

    /**
     * Keeps the bottom bar in step with the page above it, and divides the screen between the two
     */
    private fun setupPageFrame() {
        supportFragmentManager.registerFragmentLifecycleCallbacks(
            object : FragmentManager.FragmentLifecycleCallbacks() {
                override fun onFragmentViewCreated(
                    fm: FragmentManager, f: Fragment, v: View, savedInstanceState: Bundle?
                ) = onPageChanged(f)

                override fun onFragmentResumed(fm: FragmentManager, f: Fragment) = onPageChanged(f)

                private fun onPageChanged(page: Fragment) {
                    if (page.id != R.id.startup_activity) return // A dialog
                    bottomBar.onPageChanged(page)
                    updateBottomBar()
                }
            }, false
        )

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            updateBottomBar()

            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            if (!bottomBar.isVisible) {
                val keyboard = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
                miniPlayer.setInsets(bars.right, maxOf(bars.bottom, keyboard))
                return@setOnApplyWindowInsetsListener insets
            }

            miniPlayer.setInsets(bars.right, 0)
            bottomBar.setPadding(bars.left, bars.right, bars.bottom)

            // The bar already keeps the pages away from the bottom of the screen
            val navigation = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            WindowInsetsCompat.Builder(insets)
                .setInsets(
                    WindowInsetsCompat.Type.navigationBars(),
                    Insets.of(navigation.left, navigation.top, navigation.right, 0)
                )
                .build()
        }

        // Older versions of Android resize the window for the keyboard instead of reporting it
        binding.root.viewTreeObserver.addOnGlobalLayoutListener { updateBottomBar() }
    }

    private fun updateBottomBar() {
        val isTyping = ViewCompat.getRootWindowInsets(binding.root)
            ?.isVisible(WindowInsetsCompat.Type.ime()) == true
        if (bottomBar.updateVisibility(!isTyping && !isPictureInPicture)) {
            ViewCompat.requestApplyInsets(binding.root)
        }
    }

    override fun onStart() {
        super.onStart()
        miniPlayer.onStart()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) miniPlayer.onStop()
    }

    override fun onDestroy() {
        miniPlayer.detach()
        super.onDestroy()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Newer versions do this by themselves
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) miniPlayer.enterPictureInPicture()
    }

    @RequiresApi(Build.VERSION_CODES.O)
    override fun onPictureInPictureModeChanged(enabled: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(enabled, newConfig)
        isPictureInPicture = enabled
        miniPlayer.onPictureInPictureChanged(enabled)
        updateBottomBar()

        // Closing the small window stops the activity first, while expanding it doesn't
        if (!enabled && !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            miniPlayer.close()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        miniPlayer.resetPosition()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        saveSingleStack(outState)
    }

    private fun saveSingleStack(outState: Bundle) {
        val stackBundle = Bundle()
        stackBundle.putInt(SINGLE_STACK_SIZE_KEY, singleStack.size)
        singleStack.forEachIndexed { index: Int, pair: Pair<Class<out Fragment>, Bundle?> ->
            stackBundle.putString(SINGLE_STACK_CLASS_KEY_PREFIX + index, pair.first.name)
            pair.second?.let { stackBundle.putBundle(SINGLE_STACK_ARGS_KEY_PREFIX + index, it) }
        }
        outState.putBundle(SINGLE_STACK_KEY, stackBundle)
    }

    private fun restoreSingleStack(savedInstanceState: Bundle) {
        val stackBundle = savedInstanceState.getBundle(SINGLE_STACK_KEY) ?: return
        val size = stackBundle.getInt(SINGLE_STACK_SIZE_KEY)
        singleStack.clear()
        for (i in 0 until size) {
            val className = stackBundle.getString(SINGLE_STACK_CLASS_KEY_PREFIX + i) ?: continue
            val args = stackBundle.getBundle(SINGLE_STACK_ARGS_KEY_PREFIX + i)
            try {
                val clazz = Class.forName(className) as Class<out Fragment>
                singleStack.push(Pair(clazz, args))
            } catch (e: ClassNotFoundException) {
                Timber.e(e)
            }
        }
    }

    private fun validateToken() {
        Execute.background(ValidateOauthTokenTask()) { validation: String? ->
            if (validation == null) {
                Timber.e("Token invalid")
                val args =
                    bundleOf(getString(R.string.login_intent_token_not_valid) to true)

                navigate(LoginFragment::class.java, args, backStack = false)
            }
        }
    }
}
