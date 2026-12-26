package com.aperture.app.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.aperture.app.data.tracker.MdblistListSummary
import com.aperture.app.data.tracker.MdblistSessionState
import com.aperture.app.domain.model.MediaCategory
import com.aperture.app.domain.model.MediaItem
import com.aperture.app.ui.components.ApertureChip
import com.aperture.app.ui.components.ApertureLoadingIndicator
import com.aperture.app.ui.components.LocalIsTv
import com.aperture.app.ui.components.apertureFocusRing
import com.aperture.app.ui.components.tvDpadVerticalFocusExit
import com.aperture.app.ui.theme.ApertureColors
import kotlinx.coroutines.yield

@OptIn(ExperimentalLayoutApi::class)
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
    var selectedTab by remember { mutableIntStateOf(0) }
    var apiKeyInput by remember { mutableStateOf("") }
    var isApiKeyEditing by remember { mutableStateOf(false) }
    val apiKeyFocus = remember { FocusRequester() }
    var searchInput by remember { mutableStateOf("") }
    var isSearchEditing by remember { mutableStateOf(false) }
    val searchFocus = remember { FocusRequester() }

    LaunchedEffect(session.isConnected) {
        if (session.isConnected) onRefresh()
    }
    LaunchedEffect(isApiKeyEditing) {
        if (isTv && isApiKeyEditing) {
            yield()
            runCatching { apiKeyFocus.requestFocus() }
            keyboard?.show()
        }
    }
    LaunchedEffect(isSearchEditing) {
        if (isTv && isSearchEditing) {
            yield()
            runCatching { searchFocus.requestFocus() }
            keyboard?.show()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = Color(0xFA101218),
            border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.22f)),
            modifier = Modifier
                .fillMaxWidth(if (isTv) 0.86f else 0.94f)
                .widthIn(max = 760.dp)
                .heightIn(max = 560.dp)
                .testTag("mdblist_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        if (selectedListName.isNotBlank()) {
                            IconButton(
                                onClick = onBackFromList,
                                modifier = Modifier
                                    .size(40.dp)
                                    .apertureFocusRing(shape = CircleShape),
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                            }
                        }
                        Column {
                            Text(
                                text = selectedListName.ifBlank { "MDBList" },
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = when {
                                    session.isConnected && session.username.isNotBlank() ->
                                        "@${session.username}" + if (session.patronStatus.isNotBlank()) " · ${session.patronStatus}" else " · Tap any title to stream via addons"
                                    session.isConnected -> "Connected · Tap any title to stream via addons"
                                    else -> "Sync movies & TV series, then stream with your addons"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = ApertureColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (session.isConnected) {
                            IconButton(
                                onClick = onRefresh,
                                modifier = Modifier
                                    .size(40.dp)
                                    .apertureFocusRing(shape = CircleShape),
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = Color.White)
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(40.dp)
                                .apertureFocusRing(shape = CircleShape),
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }
                }

                if (!session.isConnected) {
                    // Sign-in Options: PKCE, TV Device Code, API Key
                    if (!session.deviceUserCode.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color.White.copy(alpha = 0.08f),
                            border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.18f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "Open on your phone or PC:",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = ApertureColors.TextSecondary,
                                )
                                Text(
                                    text = session.deviceVerificationUrl.orEmpty(),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                )
                                Text(
                                    text = session.deviceUserCode.orEmpty(),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 30.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 4.sp,
                                    color = Color.White,
                                )
                                TextButton(
                                    onClick = onCancelSignIn,
                                    modifier = Modifier.apertureFocusRing(shape = CircleShape),
                                ) {
                                    Text("Cancel", color = ApertureColors.TextSecondary)
                                }
                            }
                        }
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = onConnectPkce,
                                enabled = !session.isSigningIn,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                                modifier = Modifier
                                    .heightIn(min = 46.dp)
                                    .apertureFocusRing(shape = CircleShape)
                                    .testTag("mdblist_signin_pkce"),
                            ) {
                                Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Sign In (PKCE)")
                            }
                            Button(
                                onClick = onConnectDevice,
                                enabled = !session.isSigningIn,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White.copy(alpha = 0.16f),
                                    contentColor = Color.White,
                                ),
                                modifier = Modifier
                                    .heightIn(min = 46.dp)
                                    .apertureFocusRing(shape = CircleShape)
                                    .testTag("mdblist_signin_device"),
                            ) {
                                Icon(Icons.Rounded.Devices, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("TV Code Login")
                            }
                        }

                        Text(
                            text = "Or paste your MDBList API key (mdblist.com/preferences/#api):",
                            style = MaterialTheme.typography.labelMedium,
                            color = ApertureColors.TextTertiary,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (isTv && !isApiKeyEditing) {
                                Surface(
                                    onClick = { isApiKeyEditing = true },
                                    shape = RoundedCornerShape(16.dp),
                                    color = ApertureColors.Charcoal,
                                    border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.18f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 50.dp)
                                        .apertureFocusRing(shape = RoundedCornerShape(16.dp)),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Icon(Icons.Rounded.Key, contentDescription = null, tint = ApertureColors.TextTertiary)
                                        Text(
                                            text = apiKeyInput.ifBlank { "Paste API key... (Press OK)" },
                                            color = if (apiKeyInput.isBlank()) ApertureColors.TextTertiary else Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            } else {
                                OutlinedTextField(
                                    value = apiKeyInput,
                                    onValueChange = { apiKeyInput = it },
                                    placeholder = { Text("Paste API key...", color = ApertureColors.TextTertiary) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(16.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = ApertureColors.Charcoal,
                                        unfocusedContainerColor = ApertureColors.Charcoal,
                                        focusedBorderColor = Color.White.copy(alpha = 0.6f),
                                        unfocusedBorderColor = Color.White.copy(alpha = 0.18f),
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .focusRequester(apiKeyFocus)
                                        .tvDpadVerticalFocusExit()
                                        .apertureFocusRing(shape = RoundedCornerShape(16.dp)),
                                )
                            }
                            Button(
                                onClick = {
                                    isApiKeyEditing = false
                                    onConnectApiKey(apiKeyInput)
                                },
                                enabled = !session.isSigningIn,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White.copy(alpha = 0.18f),
                                    contentColor = Color.White,
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .apertureFocusRing(shape = CircleShape),
                            ) {
                                Text("Connect")
                            }
                        }
                    }

                    val errText = session.errorMessage ?: errorMessage
                    if (!errText.isNullOrBlank()) {
                        Text(errText, style = MaterialTheme.typography.bodySmall, color = ApertureColors.ErrorRed)
                    }
                    if (session.isSigningIn && session.deviceUserCode.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ApertureLoadingIndicator(size = 18.dp, color = Color.White, strokeWidth = 2.dp)
                            Text("Waiting for MDBList sign-in…", style = MaterialTheme.typography.bodySmall, color = ApertureColors.TextSecondary)
                        }
                    }
                } else {
                    // Clean connected view matching Trakt and SIMKL — all lists now live on Home and Saved.
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White.copy(alpha = 0.06f),
                            border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.14f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = if (session.username.isNotBlank()) {
                                        "Connected as @${session.username}"
                                    } else {
                                        "Connected to MDBList"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                )
                                Text(
                                    text = "Watch History, Currently Watching, Watch Later, Collection, Rated, and all custom lists sync automatically and appear on Home and Saved.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ApertureColors.TextSecondary,
                                )
                                if (!syncStatus.isNullOrBlank()) {
                                    Text(
                                        text = syncStatus,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Button(
                                onClick = onSyncNow,
                                enabled = !isSyncing,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = Color.Black,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 46.dp)
                                    .apertureFocusRing(shape = CircleShape),
                            ) {
                                Text(if (isSyncing) "Syncing…" else "Sync Now")
                            }
                            TextButton(
                                onClick = onDisconnect,
                                modifier = Modifier
                                    .heightIn(min = 46.dp)
                                    .apertureFocusRing(shape = CircleShape),
                            ) {
                                Text("Disconnect", color = ApertureColors.ErrorRed)
                            }
                        }
                    }
                }
            }
        }
    }
}
