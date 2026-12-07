package com.feedcontroller.app

import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView

/**
 * Native hardware-accelerated YouTube player using standard automatic initialization
 * (the official Jetpack Compose pattern for android-youtube-player 12.x).
 *
 * - Renders loading indicator until video stream is ready
 * - Surfaces clear fallback ("Open in YouTube") if a specific video disables embedding
 * - Releases cleanly when swiped off-screen or when Activity pauses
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
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            Text("Swipe to play", color = MonochromeColors.TextMuted, fontSize = 13.sp)
        }
        return
    }

    val safeId = remember(videoId) { videoId.replace(Regex("[^A-Za-z0-9_-]"), "") }
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current

    key(safeId) {
        var playerReady by remember { mutableStateOf(false) }
        var playerError by remember { mutableStateOf<String?>(null) }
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

        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val playerView = YouTubePlayerView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        enableAutomaticInitialization = true
                        enableBackgroundPlayback(false)
                    }
                    lifecycleOwner.lifecycle.addObserver(playerView)

                    playerView.addYouTubePlayerListener(
                        object : AbstractYouTubePlayerListener() {
                            override fun onReady(youTubePlayer: YouTubePlayer) {
                                playerReady = true
                                playerError = null
                                youTubePlayer.loadVideo(safeId, 0f)
                            }

                            override fun onError(
                                youTubePlayer: YouTubePlayer,
                                error: PlayerConstants.PlayerError,
                            ) {
                                playerReady = true
                                playerError = when (error) {
                                    PlayerConstants.PlayerError.VIDEO_NOT_PLAYABLE_IN_EMBEDDED_PLAYER ->
                                        "Creator disabled embedded playback"
                                    else -> "Playback error (${error.name})"
                                }
                            }
                        },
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

            if (!playerReady && playerError == null) {
                CircularProgressIndicator(
                    color = MonochromeColors.Primary,
                    strokeWidth = 2.dp,
                )
            }

            playerError?.let { err ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xE60F0F0F))
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(err, color = MonochromeColors.TextSecondary, fontSize = 13.sp)
                    Box(modifier = Modifier.padding(top = 12.dp)) {
                        NeutralPill(label = "Open in YouTube ↗", emphasized = true) {
                            val intent = Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("https://www.youtube.com/watch?v=$safeId"),
                            )
                            context.startActivity(intent)
                        }
                    }
                }
            }
        }
    }
}
