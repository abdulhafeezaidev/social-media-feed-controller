package com.feedcontroller.app

import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.options.IFramePlayerOptions
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView

/**
 * Native hardware-accelerated YouTube player powered by android-youtube-player.
 * - Unclipped full-width video surface (eliminates the black-screen / audio-only compositor bug)
 * - Mounts ONLY on the currently active VerticalPager page and releases cleanly on swipe/exit
 * - Tied directly to Android Lifecycle so background audio never leaks
 */
@Composable
fun SingleVideoEmbedPlayer(
    videoId: String,
    isActive: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!isActive) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(MonochromeColors.Background),
            contentAlignment = Alignment.Center,
        ) {
            Text("Swipe to play", color = MonochromeColors.TextMuted, fontSize = 13.sp)
        }
        return
    }

    val safeId = remember(videoId) { videoId.replace(Regex("[^A-Za-z0-9_-]"), "") }
    val lifecycleOwner = LocalLifecycleOwner.current

    key(safeId) {
        var playerViewRef: YouTubePlayerView? = remember { null }

        DisposableEffect(lifecycleOwner) {
            onDispose {
                playerViewRef?.let { view ->
                    lifecycleOwner.lifecycle.removeObserver(view)
                    view.release()
                }
                playerViewRef = null
            }
        }

        AndroidView(
            modifier = modifier
                .fillMaxSize()
                .background(MonochromeColors.Background),
            factory = { ctx ->
                val playerView = YouTubePlayerView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    enableAutomaticInitialization = false
                }
                lifecycleOwner.lifecycle.addObserver(playerView)

                val options = IFramePlayerOptions.Builder()
                    .controls(1)
                    .rel(0)
                    .ivLoadPolicy(3)
                    .build()

                playerView.initialize(
                    object : AbstractYouTubePlayerListener() {
                        override fun onReady(youTubePlayer: YouTubePlayer) {
                            youTubePlayer.loadVideo(safeId, 0f)
                        }
                    },
                    options,
                )

                playerViewRef = playerView
                playerView
            },
            onRelease = { view ->
                lifecycleOwner.lifecycle.removeObserver(view)
                view.release()
                playerViewRef = null
            },
        )
    }
}
