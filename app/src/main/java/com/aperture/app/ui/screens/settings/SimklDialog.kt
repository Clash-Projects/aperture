package com.aperture.app.ui.screens.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aperture.app.BuildConfig
import com.aperture.app.R
import com.aperture.app.data.tracker.SimklSessionState
import com.aperture.app.ui.components.ApertureLoadingIndicator
import com.aperture.app.ui.components.LocalIsTv
import com.aperture.app.ui.components.apertureFocusRing
import com.aperture.app.ui.theme.ApertureColors

/**
 * In-app SIMKL setup and sign-in dialog supporting PKCE browser login (`aperture://simkl/callback`),
 * TV Device PIN login, and a user-supplied Client ID (so it works immediately without rebuilding).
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
                    painter = painterResource(R.drawable.ic_simkl_logo),
                    contentDescription = "SIMKL",
                    modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)),
                )
                Column {
                    Text("SIMKL", color = ApertureColors.TextPrimary, style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = when {
                            session.isConnected && session.username.isNotBlank() -> "Connected as ${session.username}"
                            session.isConnected -> "Connected"
                            session.isSigningIn -> "Waiting for authorization…"
                            else -> "Movies, TV & Anime · Automatic Sync"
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
                        text = "Your Watch History, Continue Watching, Watch Later, Watching, On Hold, and Dropped lists sync automatically and appear on Home and Saved.",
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
                } else {
                    if (BuildConfig.SIMKL_CLIENT_ID.isBlank()) {
                        OutlinedTextField(
                            value = clientIdInput,
                            onValueChange = { clientIdInput = it },
                            label = { Text("SIMKL Client ID") },
                            placeholder = { Text("Paste Client ID from simkl.com/settings/developer") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color.White,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedLabelColor = Color.White,
                                unfocusedLabelColor = ApertureColors.TextSecondary,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (!isTv && BuildConfig.SIMKL_CLIENT_ID.isBlank()) {
                        Text(
                            text = "Redirect URI: aperture://simkl/callback",
                            color = ApertureColors.TextTertiary,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }

                    if (session.isSigningIn && !session.deviceUserCode.isNullOrBlank()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White.copy(alpha = 0.08f))
                                .padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "Open ${session.deviceVerificationUrl ?: "https://simkl.com/pin"}",
                                color = ApertureColors.TextSecondary,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text(
                                text = session.deviceUserCode,
                                color = Color.White,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                ApertureLoadingIndicator(size = 16.dp, color = Color.White, strokeWidth = 2.dp)
                                Text("Waiting for approval…", color = ApertureColors.TextSecondary, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    } else if (session.isSigningIn) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ApertureLoadingIndicator(size = 18.dp, color = Color.White, strokeWidth = 2.dp)
                            Text("Waiting for browser authorization…", color = ApertureColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                        }
                    } else {
                        Text(
                            text = "Sign in to sync Watch History, Watchlist, Watching, On Hold, and Dropped lists automatically across Aperture.",
                            color = ApertureColors.TextSecondary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }

                    if (isTv) {
                        Button(
                            onClick = {
                                onSaveClientId(clientIdInput)
                                onConnectPin()
                            },
                            enabled = clientIdInput.trim().isNotBlank() && !session.isSigningIn,
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                            modifier = Modifier.fillMaxWidth().apertureFocusRing(shape = RoundedCornerShape(12.dp)),
                        ) {
                            Text("Get TV PIN Code")
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = {
                                    onSaveClientId(clientIdInput)
                                    onConnectPkce()
                                },
                                enabled = clientIdInput.trim().isNotBlank() && !session.isSigningIn,
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                                modifier = Modifier.weight(1f).apertureFocusRing(shape = RoundedCornerShape(12.dp)),
                            ) {
                                Text("Browser Login")
                            }
                            OutlinedButton(
                                onClick = {
                                    onSaveClientId(clientIdInput)
                                    onConnectPin()
                                },
                                enabled = clientIdInput.trim().isNotBlank() && !session.isSigningIn,
                                modifier = Modifier.weight(1f).apertureFocusRing(shape = RoundedCornerShape(12.dp)),
                            ) {
                                Text("PIN Code", color = Color.White)
                            }
                        }
                    }
                }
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
            } else if (session.isSigningIn) {
                TextButton(
                    onClick = onCancelSignIn,
                    modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(10.dp)),
                ) {
                    Text("Cancel", color = ApertureColors.TextSecondary)
                }
            } else {
                TextButton(
                    onClick = {
                        onSaveClientId(clientIdInput)
                        onDismiss()
                    },
                    modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(10.dp)),
                ) {
                    Text("Done", color = Color.White)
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
