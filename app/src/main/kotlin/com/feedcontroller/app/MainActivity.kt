package com.feedcontroller.app

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.feedcontroller.accessibility.DiagnosticRepository
import com.feedcontroller.classifier.MasteryFeedRanker
import com.feedcontroller.core.model.DwellSignal
import com.feedcontroller.core.model.MasteryLevel
import com.feedcontroller.core.model.MasteryTrack
import com.feedcontroller.core.model.MasteryVideo
import com.feedcontroller.core.model.SavedInsight
import com.feedcontroller.data.MasteryRepository
import com.feedcontroller.data.PreferencesRepository
import com.feedcontroller.data.YouTubeAtomFeedFetcher
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val openFeedSignal = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        PreferencesRepository.init(applicationContext)
        MasteryRepository.init(applicationContext)
        if (intent?.getBooleanExtra("open_focus_feed", false) == true) {
            openFeedSignal.intValue += 1
        }

        setContent {
            MonochromeTheme {
                MasteryFeedRoot(
                    openFeedSignal = openFeedSignal.intValue,
                    onOpenAccessibilitySettings = {
                        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    },
                    onOpenOverlaySettings = {
                        startActivity(
                            Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:$packageName"),
                            ),
                        )
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra("open_focus_feed", false)) {
            openFeedSignal.intValue += 1
        }
    }
}

