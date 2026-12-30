package com.aperture.app.ui.screens.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.aperture.app.data.tracker.ImdbImportSummary
import com.aperture.app.ui.components.LocalIsTv
import com.aperture.app.ui.components.apertureFocusRing
import com.aperture.app.ui.theme.ApertureColors

/**
 * Full-screen solid dark IMDb integration screen.
 * IMDb does not offer a free public OAuth API for watchlists/ratings, so this supports
 * zero-key IMDb Watchlist/Ratings CSV imports straight into Aperture's Library.
 */
@Composable
fun ImdbDialog(
    onImportCsvUri: (android.net.Uri, (Result<ImdbImportSummary>) -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    val isTv = LocalIsTv.current
    var isImporting by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val csvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            isImporting = true
            statusText = null
            errorText = null
            onImportCsvUri(uri) { result ->
                isImporting = false
                result.onSuccess { summary ->
                    statusText = "Imported ${summary.importedCount} titles (${summary.movieCount} movies, ${summary.seriesCount} shows) into your Watchlist."
                }.onFailure { err ->
                    errorText = err.message ?: "Could not import this CSV file."
                }
            }
        }
    }

    IntegrationFullScreenOverlay(
        title = "IMDb",
        subtitle = "Watchlist & Ratings CSV Import",
        logoContent = {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(if (isTv) 68.dp else 62.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFFF5C518)),
            ) {
                Text(
                    text = "IMDb",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Black,
                    color = Color.Black,
                )
            }
        },
        onDismiss = onDismiss,
        footerActions = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(50)),
            ) {
                Text("Close", color = Color.White.copy(alpha = 0.72f))
            }
        },
    ) {
        Text(
            text = "IMDb does not provide a free public OAuth login API (only paid enterprise access on developer.imdb.com). Export your Watchlist or Ratings as CSV from imdb.com and import it directly here — no API key needed.",
            color = Color.White.copy(alpha = 0.72f),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )

        if (!errorText.isNullOrBlank()) {
            Text(
                text = errorText!!,
                color = ApertureColors.ErrorRed,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
        }
        if (!statusText.isNullOrBlank()) {
            Text(
                text = statusText!!,
                color = Color(0xFF8CF0B2),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
        }

        Button(
            onClick = {
                runCatching {
                    csvLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/*", "application/octet-stream"))
                }.onFailure {
                    errorText = "No file picker available on this device. Import on your phone and sync via your Aperture account."
                }
            },
            enabled = !isImporting,
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
            modifier = Modifier
                .fillMaxWidth(0.78f)
                .heightIn(min = 50.dp)
                .apertureFocusRing(shape = RoundedCornerShape(50)),
        ) {
            Text(if (isImporting) "Importing…" else "Import IMDb CSV", fontWeight = FontWeight.SemiBold)
        }

        Text(
            text = "Tip: For automatic cloud syncing of IMDb lists, connect MDBList in Settings.",
            color = Color.White.copy(alpha = 0.50f),
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
        )
    }
}
