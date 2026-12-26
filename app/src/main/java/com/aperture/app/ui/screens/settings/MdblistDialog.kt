package com.aperture.app.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aperture.app.R
import com.aperture.app.data.tracker.MdblistListSummary
import com.aperture.app.data.tracker.MdblistSessionState
import com.aperture.app.domain.model.MediaItem
import com.aperture.app.ui.components.ApertureLoadingIndicator
import com.aperture.app.ui.components.LocalIsTv
import com.aperture.app.ui.components.apertureFocusRing
import com.aperture.app.ui.components.tvDpadVerticalFocusExit
import com.aperture.app.ui.theme.ApertureColors
import kotlinx.coroutines.yield

/**
 * Clean MDBList account dialog matching TraktDialog and SimklDialog pixel-for-pixel:
 * logo header, connected account status, full-width Sync Now, Disconnect, and Close.
 * Keeps PKCE, TV Device Code, and API Key login options when disconnected.
 */
@Composable
fun MdblistDialog(
    session: MdblistSessionState,
    syncStatus: String? = null,
    isSyncing: Boolean = false,
    onSyncNow: () -> Unit = {},
    watchlist: List<MediaItem>,
    userLists: List<MdblistListSummary>,
    topLists: List<MdblistListSummary>,
    selectedListName: String,
    selectedListItems: List<MediaItem>,
    isLoading: Boolean,
    errorMessage: String?,
    onConnectPkce: () -> Unit,
    onConnectDevice: () -> Unit,
    onConnectApiKey: (String) -> Unit,
    onCancelSignIn: () -> Unit,
    onDisconnect: () -> Unit,
    onRefresh: () -> Unit,
    onOpenList: (MdblistListSummary) -> Unit,
    onBackFromList: () -> Unit,
    onSearch: (String) -> Unit,
    onPlayWithAddons: (MediaItem) -> Unit,
    onDismiss: () -> Unit,
) {
    val isTv = LocalIsTv.current
    val keyboard = LocalSoftwareKeyboardController.current
    var apiKeyInput by remember { mutableStateOf("") }
    var isApiKeyEditing by remember { mutableStateOf(false) }
    val apiKeyFocus = remember { FocusRequester() }

    LaunchedEffect(isApiKeyEditing) {
        if (isTv && isApiKeyEditing) {
            yield()
            runCatching { apiKeyFocus.requestFocus() }
            keyboard?.show()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ApertureColors.CharcoalElevated,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.testTag("mdblist_dialog"),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_mdblist_logo),
                    contentDescription = "MDBList",
                    modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)),
                )
                Column {
                    Text("MDBList", color = ApertureColors.TextPrimary, style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = when {
                            session.isConnected && session.username.isNotBlank() -> "Connected as @${session.username}"
                            session.isConnected -> "Connected"
                            session.isSigningIn -> "Waiting for authorization…"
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
                val errText = session.errorMessage ?: errorMessage
                if (!errText.isNullOrBlank()) {
                    Text(
                        text = errText,
                        color = ApertureColors.ErrorRed,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                if (session.isConnected) {
                    Text(
                        text = "Your Watch History, Currently Watching, Watch Later, Collection, Rated, and custom lists sync automatically and appear on Home and Saved.",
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
                                text = "Open ${session.deviceVerificationUrl.orEmpty()}",
                                color = ApertureColors.TextSecondary,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text(
                                text = session.deviceUserCode.orEmpty(),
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
                            Text("Waiting for authorization…", color = ApertureColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                        }
                    } else {
                        Text(
                            text = "Sign in to sync Watch History, Watchlist, Collection, Rated, and custom lists automatically across Aperture.",
                            color = ApertureColors.TextSecondary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onConnectPkce,
                            enabled = !session.isSigningIn,
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                            modifier = Modifier
                                .weight(1f)
                                .apertureFocusRing(shape = RoundedCornerShape(12.dp))
                                .testTag("mdblist_signin_pkce"),
                        ) {
                            Text("Browser Login")
                        }
                        OutlinedButton(
                            onClick = onConnectDevice,
                            enabled = !session.isSigningIn,
                            modifier = Modifier
                                .weight(1f)
                                .apertureFocusRing(shape = RoundedCornerShape(12.dp))
                                .testTag("mdblist_signin_device"),
                        ) {
                            Text("TV Code", color = Color.White)
                        }
                    }

                    if (isTv && !isApiKeyEditing) {
                        Surface(
                            onClick = { isApiKeyEditing = true },
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White.copy(alpha = 0.06f),
                            border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.16f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 44.dp)
                                .apertureFocusRing(shape = RoundedCornerShape(12.dp)),
                        ) {
                            Text(
                                text = apiKeyInput.ifBlank { "Or paste API key…" },
                                color = if (apiKeyInput.isBlank()) ApertureColors.TextTertiary else Color.White,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            )
                        }
                    } else {
                        OutlinedTextField(
                            value = apiKeyInput,
                            onValueChange = { apiKeyInput = it },
                            label = { Text("Or paste API key") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color.White,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedLabelColor = Color.White,
                                unfocusedLabelColor = ApertureColors.TextSecondary,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(apiKeyFocus)
                                .tvDpadVerticalFocusExit(),
                        )
                    }
                    if (apiKeyInput.trim().isNotBlank() && !session.isSigningIn) {
                        OutlinedButton(
                            onClick = {
                                isApiKeyEditing = false
                                onConnectApiKey(apiKeyInput)
                            },
                            modifier = Modifier.fillMaxWidth().apertureFocusRing(shape = RoundedCornerShape(12.dp)),
                        ) {
                            Text("Connect with API Key", color = Color.White)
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