@Composable
fun MasteryFeedRoot(
    openFeedSignal: Int,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current

    val masteryState by MasteryRepository.state.collectAsStateWithLifecycle()
    val shieldPrefs by PreferencesRepository.preferences.collectAsStateWithLifecycle()
    val shieldStats by PreferencesRepository.stats.collectAsStateWithLifecycle()
    val diagnosticState by DiagnosticRepository.state.collectAsStateWithLifecycle()

    val fetcher = remember { YouTubeAtomFeedFetcher() }
    val ranker = remember { MasteryFeedRanker() }

    var selectedTab by remember { mutableIntStateOf(0) }
    var rawVideos by remember { mutableStateOf<List<MasteryVideo>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var canDrawOverlays by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var showDisclosureDialog by remember { mutableStateOf(false) }
    var insightTargetVideo by remember { mutableStateOf<MasteryVideo?>(null) }
    var fullscreenVideo by remember { mutableStateOf<MasteryVideo?>(null) }

    LaunchedEffect(openFeedSignal) {
        if (openFeedSignal > 0) selectedTab = 0
    }

    // Rotate to landscape cleanly when user enters Fullscreen mode on a video they love
    DisposableEffect(fullscreenVideo) {
        if (fullscreenVideo != null) {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canDrawOverlays = Settings.canDrawOverlays(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(masteryState.activeTrack) {
        isLoading = true
        rawVideos = fetcher.fetchTrackVideos(masteryState.activeTrack)
        isLoading = false
    }

    val sessionQueue = remember(rawVideos, masteryState.activeTrack, masteryState.preferredLevel) {
        ranker.rank(
            candidates = rawVideos,
            preferredLevel = masteryState.preferredLevel,
            watchedVideoIds = masteryState.watchedVideoIds,
            channelAffinities = masteryState.channelAffinities,
            mutedChannelIds = masteryState.mutedChannelIds,
        )
    }

    // Dedicated Fullscreen Landscape Video Mode
    fullscreenVideo?.let { video ->
        BackHandler { fullscreenVideo = null }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            SingleVideoEmbedPlayer(
                videoId = video.videoId,
                isActive = true,
                modifier = Modifier.fillMaxSize(),
            )
            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(16.dp)
                    .clickable { fullscreenVideo = null },
                shape = RoundedCornerShape(20.dp),
                color = Color(0xB30F0F0F),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Exit fullscreen",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                    Text("Exit", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        return
    }

    if (showDisclosureDialog) {
        DisclosureModal(
            onDismiss = { showDisclosureDialog = false },
            onProceed = {
                showDisclosureDialog = false
                onOpenAccessibilitySettings()
            },
        )
    }

    insightTargetVideo?.let { video ->
        SaveInsightModal(
            video = video,
            onDismiss = { insightTargetVideo = null },
            onSave = { note ->
                MasteryRepository.saveInsight(video, note)
                val currentAff = masteryState.channelAffinities[video.channelId] ?: 0.0
                val signal = DwellSignal(video.videoId, video.channelId, dwellSeconds = 0, wasBookmarked = true)
                MasteryRepository.recordDwellAndAffinity(signal, ranker.updateChannelAffinity(currentAff, signal))
                insightTargetVideo = null
            },
        )
    }

    Scaffold(
        containerColor = MonochromeColors.Background,
        bottomBar = {
            Column {
                HorizontalDivider(thickness = 0.5.dp, color = MonochromeColors.Divider)
                NavigationBar(
                    containerColor = MonochromeColors.Background,
                    tonalElevation = 0.dp,
                ) {
                    val itemColors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MonochromeColors.Primary,
                        selectedTextColor = MonochromeColors.Primary,
                        unselectedIconColor = MonochromeColors.TextMuted,
                        unselectedTextColor = MonochromeColors.TextMuted,
                        indicatorColor = Color.Transparent,
                    )
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        icon = { Icon(Icons.Rounded.PlayArrow, contentDescription = "Feed") },
                        label = { Text("Feed", fontSize = 11.sp) },
                        colors = itemColors,
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        icon = { Icon(Icons.AutoMirrored.Rounded.List, contentDescription = "Topics") },
                        label = { Text("Topics", fontSize = 11.sp) },
                        colors = itemColors,
                    )
                    NavigationBarItem(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        icon = { Icon(Icons.Rounded.Star, contentDescription = "Library") },
                        label = { Text("Library", fontSize = 11.sp) },
                        colors = itemColors,
                    )
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MonochromeColors.Background)
                .padding(innerPadding),
        ) {
            when (selectedTab) {
                0 -> FacebookReelsStyleFeedScreen(
                    track = masteryState.activeTrack,
                    level = masteryState.preferredLevel,
                    videos = sessionQueue,
                    hasMutedChannels = masteryState.mutedChannelIds.isNotEmpty(),
                    isLoading = isLoading,
                    onOpenTracks = { selectedTab = 1 },
                    onUnmuteAll = {
                        MasteryRepository.unmuteAllChannels()
                        rawVideos = rawVideos.toList()
                    },
                    onCycleLevel = {
                        val entries = MasteryLevel.entries
                        val next = entries[(masteryState.preferredLevel.ordinal + 1) % entries.size]
                        MasteryRepository.selectLevel(next)
                    },
                    onSaveInsight = { insightTargetVideo = it },
                    onOpenFullscreen = { fullscreenVideo = it },
                    onBoostCreator = { video ->
                        val currentAff = masteryState.channelAffinities[video.channelId] ?: 0.0
                        val signal = DwellSignal(video.videoId, video.channelId, dwellSeconds = 0, wasBoosted = true)
                        MasteryRepository.recordDwellAndAffinity(signal, ranker.updateChannelAffinity(currentAff, signal))
                    },
                    onMuteCreator = { video ->
                        val currentAff = masteryState.channelAffinities[video.channelId] ?: 0.0
                        val signal = DwellSignal(video.videoId, video.channelId, dwellSeconds = 0, wasMuted = true)
                        MasteryRepository.recordDwellAndAffinity(signal, ranker.updateChannelAffinity(currentAff, signal))
                    },
                    onDwellRecorded = { video, dwellSec ->
                        if (dwellSec > 0) {
                            val currentAff = masteryState.channelAffinities[video.channelId] ?: 0.0
                            val signal = DwellSignal(video.videoId, video.channelId, dwellSeconds = dwellSec)
                            MasteryRepository.recordDwellAndAffinity(signal, ranker.updateChannelAffinity(currentAff, signal))
                        }
                    },
                )
                1 -> TracksSelectorScreen(
                    activeTrack = masteryState.activeTrack,
                    watchedCount = masteryState.watchedVideoIds.size,
                    onSelectTrack = { track ->
                        MasteryRepository.selectTrack(track)
                        selectedTab = 0
                    },
                )
                else -> LibraryAndShieldScreen(
                    masteryState = masteryState,
                    isShieldEnabled = shieldPrefs.isShieldEnabled,
                    redirectsSaved = shieldStats.redirectsSaved,
                    isServiceConnected = diagnosticState.isServiceConnected,
                    canDrawOverlays = canDrawOverlays,
                    onRequestAccessibility = { showDisclosureDialog = true },
                    onOpenOverlaySettings = onOpenOverlaySettings,
                )
            }
        }
    }
}

@Composable
private fun FacebookReelsStyleFeedScreen(
    track: MasteryTrack,
    level: MasteryLevel,
    videos: List<MasteryVideo>,
    hasMutedChannels: Boolean,
    isLoading: Boolean,
    onOpenTracks: () -> Unit,
    onUnmuteAll: () -> Unit,
    onCycleLevel: () -> Unit,
    onSaveInsight: (MasteryVideo) -> Unit,
    onOpenFullscreen: (MasteryVideo) -> Unit,
    onBoostCreator: (MasteryVideo) -> Unit,
    onMuteCreator: (MasteryVideo) -> Unit,
    onDwellRecorded: (MasteryVideo, Int) -> Unit,
) {
    val scope = rememberCoroutineScope()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                color = MonochromeColors.Primary,
                strokeWidth = 2.dp,
                modifier = Modifier.align(Alignment.Center),
            )
        } else if (videos.isEmpty()) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "No videos loaded",
                    color = MonochromeColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 17.sp,
                )
                Text(
                    "Check your connection or pick another topic.",
                    color = MonochromeColors.TextSecondary,
                    fontSize = 14.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onOpenTracks) { Text("Topics") }
                    if (hasMutedChannels) {
                        OutlinedButton(onClick = onUnmuteAll) { Text("Unmute all") }
                    }
                }
            }
        } else {
            val pagerState = rememberPagerState(pageCount = { videos.size })

            var activeVideo by remember(videos) { mutableStateOf<MasteryVideo?>(videos.firstOrNull()) }
            var pageEnteredAtMs by remember(videos) { mutableStateOf(SystemClock.elapsedRealtime()) }

            LaunchedEffect(pagerState.settledPage, videos) {
                val settled = pagerState.settledPage
                val currentVideo = videos.getOrNull(settled) ?: return@LaunchedEffect
                val prev = activeVideo
                if (prev != null && prev.videoId != currentVideo.videoId) {
                    val dwellSec = ((SystemClock.elapsedRealtime() - pageEnteredAtMs) / 1000L).toInt()
                    onDwellRecorded(prev, dwellSec)
                    activeVideo = currentVideo
                    pageEnteredAtMs = SystemClock.elapsedRealtime()
                }
            }

            VerticalPager(
                state = pagerState,
                key = { videos[it].videoId },
                modifier = Modifier.fillMaxSize(),
                beyondViewportPageCount = 0,
            ) { page ->
                val video = videos[page]
                val isCurrentPage = pagerState.settledPage == page

                FacebookReelsPage(
                    video = video,
                    isActive = isCurrentPage,
                    onSaveInsight = { onSaveInsight(video) },
                    onOpenFullscreen = { onOpenFullscreen(video) },
                    onBoostCreator = { onBoostCreator(video) },
                    onMuteCreator = {
                        onMuteCreator(video)
                        if (page + 1 < videos.size) {
                            scope.launch { pagerState.animateScrollToPage(page + 1) }
                        }
                    },
                )
            }
        }

        // Top Minimal Reels Header Overlay
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.clickable { onOpenTracks() },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = track.displayName,
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                )
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Switch topic",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }

            NeutralPill(label = level.displayName, onClick = onCycleLevel)
        }
    }
}

