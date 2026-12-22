package dev.gabs.foreverahwatcher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.gabs.foreverahwatcher.domain.CatalogSyncProgress

const val CATALOG_SYNC_DIALOG_TAG = "catalog-sync-dialog"

@Composable
fun CatalogSyncDialog(
    progress: CatalogSyncProgress,
    onHide: () -> Unit,
) {
    if (!progress.visible || !progress.running) return
    AlertDialog(
        onDismissRequest = onHide,
        modifier = Modifier.testTag(CATALOG_SYNC_DIALOG_TAG),
        title = { Text(if (progress.phase == "snapshot") "Loading market snapshot" else "Updating item catalog") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val fraction = if (progress.phase == "snapshot") null else progress.percent?.div(100f)
                if (fraction != null) {
                    LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                Text(progress.pageLabel, style = MaterialTheme.typography.bodyMedium)
                Text(progress.itemsLabel, style = MaterialTheme.typography.bodyMedium)
                progress.percent?.takeIf { progress.phase != "snapshot" }?.let { percent ->
                    Text("$percent%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                progress.sampleName?.takeIf { it.isNotBlank() && progress.phase != "snapshot" }?.let { sample ->
                    Text(
                        "Latest: $sample",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onHide) { Text("Run in background") }
        },
        dismissButton = {
            TextButton(onClick = onHide) { Text("Hide") }
        },
    )
}
