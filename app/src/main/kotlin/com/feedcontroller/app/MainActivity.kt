package com.feedcontroller.app

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.feedcontroller.accessibility.DiagnosticRepository
import com.feedcontroller.core.model.DiagnosticSnapshot

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    DiagnosticScreen(
                        onOpenAccessibilitySettings = {
                            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticScreen(
    onOpenAccessibilitySettings: () -> Unit,
) {
    val uiState by DiagnosticRepository.state.collectAsStateWithLifecycle()
    var showDisclosureDialog by remember { mutableStateOf(false) }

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
                title = { Text("Feed Controller · Phase 1 Inspector") },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StatusCard(
                isConnected = uiState.isServiceConnected,
                onEnableClick = { showDisclosureDialog = true },
            )

            MetricsCard(
                reelsInspected = uiState.reelsInspectedCount,
                captureRatePercent = uiState.captionCaptureRatePercent,
                avgLatencyMs = uiState.averageExtractionMs,
                onClear = { DiagnosticRepository.clearSession() },
            )

            Text(
                text = "Recent Anonymized Snapshots (${uiState.snapshots.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )

            if (uiState.snapshots.isEmpty()) {
                Text(
                    text = "Enable the read-only inspector above, then open Instagram Reels to record Experiment D metrics.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    items(uiState.snapshots, key = { it.id }) { snapshot ->
                        SnapshotRow(snapshot)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusCard(
    isConnected: Boolean,
    onEnableClick: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isConnected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
        ),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = if (isConnected) "Inspector Active (Read-Only)" else "Inspector Disabled",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Zero internet permission · Zero auto-scrolling · Ignores DMs & passwords.",
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Button(onClick = onEnableClick) {
                Text(if (isConnected) "Accessibility Settings" else "Review Disclosure & Enable")
            }
        }
    }
}

@Composable
private fun MetricsCard(
    reelsInspected: Int,
    captureRatePercent: Int,
    avgLatencyMs: Long,
    onClear: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                MetricItem("Reels", reelsInspected.toString())
                MetricItem("Caption Rate", "$captureRatePercent%")
                MetricItem("Avg Latency", "${avgLatencyMs}ms")
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(onClick = onClear) {
                Text("Clear Session")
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
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = "#${snapshot.id} · ${snapshot.screenContext}",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Caption: ${if (snapshot.captionDetected) "${snapshot.captionCharCount} chars" else "None"} · " +
                    "Hashtags: ${snapshot.hashtagCount} · Creator: ${if (snapshot.creatorDetected) "Yes" else "No"} · " +
                    "${snapshot.extractionTimeMs}ms (${snapshot.nodeCountVisited} nodes)",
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
                "Feed Controller uses Android's Accessibility Service solely to inspect visible " +
                    "captions and hashtags on Instagram Reels locally on your device.\n\n" +
                    "• Never reads Direct Messages, passwords, or keystrokes\n" +
                    "• Does not record your screen\n" +
                    "• Has zero internet permission — nothing leaves your device\n" +
                    "• Phase 1 is strictly read-only (no automated scrolling)",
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
