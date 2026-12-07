package com.feedcontroller.app

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.feedcontroller.accessibility.DiagnosticRepository
import com.feedcontroller.core.model.DiagnosticSnapshot
import com.feedcontroller.core.model.FocusFeedFormat
import com.feedcontroller.core.model.FocusPreferences
import com.feedcontroller.core.model.FocusStats
import com.feedcontroller.core.model.FocusTopicPreset
import com.feedcontroller.data.PreferencesRepository
import java.net.URLEncoder

class MainActivity : ComponentActivity() {
    private val openFocusFeedSignal = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PreferencesRepository.init(applicationContext)
        PreferencesRepository.recordFocusSessionStarted()
        if (intent?.getBooleanExtra("open_focus_feed", false) == true) {
            openFocusFeedSignal.intValue += 1
        }

        setContent {
            val colors = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()
            MaterialTheme(colorScheme = colors) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    FocusFeedApp(
                        openFocusFeedSignal = openFocusFeedSignal.intValue,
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
                        onOpenNativeYouTubeTopic = { query ->
                            val encoded = URLEncoder.encode(query, "UTF-8")
                            val intent = Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("https://www.youtube.com/results?search_query=$encoded"),
                            )
                            startActivity(intent)
                        },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra("open_focus_feed", false)) {
            openFocusFeedSignal.intValue += 1
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FocusFeedApp(
    openFocusFeedSignal: Int,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onOpenNativeYouTubeTopic: (String) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val diagnosticState by DiagnosticRepository.state.collectAsStateWithLifecycle()
    val preferences by PreferencesRepository.preferences.collectAsStateWithLifecycle()
    val stats by PreferencesRepository.stats.collectAsStateWithLifecycle()

    var canDrawOverlays by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var showDisclosureDialog by remember { mutableStateOf(false) }

    LaunchedEffect(openFocusFeedSignal) {
        if (openFocusFeedSignal > 0) {
            selectedTab = 0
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
                title = {
                    Text(
                        text = when (selectedTab) {
                            0 -> "Focus: ${preferences.activeTopicTitle}"
                            1 -> "1-Topic Synchronizer"
                            else -> "Dopamine Shield"
                        },
                    )
                },
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Text("▶", fontWeight = FontWeight.Bold) },
                    label = { Text("Focus Feed") },
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Text("◎", fontWeight = FontWeight.Bold) },
                    label = { Text("1 Topic") },
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Text("◈", fontWeight = FontWeight.Bold) },
                    label = { Text("Shield") },
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when (selectedTab) {
                0 -> FocusFeedPlayerTab(
                    preferences = preferences,
                    onSwitchTopicClick = { selectedTab = 1 },
                    onOpenNativeYouTube = { onOpenNativeYouTubeTopic(preferences.activeTopicQuery) },
                )
                1 -> TopicSelectorTab(
                    preferences = preferences,
                    stats = stats,
                    onTopicConfirmed = { selectedTab = 0 },
                )
                else -> ShieldTab(
                    preferences = preferences,
                    stats = stats,
                    diagnosticState = diagnosticState,
                    canDrawOverlays = canDrawOverlays,
                    onRequestAccessibility = { showDisclosureDialog = true },
                    onOpenOverlaySettings = onOpenOverlaySettings,
                )
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun FocusFeedPlayerTab(
    preferences: FocusPreferences,
    onSwitchTopicClick: () -> Unit,
    onOpenNativeYouTube: () -> Unit,
) {
    val encodedQuery = remember(preferences.activeTopicQuery) {
        URLEncoder.encode(preferences.activeTopicQuery, "UTF-8")
    }
    val feedUrl = remember(encodedQuery, preferences.feedFormat) {
        "https://m.youtube.com/results?search_query=$encodedQuery&sp=${preferences.feedFormat.youtubeSpParam}"
    }
    val currentFeedUrl by rememberUpdatedState(feedUrl)
    val lifecycleOwner = LocalLifecycleOwner.current

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    var lastLoadedUrl by remember { mutableStateOf("") }

    DisposableEffect(lifecycleOwner, webViewRef) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> webViewRef?.onPause()
                Lifecycle.Event.ON_RESUME -> webViewRef?.onResume()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = canGoBack) {
        webViewRef?.goBack()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Compact control strip above the 1-Topic Feed
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FocusFeedFormat.entries.forEach { format ->
                FilterChip(
                    selected = preferences.feedFormat == format,
                    onClick = { PreferencesRepository.setFeedFormat(format) },
                    label = { Text(format.displayName) },
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            TextButton(onClick = onSwitchTopicClick) {
                Text("Topic")
            }
            TextButton(onClick = onOpenNativeYouTube) {
                Text("YouTube ↗")
            }
        }

        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.mediaPlaybackRequiresUserGesture = false
                    webChromeClient = WebChromeClient()
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): Boolean {
                            if (request?.isForMainFrame != true) return false
                            val uri = request.url ?: return true
                            val scheme = uri.scheme?.lowercase()
                            val host = uri.host?.lowercase().orEmpty()
                            if (scheme != "https" || host !in ALLOWED_WEBVIEW_HOSTS) {
                                return true
                            }
                            val path = uri.path.orEmpty()
                            if (path == "/" || path.startsWith("/shorts")) {
                                view?.loadUrl(currentFeedUrl)
                                return true
                            }
                            return false
                        }

                        override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                            super.doUpdateVisitedHistory(view, url, isReload)
                            canGoBack = view?.canGoBack() == true
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            canGoBack = view?.canGoBack() == true
                            val host = Uri.parse(url.orEmpty()).host?.lowercase().orEmpty()
                            if (host in ALLOWED_WEBVIEW_HOSTS) {
                                view?.evaluateJavascript(DISTRACTION_STRIP_JS, null)
                            }
                        }
                    }
                    lastLoadedUrl = feedUrl
                    loadUrl(feedUrl)
                    webViewRef = this
                }
            },
            update = { view ->
                webViewRef = view
                if (lastLoadedUrl != feedUrl) {
                    lastLoadedUrl = feedUrl
                    view.loadUrl(feedUrl)
                }
            },
            onRelease = { view ->
                webViewRef = null
                canGoBack = false
                view.stopLoading()
                view.loadUrl("about:blank")
                view.onPause()
                view.removeAllViews()
                view.destroy()
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TopicSelectorTab(
    preferences: FocusPreferences,
    stats: FocusStats,
    onTopicConfirmed: () -> Unit,
) {
    var customTopicInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("LOCKED FOCUS TOPIC", style = MaterialTheme.typography.labelMedium)
                Text(
                    text = preferences.activeTopicTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Your entire Focus Feed & Redirect Shield are synchronized to this single topic.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    MetricItem("Redirects Saved", stats.redirectsSaved.toString())
                    MetricItem("Focus Sessions", stats.focusSessionsStarted.toString())
                }
            }
        }

        Text("Lock Any Custom Topic", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        OutlinedTextField(
            value = customTopicInput,
            onValueChange = { customTopicInput = it },
            label = { Text("e.g., Kotlin Coroutines, Surah Kahf, GPU Architecture") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = {
                PreferencesRepository.setCustomTopic(customTopicInput)
                customTopicInput = ""
                onTopicConfirmed()
            },
            enabled = customTopicInput.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Sync Feed to Custom Topic")
        }

        Text("Or Pick a Productive Focus Topic", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FocusTopicPreset.entries.forEach { preset ->
                FilterChip(
                    selected = preferences.activeTopicTitle == preset.displayName,
                    onClick = {
                        PreferencesRepository.selectPresetTopic(preset)
                        onTopicConfirmed()
                    },
                    label = { Text(preset.displayName) },
                )
            }
        }
    }
}

