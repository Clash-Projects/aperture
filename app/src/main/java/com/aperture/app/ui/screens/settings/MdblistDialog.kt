package com.aperture.app.ui.screens.settings

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
 * Full-screen MDBList integration view matching TraktDialog and SimklDialog.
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

    IntegrationFullScreenOverlay(
        title = "MDBList",
        subtitle = when {
            session.isConnected && session.username.isNotBlank() -> "Connected as @${session.username}"
            session.isConnected -> "Connected"
            session.isSigningIn -> "Waiting for authorization…"
            else -> "Movies & TV · Automatic Sync"
        },
        logoResId = R.drawable.ic_mdblist_logo,
        logoShape = RoundedCornerShape(18.dp),
        onDismiss = onDismiss,
        modifier = Modifier.testTag("mdblist_dialog"),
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
            }
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(50)),
            ) {
                Text("Close", color = Color.White.copy(alpha = 0.72f))
            }
        },
    ) {
        val errText = session.errorMessage ?: errorMessage
        if (!errText.isNullOrBlank()) {
            Text(
                text = errText,
                color = ApertureColors.ErrorRed,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
        }

        if (session.isConnected) {
            Text(
                text = "Your Watch History, Currently Watching, Watch Later, Collection, Rated, and custom lists sync automatically and appear on Home and Saved.",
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
                        text = "Open ${session.deviceVerificationUrl.orEmpty()}",
                        color = Color.White.copy(alpha = 0.72f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = session.deviceUserCode.orEmpty(),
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
                    Text("Waiting for authorization…", color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.bodyMedium)
                }
            } else {
                Text(
                    text = "Sign in to sync Watch History, Watchlist, Collection, Rated, and custom lists automatically across Aperture.",
                    color = Color.White.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(
                    onClick = onConnectPkce,
                    enabled = !session.isSigningIn,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .apertureFocusRing(shape = RoundedCornerShape(50))
                        .testTag("mdblist_signin_pkce"),
                ) {
                    Text("Browser Login", fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = onConnectDevice,
                    enabled = !session.isSigningIn,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .apertureFocusRing(shape = RoundedCornerShape(50))
                        .testTag("mdblist_signin_device"),
                ) {
                    Text("TV Code", color = Color.White)
                }
            }

            if (isTv && !isApiKeyEditing) {
                Surface(
                    onClick = { isApiKeyEditing = true },
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White.copy(alpha = 0.06f),
                    border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .apertureFocusRing(shape = RoundedCornerShape(14.dp)),
                ) {
                    Text(
                        text = apiKeyInput.ifBlank { "Or paste API key…" },
                        color = if (apiKeyInput.isBlank()) Color.White.copy(alpha = 0.50f) else Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    )
                }
            } else {
                OutlinedTextField(
                    value = apiKeyInput,
                    onValueChange = { apiKeyInput = it },
                    label = { Text("Or paste API key") },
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
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .fillMaxWidth(0.75f)
                        .heightIn(min = 48.dp)
                        .apertureFocusRing(shape = RoundedCornerShape(50)),
                ) {
                    Text("Connect with API Key", color = Color.White)
                }
            }
        }
    }
}
