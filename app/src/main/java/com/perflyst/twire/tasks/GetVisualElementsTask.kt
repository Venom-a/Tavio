package com.perflyst.twire.tasks

import androidx.fragment.app.Fragment
import com.netflix.hystrix.exception.HystrixRuntimeException
import com.perflyst.twire.activities.main.LazyFetchingFragment
import com.perflyst.twire.utils.Execute
import timber.log.Timber
import java.util.concurrent.Callable

class GetVisualElementsTask<T>(private val mLazyActivity: LazyFetchingFragment<T>) :
    Callable<MutableList<T>> {
    override fun call(): MutableList<T> {
        val resultList: MutableList<T> = ArrayList()

        try {
            resultList.addAll(mLazyActivity.visualElements)
        } catch (e: HystrixRuntimeException) {
            if (e.cause is InterruptedException) return resultList
            else Timber.e(e)
        } catch (e: Exception) {
            Timber.e(e)
        }

        Execute.ui {
            // The user left the page while its content was loading
            if (mLazyActivity is Fragment && mLazyActivity.view == null) return@ui

            if (resultList.isEmpty()) {
                Timber.i("ADDING 0 VISUAL ELEMENTS")
                mLazyActivity.notifyUserNoElementsAdded()
            }
            mLazyActivity.addToAdapter(resultList)
            mLazyActivity.stopProgress()
            mLazyActivity.stopRefreshing()
        }

        return resultList
    }
}