/**
 * Facebook Reels-inspired vertical page:
 * - Centered unclipped 16:9 media stage in the middle of the black canvas
 * - Right-side vertical icon rail (Save, Boost, Fullscreen, Mute)
 * - Bottom-left channel avatar, bold channel name, and caption text over a soft gradient scrim
 */
@Composable
private fun FacebookReelsPage(
    video: MasteryVideo,
    isActive: Boolean,
    onSaveInsight: () -> Unit,
    onOpenFullscreen: () -> Unit,
    onBoostCreator: () -> Unit,
    onMuteCreator: () -> Unit,
) {
    var captionExpanded by remember(video.videoId) { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        // 1. Centered Media Player Stage (middle of screen)
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(Color.Black),
        ) {
            SingleVideoEmbedPlayer(
                videoId = video.videoId,
                isActive = isActive,
            )
        }

        // 2. Subtle Bottom Gradient Scrim for Legibility
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(210.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color(0xE6000000)),
                    ),
                ),
        )

        // 3. Bottom-Right Vertical Reels Action Rail (Save / More / Full / Mute)
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 14.dp, bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            ReelsRailAction(
                icon = Icons.Rounded.Star,
                label = "Save",
                onClick = onSaveInsight,
            )
            ReelsRailAction(
                icon = Icons.Rounded.ThumbUp,
                label = "More",
                onClick = onBoostCreator,
            )
            ReelsRailAction(
                icon = Icons.Rounded.Add,
                label = "Full",
                onClick = onOpenFullscreen,
            )
            ReelsRailAction(
                icon = Icons.Rounded.Close,
                label = "Mute",
                onClick = onMuteCreator,
            )
        }

        // 4. Bottom-Left Facebook Reels Channel + Caption Block
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(start = 16.dp, end = 78.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(MonochromeColors.Pill),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = video.channelName.firstOrNull()?.uppercase() ?: "F",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = video.channelName,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0x33FFFFFF),
                ) {
                    Text(
                        text = video.level.displayName,
                        color = Color.White,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }

            Text(
                text = video.title,
                color = Color(0xFFF1F1F1),
                fontSize = 14.sp,
                lineHeight = 20.sp,
                maxLines = if (captionExpanded) 5 else 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable { captionExpanded = !captionExpanded },
            )
        }
    }
}