@Composable
private fun ShieldTab(
    preferences: FocusPreferences,
    stats: FocusStats,
    diagnosticState: DiagnosticRepository.DiagnosticUiState,
    canDrawOverlays: Boolean,
    onRequestAccessibility: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = if (diagnosticState.isServiceConnected && preferences.isShieldEnabled) {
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
                            text = if (preferences.isShieldEnabled) "Slot-Machine Shield ON" else "Shield Paused",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Redirects you from Instagram Reels, Facebook Reels & YouTube Shorts back to \"${preferences.activeTopicTitle}\".",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Switch(
                        checked = preferences.isShieldEnabled,
                        onCheckedChange = { PreferencesRepository.setShieldEnabled(it) },
                    )
                }

                if (preferences.isOnBreak()) {
                    OutlinedButton(onClick = { PreferencesRepository.endBreakNow() }) {
                        Text("On 2-Min Break · Tap to Resume Shield Now")
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onRequestAccessibility) {
                        Text(if (diagnosticState.isServiceConnected) "Accessibility ON" else "Enable Service")
                    }
                    OutlinedButton(onClick = onOpenOverlaySettings) {
                        Text(if (canDrawOverlays) "Overlay Ready" else "Enable Overlay")
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Recent Redirects (${diagnosticState.snapshots.size}) · Saved: ${stats.redirectsSaved}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            TextButton(onClick = { DiagnosticRepository.clearSession() }) {
                Text("Clear")
            }
        }

        if (diagnosticState.snapshots.isEmpty()) {
            Text(
                text = "When Shield is ON, opening Instagram Reels, Facebook Reels, or YouTube Shorts will offer a 1-tap jump back to your 1-Topic Focus Feed.",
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
                text = "#${snapshot.id} · ${snapshot.platform.displayName}",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = snapshot.decisionSummary,
                style = MaterialTheme.typography.bodySmall,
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
                "FocusFeed uses Android's Accessibility Service solely to detect when you open " +
                    "Instagram Reels, Facebook Reels, or YouTube Shorts so it can offer a 1-tap " +
                    "redirect back to your chosen 1-Topic Focus Feed.\n\n" +
                    "• Never reads Direct Messages, browsers, passwords, or keystrokes\n" +
                    "• Never performs automated swiping or clicking\n" +
                    "• Does not record your screen or send any accessibility data off your device",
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

private val ALLOWED_WEBVIEW_HOSTS = setOf(
    "m.youtube.com",
    "www.youtube.com",
    "youtube.com",
    "youtu.be",
)

private const val DISTRACTION_STRIP_JS = """
(function() {
  try {
    var style = document.getElementById('focusfeed-strip-style');
    if (!style) {
      style = document.createElement('style');
      style.id = 'focusfeed-strip-style';
      style.innerHTML = 'ytm-pivot-bar-renderer, ytm-reel-shelf-renderer, .pivot-bar-item-tab { display: none !important; }';
      document.head.appendChild(style);
    }
  } catch (e) {}
})();
"""
