package com.perflyst.twire.activities.setup

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebViewDatabase
import android.widget.Toast
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import com.perflyst.twire.R
import com.perflyst.twire.databinding.ActivityLoginBinding
import com.perflyst.twire.fragments.BindingFragment
import com.perflyst.twire.misc.SecretKeys
import com.perflyst.twire.misc.addBackPressed
import com.perflyst.twire.misc.navigate
import com.perflyst.twire.misc.popBackStack
import com.perflyst.twire.service.Service
import com.perflyst.twire.service.Settings.generalTwitchAccessToken
import com.perflyst.twire.service.Settings.isSetup
import com.perflyst.twire.tasks.GetFollowsFromDB
import com.perflyst.twire.tasks.HandlerUserLoginTask
import com.perflyst.twire.utils.Constants
import com.perflyst.twire.utils.Execute
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber

/**
 * Shows the login page of Twitch. This is the first page of the app, which can only be used after
 * logging in once.
 */
class LoginFragment : BindingFragment<ActivityLoginBinding>(ActivityLoginBinding::inflate) {
    private val loginUrl = "https://id.twitch.tv/oauth2/authorize" +
            "?client_id=" + SecretKeys.APPLICATION_CLIENT_ID +
            "&redirect_uri=https%3A%2F%2Flocalhost/oauth_authorizing" +
            "&response_type=token" +
            "&scope=" + Constants.TWITCH_SCOPES.joinToString("%20")

    /** Twitch has sent the user back, so the web page isn't needed anymore */
    private var hasToken = false
    private var isLoginDone = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        hasToken = false
        isLoginDone = false

        // Keep the page clear of the system bars, and its text fields clear of the keyboard
        ViewCompat.setOnApplyWindowInsetsListener(view) { _, insets ->
            val space = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or
                        WindowInsetsCompat.Type.displayCutout() or
                        WindowInsetsCompat.Type.ime()
            )
            view.updatePadding(space.left, space.top, space.right, space.bottom)
            insets
        }

        val isExpired = arguments
            ?.getBoolean(getString(R.string.login_intent_token_not_valid), false) == true
        if (isExpired && savedInstanceState == null) {
            Toast.makeText(requireContext(), R.string.login_expired, Toast.LENGTH_LONG).show()
        }

        binding.loginRetry.setOnClickListener { loadLoginPage() }
        setUpWebView()
        loadLoginPage()

        addBackPressed(this::onBackPressed)
    }

    override fun onDestroyView() {
        binding.loginWebview.apply {
            webViewClient = WebViewClient()
            stopLoading()
            destroy()
        }
        super.onDestroyView()
    }

    private fun onBackPressed(): Boolean {
        val activity = activity ?: return true
        when {
            isLoginDone -> openStartPage()
            !hasToken && binding.loginWebview.isVisible && binding.loginWebview.canGoBack() ->
                binding.loginWebview.goBack()

            // There is nothing to go back to before the first login
            !isSetup -> activity.finish()
            activity.supportFragmentManager.backStackEntryCount > 0 -> popBackStack()
            // Opened because the login expired, so there is no page to go back to
            else -> openStartPage()
        }
        return true
    }

    private fun loadLoginPage() {
        hasToken = false
        binding.loginError.isVisible = false
        binding.loginWebview.isVisible = true
        binding.loginProgress.isVisible = true
        binding.loginWebview.loadUrl(loginUrl)
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Suppress("DEPRECATION")
    private fun setUpWebView() {
        CookieManager.getInstance().removeAllCookie()
        WebViewDatabase.getInstance(requireContext()).clearFormData()

        val webView = binding.loginWebview
        webView.clearCache(true)
        // Shows the app's own background until Twitch's page is there
        webView.setBackgroundColor(Color.TRANSPARENT)
        webView.settings.apply {
            saveFormData = false
            savePassword = false
            javaScriptEnabled = true
            javaScriptCanOpenWindowsAutomatically = true
            setSupportZoom(true)
            userAgentString = userAgentString
                .replaceFirst("Mobile Safari".toRegex(), "Safari")
                .replaceFirst("\\(.+?\\)".toRegex(), "(X11; Linux x86_64)")
        }
        webView.webViewClient = LoginClient()
    }

    // The older versions of these methods are also called by newer versions of Android
    @Suppress("OVERRIDE_DEPRECATION")
    private inner class LoginClient : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean =
            handleRedirect(url)

        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
            if (handleRedirect(url)) view.stopLoading()
        }

        override fun onPageFinished(view: WebView, url: String) {
            if (!hasToken) binding.loginProgress.isVisible = false
        }

        override fun onReceivedError(
            view: WebView, errorCode: Int, description: String?, failingUrl: String?
        ) {
            // The address that Twitch sends the user back to doesn't exist
            if (hasToken || failingUrl?.startsWith(REDIRECT_URL) == true) return

            Timber.e("The login page failed to load: %s", description)
            showError()
        }
    }

    /**
     * Handles the address that Twitch sends the user to after the login.
     * Never log this address: after logging in it contains the access token.
     *
     * @return whether this was that address
     */
    private fun handleRedirect(url: String): Boolean {
        if (!url.startsWith(REDIRECT_URL)) return false
        if (hasToken) return true

        // https://localhost/oauth_authorizing#access_token=<token>&scope=<scopes>&token_type=bearer
        val token = "$REDIRECT_URL?${url.toUri().encodedFragment.orEmpty()}".toUri()
            .getQueryParameter("access_token")
        if (token.isNullOrEmpty()) {
            Timber.d("The user cancelled the login")
            Toast.makeText(requireContext(), R.string.login_user_cancel, Toast.LENGTH_LONG).show()
            // Wait for the web page to be done with the current address
            binding.root.post { if (view != null) loadLoginPage() }
            return true
        }

        Timber.d("Access token received")
        hasToken = true
        binding.loginWebview.isVisible = false
        binding.loginProgress.isVisible = true

        // The request for the user's name needs the token
        generalTwitchAccessToken = token
        Execute.background(HandlerUserLoginTask(this))

        CookieManager.getInstance().removeAllCookies(null)
        binding.loginWebview.apply {
            clearCache(true)
            clearHistory()
            clearFormData()
        }
        return true
    }

    fun showError() {
        if (view == null) return

        binding.loginWebview.isVisible = false
        binding.loginProgress.isVisible = false
        binding.loginError.isVisible = true
    }

    fun onLoggedIn() {
        if (view == null) return
        isLoginDone = true

        // Gets the follows from Twitch, so that the first page isn't empty
        val follows = GetFollowsFromDB(requireContext().applicationContext)
        Execute.background(follows)
        viewLifecycleOwner.lifecycleScope.launch {
            withTimeoutOrNull(MAX_WAIT_FOR_FOLLOWS) {
                while (!follows.isFinished) delay(100)
            }
            openStartPage()
        }
    }

    private fun openStartPage() {
        if (isLoginDone) isSetup = true
        val context = context ?: return
        navigate(Service.getStartPageClass(context), single = true, backStack = false)
    }

    private companion object {
        const val REDIRECT_URL = "https://localhost/oauth_authorizing"
        const val MAX_WAIT_FOR_FOLLOWS = 15_000L
    }
}