@Composable
private fun ReelsRailAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier.clickable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(Color(0x66272727)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(22.dp),
            )
        }
        Text(
            text = label,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun TracksSelectorScreen(
    activeTrack: MasteryTrack,
    watchedCount: Int,
    onSelectTrack: (MasteryTrack) -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MonochromeColors.Background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column(
                modifier = Modifier.padding(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "Topics",
                    color = MonochromeColors.TextPrimary,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Choose 1 topic for your session · $watchedCount videos watched",
                    color = MonochromeColors.TextSecondary,
                    fontSize = 14.sp,
                )
            }
        }

        items(MasteryTrack.entries) { track ->
            val selected = track == activeTrack
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectTrack(track) },
                shape = RoundedCornerShape(12.dp),
                color = if (selected) MonochromeColors.Pill else MonochromeColors.Surface,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = track.displayName,
                            color = MonochromeColors.TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = track.tagline,
                            color = MonochromeColors.TextSecondary,
                            fontSize = 13.sp,
                        )
                        Text(
                            text = track.channels.joinToString(" · ") { it.name },
                            color = MonochromeColors.TextMuted,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (selected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Selected",
                            tint = MonochromeColors.Primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryAndShieldScreen(
    masteryState: MasteryRepository.MasteryState,
    isShieldEnabled: Boolean,
    redirectsSaved: Long,
    isServiceConnected: Boolean,
    canDrawOverlays: Boolean,
    onRequestAccessibility: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MonochromeColors.Background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Text(
                text = "Library",
                color = MonochromeColors.TextPrimary,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MonochromeColors.Surface,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp, horizontal = 12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    StatCell("${masteryState.stats.focusMinutes}m", "Focus")
                    StatCell("${masteryState.stats.completionRatePercent}%", "Deep watch")
                    StatCell("${masteryState.savedInsights.size}", "Saved")
                    StatCell("$redirectsSaved", "Redirects")
                }
            }
        }

        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MonochromeColors.Surface,
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Reels & Shorts Redirect",
                                color = MonochromeColors.TextPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Redirects random feeds back to ${masteryState.activeTrack.displayName}.",
                                color = MonochromeColors.TextSecondary,
                                fontSize = 13.sp,
                            )
                        }
                        Switch(
                            checked = isShieldEnabled,
                            onCheckedChange = { PreferencesRepository.setShieldEnabled(it) },
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NeutralPill(
                            label = if (isServiceConnected) "Service active" else "Enable service",
                            onClick = onRequestAccessibility,
                        )
                        NeutralPill(
                            label = if (canDrawOverlays) "Overlay ready" else "Enable overlay",
                            onClick = onOpenOverlaySettings,
                        )
                    }
                }
            }
        }

        item {
            Text(
                text = "Saved notes",
                color = MonochromeColors.TextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }

        if (masteryState.savedInsights.isEmpty()) {
            item {
                Text(
                    text = "Tap Save on any video to keep your key takeaways here.",
                    color = MonochromeColors.TextMuted,
                    fontSize = 14.sp,
                )
            }
        } else {
            items(masteryState.savedInsights, key = { it.id }) { insight ->
                InsightListRow(
                    insight = insight,
                    onDelete = { MasteryRepository.deleteInsight(insight.id) },
                )
                HorizontalDivider(thickness = 0.5.dp, color = MonochromeColors.Divider)
            }
        }
    }
}

