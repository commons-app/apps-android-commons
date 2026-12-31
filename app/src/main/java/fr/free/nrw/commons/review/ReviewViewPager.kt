package fr.free.nrw.commons.review

import android.annotation.SuppressLint
import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import androidx.viewpager.widget.ViewPager

class ReviewViewPager
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
    ) : ViewPager(context, attrs) {
        /** Whether swiping switches between the questions. */
        var isSwipeEnabled = false

        override fun onInterceptTouchEvent(event: MotionEvent): Boolean =
            isSwipeEnabled && super.onInterceptTouchEvent(event)

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean = isSwipeEnabled && super.onTouchEvent(event)
    }
