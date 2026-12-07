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
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.feedcontroller.core.model.FeedPlatform

/**
 * Lightweight, Play-compliant Focus Redirect Shield (v1.0.0).
 *
 * Hardened against WindowManager leaks & stuck overlays:
 * - Synchronous destroy() cancels all pending handler callbacks and removes any attached view
 * - Exposes isShowing() so the service avoids redundant tree walks and auto-hides on Home/app switch
 */
class CoPilotOverlayController(
    private val context: Context,
    private val onJumpToFocusFeed: () -> Unit,
    private val onTakeTwoMinBreak: () -> Unit,
    private val onPauseShield: () -> Unit,
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    @Volatile
    private var isDestroyed = false

    @Volatile
    private var overlayView: View? = null

    private var currentlyShowingForTopic: String? = null

    fun isShowing(): Boolean = overlayView != null

    fun showRedirectShield(platform: FeedPlatform, activeTopicTitle: String) {
        if (isDestroyed) return
        mainHandler.post {
            if (isDestroyed) return@post
            if (!Settings.canDrawOverlays(context)) {
                hideInternal()
                return@post
            }
            if (overlayView != null && currentlyShowingForTopic == activeTopicTitle) return@post
            showInternal(platform, activeTopicTitle)
        }
    }

    fun hide() {
        mainHandler.post { hideInternal() }
    }

    fun destroy() {
        isDestroyed = true
        mainHandler.removeCallbacksAndMessages(null)
        if (Looper.myLooper() == Looper.getMainLooper()) {
            hideInternal()
        } else {
            mainHandler.post { hideInternal() }
        }
    }

    private fun showInternal(platform: FeedPlatform, activeTopicTitle: String) {
        hideInternal()
        if (isDestroyed) return

        val density = context.resources.displayMetrics.density
        val dp: (Int) -> Int = { value -> (value * density).toInt() }

        val rootBackdrop = FrameLayout(context).apply {
            setBackgroundColor(Color.argb(246, 11, 14, 21))
        }

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(28), dp(24), dp(24))
            background = GradientDrawable().apply {
                setColor(Color.argb(255, 22, 27, 38))
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), Color.argb(140, 129, 178, 255))
            }
        }

        val badge = TextView(context).apply {
            text = "DOPAMINE SYNC SHIELD · ${platform.displayName.uppercase()}"
            setTextColor(Color.rgb(138, 180, 248))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            paint.isFakeBoldText = true
            setPadding(0, 0, 0, dp(10))
        }

        val titleView = TextView(context).apply {
            text = "Protect Your Focus"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            paint.isFakeBoldText = true
            gravity = Gravity.CENTER
        }

        val subtitleView = TextView(context).apply {
            text = "Random feeds scatter your dopamine.\nJump back to your 1-topic feed:\n\n\"$activeTopicTitle\""
            setTextColor(Color.argb(215, 220, 228, 244))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, dp(22))
        }

        val primaryBtn = makeActionButton(
            label = "Open $activeTopicTitle Feed",
            dp = dp,
            highlight = true,
            fullWidth = true,
        ) {
            hideInternal()
            onJumpToFocusFeed()
        }

        val secondaryRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, 0)
        }

        secondaryRow.addView(
            makeActionButton("2-Min Break", dp) {
                hideInternal()
                onTakeTwoMinBreak()
            },
        )

        secondaryRow.addView(
            makeActionButton("Pause Shield", dp) {
                hideInternal()
                onPauseShield()
            },
        )

        card.addView(badge)
        card.addView(titleView)
        card.addView(subtitleView)
        card.addView(primaryBtn)
        card.addView(secondaryRow)

        val cardParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER,
        ).apply {
            marginStart = dp(24)
            marginEnd = dp(24)
        }
        rootBackdrop.addView(card, cardParams)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        )

        try {
            windowManager.addView(rootBackdrop, params)
            overlayView = rootBackdrop
            currentlyShowingForTopic = activeTopicTitle
        } catch (_: Exception) {
            overlayView = null
            currentlyShowingForTopic = null
        }
    }

    private fun makeActionButton(
        label: String,
        dp: (Int) -> Int,
        highlight: Boolean = false,
        fullWidth: Boolean = false,
        onClick: () -> Unit,
    ): Button = Button(context).apply {
        text = label
        isAllCaps = false
        setTextSize(TypedValue.COMPLEX_UNIT_SP, if (highlight) 15f else 13f)
        setTextColor(if (highlight) Color.rgb(14, 18, 26) else Color.WHITE)
        minHeight = dp(44)
        minimumHeight = dp(44)
        setPadding(dp(16), dp(8), dp(16), dp(8))
        background = GradientDrawable().apply {
            setColor(if (highlight) Color.rgb(138, 180, 248) else Color.argb(60, 255, 255, 255))
            cornerRadius = dp(14).toFloat()
        }
        layoutParams = LinearLayout.LayoutParams(
            if (fullWidth) LinearLayout.LayoutParams.MATCH_PARENT else LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply {
            if (!fullWidth) {
                marginStart = dp(6)
                marginEnd = dp(6)
            }
        }
        setOnClickListener { onClick() }
    }

    private fun hideInternal() {
        val current = overlayView ?: return
        try {
            windowManager.removeView(current)
        } catch (_: Exception) {
            // Already detached
        } finally {
            overlayView = null
            currentlyShowingForTopic = null
        }
    }
}