@Composable
private fun InsightListRow(insight: SavedInsight, onDelete: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = insight.note,
                color = MonochromeColors.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = "${insight.channelName} · ${insight.videoTitle}",
                color = MonochromeColors.TextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = "Delete note",
            tint = MonochromeColors.TextMuted,
            modifier = Modifier
                .clickable { onDelete() }
                .padding(6.dp)
                .size(18.dp),
        )
    }
}

@Composable
fun NeutralPill(
    label: String,
    emphasized: Boolean = false,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.clickable { onClick() },
        shape = RoundedCornerShape(20.dp),
        color = if (emphasized) MonochromeColors.Primary else MonochromeColors.Pill,
    ) {
        Text(
            text = label,
            color = if (emphasized) MonochromeColors.OnPrimary else MonochromeColors.TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun StatCell(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = MonochromeColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(label, color = MonochromeColors.TextSecondary, fontSize = 12.sp)
    }
}

@Composable
private fun SaveInsightModal(
    video: MasteryVideo,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MonochromeColors.Surface,
        title = { Text("Save note", color = MonochromeColors.TextPrimary, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(video.title, color = MonochromeColors.TextSecondary, fontSize = 13.sp, maxLines = 2)
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Key takeaway (optional)") },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(note) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MonochromeColors.Primary,
                    contentColor = MonochromeColors.OnPrimary,
                ),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun DisclosureModal(
    onDismiss: () -> Unit,
    onProceed: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MonochromeColors.Surface,
        title = { Text("Accessibility disclosure", color = MonochromeColors.TextPrimary) },
        text = {
            Text(
                "FocusFeed uses Android's Accessibility Service solely to detect when you open " +
                    "Instagram Reels, Facebook Reels, or YouTube Shorts so it can offer a 1-tap " +
                    "redirect back to your chosen topic.\n\n" +
                    "• Never performs automated swiping\n" +
                    "• Never reads browsers, passwords, or keystrokes\n" +
                    "• Zero accessibility data leaves your device",
                color = MonochromeColors.TextSecondary,
                fontSize = 13.sp,
            )
        },
        confirmButton = { Button(onClick = onProceed) { Text("Open settings") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
