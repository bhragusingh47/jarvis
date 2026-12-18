package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.ChatSessionEntity
import com.example.ui.JarvisSection
import com.example.ui.theme.AmberPreview
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.DeepSlateNavy
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElevatedNavy
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.GlassBorderBlue
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.VoidBlack

fun JarvisSection.icon(selected: Boolean): ImageVector = when (this) {
    JarvisSection.HOME -> if (selected) Icons.Filled.Home else Icons.Outlined.Home
    JarvisSection.CHAT -> if (selected) Icons.AutoMirrored.Filled.Chat else Icons.AutoMirrored.Outlined.Chat
    JarvisSection.TASKS -> if (selected) Icons.Filled.CheckCircle else Icons.Outlined.CheckCircle
    JarvisSection.MEMORY -> if (selected) Icons.Filled.Memory else Icons.Outlined.Memory
    JarvisSection.SETTINGS -> if (selected) Icons.Filled.Settings else Icons.Outlined.Settings
}

@Composable
fun Modifier.jarvisHudBackground(): Modifier = this.drawWithCache {
    val verticalBrush = Brush.verticalGradient(
        colors = listOf(VoidBlack, MidnightSurface, VoidBlack)
    )
    val cyanRadial = Brush.radialGradient(
        colors = listOf(ElectricCyan.copy(alpha = 0.09f), Color.Transparent),
        center = Offset(size.width * 0.85f, size.height * 0.12f),
        radius = size.maxDimension * 0.55f
    )
    val blueRadial = Brush.radialGradient(
        colors = listOf(Color(0xFF1D4ED8).copy(alpha = 0.08f), Color.Transparent),
        center = Offset(size.width * 0.12f, size.height * 0.82f),
        radius = size.maxDimension * 0.45f
    )
    onDrawBehind {
        drawRect(brush = verticalBrush)
        drawCircle(brush = cyanRadial)
        drawCircle(brush = blueRadial)
    }
}

@Composable
fun JarvisStatusBadge(
    isLiveAiEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "pulse")
    val alpha by transition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )
    val dotColor = if (isLiveAiEnabled) EmeraldOnline else AmberPreview
    val label = if (isLiveAiEnabled) "GEMINI LIVE" else "OFFLINE"

    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = dotColor.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor.copy(alpha = alpha))
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = dotColor,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun JarvisSidebarContent(
    currentSection: JarvisSection,
    sessions: List<ChatSessionEntity>,
    activeSessionId: Long?,
    pendingTaskCount: Int,
    memoryCount: Int,
    isLiveAiEnabled: Boolean,
    onSelectSection: (JarvisSection) -> Unit,
    onNewChat: () -> Unit,
    onOpenSession: (Long) -> Unit,
    onDeleteSession: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .width(292.dp)
            .background(MidnightSurface)
            .border(width = 1.dp, color = GlassBorderBlue.copy(alpha = 0.45f))
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Image(
                painter = painterResource(R.drawable.img_jarvis_avatar),
                contentDescription = stringResource(R.string.cd_jarvis_avatar),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .border(1.5.dp, ElectricCyan.copy(alpha = 0.7f), CircleShape)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "JARVIS",
                    style = MaterialTheme.typography.titleLarge,
                    color = CyanGlow,
                    letterSpacing = 1.5.sp
                )
                Text(
                    text = "EN • हिंदी Assistant",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            JarvisStatusBadge(isLiveAiEnabled = isLiveAiEnabled)
        }

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = onNewChat,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("sidebar_new_chat_button"),
            shape = MaterialTheme.shapes.small,
            colors = ButtonDefaults.buttonColors(
                containerColor = ElectricCyan,
                contentColor = VoidBlack
            )
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = stringResource(R.string.cd_new_chat),
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "New Conversation",
                style = MaterialTheme.typography.labelLarge
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "NAVIGATION",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )

        JarvisSection.entries.forEach { section ->
            val selected = currentSection == section
            val badgeCount = when (section) {
                JarvisSection.TASKS -> pendingTaskCount
                JarvisSection.MEMORY -> memoryCount
                else -> 0
            }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp)
                    .clip(MaterialTheme.shapes.small)
                    .clickable { onSelectSection(section) }
                    .testTag("sidebar_nav_${section.name.lowercase()}"),
                shape = MaterialTheme.shapes.small,
                color = if (selected) ElectricCyan.copy(alpha = 0.14f) else Color.Transparent,
                border = if (selected) BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)) else null
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = section.icon(selected),
                        contentDescription = section.label,
                        tint = if (selected) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = section.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) CyanGlow else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    if (badgeCount > 0) {
                        Surface(
                            shape = CircleShape,
                            color = ElevatedNavy,
                            border = BorderStroke(1.dp, GlassBorderBlue)
                        ) {
                            Text(
                                text = badgeCount.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanGlow,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = GlassBorderBlue.copy(alpha = 0.5f))
        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "CHAT HISTORY",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(sessions, key = { it.id }) { session ->
                val isActive = session.id == activeSessionId && currentSection == JarvisSection.CHAT
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .clickable { onOpenSession(session.id) },
                    shape = MaterialTheme.shapes.small,
                    color = if (isActive) DeepSlateNavy else Color.Transparent,
                    border = if (isActive) BorderStroke(1.dp, GlassBorderBlue) else null
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = session.title,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isActive) CyanGlow else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { onDeleteSession(session.id) }) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Delete conversation ${session.title}",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
