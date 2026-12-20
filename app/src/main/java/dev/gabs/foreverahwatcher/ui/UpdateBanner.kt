package dev.gabs.foreverahwatcher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.gabs.foreverahwatcher.domain.releaseNotesPreview

private val Gold = Color(0xFFE0B15A)
private val Ink = Color(0xFF2A210F)

@Composable
fun UpdateBanner(
    state: UiState,
    onUpdate: () -> Unit,
    onDismiss: () -> Unit,
) {
    val release = state.availableUpdate ?: return
    if (state.updateBannerDismissed && !state.updateDownloading) return
    Surface(modifier = Modifier.fillMaxWidth(), color = Color(0xFF4A3818)) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Update available: v${release.versionName}",
                        color = Gold,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    releaseNotesPreview(release.notes)?.let { preview ->
                        Text(preview, color = Color(0xFFFFE3AE), style = MaterialTheme.typography.bodySmall, maxLines = 2)
                    }
                }
                if (!state.updateDownloading) {
                    Button(onClick = onUpdate) { Text("Update") }
                    TextButton(onClick = onDismiss) { Text("Dismiss", color = Gold) }
                }
            }
            if (state.updateDownloading) {
                val progress = state.updateProgress
                if (progress != null) {
                    LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth(), color = Gold)
                    Text("Downloading… $progress%", color = Gold, style = MaterialTheme.typography.bodySmall)
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = Gold)
                    Text("Downloading…", color = Gold, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (!state.updateError.isNullOrBlank()) {
                Text(state.updateError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
