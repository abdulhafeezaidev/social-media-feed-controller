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
import com.feedcontroller.core.model.FilterActionMode
import com.feedcontroller.core.model.FilterDecision
import com.feedcontroller.core.model.FilterDecisionType

/**
 * Mindful Feed Co-Pilot overlay controller supporting 3 modes:
 * 1. BANNER_ONLY: Non-intrusive top pill
 * 2. FOCUS_CURTAIN: Full-screen opaque dark shield covering the off-topic video with 1-tap Skip / Watch Anyway
 * 3. AUTO_SKIP_CURTAIN: Instant shield while auto-skipping (<1s) + Circuit-Breaker recovery view
 */
class CoPilotOverlayController(
    private val context: Context,
    private val onRequestSkip: () -> Unit,
    private val onTrustCreator: (String) -> Unit,
    private val onPauseFiltering: () -> Unit,
    private val onResumeAutoSkip: () -> Unit,
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private var overlayView: View? = null
    private var autoHideRunnable: Runnable? = null

    fun render(
        decision: FilterDecision,
        overlayEnabled: Boolean,
        actionMode: FilterActionMode,
        isAutoSkipping: Boolean = false,
        isCircuitBreakerTripped: Boolean = false,
    ) {
        mainHandler.post {
            cancelPendingAutoHide()
            if (!overlayEnabled || decision.type != FilterDecisionType.NUDGE_OFF_TOPIC) {
                hideInternal()
                return@post
            }
            if (!Settings.canDrawOverlays(context)) {
                hideInternal()
                return@post
            }

            when {
                isCircuitBreakerTripped -> showCurtainInternal(
                    title = "Auto-Skip Paused (Safety Limit)",
                    subtitle = "Consecutive off-topic skip limit reached.\nTap Resume or adjust limit in Filter tab.\n${decision.reason}",
                    decision = decision,
                    isAutoSkipping = false,
                    isCircuitBreaker = true,
                )
                actionMode == FilterActionMode.BANNER_ONLY -> showBannerInternal(decision)
                actionMode == FilterActionMode.AUTO_SKIP_CURTAIN && isAutoSkipping -> {
                    showCurtainInternal(
                        title = "Skipping Off-Topic Video...",
                        subtitle = "${decision.reason}\nTraining your feed algorithm (<1s dwell)",
                        decision = decision,
                        isAutoSkipping = true,
                        isCircuitBreaker = false,
                    )
                    val hideTask = Runnable { hideInternal() }
                    autoHideRunnable = hideTask
                    mainHandler.postDelayed(hideTask, AUTO_SKIP_CURTAIN_HOLD_MS)
                }
                else -> showCurtainInternal(
                    title = "Off-Topic Video Shielded",
                    subtitle = decision.reason,
                    decision = decision,
                    isAutoSkipping = false,
                    isCircuitBreaker = false,
                )
            }
        }
    }

    fun hide() {
        mainHandler.post {
            cancelPendingAutoHide()
            hideInternal()
        }
    }

    private fun showBannerInternal(decision: FilterDecision) {
        hideInternal()

        val density = context.resources.displayMetrics.density
        val dp: (Int) -> Int = { value -> (value * density).toInt() }

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.argb(238, 22, 24, 30))
                cornerRadius = dp(16).toFloat()
                setStroke(dp(1), Color.argb(150, 255, 167, 38))
            }
        }

        val titleView = TextView(context).apply {
            text = "Off-Topic Video Detected"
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

        buttonRow.addView(
            makeActionButton("Skip", dp, highlight = true) {
                hideInternal()
                onRequestSkip()
            },
        )

        val creator = decision.creatorHandle
        if (!creator.isNullOrBlank()) {
            buttonRow.addView(
                makeActionButton("Trust $creator", dp) {
                    onTrustCreator(creator)
                    hideInternal()
                },
            )
        }

        buttonRow.addView(makeActionButton("Dismiss", dp) { hideInternal() })
        buttonRow.addView(
            makeActionButton("Pause", dp) {
                onPauseFiltering()
                hideInternal()
            },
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

        attachOverlay(container, params)
    }

    private fun showCurtainInternal(
        title: String,
        subtitle: String,
        decision: FilterDecision,
        isAutoSkipping: Boolean,
        isCircuitBreaker: Boolean,
    ) {
        hideInternal()

        val density = context.resources.displayMetrics.density
        val dp: (Int) -> Int = { value -> (value * density).toInt() }

        val rootBackdrop = FrameLayout(context).apply {
            // Nearly opaque dark shield so the user cannot visually get hooked by the off-topic video
            setBackgroundColor(Color.argb(246, 12, 14, 20))
        }

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(24), dp(24), dp(24))
            background = GradientDrawable().apply {
                setColor(Color.argb(255, 24, 28, 38))
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), Color.argb(130, 120, 144, 255))
            }
        }

        val badge = TextView(context).apply {
            text = "MINDFUL FEED CO-PILOT"
            setTextColor(Color.rgb(138, 180, 248))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            paint.isFakeBoldText = true
            setPadding(0, 0, 0, dp(8))
        }

        val titleView = TextView(context).apply {
            text = title
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            paint.isFakeBoldText = true
            gravity = Gravity.CENTER
        }

        val subtitleView = TextView(context).apply {
            text = subtitle
            setTextColor(Color.argb(210, 220, 226, 240))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(20))
        }

        card.addView(badge)
        card.addView(titleView)
        card.addView(subtitleView)

        if (!isAutoSkipping) {
            val primaryRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }

            if (isCircuitBreaker) {
                primaryRow.addView(
                    makeActionButton("Resume Auto-Skip", dp, highlight = true) {
                        onResumeAutoSkip()
                        hideInternal()
                        onRequestSkip()
                    },
                )
            } else {
                primaryRow.addView(
                    makeActionButton("Skip Video", dp, highlight = true) {
                        hideInternal()
                        onRequestSkip()
                    },
                )
            }

            primaryRow.addView(
                makeActionButton("Watch Anyway", dp) {
                    hideInternal()
                },
            )
            card.addView(primaryRow)

            val secondaryRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(0, dp(10), 0, 0)
            }

            val creator = decision.creatorHandle
            if (!creator.isNullOrBlank()) {
                secondaryRow.addView(
                    makeActionButton("Trust $creator", dp) {
                        onTrustCreator(creator)
                        hideInternal()
                    },
                )
            }

            secondaryRow.addView(
                makeActionButton("Pause Filter", dp) {
                    onPauseFiltering()
                    hideInternal()
                },
            )
            card.addView(secondaryRow)
        }

        val cardParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER,
        ).apply {
            marginStart = dp(24)
            marginEnd = dp(24)
        }
        rootBackdrop.addView(card, cardParams)

        // When auto-skipping, let touches pass through so our own dispatchGesture swipe reaches the feed!
        val flags = if (isAutoSkipping) {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT,
        )

        attachOverlay(rootBackdrop, params)
    }

    private fun attachOverlay(view: View, params: WindowManager.LayoutParams) {
        try {
            windowManager.addView(view, params)
            overlayView = view
        } catch (_: Exception) {
            overlayView = null
        }
    }

    private fun makeActionButton(
        label: String,
        dp: (Int) -> Int,
        highlight: Boolean = false,
        onClick: () -> Unit,
    ): Button = Button(context).apply {
        text = label
        isAllCaps = false
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        setTextColor(if (highlight) Color.rgb(16, 20, 28) else Color.WHITE)
        minHeight = dp(38)
        minimumHeight = dp(38)
        setPadding(dp(14), dp(6), dp(14), dp(6))
        background = GradientDrawable().apply {
            setColor(if (highlight) Color.rgb(138, 180, 248) else Color.argb(65, 255, 255, 255))
            cornerRadius = dp(12).toFloat()
        }
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply {
            marginStart = dp(6)
            marginEnd = dp(6)
        }
        setOnClickListener { onClick() }
    }

    private fun cancelPendingAutoHide() {
        autoHideRunnable?.let { mainHandler.removeCallbacks(it) }
        autoHideRunnable = null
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

    companion object {
        private const val AUTO_SKIP_CURTAIN_HOLD_MS = 750L
    }
}
