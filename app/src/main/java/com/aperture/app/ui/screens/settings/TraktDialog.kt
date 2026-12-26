package com.aperture.app.ui.screens.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.aperture.app.R
import com.aperture.app.data.tracker.TraktSessionState
import com.aperture.app.ui.components.ApertureLoadingIndicator
import com.aperture.app.ui.components.apertureFocusRing
import com.aperture.app.ui.theme.ApertureColors

/**
 * Clean Trakt account dialog matching SIMKL and MDBList:
 * shows connected account, automatic sync status, Sync Now, and Disconnect.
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
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ApertureColors.CharcoalElevated,
        shape = RoundedCornerShape(24.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_trakt_logo),
                    contentDescription = "Trakt.tv",
                    modifier = Modifier.size(32.dp).clip(CircleShape),
                )
                Column {
                    Text("Trakt.tv", color = ApertureColors.TextPrimary, style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = when {
                            session.isConnected && session.username.isNotBlank() -> "Connected as @${session.username}"
                            session.isConnected -> "Connected"
                            session.isSigningIn -> "Waiting for browser authorization…"
                            else -> "Movies & TV · Automatic Sync"
                        },
                        color = ApertureColors.TextSecondary,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (session.errorMessage != null) {
                    Text(
                        text = session.errorMessage,
                        color = ApertureColors.ErrorRed,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (session.isConnected) {
                    Text(
                        text = "Your Watch History, Currently Watching, Watch Later, Favorites, Collection, Rated, Recommendations, and Custom Lists sync automatically and appear on Home and Saved.",
                        color = ApertureColors.TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (!syncStatus.isNullOrBlank()) {
                        Text(
                            text = syncStatus,
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                    Button(
                        onClick = onSyncNow,
                        enabled = !isSyncing,
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                        modifier = Modifier.fillMaxWidth().apertureFocusRing(shape = RoundedCornerShape(12.dp)),
                    ) {
                        Text(if (isSyncing) "Syncing…" else "Sync Now")
                    }
                } else if (session.isSigningIn) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ApertureLoadingIndicator(size = 18.dp, color = Color.White, strokeWidth = 2.dp)
                        Text("Waiting for authorization…", color = ApertureColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                } else {
                    Text(
                        text = "Sign in to sync Watch History, Watchlist, Favorites, Collection, and Lists automatically across Aperture.",
                        color = ApertureColors.TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Text(
                    text = "Aperture uses Trakt but is not endorsed or certified by Trakt.",
                    color = ApertureColors.TextTertiary,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        },
        confirmButton = {
            if (session.isConnected) {
                TextButton(
                    onClick = onDisconnect,
                    modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(10.dp)),
                ) {
                    Text("Disconnect", color = ApertureColors.ErrorRed)
                }
            } else if (session.isConfigured && !session.isSigningIn) {
                TextButton(
                    onClick = onConnect,
                    modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(10.dp)),
                ) {
                    Text("Connect", color = Color.White)
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(10.dp)),
            ) {
                Text("Close", color = ApertureColors.TextSecondary)
            }
        },
    )
}
