package com.feedcontroller.app

import android.content.Intent
import android.net.Uri
import android.util.Log
import android.view.ViewGroup
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.options.IFramePlayerOptions
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView
import kotlinx.coroutines.delay

/**
 * Custom-skinned native video player using android-youtube-player 13.0.0 with controls(0).
 *
 * - Hides YouTube's built-in red bar, title bar, and duplicate settings chrome
 * - Intercepts taps cleanly with our own monochrome Play/Pause, -10s/+10s seek,
 *   thin white scrubber bar, playback speed (1x/1.25x/1.5x/2x), and Mute controls
 * - Auto-hides controls after 2.5s while playing for an uncluttered cinematic canvas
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
        var isPlaying by remember { mutableStateOf(false) }
        var isEnded by remember { mutableStateOf(false) }
        var hasVideoRevealed by remember { mutableStateOf(false) }
        var isMuted by remember { mutableStateOf(false) }
        var currentSec by remember { mutableFloatStateOf(0f) }
        var durationSec by remember { mutableFloatStateOf(0f) }
        var speedIndex by remember { mutableIntStateOf(0) }
        var showControls by remember { mutableStateOf(false) }
        var playerError by remember { mutableStateOf<String?>(null) }

        var playerRef by remember { mutableStateOf<YouTubePlayer?>(null) }
        var playerViewRef: YouTubePlayerView? = remember { null }

        val speeds = remember {
            listOf(
                PlayerConstants.PlaybackRate.RATE_1 to "1x",
                PlayerConstants.PlaybackRate.RATE_1_25 to "1.25x",
                PlayerConstants.PlaybackRate.RATE_1_5 to "1.5x",
                PlayerConstants.PlaybackRate.RATE_2 to "2x",
            )
        }

        // Reveal the video smoothly ONLY after actual playback has started (hides the initial 1-2s YouTube splash)
        LaunchedEffect(isPlaying) {
            if (isPlaying && !hasVideoRevealed) {
                delay(450L)
                hasVideoRevealed = true
            }
        }

        // Auto-hide custom controls after 2.5s while playing
        LaunchedEffect(showControls, isPlaying) {
            if (showControls && isPlaying) {
                delay(2_500L)
                showControls = false
            }
        }

        DisposableEffect(lifecycleOwner) {
            onDispose {
                playerRef = null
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
            // 1. Chromeless YouTubePlayerView (controls = 0)
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val playerView = YouTubePlayerView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        enableAutomaticInitialization = false
                        enableBackgroundPlayback(false)
                    }
                    lifecycleOwner.lifecycle.addObserver(playerView)

                    val options = IFramePlayerOptions.Builder(ctx)
                        .controls(0)
                        .rel(0)
                        .ivLoadPolicy(3)
                        .ccLoadPolicy(0)
                        .autoplay(1)
                        .build()

                    playerView.initialize(
                        object : AbstractYouTubePlayerListener() {
                            override fun onReady(youTubePlayer: YouTubePlayer) {
                                Log.d("FocusPlayer", "onReady videoId=$safeId")
                                playerRef = youTubePlayer
                                playerReady = true
                                playerError = null
                                youTubePlayer.loadVideo(safeId, 0f)
                            }

                            override fun onStateChange(
                                youTubePlayer: YouTubePlayer,
                                state: PlayerConstants.PlayerState,
                            ) {
                                Log.d("FocusPlayer", "state=$state videoId=$safeId")
                                when (state) {
                                    PlayerConstants.PlayerState.PLAYING -> {
                                        playerReady = true
                                        isPlaying = true
                                        isEnded = false
                                    }
                                    PlayerConstants.PlayerState.PAUSED -> {
                                        playerReady = true
                                        isPlaying = false
                                        showControls = true
                                    }
                                    PlayerConstants.PlayerState.ENDED -> {
                                        playerReady = true
                                        isPlaying = false
                                        isEnded = true
                                        showControls = true
                                    }
                                    PlayerConstants.PlayerState.BUFFERING -> {
                                        playerReady = true
                                    }
                                    else -> Unit
                                }
                            }

                            override fun onCurrentSecond(youTubePlayer: YouTubePlayer, second: Float) {
                                currentSec = second
                            }

                            override fun onVideoDuration(youTubePlayer: YouTubePlayer, duration: Float) {
                                durationSec = duration
                            }

                            override fun onError(
                                youTubePlayer: YouTubePlayer,
                                error: PlayerConstants.PlayerError,
                            ) {
                                Log.w("FocusPlayer", "onError=$error videoId=$safeId")
                                playerReady = true
                                playerError = when (error) {
                                    PlayerConstants.PlayerError.VIDEO_NOT_PLAYABLE_IN_EMBEDDED_PLAYER ->
                                        "Creator disabled embedded playback"
                                    else -> "Playback error (${error.name})"
                                }
                            }
                        },
                        true,
                        options,
                        safeId,
                    )

                    playerViewRef = playerView
                    playerView
                },
                onRelease = { view ->
                    playerRef = null
                    lifecycleOwner.lifecycle.removeObserver(view)
                    view.release()
                    playerViewRef = null
                },
            )

            // 2. Full-surface touch shield so tapping NEVER opens YouTube's built-in title/logo/links
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        if (hasVideoRevealed) {
                            showControls = !showControls
                        }
                    },
            )

            // 3. Minimal thin white progress line at bottom even when controls are hidden
            if (hasVideoRevealed && !showControls && durationSec > 0f) {
                val fraction = (currentSec / durationSec).coerceIn(0f, 1f)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(Color(0x33FFFFFF)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .height(2.dp)
                            .background(Color.White),
                    )
                }
            }

            // 4. Our Own Sleek Monochrome Controls Overlay
            // When paused or ended, uses an opaque dark curtain to completely cover YouTube's
            // "More videos" shelf and pause chrome.
            AnimatedVisibility(
                visible = hasVideoRevealed && (showControls || !isPlaying) && playerError == null,
                enter = fadeIn(tween(120)),
                exit = fadeOut(tween(180)),
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            if (!isPlaying) {
                                Brush.verticalGradient(
                                    colors = listOf(Color(0xFA0F0F0F), Color(0xFA0F0F0F)),
                                )
                            } else {
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0x73000000),
                                        Color(0x4D000000),
                                        Color(0xB3000000),
                                    ),
                                )
                            },
                        ),
                ) {
                    // Top-right: Our own Speed & Mute controls (zero duplicate YouTube menus)
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MiniControlPill(label = speeds[speedIndex].second) {
                            val nextIdx = (speedIndex + 1) % speeds.size
                            speedIndex = nextIdx
                            playerRef?.setPlaybackRate(speeds[nextIdx].first)
                        }
                        MiniControlPill(label = if (isMuted) "Muted" else "Sound") {
                            isMuted = !isMuted
                            if (isMuted) playerRef?.mute() else playerRef?.unMute()
                        }
                    }

                    // Center: -10s · Play/Pause · +10s
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MiniControlPill(label = "-10s") {
                            val target = (currentSec - 10f).coerceAtLeast(0f)
                            playerRef?.seekTo(target)
                            currentSec = target
                        }

                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(Color(0xCCFFFFFF))
                                .clickable {
                                    if (isPlaying) {
                                        playerRef?.pause()
                                    } else {
                                        if (isEnded) {
                                            playerRef?.seekTo(0f)
                                            currentSec = 0f
                                            isEnded = false
                                        }
                                        playerRef?.play()
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isPlaying) {
                                // Clean monochrome pause bars
                                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(width = 4.dp, height = 18.dp)
                                            .background(Color.Black, RoundedCornerShape(2.dp)),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(width = 4.dp, height = 18.dp)
                                            .background(Color.Black, RoundedCornerShape(2.dp)),
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Play",
                                    tint = Color.Black,
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                        }

                        MiniControlPill(label = "+10s") {
                            val target = (currentSec + 10f).coerceAtMost(durationSec.coerceAtLeast(currentSec + 10f))
                            playerRef?.seekTo(target)
                            currentSec = target
                        }
                    }

                    // Bottom: Monochrome Scrubber + Timecode
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = formatSeconds(currentSec),
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = formatSeconds(durationSec),
                                color = MonochromeColors.TextSecondary,
                                fontSize = 11.sp,
                            )
                        }
                        if (durationSec > 0f) {
                            Slider(
                                value = currentSec.coerceIn(0f, durationSec),
                                onValueChange = { next ->
                                    currentSec = next
                                    playerRef?.seekTo(next)
                                },
                                valueRange = 0f..durationSec,
                                colors = SliderDefaults.colors(
                                    thumbColor = Color.White,
                                    activeTrackColor = Color.White,
                                    inactiveTrackColor = Color(0x4DFFFFFF),
                                ),
                                modifier = Modifier.height(26.dp),
                            )
                        }
                    }
                }
            }

            // 5. Seamless black curtain covering the initial 1-2s embed splash until playback starts
            AnimatedVisibility(
                visible = !hasVideoRevealed && playerError == null,
                enter = fadeIn(tween(100)),
                exit = fadeOut(tween(260)),
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        color = MonochromeColors.Primary,
                        strokeWidth = 2.dp,
                    )
                }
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
                    Spacer(modifier = Modifier.height(12.dp))
                    NeutralPill(label = "Open Externally ↗", emphasized = true) {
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

@Composable
private fun MiniControlPill(label: String, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.clickable { onClick() },
        shape = RoundedCornerShape(14.dp),
        color = Color(0x991C1C1E),
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

private fun formatSeconds(sec: Float): String {
    val total = sec.toInt().coerceAtLeast(0)
    val mins = total / 60
    val rem = total % 60
    return "%d:%02d".format(mins, rem)
}
