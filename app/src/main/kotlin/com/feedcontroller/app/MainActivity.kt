package com.feedcontroller.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.feedcontroller.accessibility.DiagnosticRepository
import com.feedcontroller.core.model.ContentCategory
import com.feedcontroller.core.model.DiagnosticSnapshot
import com.feedcontroller.core.model.FilterActionMode
import com.feedcontroller.core.model.FilterStrictness
import com.feedcontroller.core.model.SessionStats
import com.feedcontroller.core.model.UserFilterPreferences
import com.feedcontroller.data.PreferencesRepository

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PreferencesRepository.init(applicationContext)

        setContent {
            val colors = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()
            MaterialTheme(colorScheme = colors) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    FeedControllerApp(
                        onOpenAccessibilitySettings = {
                            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        },
                        onOpenOverlaySettings = {
                            val intent = Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:$packageName"),
                            )
                            startActivity(intent)
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedControllerApp(
    onOpenAccessibilitySettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val diagnosticState by DiagnosticRepository.state.collectAsStateWithLifecycle()
    val preferences by PreferencesRepository.preferences.collectAsStateWithLifecycle()
    val stats by PreferencesRepository.stats.collectAsStateWithLifecycle()

    var canDrawOverlays by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var showDisclosureDialog by remember { mutableStateOf(false) }

    // Refresh overlay permission whenever returning from Android Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canDrawOverlays = Settings.canDrawOverlays(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (showDisclosureDialog) {
        ProminentDisclosureDialog(
            onDismiss = { showDisclosureDialog = false },
            onProceedToSettings = {
                showDisclosureDialog = false
                onOpenAccessibilitySettings()
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Feed Controller · Mindful Co-Pilot") },
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Text("F", fontWeight = FontWeight.Bold) },
                    label = { Text("Filter") },
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Text("@", fontWeight = FontWeight.Bold) },
                    label = { Text("Creators") },
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Text("D", fontWeight = FontWeight.Bold) },
                    label = { Text("Inspector") },
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when (selectedTab) {
                0 -> FilterTab(
                    preferences = preferences,
                    stats = stats,
                    isServiceConnected = diagnosticState.isServiceConnected,
                    canDrawOverlays = canDrawOverlays,
                    onRequestAccessibility = { showDisclosureDialog = true },
                    onOpenOverlaySettings = onOpenOverlaySettings,
                )
                1 -> CreatorsTab(preferences = preferences)
                else -> InspectorTab(
                    diagnosticState = diagnosticState,
                    onRequestAccessibility = { showDisclosureDialog = true },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterTab(
    preferences: UserFilterPreferences,
    stats: SessionStats,
    isServiceConnected: Boolean,
    canDrawOverlays: Boolean,
    onRequestAccessibility: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
) {
    var keywordInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Hero Status & Permissions Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = if (isServiceConnected && preferences.isFilteringEnabled) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
            ),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (preferences.isFilteringEnabled) "Filtering Active" else "Filtering Paused",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Accessibility: ${if (isServiceConnected) "Connected" else "Off"} · " +
                                "Overlay: ${if (canDrawOverlays) "Ready" else "Off"}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Switch(
                        checked = preferences.isFilteringEnabled,
                        onCheckedChange = { PreferencesRepository.setFilteringEnabled(it) },
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onRequestAccessibility) {
                        Text(if (isServiceConnected) "Accessibility" else "Enable Service")
                    }
                    OutlinedButton(onClick = onOpenOverlaySettings) {
                        Text(if (canDrawOverlays) "Overlay Ready" else "Enable Overlay")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Show Co-Pilot Nudge Banner on off-topic Reels",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = preferences.overlayEnabled,
                        onCheckedChange = { PreferencesRepository.setOverlayEnabled(it) },
                    )
                }
            }
        }

        // 2. Algorithm Alignment Meter Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Algorithm Alignment · ${stats.alignmentPercent}%",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    TextButton(onClick = { PreferencesRepository.resetStats() }) {
                        Text("Reset")
                    }
                }
                LinearProgressIndicator(
                    progress = { (stats.alignmentPercent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    MetricItem("Analyzed", stats.totalReelsAnalyzed.toString())
                    MetricItem("Aligned", stats.totalAllowed.toString())
                    MetricItem("Shielded", stats.totalNudged.toString())
                }
            }
        }

        // 3. Off-Topic Action Mode (Banner / Curtain / Auto-Skip)
        Text("Off-Topic Action Mode", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterActionMode.entries.forEach { mode ->
                FilterChip(
                    selected = preferences.actionMode == mode,
                    onClick = { PreferencesRepository.setActionMode(mode) },
                    label = { Text(mode.displayName) },
                )
            }
        }
        Text(
            text = preferences.actionMode.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (preferences.actionMode == FilterActionMode.AUTO_SKIP_CURTAIN) {
            Text(
                text = "Auto-Skip Safety Pause Limit",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5 to "5 skips", 10 to "10 skips", 0 to "Never").forEach { (limit, label) ->
                    FilterChip(
                        selected = preferences.maxConsecutiveAutoSkips == limit,
                        onClick = { PreferencesRepository.setMaxConsecutiveAutoSkips(limit) },
                        label = { Text(label) },
                    )
                }
            }
        }

        // 4. Productive / Interest Categories (Topics to Keep)
        Text("Topics You Want to See", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ContentCategory.entries.filter { !it.isDistractionDefault }.forEach { category ->
                val selected = category in preferences.selectedCategories
                FilterChip(
                    selected = selected,
                    onClick = { PreferencesRepository.toggleCategory(category) },
                    label = { Text(category.displayName) },
                )
            }
        }

        // 5. Entertainment / Distractions (Unselected = Skip when clearly detected)
        Text(
            text = "Distractions (Unselected = Auto-Skip/Shield)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ContentCategory.entries.filter { it.isDistractionDefault }.forEach { category ->
                val selected = category in preferences.selectedCategories
                FilterChip(
                    selected = selected,
                    onClick = { PreferencesRepository.toggleCategory(category) },
                    label = { Text(category.displayName) },
                )
            }
        }

        // 4. Strictness Mode
        Text("Filtering Strictness", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterStrictness.entries.forEach { mode ->
                FilterChip(
                    selected = preferences.strictness == mode,
                    onClick = { PreferencesRepository.setStrictness(mode) },
                    label = { Text(mode.displayName) },
                )
            }
        }
        Text(
            text = preferences.strictness.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // 5. Custom Keywords
        Text("Custom Keywords", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        OutlinedTextField(
            value = keywordInput,
            onValueChange = { keywordInput = it },
            label = { Text("Add keyword (e.g., rust, crypto, prank)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    PreferencesRepository.addAllowKeyword(keywordInput)
                    keywordInput = ""
                },
                enabled = keywordInput.isNotBlank(),
            ) {
                Text("Prefer Keyword")
            }
            OutlinedButton(
                onClick = {
                    PreferencesRepository.addBlockKeyword(keywordInput)
                    keywordInput = ""
                },
                enabled = keywordInput.isNotBlank(),
            ) {
                Text("Mute Keyword")
            }
        }

        if (preferences.customAllowKeywords.isNotEmpty() || preferences.customBlockKeywords.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                preferences.customAllowKeywords.sorted().forEach { kw ->
                    InputChip(
                        selected = true,
                        onClick = { PreferencesRepository.removeKeyword(kw) },
                        label = { Text("+ $kw  ✕") },
                    )
                }
                preferences.customBlockKeywords.sorted().forEach { kw ->
                    InputChip(
                        selected = false,
                        onClick = { PreferencesRepository.removeKeyword(kw) },
                        label = { Text("− $kw  ✕") },
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreatorsTab(preferences: UserFilterPreferences) {
    var handleInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Creator Memory", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            text = "Trusted creators are always allowed even when their Reels have short or empty captions. Muted creators always trigger a nudge.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        OutlinedTextField(
            value = handleInput,
            onValueChange = { handleInput = it },
            label = { Text("Instagram @handle") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    PreferencesRepository.trustCreator(handleInput)
                    handleInput = ""
                },
                enabled = handleInput.isNotBlank(),
            ) {
                Text("Trust Creator")
            }
            OutlinedButton(
                onClick = {
                    PreferencesRepository.muteCreator(handleInput)
                    handleInput = ""
                },
                enabled = handleInput.isNotBlank(),
            ) {
                Text("Mute Creator")
            }
        }

        Text("Trusted Creators (${preferences.allowlistedCreators.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        if (preferences.allowlistedCreators.isEmpty()) {
            Text("None yet. Tap 'Trust @creator' on any Co-Pilot banner or add above.", style = MaterialTheme.typography.bodySmall)
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                preferences.allowlistedCreators.sorted().forEach { creator ->
                    InputChip(
                        selected = true,
                        onClick = { PreferencesRepository.removeCreator(creator) },
                        label = { Text("$creator  ✕") },
                    )
                }
            }
        }

        Text("Muted Creators (${preferences.blocklistedCreators.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        if (preferences.blocklistedCreators.isEmpty()) {
            Text("None yet.", style = MaterialTheme.typography.bodySmall)
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                preferences.blocklistedCreators.sorted().forEach { creator ->
                    InputChip(
                        selected = false,
                        onClick = { PreferencesRepository.removeCreator(creator) },
                        label = { Text("$creator  ✕") },
                    )
                }
            }
        }
    }
}

@Composable
private fun InspectorTab(
    diagnosticState: DiagnosticRepository.DiagnosticUiState,
    onRequestAccessibility: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    MetricItem("Reels", diagnosticState.reelsInspectedCount.toString())
                    MetricItem("Caption Rate", "${diagnosticState.captionCaptureRatePercent}%")
                    MetricItem("Avg Latency", "${diagnosticState.averageExtractionMs}ms")
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { DiagnosticRepository.clearSession() }) {
                        Text("Clear Session")
                    }
                    if (!diagnosticState.isServiceConnected) {
                        Button(onClick = onRequestAccessibility) {
                            Text("Enable Service")
                        }
                    }
                }
            }
        }

        Text(
            text = "Recent Anonymized Decisions (${diagnosticState.snapshots.size})",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )

        if (diagnosticState.snapshots.isEmpty()) {
            Text(
                text = "Open Instagram Reels after enabling the Accessibility Service to inspect caption capture rates and live filter decisions.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(diagnosticState.snapshots, key = { it.id }) { snapshot ->
                    SnapshotRow(snapshot)
                }
            }
        }
    }
}

