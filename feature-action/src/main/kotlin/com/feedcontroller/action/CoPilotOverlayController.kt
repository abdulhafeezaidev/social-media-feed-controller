package com.feedcontroller.action

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.feedcontroller.core.model.FilterDecision
import com.feedcontroller.core.model.FilterDecisionType

/**
 * Mindful Feed Co-Pilot floating overlay banner (Option 2).
 *
 * Non-intrusive, Play-safer alternative to blind auto-scrolling:
 * - Appears at the top of the screen ONLY when an off-topic Reel is detected
 * - Lets the user 1-tap Trust Creator, Dismiss (watch anyway), or Pause Filtering
 * - Automatically hides when scrolling to an allowed Reel or leaving Reels
 * - Degrades safely to a no-op if SYSTEM_ALERT_WINDOW permission is not granted
 */
class CoPilotOverlayController(
    private val context: Context,
    private val onTrustCreator: (String) -> Unit,
    private val onPauseFiltering: () -> Unit,
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private var overlayView: View? = null

    fun render(decision: FilterDecision, overlayEnabled: Boolean) {
        mainHandler.post {
            if (!overlayEnabled || decision.type != FilterDecisionType.NUDGE_OFF_TOPIC) {
                hideInternal()
                return@post
            }
            if (!Settings.canDrawOverlays(context)) {
                hideInternal()
                return@post
            }
            showInternal(decision)
        }
    }

    fun hide() {
        mainHandler.post { hideInternal() }
    }

    private fun showInternal(decision: FilterDecision) {
        hideInternal()

        val density = context.resources.displayMetrics.density
        val dp: (Int) -> Int = { value -> (value * density).toInt() }

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.argb(235, 22, 24, 30))
                cornerRadius = dp(16).toFloat()
                setStroke(dp(1), Color.argb(140, 255, 167, 38))
            }
        }

        val titleView = TextView(context).apply {
            text = "Off-Topic Reel Detected"
            setTextColor(Color.rgb(255, 193, 7))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            paint.isFakeBoldText = true
        }

        val reasonView = TextView(context).apply {
            text = decision.reason
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, dp(2), 0, dp(8))
        }

        val buttonRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }

        val creator = decision.creatorHandle
        if (!creator.isNullOrBlank()) {
            buttonRow.addView(
                makeActionButton("Trust $creator", dp) {
                    onTrustCreator(creator)
                    hideInternal()
                }
            )
        }

        buttonRow.addView(
            makeActionButton("Dismiss", dp) {
                hideInternal()
            }
        )

        buttonRow.addView(
            makeActionButton("Pause", dp) {
                onPauseFiltering()
                hideInternal()
            }
        )

        container.addView(titleView)
        container.addView(reasonView)
        container.addView(buttonRow)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(48)
            horizontalMargin = 0.04f
        }

        try {
            windowManager.addView(container, params)
            overlayView = container
        } catch (_: Exception) {
            overlayView = null
        }
    }

    private fun makeActionButton(
        label: String,
        dp: (Int) -> Int,
        onClick: () -> Unit,
    ): Button = Button(context).apply {
        text = label
        isAllCaps = false
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        setTextColor(Color.WHITE)
        minHeight = dp(32)
        minimumHeight = dp(32)
        setPadding(dp(10), dp(4), dp(10), dp(4))
        background = GradientDrawable().apply {
            setColor(Color.argb(70, 255, 255, 255))
            cornerRadius = dp(10).toFloat()
        }
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply {
            marginStart = dp(6)
        }
        setOnClickListener { onClick() }
    }

    private fun hideInternal() {
        val current = overlayView ?: return
        try {
            windowManager.removeView(current)
        } catch (_: Exception) {
            // View was already detached
        } finally {
            overlayView = null
        }
    }
}
