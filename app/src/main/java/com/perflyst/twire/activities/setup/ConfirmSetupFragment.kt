package com.perflyst.twire.activities.setup

import android.os.Bundle
import android.os.Handler
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.AnimationSet
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.isVisible
import com.perflyst.twire.databinding.ActivityConfirmSetupBinding
import com.perflyst.twire.misc.navigate
import com.perflyst.twire.service.Service
import com.perflyst.twire.utils.Execute
import com.rey.material.widget.ProgressView
import io.codetail.animation.SupportAnimator
import io.codetail.animation.ViewAnimationUtils
import timber.log.Timber
import java.lang.ref.WeakReference
import kotlin.math.hypot
import kotlin.math.max

class ConfirmSetupFragment :
    SetupBaseFragment<ActivityConfirmSetupBinding>(ActivityConfirmSetupBinding::inflate) {
    private val revealAnimationDuration = 650
    private val revealAnimationDelay = 200
    private lateinit var mGearIcon: ImageView
    private lateinit var mContinueIcon: ImageView
    private lateinit var mSetupProgress: ProgressView
    private lateinit var mLoginTextLineOne: TextView
    private lateinit var mLoginTextLineTwo: TextView
    private lateinit var mContinueFAB: View
    private lateinit var mContinueFABShadow: View
    private lateinit var mTransitionViewWhite: View
    private lateinit var mContinueFABContainer: FrameLayout

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val mLoginTextContainer = binding.loginTextContainer
        mSetupProgress = binding.SetupProgress
        mContinueFABContainer = binding.loginContinueCircleContainer
        mGearIcon = binding.loginIcon
        mContinueIcon = binding.forwardArrow
        mLoginTextLineOne = binding.loginTextLineOne
        mLoginTextLineTwo = binding.loginTextLineTwo
        mContinueFAB = binding.loginContinueCircle
        mContinueFABShadow = binding.loginContinueCircleShadow
        mTransitionViewWhite = binding.transitionViewBlue

        mContinueIcon.setVisibility(View.INVISIBLE)
        mLoginTextLineOne.visibility = View.INVISIBLE
        mLoginTextLineTwo.visibility = View.INVISIBLE
        mGearIcon.setVisibility(View.INVISIBLE)
        mTransitionViewWhite.visibility = View.INVISIBLE

        val textPosition = (2.5 * (Service.getScreenHeight(requireContext()) / 5)).toInt().toFloat()
        mLoginTextContainer.y = textPosition

        mContinueFABContainer.bringToFront()
        mLoginTextLineOne.bringToFront()
        mLoginTextLineTwo.bringToFront()
        Service.bringToBack(mTransitionViewWhite)

        showLogoAnimations(mGearIcon)
        showTextLineAnimations(mLoginTextLineOne, 1)
        showTextLineAnimations(mLoginTextLineTwo, 2)

        val checkingTask = CheckDataFetchingTask(this)
        Execute.background(checkingTask)
    }

    private fun navigateToNextActivity() {
        val context = context ?: return
        navigate(Service.getStartPageClass(context), single = true, backStack = false)
    }

    /**
     * Animations here from and down
     */
    private fun hideAllViews(): AnimationSet {
        if (mContinueIcon.isVisible) {
            hideContinueIconAnimations(mContinueIcon)
        }
        val hideViewAnimationDuration = 550
        hideViewAnimation(mGearIcon, hideViewAnimationDuration)
        hideViewAnimation(mLoginTextLineOne, hideViewAnimationDuration)
        hideViewAnimation(mLoginTextLineTwo, hideViewAnimationDuration)
        hideViewAnimation(mSetupProgress, hideViewAnimationDuration)

        return hideViewAnimation(mLoginTextLineTwo, hideViewAnimationDuration)
    }

    private fun showTransitionAnimation(): SupportAnimator {
        // Get the center for the FAB
        val cx =
            mContinueFABContainer.x.toInt() + mContinueFABContainer.measuredHeight / 2
        val cy =
            mContinueFABContainer.y.toInt() + mContinueFABContainer.measuredWidth / 2

        // get the final radius for the clipping circle
        val dx = max(cx, mTransitionViewWhite.width - cx)
        val dy = max(cy, mTransitionViewWhite.height - cy)
        val finalRadius = hypot(dx.toDouble(), dy.toDouble()).toFloat()

        mTransitionViewWhite.isAttachedToWindow

        val blueTransitionAnimation =
            ViewAnimationUtils.createCircularReveal(mTransitionViewWhite, cx, cy, 0f, finalRadius)
        blueTransitionAnimation.interpolator = AccelerateDecelerateInterpolator()
        blueTransitionAnimation.duration = revealAnimationDuration.toLong()
        blueTransitionAnimation.addListener(object : SupportAnimator.AnimatorListener {
            override fun onAnimationStart() {
                //mTransitionViewWhite.setLayerType(View.LAYER_TYPE_HARDWARE, null);
                mTransitionViewWhite.visibility = View.VISIBLE
                mTransitionViewWhite.bringToFront()
                mContinueFABShadow.bringToFront()
                mContinueFAB.bringToFront()
            }

            override fun onAnimationEnd() {
                //mTransitionViewWhite.setLayerType(View.LAYER_TYPE_NONE, null);
            }

            override fun onAnimationCancel() {
            }

            override fun onAnimationRepeat() {
            }
        })

        Handler().postDelayed(
            { blueTransitionAnimation.start() },
            revealAnimationDelay.toLong()
        )

        return blueTransitionAnimation
    }

    private class CheckDataFetchingTask(activity: ConfirmSetupFragment?) : Runnable {
        private val activity: WeakReference<ConfirmSetupFragment?> =
            WeakReference<ConfirmSetupFragment?>(activity)

        override fun run() {
            while (LoginFragment.loadingFollows()) {
                try {
                    Thread.sleep(200)
                } catch (e: InterruptedException) {
                    Timber.e(e)
                }
            }

            val animator: SupportAnimator.AnimatorListener =
                object : SupportAnimator.AnimatorListener {
                    override fun onAnimationEnd() {
                        activity.get()?.navigateToNextActivity()
                    }

                    override fun onAnimationStart() {
                    }

                    override fun onAnimationCancel() {
                    }

                    override fun onAnimationRepeat() {
                    }
                }

            Execute.ui {
                val page = activity.get()?.takeIf { it.view != null } ?: return@ui
                if (page.mTransitionViewWhite.isAttachedToWindow) {
                    page.showTransitionAnimation().addListener(animator)
                } else {
                    page.navigateToNextActivity()
                }
            }
        }
    }
}
