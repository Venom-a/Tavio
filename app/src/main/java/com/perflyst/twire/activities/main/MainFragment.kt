package com.perflyst.twire.activities.main

import android.os.Bundle
import android.view.Menu
import android.view.MenuInflater
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.insets.GradientProtection
import androidx.core.view.insets.Protection
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.perflyst.twire.R
import com.perflyst.twire.adapters.MainActivityAdapter
import com.perflyst.twire.databinding.ActivityMainBinding
import com.perflyst.twire.fragments.BindingFragment
import com.perflyst.twire.misc.UniversalOnScrollListener
import com.perflyst.twire.misc.addBackPressed
import com.perflyst.twire.misc.navigate
import com.perflyst.twire.misc.navigateToLogin
import com.perflyst.twire.misc.popBackStack
import com.perflyst.twire.service.Service
import com.perflyst.twire.service.Settings.isLoggedIn
import com.perflyst.twire.tasks.ScrollToStartPositionTask
import com.perflyst.twire.utils.Execute
import com.perflyst.twire.views.recyclerviews.AutoSpanRecyclerView
import com.perflyst.twire.views.recyclerviews.auto_span_behaviours.AutoSpanBehaviour
import dev.chrisbanes.insetter.Insetter
import dev.chrisbanes.insetter.Side.LEFT
import dev.chrisbanes.insetter.Side.RIGHT
import dev.chrisbanes.insetter.ViewState