@Composable
private fun MetricItem(label: String, value: String) {
    Column {
        Text(text = value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(text = label, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun SnapshotRow(snapshot: DiagnosticSnapshot) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "#${snapshot.id} · ${snapshot.platform.displayName} · ${snapshot.screenContext}",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = snapshot.decisionSummary,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = "Caption: ${if (snapshot.captionDetected) "${snapshot.captionCharCount} chars" else "None"} · " +
                    "Hashtags: ${snapshot.hashtagCount} · Creator: ${if (snapshot.creatorDetected) "Yes" else "No"} · " +
                    "${snapshot.extractionTimeMs}ms (${snapshot.nodeCountVisited} nodes)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ProminentDisclosureDialog(
    onDismiss: () -> Unit,
    onProceedToSettings: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Accessibility Service Disclosure") },
        text = {
            Text(
                "Feed Controller uses Android's Accessibility Service solely to inspect visible " +
                    "captions, titles, hashtags, and creator handles on Instagram Reels, Facebook Reels, " +
                    "and YouTube Shorts locally on your device.\n\n" +
                    "• Never reads Direct Messages, browsers, passwords, or keystrokes\n" +
                    "• Does not record your screen\n" +
                    "• Has zero internet permission — nothing leaves your device\n" +
                    "• Never auto-scrolls or clicks without your action",
            )
        },
        confirmButton = {
            Button(onClick = onProceedToSettings) {
                Text("Open Settings")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
