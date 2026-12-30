package com.aperture.app.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import com.aperture.app.BuildConfig
import com.aperture.app.R
import com.aperture.app.data.tracker.SimklSessionState
import com.aperture.app.ui.components.ApertureLoadingIndicator
import com.aperture.app.ui.components.LocalIsTv
import com.aperture.app.ui.components.apertureFocusRing
import com.aperture.app.ui.theme.ApertureColors

/**
 * Full-screen SIMKL integration view supporting PKCE browser login, TV Device PIN login,
 * and a user-supplied Client ID.
 */
@Composable
fun SimklDialog(
    session: SimklSessionState,
    syncStatus: String? = null,
    isSyncing: Boolean = false,
    onSyncNow: () -> Unit = {},
    onSaveClientId: (String) -> Unit,
    onConnectPkce: () -> Unit,
    onConnectPin: () -> Unit,
    onCancelSignIn: () -> Unit,
    onDisconnect: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isTv = LocalIsTv.current
    var clientIdInput by remember(session.clientId) { mutableStateOf(session.clientId) }

    IntegrationFullScreenOverlay(
        title = "SIMKL",
        subtitle = when {
            session.isConnected && session.username.isNotBlank() -> "Connected as ${session.username}"
            session.isConnected -> "Connected"
            session.isSigningIn -> "Waiting for authorization…"
            else -> "Movies, TV & Anime · Automatic Sync"
        },
        logoResId = R.drawable.ic_simkl_logo,
        logoShape = RoundedCornerShape(18.dp),
        onDismiss = onDismiss,
        footerActions = {
            if (session.isConnected) {
                TextButton(
                    onClick = onDisconnect,
                    modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(50)),
                ) {
                    Text("Disconnect", color = ApertureColors.ErrorRed)
                }
            } else if (session.isSigningIn) {
                TextButton(
                    onClick = onCancelSignIn,
                    modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(50)),
                ) {
                    Text("Cancel", color = Color.White.copy(alpha = 0.72f))
                }
            } else if (BuildConfig.SIMKL_CLIENT_ID.isBlank()) {
                TextButton(
                    onClick = {
                        onSaveClientId(clientIdInput)
                        onDismiss()
                    },
                    modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(50)),
                ) {
                    Text("Done", color = Color.White)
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
                text = "Your Watch History, Continue Watching, Watch Later, Watching, On Hold, and Dropped lists sync automatically and appear on Home and Saved.",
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
        } else {
            if (BuildConfig.SIMKL_CLIENT_ID.isBlank()) {
                OutlinedTextField(
                    value = clientIdInput,
                    onValueChange = { clientIdInput = it },
                    label = { Text("SIMKL Client ID") },
                    placeholder = { Text("Paste Client ID from simkl.com/settings/developer") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.White,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedLabelColor = Color.White,
                        unfocusedLabelColor = Color.White.copy(alpha = 0.72f),
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (!isTv && BuildConfig.SIMKL_CLIENT_ID.isBlank()) {
                Text(
                    text = "Redirect URI: aperture://simkl/callback",
                    color = Color.White.copy(alpha = 0.50f),
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                )
            }

            if (session.isSigningIn && !session.deviceUserCode.isNullOrBlank()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Open ${session.deviceVerificationUrl ?: "https://simkl.com/pin"}",
                        color = Color.White.copy(alpha = 0.72f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = session.deviceUserCode,
                        color = Color.White,
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ApertureLoadingIndicator(size = 18.dp, color = Color.White, strokeWidth = 2.dp)
                        Text("Waiting for approval…", color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.labelMedium)
                    }
                }
            } else if (session.isSigningIn) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ApertureLoadingIndicator(size = 20.dp, color = Color.White, strokeWidth = 2.dp)
                    Text("Waiting for browser authorization…", color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.bodyMedium)
                }
            } else {
                Text(
                    text = "Sign in to sync Watch History, Watchlist, Watching, On Hold, and Dropped lists automatically across Aperture.",
                    color = Color.White.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
            }

            if (isTv) {
                Button(
                    onClick = {
                        onSaveClientId(clientIdInput)
                        onConnectPin()
                    },
                    enabled = clientIdInput.trim().isNotBlank() && !session.isSigningIn,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                    modifier = Modifier
                        .fillMaxWidth(0.75f)
                        .heightIn(min = 50.dp)
                        .apertureFocusRing(shape = RoundedCornerShape(50)),
                ) {
                    Text("Get TV PIN Code", fontWeight = FontWeight.SemiBold)
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Button(
                        onClick = {
                            onSaveClientId(clientIdInput)
                            onConnectPkce()
                        },
                        enabled = clientIdInput.trim().isNotBlank() && !session.isSigningIn,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .apertureFocusRing(shape = RoundedCornerShape(50)),
                    ) {
                        Text("Browser Login", fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = {
                            onSaveClientId(clientIdInput)
                            onConnectPin()
                        },
                        enabled = clientIdInput.trim().isNotBlank() && !session.isSigningIn,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .apertureFocusRing(shape = RoundedCornerShape(50)),
                    ) {
                        Text("PIN Code", color = Color.White)
                    }
                }
            }
        }
    }
}
