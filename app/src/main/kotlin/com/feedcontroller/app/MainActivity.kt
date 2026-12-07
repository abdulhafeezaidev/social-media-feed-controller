package com.feedcontroller.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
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
            ObsidianTheme {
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

    LaunchedEffect(openFeedSignal) {
        if (openFeedSignal > 0) selectedTab = 0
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

    // Fetch official YouTube Atom feeds for the active Mastery Track
    LaunchedEffect(masteryState.activeTrack) {
        isLoading = true
        rawVideos = fetcher.fetchTrackVideos(masteryState.activeTrack)
        isLoading = false
    }

    // Compute a STABLE session queue when track, level, or rawVideos changes — never yank the
    // currently playing video mid-watch when dwell/affinity/bookmarks update!
    val sessionQueue = remember(rawVideos, masteryState.activeTrack, masteryState.preferredLevel) {
        ranker.rank(
            candidates = rawVideos,
            preferredLevel = masteryState.preferredLevel,
            watchedVideoIds = masteryState.watchedVideoIds,
            channelAffinities = masteryState.channelAffinities,
            mutedChannelIds = masteryState.mutedChannelIds,
        )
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
                // Pass dwellSeconds = 0 so bookmarking never fabricates watch time or prematurely marks watched
                val signal = DwellSignal(video.videoId, video.channelId, dwellSeconds = 0, wasBookmarked = true)
                MasteryRepository.recordDwellAndAffinity(signal, ranker.updateChannelAffinity(currentAff, signal))
                insightTargetVideo = null
            },
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianColors.Canvas),
    ) {
        // Main full-bleed content
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 78.dp),
        ) {
            when (selectedTab) {
                0 -> VerticalMasteryFeedScreen(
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
                else -> VaultAndShieldScreen(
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

        // Floating OLED Glass Bottom Dock
        FloatingObsidianDock(
            selectedTab = selectedTab,
            onSelectTab = { selectedTab = it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun VerticalMasteryFeedScreen(
    track: MasteryTrack,
    level: MasteryLevel,
    videos: List<MasteryVideo>,
    hasMutedChannels: Boolean,
    isLoading: Boolean,
    onOpenTracks: () -> Unit,
    onUnmuteAll: () -> Unit,
    onCycleLevel: () -> Unit,
    onSaveInsight: (MasteryVideo) -> Unit,
    onBoostCreator: (MasteryVideo) -> Unit,
    onMuteCreator: (MasteryVideo) -> Unit,
    onDwellRecorded: (MasteryVideo, Int) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val trackAccent = Color(track.accentHex)

    Box(modifier = Modifier.fillMaxSize()) {
        if (isLoading) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CircularProgressIndicator(color = trackAccent, strokeWidth = 2.dp)
                Text(
                    text = "Ranking ${track.displayName} stream...",
                    color = ObsidianColors.TextSecondary,
                    fontSize = 13.sp,
                )
            }
        } else if (videos.isEmpty()) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("No Videos Available", color = ObsidianColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text(
                    "Check internet connection, switch tracks, or unmute muted creators.",
                    color = ObsidianColors.TextSecondary,
                    fontSize = 13.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onOpenTracks) { Text("Switch Track") }
                    if (hasMutedChannels) {
                        OutlinedButton(onClick = onUnmuteAll) { Text("Unmute Creators") }
                    }
                }
            }
        } else {
            val pagerState = rememberPagerState(pageCount = { videos.size })

            // Attribute dwell time strictly by video identity (never by fragile index)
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

                MasteryVideoPage(
                    video = video,
                    index = page,
                    total = videos.size,
                    trackAccent = trackAccent,
                    isActive = isCurrentPage,
                    onSaveInsight = { onSaveInsight(video) },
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

        // Top Floating Glass HUD (Track Pill + Mastery Depth Pill)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassPill(
                onClick = onOpenTracks,
                borderColor = trackAccent.copy(alpha = 0.45f),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(trackAccent),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = track.displayName,
                    color = ObsidianColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            GlassPill(onClick = onCycleLevel) {
                Text(
                    text = level.displayName,
                    color = ObsidianColors.TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun MasteryVideoPage(
    video: MasteryVideo,
    index: Int,
    total: Int,
    trackAccent: Color,
    isActive: Boolean,
    onSaveInsight: () -> Unit,
    onBoostCreator: () -> Unit,
    onMuteCreator: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianColors.Canvas)
            .statusBarsPadding()
            .padding(top = 56.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Center Immersive Single-Video Player Stage
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .aspectRatio(16f / 9f),
                shape = RoundedCornerShape(20.dp),
                color = ObsidianColors.SurfaceElevated,
                border = BorderStroke(1.dp, ObsidianColors.Hairline),
            ) {
                SingleVideoEmbedPlayer(
                    videoId = video.videoId,
                    isActive = isActive,
                )
            }
        }

        // Bottom Glass Metadata & Action Bar
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = RoundedCornerShape(20.dp),
            color = ObsidianColors.SurfaceElevated,
            border = BorderStroke(1.dp, ObsidianColors.Hairline),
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
                    Text(
                        text = video.rankReason.uppercase(),
                        color = trackAccent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp,
                    )
                    Text(
                        text = "${index + 1} / $total",
                        color = ObsidianColors.TextMuted,
                        fontSize = 11.sp,
                    )
                }

                Text(
                    text = video.title,
                    color = ObsidianColors.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 21.sp,
                )

                Text(
                    text = video.channelName,
                    color = ObsidianColors.TextSecondary,
                    fontSize = 13.sp,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ActionChipButton(
                        label = "Save Insight",
                        accent = ObsidianColors.AccentEmerald,
                        modifier = Modifier.weight(1f),
                        onClick = onSaveInsight,
                    )
                    ActionChipButton(
                        label = "More Like This",
                        accent = trackAccent,
                        modifier = Modifier.weight(1f),
                        onClick = onBoostCreator,
                    )
                    ActionChipButton(
                        label = "Mute",
                        accent = ObsidianColors.TextSecondary,
                        onClick = onMuteCreator,
                    )
                }
            }
        }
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
            .statusBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "MASTERY TRACKS",
                    color = ObsidianColors.AccentPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                )
                Text(
                    text = "Lock 1 Topic",
                    color = ObsidianColors.TextPrimary,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Vetted creators only · Zero clickbait · $watchedCount videos mastered",
                    color = ObsidianColors.TextSecondary,
                    fontSize = 13.sp,
                )
                Spacer(modifier = Modifier.height(6.dp))
            }
        }

        items(MasteryTrack.entries) { track ->
            val selected = track == activeTrack
            val accent = Color(track.accentHex)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectTrack(track) },
                shape = RoundedCornerShape(18.dp),
                color = if (selected) accent.copy(alpha = 0.12f) else ObsidianColors.SurfaceElevated,
                border = BorderStroke(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) accent else ObsidianColors.Hairline,
                ),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(accent),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = track.displayName,
                                color = ObsidianColors.TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Text(
                            text = track.tagline,
                            color = ObsidianColors.TextSecondary,
                            fontSize = 13.sp,
                        )
                        Text(
                            text = track.channels.joinToString(" · ") { it.name },
                            color = ObsidianColors.TextMuted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (selected) {
                        Text(
                            text = "ACTIVE",
                            color = accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VaultAndShieldScreen(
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
            .statusBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text(
                text = "INSIGHTS VAULT",
                color = ObsidianColors.AccentEmerald,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
            )
            Text(
                text = "Your Mastery Telemetry",
                color = ObsidianColors.TextPrimary,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        // Behavioral Telemetry Grid
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = ObsidianColors.SurfaceElevated,
                border = BorderStroke(1.dp, ObsidianColors.Hairline),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    StatCell("${masteryState.stats.focusMinutes}m", "Focus Time")
                    StatCell("${masteryState.stats.completionRatePercent}%", "Deep Watch")
                    StatCell("${masteryState.savedInsights.size}", "Insights")
                    StatCell("$redirectsSaved", "Redirects")
                }
            }
        }

        // Compact Dopamine Shield Card
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = ObsidianColors.SurfaceElevated,
                border = BorderStroke(1.dp, ObsidianColors.Hairline),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Reels & Shorts Redirect Shield",
                                color = ObsidianColors.TextPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Pulls you back to ${masteryState.activeTrack.displayName} if you open random feeds.",
                                color = ObsidianColors.TextSecondary,
                                fontSize = 12.sp,
                            )
                        }
                        Switch(
                            checked = isShieldEnabled,
                            onCheckedChange = { PreferencesRepository.setShieldEnabled(it) },
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onRequestAccessibility) {
                            Text(if (isServiceConnected) "Service ON" else "Enable Service", fontSize = 12.sp)
                        }
                        OutlinedButton(onClick = onOpenOverlaySettings) {
                            Text(if (canDrawOverlays) "Overlay Ready" else "Enable Overlay", fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Saved Insights (${masteryState.savedInsights.size})",
                color = ObsidianColors.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }

        if (masteryState.savedInsights.isEmpty()) {
            item {
                Text(
                    text = "Tap 'Save Insight' on any video in your Mastery Feed to build your personal knowledge vault.",
                    color = ObsidianColors.TextMuted,
                    fontSize = 13.sp,
                )
            }
        } else {
            items(masteryState.savedInsights, key = { it.id }) { insight ->
                InsightVaultCard(
                    insight = insight,
                    onDelete = { MasteryRepository.deleteInsight(insight.id) },
                )
            }
        }
    }
}

