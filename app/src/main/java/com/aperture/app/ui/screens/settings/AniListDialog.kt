package com.aperture.app.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import com.aperture.app.data.tracker.AniListAuthRepository
import com.aperture.app.data.tracker.AniListSessionState
import com.aperture.app.ui.components.ApertureLoadingIndicator
import com.aperture.app.ui.components.LocalIsTv
import com.aperture.app.ui.components.apertureFocusRing
import com.aperture.app.ui.theme.ApertureColors

/**
 * Full-screen solid dark AniList integration screen supporting official OAuth 2.0 Implicit Grant
 * and direct access token sign-in (works cleanly on both Mobile and Android TV).
 */
@Composable
fun AniListDialog(
    session: AniListSessionState,
    onSaveClientId: (String) -> Unit,
    onConnectBrowser: () -> Unit,
    onSignInWithToken: (String) -> Unit,
    onRefresh: () -> Unit,
    onCancelSignIn: () -> Unit,
    onDisconnect: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isTv = LocalIsTv.current
    var clientIdInput by remember(session.clientId) { mutableStateOf(session.clientId) }
    var showCustomClientId by remember { mutableStateOf(false) }
    var tokenInput by remember { mutableStateOf("") }
    val needsClientIdInput = !isTv && (!session.hasBuiltInClientId || showCustomClientId)
    val trimmedClientId = clientIdInput.trim()
    val canSignInWithBrowser = if (needsClientIdInput) {
        trimmedClientId.isNotBlank() && trimmedClientId.all(Char::isDigit)
    } else {
        session.hasBuiltInClientId
    }

    IntegrationFullScreenOverlay(
        title = "AniList",
        subtitle = when {
            session.isConnected && session.username.isNotBlank() -> "Connected as ${session.username}"
            session.isConnected -> "Connected"
            session.isSigningIn -> "Waiting for authorization…"
            else -> "Anime & Manga · Official GraphQL OAuth"
        },
        logoContent = {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(if (isTv) 68.dp else 62.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF02A9FF)),
            ) {
                Text(
                    text = "AL",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                )
            }
        },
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
            }
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(50)),
            ) {
                Text("Close", color = Color.White.copy(alpha = 0.72f))
            }
        },
    ) {
        if (!session.errorMessage.isNullOrBlank()) {
            Text(
                text = session.errorMessage,
                color = ApertureColors.ErrorRed,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
        }

        if (session.isConnected) {
            Text(
                text = "${session.animeCount} anime • ${session.mangaCount} manga in your AniList account",
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            if (!session.statusMessage.isNullOrBlank()) {
                Text(
                    text = session.statusMessage,
                    color = Color.White.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                )
            }
            Button(
                onClick = onRefresh,
                enabled = !session.isRefreshing,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                modifier = Modifier
                    .fillMaxWidth(0.75f)
                    .heightIn(min = 50.dp)
                    .apertureFocusRing(shape = RoundedCornerShape(50)),
            ) {
                Text(if (session.isRefreshing) "Refreshing…" else "Refresh Stats", fontWeight = FontWeight.SemiBold)
            }
        } else {
            if (session.isSigningIn) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ApertureLoadingIndicator(size = 20.dp, color = Color.White, strokeWidth = 2.dp)
                    Text(
                        text = session.statusMessage ?: "Waiting for AniList…",
                        color = Color.White.copy(alpha = 0.72f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            } else if (isTv && !session.hasBuiltInClientId) {
                Text(
                    text = "Generate an AniList access token on your phone or computer and paste it below to connect.",
                    color = Color.White.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                )
            } else if (!session.hasBuiltInClientId || showCustomClientId) {
                Text(
                    text = "Create a free client at anilist.co/settings/developer with Redirect URL:\n${AniListAuthRepository.REDIRECT_URI}",
                    color = Color.White.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                )
            } else {
                Text(
                    text = "Sign in with your AniList account in your browser. Aperture will verify and connect automatically.",
                    color = Color.White.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                )
            }

            if (session.hasBuiltInClientId || !isTv) {
                Button(
                    onClick = {
                        if (needsClientIdInput) {
                            onSaveClientId(clientIdInput)
                        } else if (session.hasBuiltInClientId && session.clientId.isNotBlank()) {
                            onSaveClientId("")
                        }
                        onConnectBrowser()
                    },
                    enabled = canSignInWithBrowser && !session.isSigningIn,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                    modifier = Modifier
                        .fillMaxWidth(0.8f)
                        .heightIn(min = 50.dp)
                        .apertureFocusRing(shape = RoundedCornerShape(50)),
                ) {
                    Text("Sign in with AniList", fontWeight = FontWeight.SemiBold)
                }
            }

            if (!isTv && needsClientIdInput) {
                OutlinedTextField(
                    value = clientIdInput,
                    onValueChange = {
                        clientIdInput = it
                        onSaveClientId(it)
                    },
                    label = { Text("AniList Client ID") },
                    placeholder = { Text("Numeric Client ID") },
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
            } else if (!isTv && session.hasBuiltInClientId) {
                TextButton(
                    onClick = { showCustomClientId = true },
                    modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(50)),
                ) {
                    Text("Use custom Client ID", color = Color.White.copy(alpha = 0.72f))
                }
            }

            OutlinedTextField(
                value = tokenInput,
                onValueChange = { tokenInput = it },
                label = { Text(if (isTv) "Paste AniList Access Token" else "Or paste Access Token") },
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
            OutlinedButton(
                onClick = { onSignInWithToken(tokenInput) },
                enabled = tokenInput.trim().isNotBlank() && !session.isSigningIn,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .fillMaxWidth(0.8f)
                    .heightIn(min = 48.dp)
                    .apertureFocusRing(shape = RoundedCornerShape(50)),
            ) {
                Text("Connect with Token", color = Color.White)
            }
        }
    }
}
