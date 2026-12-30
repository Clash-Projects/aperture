package com.aperture.app.ui.screens.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.aperture.app.ui.components.LocalIsTv
import com.aperture.app.ui.theme.ApertureColors

/**
 * Full-screen translucent overlay shared by tracker integrations (Trakt, MDBList, SIMKL).
 * Gives every integration generous breathing room on both Android TV and mobile/tablet,
 * with a centered logo header, calm typography, and zero cramped dialog boxes.
 */
@Composable
internal fun IntegrationFullScreenOverlay(
    title: String,
    subtitle: String,
    logoResId: Int,
    logoShape: Shape = CircleShape,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    footerActions: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val isTv = LocalIsTv.current
    var closeFocused by remember { mutableStateOf(false) }
    val closeScale by animateFloatAsState(
        targetValue = if (closeFocused) 1.16f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "integration_close_scale",
    )
    val closeBgAlpha by animateFloatAsState(
        targetValue = if (closeFocused) 0.16f else 0.06f,
        animationSpec = tween(140, easing = FastOutSlowInEasing),
        label = "integration_close_bg",
    )
    val closeTint by animateColorAsState(
        targetValue = if (closeFocused) Color.White else Color.White.copy(alpha = 0.72f),
        animationSpec = tween(140, easing = FastOutSlowInEasing),
        label = "integration_close_tint",
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF1B1F2B).copy(alpha = 0.96f),
                            Color(0xFF0A0B0F).copy(alpha = 0.98f),
                            ApertureColors.PureBlack,
                        ),
                    ),
                )
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = if (isTv) 48.dp else 24.dp, vertical = if (isTv) 28.dp else 18.dp),
            ) {
                // Top bar with subtle borderless Close button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusGroup(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Integration",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White.copy(alpha = 0.44f),
                    )
                    val closeInteraction = remember { MutableInteractionSource() }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(44.dp)
                            .graphicsLayer { scaleX = closeScale; scaleY = closeScale }
                            .onFocusChanged { closeFocused = it.isFocused }
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = closeBgAlpha))
                            .clickable(
                                interactionSource = closeInteraction,
                                indication = null,
                                onClick = onDismiss,
                            ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = closeTint,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                // Centered spacious content column
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(if (isTv) 20.dp else 18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = if (isTv) 560.dp else 460.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 12.dp),
                    ) {
                        // Soft translucent glow behind logo
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(if (isTv) 108.dp else 96.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(if (isTv) 108.dp else 96.dp)
                                    .background(
                                        Brush.radialGradient(
                                            colors = listOf(
                                                Color.White.copy(alpha = 0.10f),
                                                Color.Transparent,
                                            ),
                                        ),
                                        shape = CircleShape,
                                    ),
                            )
                            Image(
                                painter = painterResource(logoResId),
                                contentDescription = title,
                                modifier = Modifier
                                    .size(if (isTv) 68.dp else 62.dp)
                                    .clip(logoShape),
                            )
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = title,
                                style = if (isTv) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.62f),
                                textAlign = TextAlign.Center,
                            )
                        }

                        Spacer(Modifier.height(4.dp))

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusGroup(),
                            content = content,
                        )
                    }
                }

                // Bottom footer actions row
                if (footerActions != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusGroup()
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        footerActions()
                    }
                }
            }
        }
    }
}