@Composable
private fun InsightVaultCard(insight: SavedInsight, onDelete: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = ObsidianColors.SurfaceElevated,
        border = BorderStroke(1.dp, ObsidianColors.Hairline),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${insight.trackName} · ${insight.channelName}",
                    color = ObsidianColors.AccentEmerald,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "✕",
                    color = ObsidianColors.TextMuted,
                    fontSize = 13.sp,
                    modifier = Modifier.clickable { onDelete() }.padding(4.dp),
                )
            }
            Text(
                text = insight.note,
                color = ObsidianColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = insight.videoTitle,
                color = ObsidianColors.TextMuted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun FloatingObsidianDock(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = ObsidianColors.SurfaceGlass,
        border = BorderStroke(1.dp, ObsidianColors.Hairline),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            DockItem("Feed", selected = selectedTab == 0) { onSelectTab(0) }
            DockItem("Tracks", selected = selectedTab == 1) { onSelectTab(1) }
            DockItem("Vault", selected = selectedTab == 2) { onSelectTab(2) }
        }
    }
}

@Composable
private fun DockItem(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        color = if (selected) ObsidianColors.AccentPrimary.copy(alpha = 0.22f) else Color.Transparent,
    ) {
        Text(
            text = label,
            color = if (selected) ObsidianColors.TextPrimary else ObsidianColors.TextMuted,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun GlassPill(
    onClick: () -> Unit,
    borderColor: Color = ObsidianColors.Hairline,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier.clickable { onClick() },
        shape = RoundedCornerShape(20.dp),
        color = ObsidianColors.SurfaceGlass,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            content()
        }
    }
}

