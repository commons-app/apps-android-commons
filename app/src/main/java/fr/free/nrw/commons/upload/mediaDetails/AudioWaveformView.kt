package fr.free.nrw.commons.upload.mediaDetails

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.content.res.use
import fr.free.nrw.commons.R

// Space between bars, as a share of each bar's slot
private const val BAR_GAP = 0.5f

// Even silence gets a thin line, as a share of the view's height
private const val MIN_BAR_HEIGHT = 0.08f

// How visible the bars not read yet are, compared with the grey bars
private const val UNREAD_ALPHA = 0.5f

/**
 * Draws the waveform of a sound as rounded bars, centred top to bottom. The part that has
 * played is blue, the rest is grey like the file icon.
 */
internal class AudioWaveformView
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
    ) : View(context, attrs) {
        /** How loud each part of the sound is, from 0 to 1, from [readWaveform] */
        var bars: FloatArray = FloatArray(0)
            set(value) {
                field = value
                readBarCount = value.size
                invalidate()
            }

        /** How many bars are read. The rest are drawn faintly while the sound is still being read. */
        var readBarCount: Int = 0
            private set

        /** Shows the bars read so far, with [readCount] of them complete. */
        fun showPartialBars(
            bars: FloatArray,
            readCount: Int,
        ) {
            this.bars = bars
            readBarCount = readCount.coerceIn(0, bars.size)
        }

        /** How much of the sound has played, from 0 to 1 */
        var playedFraction: Float = 0f
            set(value) {
                val oldCount = playedBarCount()
                field = value.coerceIn(0f, 1f)
                // Only draws again when another bar turns blue
                if (playedBarCount() != oldCount) {
                    invalidate()
                }
            }

        // Same colours as the seek bar under the waveform. They change with the light or dark theme.
        private val unplayedPaint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = themeColor(R.attr.uploadSoundUnplayedColor, Color.GRAY)
            }

        private val playedPaint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                val fallback = ContextCompat.getColor(context, R.color.primaryLightColor)
                color = themeColor(R.attr.uploadSoundPlayedColor, fallback)
            }

        // Bars not read yet: faint dots, so the strip is there from the start
        private val unreadPaint =
            Paint(unplayedPaint).apply { alpha = (alpha * UNREAD_ALPHA).toInt() }

        private fun themeColor(
            attr: Int,
            fallback: Int,
        ): Int = context.obtainStyledAttributes(intArrayOf(attr)).use { it.getColor(0, fallback) }

        /** The colour of the bars that have played, for tests */
        internal val playedColor: Int get() = playedPaint.color

        /** The colour of the bars that have not played yet, for tests */
        internal val unplayedColor: Int get() = unplayedPaint.color

        /** How many bars are blue */
        internal fun playedBarCount(): Int = (playedFraction * bars.size).toInt()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (bars.isEmpty()) {
                return
            }
            val slot = width.toFloat() / bars.size
            val barWidth = slot * (1 - BAR_GAP)
            val middle = height / 2f
            val playedCount = playedBarCount()
            bars.forEachIndexed { index, bar ->
                val isRead = index < readBarCount
                val half = (if (isRead) maxOf(bar, MIN_BAR_HEIGHT) else MIN_BAR_HEIGHT) * height / 2
                val left = index * slot + (slot - barWidth) / 2
                val paint =
                    when {
                        !isRead -> unreadPaint
                        index < playedCount -> playedPaint
                        else -> unplayedPaint
                    }
                val corner = barWidth / 2
                canvas.drawRoundRect(left, middle - half, left + barWidth, middle + half, corner, corner, paint)
            }
        }
    }
