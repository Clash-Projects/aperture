package com.aperture.app.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.aperture.app.R
import com.aperture.app.data.tracker.TraktSessionState
import com.aperture.app.ui.components.ApertureLoadingIndicator
import com.aperture.app.ui.components.apertureFocusRing
import com.aperture.app.ui.theme.ApertureColors

/**
 * Full-screen Trakt integration view matching SIMKL and MDBList.
 */
@Composable
fun TraktDialog(
    session: TraktSessionState,
    syncStatus: String? = null,
    isSyncing: Boolean = false,
    onSyncNow: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onDismiss: () -> Unit,
) {
    IntegrationFullScreenOverlay(
        title = "Trakt.tv",
        subtitle = when {
            session.isConnected && session.username.isNotBlank() -> "Connected as @${session.username}"
            session.isConnected -> "Connected"
            session.isSigningIn -> "Waiting for browser authorization…"
            else -> "Movies & TV · Automatic Sync"
        },
        logoResId = R.drawable.ic_trakt_logo,
        logoShape = CircleShape,
        onDismiss = onDismiss,
        footerActions = {
            if (session.isConnected) {
                TextButton(
                    onClick = onDisconnect,
                    modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(50)),
                ) {
                    Text("Disconnect", color = ApertureColors.ErrorRed)
                }
            }
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(50)),
            ) {
                Text("Close", color = Color.White.copy(alpha = 0.72f))
            }
        },
    ) {
        if (session.errorMessage != null) {
            Text(
                text = session.errorMessage,
                color = ApertureColors.ErrorRed,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
        }
        if (session.isConnected) {
            Text(
                text = "Your Watch History, Currently Watching, Watch Later, Favorites, Collection, Rated, Recommendations, and Custom Lists sync automatically and appear on Home and Saved.",
                color = Color.White.copy(alpha = 0.72f),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
            if (!syncStatus.isNullOrBlank()) {
                Text(
                    text = syncStatus,
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center,
                )
            }
            Button(
                onClick = onSyncNow,
                enabled = !isSyncing,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                modifier = Modifier
                    .fillMaxWidth(0.75f)
                    .heightIn(min = 50.dp)
                    .apertureFocusRing(shape = RoundedCornerShape(50)),
            ) {
                Text(if (isSyncing) "Syncing…" else "Sync Now", fontWeight = FontWeight.SemiBold)
            }
        } else if (session.isSigningIn) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ApertureLoadingIndicator(size = 20.dp, color = Color.White, strokeWidth = 2.dp)
                Text("Waiting for authorization…", color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            Text(
                text = "Sign in to sync Watch History, Watchlist, Favorites, Collection, and Lists automatically across Aperture.",
                color = Color.White.copy(alpha = 0.72f),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
            if (session.isConfigured) {
                Button(
                    onClick = onConnect,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                    modifier = Modifier
                        .fillMaxWidth(0.75f)
                        .heightIn(min = 50.dp)
                        .apertureFocusRing(shape = RoundedCornerShape(50)),
                ) {
                    Text("Connect Trakt", fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Text(
            text = "Aperture uses Trakt but is not endorsed or certified by Trakt.",
            color = Color.White.copy(alpha = 0.50f),
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
        )
    }
}
