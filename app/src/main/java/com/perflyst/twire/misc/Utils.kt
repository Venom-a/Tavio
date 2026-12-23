package com.perflyst.twire.misc

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.format.DateUtils
import android.widget.TextView
import android.widget.Toast
import androidx.activity.addCallback
import androidx.annotation.FloatRange
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.net.toUri
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.commit
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withStarted
import androidx.transition.Fade
import androidx.transition.Transition
import com.perflyst.twire.R
import com.perflyst.twire.activities.StartUpActivity
import com.perflyst.twire.activities.setup.LoginFragment
import com.perflyst.twire.activities.stream.VideoFragment
import java.io.UnsupportedEncodingException
import java.net.MalformedURLException
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.text.NumberFormat
import java.util.Locale
import java.util.Stack
import kotlinx.coroutines.launch
import timber.log.Timber

object Utils {
    val systemLanguage: String
        get() = Locale.getDefault().language

    fun appendSpan(
        builder: SpannableStringBuilder,
        charSequence: CharSequence?,
        vararg whats: Any?
    ): SpannableStringBuilder {
        val preLength = builder.length
        builder.append(charSequence)

        for (what in whats) {
            builder.setSpan(what, preLength, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }

        return builder
    }

    /**
     * Sets the text of a [TextView] to a locale aware number.
     *
     * @param textView The [TextView] to set.
     * @param number   The number to set.
     */
    fun setNumber(textView: TextView, number: Long) {
        textView.text = NumberFormat.getIntegerInstance().format(number)
    }

    /**
     * Shortens a number the way viewer counts are usually shown, for example 9.1K or 1.2M.
     */
    fun compactNumber(number: Int): String = when {
        number >= 1_000_000 -> String.format(Locale.getDefault(), "%.1fM", number / 1_000_000.0)
        number >= 1_000 -> String.format(Locale.getDefault(), "%.1fK", number / 1_000.0)
        else -> number.toString()
    }

    /**
     * Describes a video below its title, for example "Just Chatting · 1.9K views · 3 days ago"
     */
    fun getVideoDetails(context: Context, game: String?, views: Int, publishedAt: Long): String {
        // The translations format the whole number, so put the short one in its place
        val viewText = context.getString(R.string.vod_views).replace("%,d", compactNumber(views))
        val age = DateUtils.getRelativeTimeSpanString(
            publishedAt, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS
        )

        return listOfNotNull(game?.ifEmpty { null }, viewText, age).joinToString(" · ")
    }

    /**
     * Sets the text of a [TextView] to a locale aware percent.
     *
     * @param textView The [TextView] to set.
     * @param percent  The percent to set.
     */
    fun setPercent(textView: TextView, @FloatRange(from = 0.0, to = 1.0) percent: Double) {
        textView.text = NumberFormat.getPercentInstance().format(percent)
    }

    @JvmStatic
    fun safeEncode(s: String?): String? {
        return try {
            URLEncoder.encode(s, StandardCharsets.UTF_8.toString())
        } catch (_: UnsupportedEncodingException) {
            s
        }
    }

    fun safeUrl(url: String?): URL? {
        return try {
            URL(url)
        } catch (_: MalformedURLException) {
            null
        }
    }

    fun getPreviewUrl(url: String?, width: String, height: String): String? {
        if (url == null) return null
        return url.replace("%?\\{width\\}".toRegex(), width)
            .replace("%?\\{height\\}".toRegex(), height)
    }

    fun getPreviewUrl(url: String?): String? {
        return getPreviewUrl(url, "320", "180")
    }

    fun getOnlineSince(startedAt: Long): String {
        return DateUtils.formatElapsedTime((System.currentTimeMillis() - startedAt) / 1000)
    }
}

private val FragmentActivity.singleStack: Stack<Pair<Class<out Fragment>, Bundle?>>
    get() = (this as? StartUpActivity)?.singleStack
        ?: throw IllegalStateException("single=true navigation requires a StartUpActivity host")

/**
 * The animation all pages open and close with
 */
private fun pageTransition(): Transition = Fade().setDuration(200)

fun Fragment.navigate(
    fragment: Class<out Fragment>,
    args: Bundle? = null,
    backStack: Boolean = true,
    single: Boolean = false
) {
    // The page may already be gone when an animation or request that leads here finishes
    val activity = activity ?: return
    activity.navigate(fragment, args, backStack, single)
}

fun FragmentActivity.navigate(
    fragment: Class<out Fragment>,
    args: Bundle? = null,
    backStack: Boolean = true,
    single: Boolean = false
) {
    if (isFinishing || isDestroyed) return

    // Pages can't be changed while the app is in the background, so wait until it is visible again
    if (supportFragmentManager.isStateSaved) {
        lifecycleScope.launch {
            withStarted { navigate(fragment, args, backStack, single) }
        }
        return
    }

    val current = supportFragmentManager.findFragmentById(R.id.startup_activity)
    if (current is VideoFragment<*> && !VideoFragment::class.java.isAssignableFrom(fragment)) {
        current.onLeaving()
    }

    // The main screens and start pages have no way back to the pages before them. Clearing the history
    // as part of the same change (and not immediately) keeps those old pages from being shown and
    // resumed again just before they are thrown away.
    if ((single || !backStack) && supportFragmentManager.backStackEntryCount > 0) {
        supportFragmentManager.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
    }

    supportFragmentManager.commit {
        setReorderingAllowed(true)
        // Going back plays the same transitions in reverse
        current?.exitTransition = pageTransition()

        val fragmentInstance = fragment.getDeclaredConstructor().newInstance().apply {
            arguments = args
            enterTransition = pageTransition()
        }

        replace(R.id.startup_activity, fragmentInstance)
        if (single) {
            if (!backStack) singleStack.clear()
            singleStack.removeIf { it.first == fragment }
            singleStack.push(Pair(fragment, args))
        } else if (backStack) {
            addToBackStack(null)
        }
    }
}

fun Fragment.setupToolbar(
    toolbar: Toolbar,
    title: Int? = null
) {
    val activity = requireActivity() as AppCompatActivity
    activity.setSupportActionBar(toolbar)
    activity.supportActionBar?.setDisplayHomeAsUpEnabled(true)
    activity.supportActionBar?.title = title?.let { getString(it) }
    setHasOptionsMenu(true)
}

fun Fragment.addBackPressed(callback: () -> Boolean) {
    requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner) {
        if (!callback()) {
            isEnabled = false
            requireActivity().onBackPressedDispatcher.onBackPressed()
            isEnabled = true
        }
    }
}

/**
 * Opens the login page on its own, outside of the first time setup
 */
fun Fragment.navigateToLogin() = navigate(LoginFragment::class.java)

/**
 * Opens the page where people can support the development of the app
 */
fun Fragment.openDonatePage() {
    openUrl(getString(R.string.donate_url), R.string.donate_no_browser)
}

/**
 * Opens a page in the browser, or in the app that belongs to it
 *
 * @param errorMessage Shown if there is no app for it
 */
fun Fragment.openUrl(url: String, errorMessage: Int = R.string.link_no_app) {
    val context = context ?: return
    try {
        startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
    } catch (e: ActivityNotFoundException) {
        Timber.e(e, "No app can open $url")
        Toast.makeText(context, errorMessage, Toast.LENGTH_LONG).show()
    }
}

fun Fragment.popBackStack() {
    val fragmentManager = activity?.supportFragmentManager ?: return
    if (!fragmentManager.isStateSaved) fragmentManager.popBackStack()
}

inline fun <reified T> Bundle.optional(key: String): T? {
    @Suppress("DEPRECATION")
    return get(key) as? T
}
