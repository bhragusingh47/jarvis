package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.preferences.LanguageMode
import com.example.data.preferences.PersonalityStyle
import com.example.data.preferences.UserSettings
import com.example.data.preferences.VoiceLanguage
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.DeepCobaltContainer
import com.example.ui.theme.DeepSlateNavy
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.GlassBorderBlue
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.VoidBlack

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: UserSettings,
    userEmail: String?,
    userDisplayName: String?,
    isLiveAiEnabled: Boolean,
    onUpdateUserName: (String) -> Unit,
    onUpdateLanguageMode: (LanguageMode) -> Unit,
    onUpdateVoiceLanguage: (VoiceLanguage) -> Unit,
    onUpdatePersonalityStyle: (PersonalityStyle) -> Unit,
    onUpdateAutoSpeakReplies: (Boolean) -> Unit,
    onClearAllChats: () -> Unit,
    onClearAllMemories: () -> Unit,
    onSignOut: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var nameDraft by remember(settings.userName) { mutableStateOf(settings.userName) }
    var confirmClearChats by remember { mutableStateOf(false) }
    var confirmClearMemories by remember { mutableStateOf(false) }
    var confirmSignOut by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text(
                    text = "System Settings",
                    style = MaterialTheme.typography.headlineSmall
                )
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f)),
                    colors = CardDefaults.cardColors(containerColor = DeepSlateNavy)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.VerifiedUser,
                            contentDescription = null,
                            tint = EmeraldOnline,
                            modifier = Modifier.size(28.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = userDisplayName?.takeIf { it.isNotBlank() } ?: "Google Account Connected",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = userEmail?.takeIf { it.isNotBlank() } ?: "Private Memory Vault Synced",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = { confirmSignOut = true },
                            modifier = Modifier.height(48.dp).testTag("sign_out_button"),
                            border = BorderStroke(1.dp, GlassBorderBlue)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = null,
                                tint = CyanGlow,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Sign Out", color = CyanGlow)
                        }
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, GlassBorderBlue),
                    colors = CardDefaults.cardColors(containerColor = DeepSlateNavy)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Profile Name",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = nameDraft,
                                onValueChange = { nameDraft = it },
                                singleLine = true,
                                label = { Text("How Jarvis addresses you") },
                                modifier = Modifier.weight(1f).testTag("settings_name_input")
                            )
                            Button(
                                onClick = {
                                    onUpdateUserName(nameDraft)
                                    onShowSnackbar("Profile name updated")
                                },
                                modifier = Modifier.height(48.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricCyan,
                                    contentColor = VoidBlack
                                )
                            ) {
                                Text("Save")
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, GlassBorderBlue),
                    colors = CardDefaults.cardColors(containerColor = DeepSlateNavy)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Conversation Language",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Choose how Jarvis responds across English and हिंदी.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            LanguageMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = settings.languageMode == mode,
                                    onClick = { onUpdateLanguageMode(mode) },
                                    label = { Text(mode.displayName) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = DeepCobaltContainer,
                                        selectedLabelColor = CyanGlow
                                    )
                                )
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, GlassBorderBlue),
                    colors = CardDefaults.cardColors(containerColor = DeepSlateNavy)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Voice Input Language (Mic)",
                            style = MaterialTheme.typography.titleMedium
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            VoiceLanguage.entries.forEach { lang ->
                                FilterChip(
                                    selected = settings.voiceLanguage == lang,
                                    onClick = { onUpdateVoiceLanguage(lang) },
                                    label = { Text(lang.displayName) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = DeepCobaltContainer,
                                        selectedLabelColor = CyanGlow
                                    )
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Auto-Speak Responses",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "Speak Gemini responses aloud in English or हिंदी",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.autoSpeakReplies,
                                onCheckedChange = onUpdateAutoSpeakReplies,
                                modifier = Modifier.testTag("settings_auto_speak_switch")
                            )
                        }
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, GlassBorderBlue),
                    colors = CardDefaults.cardColors(containerColor = DeepSlateNavy)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Jarvis Personality",
                            style = MaterialTheme.typography.titleMedium
                        )
                        PersonalityStyle.entries.forEach { style ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = settings.personalityStyle == style,
                                    onClick = { onUpdatePersonalityStyle(style) }
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Column {
                                    Text(
                                        text = style.displayName,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = style.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.4f)),
                    colors = CardDefaults.cardColors(containerColor = DeepSlateNavy)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Data Controls",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { confirmClearChats = true },
                                modifier = Modifier.weight(1f).height(48.dp),
                                border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.6f))
                            ) {
                                Text("Clear Chats", color = CrimsonAlert)
                            }
                            OutlinedButton(
                                onClick = { confirmClearMemories = true },
                                modifier = Modifier.weight(1f).height(48.dp),
                                border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.6f))
                            ) {
                                Text("Clear Memory", color = CrimsonAlert)
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmClearChats) {
        AlertDialog(
            onDismissRequest = { confirmClearChats = false },
            containerColor = MidnightSurface,
            title = { Text("Clear all chat history?") },
            text = { Text("This deletes all saved conversations on this device.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmClearChats = false
                        onClearAllChats()
                        onShowSnackbar("Chat history cleared")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert, contentColor = VoidBlack)
                ) {
                    Text("Clear")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearChats = false }) { Text("Cancel") }
            }
        )
    }

    if (confirmClearMemories) {
        AlertDialog(
            onDismissRequest = { confirmClearMemories = false },
            containerColor = MidnightSurface,
            title = { Text("Clear Memory Vault?") },
            text = { Text("This removes all personal memory facts stored for Jarvis.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmClearMemories = false
                        onClearAllMemories()
                        onShowSnackbar("Memory vault cleared")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert, contentColor = VoidBlack)
                ) {
                    Text("Clear")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearMemories = false }) { Text("Cancel") }
            }
        )
    }

    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            containerColor = MidnightSurface,
            title = { Text("Sign out of Google?") },
            text = { Text("Your private Cloud Memory Vault remains safely saved to your Google account.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmSignOut = false
                        onSignOut()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = VoidBlack)
                ) {
                    Text("Sign Out")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmSignOut = false }) { Text("Cancel") }
            }
        )
    }
}