abstract class MainFragment<E> :
    BindingFragment<ActivityMainBinding>(ActivityMainBinding::inflate) {
    protected lateinit var mProgressView: LinearProgressIndicator

    protected lateinit var mSwipeRefreshLayout: SwipeRefreshLayout

    protected lateinit var mRecyclerView: AutoSpanRecyclerView

    protected lateinit var mToolbarShadow: View

    protected lateinit var mCircleIconWrapper: View

    protected lateinit var mTitleView: TextView

    protected lateinit var mErrorView: TextView

    protected lateinit var mErrorEmoteView: TextView

    protected lateinit var mMainToolbar: Toolbar

    protected lateinit var mDecorativeToolbar: Toolbar
    protected lateinit var mAdapter: MainActivityAdapter<E, *>
    protected lateinit var mScrollListener: UniversalOnScrollListener

    private var animated = false

    /**
     * Refreshes the content of the activity
     */
    abstract fun refreshElements()

    /**
     * Construct the adapter used for this activity's list
     */
    protected abstract fun constructAdapter(recyclerView: AutoSpanRecyclerView): MainActivityAdapter<E, *>

    /**
     * Get the drawable resource int used to represent this activity
     *
     * @return the resource int
     */
    protected abstract val activityIconRes: Int

    /***
     * Get the string resource int used for the title of this activity
     * @return the resource int
     */
    protected abstract val activityTitleRes: Int

    /***
     * Construct the AutoSpanBehaviour used for this main activity's AutoSpanRecyclerView
     */
    protected abstract fun constructSpanBehaviour(): AutoSpanBehaviour?

    /**
     * Allows the child class to specialize the functionality in the onCreate method, although it is not required.
     */
    protected open fun customizeActivity() {
    }

    override fun onViewCreated(view: View, savedInstance: Bundle?) {
        super.onViewCreated(view, savedInstance)

        mProgressView = binding.progressView
        mSwipeRefreshLayout = binding.swipeContainer
        mRecyclerView = binding.mainList
        mToolbarShadow = binding.toolbarShadow
        mCircleIconWrapper = binding.iconContainer
        mTitleView = binding.txtTitle
        mErrorView = binding.errorView
        mErrorEmoteView = binding.emoteErrorView
        mMainToolbar = binding.mainToolbar
        mDecorativeToolbar = binding.mainDecorativeToolbar

        initErrorView()
        initTitleAndIcon()

        val activity: AppCompatActivity = requireActivity() as AppCompatActivity
        activity.setSupportActionBar(mMainToolbar)
        if (activity.supportActionBar != null) activity.supportActionBar!!.title = ""
        mMainToolbar.setPadding(
            0,
            0,
            Service.dpToPixels(requireContext(), 5f),
            0
        ) // to make sure the cast icon is aligned 16 dp from the right edge.
        mMainToolbar.bringToFront()
        mToolbarShadow.bringToFront()
        mToolbarShadow.setAlpha(0f)
        mTitleView.bringToFront()
        binding.clockBackground.bringToFront() // The header scrolls away behind it

        // Set up the RecyclerView
        mRecyclerView.setBehaviour(constructSpanBehaviour())
        mAdapter = constructAdapter(mRecyclerView)
        mRecyclerView.setAdapter(mAdapter)
        mRecyclerView.setItemAnimator(null) // We want to implement our own animations
        mRecyclerView.setHasFixedSize(true)
        mScrollListener = UniversalOnScrollListener(
            requireActivity() as AppCompatActivity,
            mMainToolbar,
            mDecorativeToolbar,
            mToolbarShadow,
            mCircleIconWrapper,
            mTitleView,
            true
        )
        mRecyclerView.addOnScrollListener(mScrollListener)

        // Only animate the cards when the page is first opened, not when the screen rotates
        if (animated) mAdapter.disableInsertAnimation()
        animated = true

        customizeActivity()
        setupNavigation()
        setupLoginPrompt()

        mAdapter.parentFragment = this

        // Handle insets
        Insetter.builder()
            .padding(WindowInsetsCompat.Type.displayCutout(), LEFT or RIGHT)
            .applyToView(binding.mainContent)

        Insetter.builder()
            .paddingTop(WindowInsetsCompat.Type.systemBars(), false)
            .applyToView(binding.mainToolbar)
            .applyToView(binding.mainList)

        Insetter.builder()
            .setOnApplyInsetsListener { view: View?, windowInsets: WindowInsetsCompat?, initialState: ViewState? ->
                val insets = windowInsets!!.getInsets(WindowInsetsCompat.Type.systemBars())
                binding.mainDecorativeToolbar.setMinimumHeight(
                    resources.getDimension(R.dimen.additional_toolbar_height)
                        .toInt() + insets.top
                )
            }.applyToView(binding.mainDecorativeToolbar)

        Insetter.builder()
            .marginTop(WindowInsetsCompat.Type.systemBars(), false)
            .applyToView(binding.iconContainer)

        Insetter.builder()
            .setOnApplyInsetsListener { view: View, windowInsets: WindowInsetsCompat, _: ViewState ->
                val height = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars()).top
                view.updateLayoutParams { this.height = height }
            }.applyToView(binding.clockBackground)

        binding.listProtection.setProtections(
            listOf<Protection?>(
                GradientProtection(
                    WindowInsetsCompat.Side.TOP,
                    Service.getColorAttribute(
                        androidx.appcompat.R.attr.colorPrimary,
                        R.color.primary,
                        requireActivity()
                    )
                )
            )
        )

        addBackPressed(this::onBackPressed)

        view.viewTreeObserver.addOnWindowFocusChangeListener(this::onWindowFocusChanged)
    }

    fun onWindowFocusChanged(hasFocus: Boolean) {
        if (hasFocus) {
            // Check if the user has changed any size or style setting.
            if (!checkElementStyleChange()) {
                checkElementSizeChange()
            }
        }
    }

    fun onBackPressed(): Boolean {
        // With nothing to pop, let StartUpActivity go back to the previous tab or close the app
        if (requireActivity().supportFragmentManager.backStackEntryCount == 0) return false
        popBackStack()
        return true
    }

    /**
     * Sets up the header tabs, and marks which one the user is on
     */
    private fun setupNavigation() {
        val current: Fragment = this
        val onFollowing = current is MyStreamsFragment
        val onLive = current is TopStreamsFragment
        val onHome = onFollowing || onLive

        binding.headerTabs.isVisible = onHome
        binding.headerTitle.isVisible = !onHome
        binding.headerTitle.text = mTitleView.text
        binding.tabFollowingLine.isInvisible = !onFollowing
        binding.tabLiveLine.isInvisible = !onLive
        binding.tabFollowing.setOnClickListener { switchTo(MyStreamsFragment::class.java) }
        binding.tabLive.setOnClickListener { switchTo(TopStreamsFragment::class.java) }
    }

    /**
     * Twitch refuses every request without a login, so explain that instead of showing an empty
     * list. The followed channels are stored on the device and don't need it.
     */
    private fun setupLoginPrompt() {
        val current: Fragment = this
        binding.loginPrompt.root.isVisible = !isLoggedIn && current !is MyChannelsFragment
        binding.loginPrompt.loginPromptButton.setOnClickListener { navigateToLogin() }
    }

    /**
     * Switches to another main screen, or refreshes the current one if it is already open
     */
    private fun switchTo(target: Class<out Fragment>) {
        if (target.isInstance(this)) {
            scrollToTopAndRefresh()
            return
        }

        navigate(target, single = true)
    }

    override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
        inflater.inflate(R.menu.menu_main_activity, menu)
    }

    /**
     * Initializes the error view, but does NOT find the view with ID's
     */
    protected fun initErrorView() {
        mErrorEmoteView.text = Service.errorEmote
        mErrorEmoteView.setAlpha(0f)
        mErrorView.setAlpha(0f)
    }

    /***
     * Set the title and icon that is used to identify this activity and the content of its list
     */
    protected fun initTitleAndIcon() {
        binding.imgIcon.setImageResource(this.activityIconRes)
        //binding.imgIcon.setImageDrawable(getResources().getDrawable());
        mTitleView.setText(this.activityTitleRes)
    }

    /**
     * Scrolls to the top of the recyclerview. When the position is reached refreshElements() is called
     */
    fun scrollToTopAndRefresh() {
        val scrollTask = ScrollToStartPositionTask(mRecyclerView, mScrollListener)
        Execute.background(scrollTask) { ignore: Void? ->
            refreshElements()
        }
    }

    /**
     * Shows the error views with an alpha animation
     */
    fun showErrorView() {
        if (view == null || binding.loginPrompt.root.isVisible) return

        mErrorEmoteView.visibility = View.VISIBLE
        mErrorView.visibility = View.VISIBLE

        mErrorEmoteView.animate().alpha(1f).start()
        mErrorView.animate().alpha(1f).start()
    }

    /**
     * Hide the error views with an alpha animation
     */
    fun hideErrorView(): Boolean {
        mErrorEmoteView.animate().alpha(0f).start()
        mErrorView.animate().alpha(0f).start()
        return false
    }

    /**
     * Checks if the user has changed the element style of this adapter type.
     * If it has Update the adapter element style and refresh the elements.
     */
    fun checkElementStyleChange(): Boolean {
        val currentAdapterStyle = mAdapter.elementStyle
        val actualStyle = mAdapter.initElementStyle()

        if (currentAdapterStyle != actualStyle) {
            mAdapter.elementStyle = mAdapter.initElementStyle()
            scrollToTopAndRefresh()
            return true
        } else {
            return false
        }
    }

    fun checkElementSizeChange() {
        if (mRecyclerView.hasSizedChanged()) {
            scrollToTopAndRefresh()
        }
    }


    val recyclerView: RecyclerView
        /**
         * Returns the activity's recyclerview.
         *
         * @return The Recyclerview
         */
        get() = mRecyclerView

    fun scrollToTop() {
        mRecyclerView.scrollToPosition(0)
    }
}
