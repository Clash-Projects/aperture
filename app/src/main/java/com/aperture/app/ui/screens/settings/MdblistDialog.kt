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
                    // Connected view: Tabs + Search + Movies/TV Series Browser
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Watchlist", "My Lists", "Top Lists").forEachIndexed { idx, label ->
                                ApertureChip(
                                    label = label,
                                    selected = selectedListName.isBlank() && selectedTab == idx,
                                    onClick = {
                                        onBackFromList()
                                        selectedTab = idx
                                    },
                                )
                            }
                        }
                        TextButton(
                            onClick = onDisconnect,
                            modifier = Modifier.apertureFocusRing(shape = CircleShape),
                        ) {
                            Text("Disconnect", color = ApertureColors.ErrorRed)
                        }
                    }

                    // Search MDBList Movies & Shows
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (isTv && !isSearchEditing) {
                            Surface(
                                onClick = { isSearchEditing = true },
                                shape = CircleShape,
                                color = ApertureColors.Charcoal,
                                border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.16f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 46.dp)
                                    .apertureFocusRing(shape = CircleShape),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(Icons.Rounded.Search, contentDescription = null, tint = ApertureColors.TextTertiary, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = searchInput.ifBlank { "Search MDBList movies & TV... (Press OK)" },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (searchInput.isBlank()) ApertureColors.TextTertiary else Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        } else {
                            OutlinedTextField(
                                value = searchInput,
                                onValueChange = { searchInput = it },
                                placeholder = { Text("Search MDBList movies & TV…", color = ApertureColors.TextTertiary) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(
                                    onSearch = {
                                        keyboard?.hide()
                                        isSearchEditing = false
                                        onSearch(searchInput)
                                    },
                                ),
                                shape = CircleShape,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = ApertureColors.Charcoal,
                                    unfocusedContainerColor = ApertureColors.Charcoal,
                                    focusedBorderColor = Color.White.copy(alpha = 0.6f),
                                    unfocusedBorderColor = Color.White.copy(alpha = 0.16f),
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(searchFocus)
                                    .tvDpadVerticalFocusExit()
                                    .apertureFocusRing(shape = CircleShape),
                            )
                        }
                        if (searchInput.isNotBlank()) {
                            Button(
                                onClick = {
                                    isSearchEditing = false
                                    onSearch(searchInput)
                                },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                                modifier = Modifier
                                    .heightIn(min = 46.dp)
                                    .apertureFocusRing(shape = CircleShape),
                            ) {
                                Text("Go")
                            }
                        }
                    }

                    if (!errorMessage.isNullOrBlank()) {
                        Text(errorMessage, style = MaterialTheme.typography.bodySmall, color = ApertureColors.ErrorRed)
                    }

                    if (isLoading) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            ApertureLoadingIndicator(size = 32.dp, color = Color.White, strokeWidth = 2.dp)
                        }
                    } else if (selectedListName.isNotBlank()) {
                        MdblistMediaListView(selectedListItems, onPlayWithAddons)
                    } else {
                        when (selectedTab) {
                            0 -> MdblistMediaListView(watchlist, onPlayWithAddons)
                            1 -> MdblistCollectionsView(userLists, onOpenList, "No custom lists found on your account.")
                            else -> MdblistCollectionsView(topLists, onOpenList, "No community lists available.")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MdblistMediaListView(
    items: List<MediaItem>,
    onPlayWithAddons: (MediaItem) -> Unit,
) {
    if (items.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("No movies or TV series here yet.", style = MaterialTheme.typography.bodyMedium, color = ApertureColors.TextSecondary)
        }
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 310.dp),
    ) {
        items(items, key = { it.id }) { item ->
            val shape = RoundedCornerShape(16.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .apertureFocusRing(shape = shape)
                    .clip(shape)
                    .background(Color.White.copy(alpha = 0.06f))
                    .clickable { onPlayWithAddons(item) }
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(48.dp)
                        .aspectRatio(2f / 3f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(ApertureColors.CharcoalElevated),
                ) {
                    if (item.posterUrl.isNotBlank()) {
                        AsyncImage(
                            model = item.posterUrl,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val meta = listOf(
                        if (item.category == MediaCategory.TV_SERIES) "TV Series" else "Movie",
                        item.releaseYear,
                        item.rating.takeIf { it.isNotBlank() }?.let { "★ $it" }.orEmpty(),
                    ).filter { it.isNotBlank() }.joinToString(" · ")
                    Text(meta, style = MaterialTheme.typography.labelSmall, color = ApertureColors.TextTertiary, maxLines = 1)
                }
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Stream with addons",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
private fun MdblistCollectionsView(
    lists: List<MdblistListSummary>,
    onOpenList: (MdblistListSummary) -> Unit,
    emptyText: String,
) {
    if (lists.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(emptyText, style = MaterialTheme.typography.bodyMedium, color = ApertureColors.TextSecondary)
        }
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 310.dp),
    ) {
        items(lists, key = { it.id }) { list ->
            val shape = RoundedCornerShape(16.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .apertureFocusRing(shape = shape)
                    .clip(shape)
                    .background(Color.White.copy(alpha = 0.06f))
                    .clickable { onOpenList(list) }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(list.name, style = MaterialTheme.typography.titleSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val meta = buildString {
                        append("${list.itemCount} items")
                        if (list.isDynamic) append(" · Dynamic")
                        if (list.likes > 0) append(" · ${list.likes} likes")
                    }
                    Text(meta, style = MaterialTheme.typography.labelSmall, color = ApertureColors.TextTertiary)
                }
                Text("Open", style = MaterialTheme.typography.labelMedium, color = Color.White)
            }
        }
    }
}