@Composable
private fun ActionChipButton(
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier.clickable { onClick() },
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.15f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                color = accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun StatCell(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = ObsidianColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(label, color = ObsidianColors.TextMuted, fontSize = 11.sp)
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
        containerColor = ObsidianColors.SurfaceElevated,
        title = { Text("Save Insight", color = ObsidianColors.TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(video.title, color = ObsidianColors.TextSecondary, fontSize = 12.sp, maxLines = 2)
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("1-line takeaway (optional)") },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(note) },
                colors = ButtonDefaults.buttonColors(containerColor = ObsidianColors.AccentEmerald),
            ) {
                Text("Save to Vault", color = Color(0xFF07090E))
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
        containerColor = ObsidianColors.SurfaceElevated,
        title = { Text("Accessibility Service Disclosure", color = ObsidianColors.TextPrimary) },
        text = {
            Text(
                "FocusFeed uses Android's Accessibility Service solely to detect when you open " +
                    "Instagram Reels, Facebook Reels, or YouTube Shorts so it can offer a 1-tap " +
                    "redirect back to your Mastery Feed.\n\n" +
                    "• Never performs automated swiping\n" +
                    "• Never reads browsers, passwords, or keystrokes\n" +
                    "• Zero accessibility data leaves your device",
                color = ObsidianColors.TextSecondary,
                fontSize = 13.sp,
            )
        },
        confirmButton = { Button(onClick = onProceed) { Text("Open Settings") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
