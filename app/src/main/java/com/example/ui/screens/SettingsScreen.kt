package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.prefs.BoothSettings
import com.example.domain.CooldownEngine

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: BoothSettings,
    onUpdateCooldownMinutes: (Int) -> Unit,
    onUpdateBoothName: (String) -> Unit,
    onUpdateLogBlocked: (Boolean) -> Unit,
    onUpdateSound: (Boolean) -> Unit,
    onUpdateHaptic: (Boolean) -> Unit,
    onUpdateAutoResetSeconds: (Int) -> Unit,
    onUpdateDarkTheme: (Boolean) -> Unit,
    onClearLocalCache: () -> Unit,
    modifier: Modifier = Modifier
) {
    var customMinutesInput by rememberSaveable { mutableStateOf(settings.cooldownMinutes.toString()) }
    var boothNameInput by rememberSaveable { mutableStateOf(settings.boothName) }
    var showClearDialog by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(settings.cooldownMinutes) {
        customMinutesInput = settings.cooldownMinutes.toString()
    }
    LaunchedEffect(settings.boothName) {
        boothNameInput = settings.boothName
    }

    val cooldownPresets = listOf(1, 5, 15, 30, 60, 240, 1440)
    val autoResetOptions = listOf(0 to "Manual", 3 to "3s", 5 to "5s")

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Cooldown & Booth Setup",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )

            // Rolling Cooldown Duration Card
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Timer,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "Rolling Cooldown Window",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Current: ${CooldownEngine.formatDurationLabel(settings.cooldownMinutes)} (${settings.cooldownMinutes} min)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        cooldownPresets.forEach { preset ->
                            FilterChip(
                                selected = settings.cooldownMinutes == preset,
                                onClick = { onUpdateCooldownMinutes(preset) },
                                label = { Text(CooldownEngine.formatDurationLabel(preset)) },
                                modifier = Modifier.testTag("cooldown_preset_$preset")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = customMinutesInput,
                            onValueChange = { customMinutesInput = it.filter(Char::isDigit) },
                            label = { Text("Custom minutes") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("custom_cooldown_input")
                        )
                        Button(
                            onClick = {
                                val parsed = customMinutesInput.toIntOrNull()
                                if (parsed != null && parsed >= 1) {
                                    onUpdateCooldownMinutes(parsed)
                                }
                            },
                            modifier = Modifier.testTag("apply_cooldown_button")
                        ) {
                            Text("Apply")
                        }
                    }
                }
            }

            // Booth Station Identity Card
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Crew Station Name",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Recorded on every scan in the Google Sheet so crew know which phone or booth handed out the last sample.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = boothNameInput,
                            onValueChange = { boothNameInput = it },
                            label = { Text("Booth / Phone Label") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("booth_name_input")
                        )
                        Button(
                            onClick = { onUpdateBoothName(boothNameInput) },
                            modifier = Modifier.testTag("save_booth_name_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Save,
                                contentDescription = "Save booth name"
                            )
                        }
                    }
                }
            }

            // Scanner Behavior & Theme Toggles
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Enforcement & Alerts",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    SettingToggleRow(
                        title = "Log Blocked Attempts",
                        subtitle = "Record denied cooldown scans in the Google Sheet audit trail",
                        checked = settings.logBlockedAttempts,
                        onCheckedChange = onUpdateLogBlocked,
                        tag = "toggle_log_blocked"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    SettingToggleRow(
                        title = "Audio Chimes",
                        subtitle = "Play distinct approval and cooldown warning tones",
                        checked = settings.soundEnabled,
                        onCheckedChange = onUpdateSound,
                        tag = "toggle_sound"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    SettingToggleRow(
                        title = "Haptic Vibration",
                        subtitle = "Vibrate on scan decision for noisy expo halls",
                        checked = settings.hapticEnabled,
                        onCheckedChange = onUpdateHaptic,
                        tag = "toggle_haptic"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    SettingToggleRow(
                        title = "Dark Event Ops Theme",
                        subtitle = "High-contrast dark display for booth visibility",
                        checked = settings.darkTheme,
                        onCheckedChange = onUpdateDarkTheme,
                        tag = "toggle_dark_theme"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Auto-Ready After Scan",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            autoResetOptions.forEach { (sec, label) ->
                                FilterChip(
                                    selected = settings.autoResetSeconds == sec,
                                    onClick = { onUpdateAutoResetSeconds(sec) },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = { showClearDialog = true },
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("clear_cache_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = null
                )
                Spacer(Modifier.width(8.dp))
                Text("Clear Local Scan Cache")
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Clear Local Scan Cache?") },
            text = {
                Text("This clears locally cached scan records on this phone. Any scans already synced to your Google Sheet remain intact and will re-sync on the next poll.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearDialog = false
                        onClearLocalCache()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Clear Cache")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag)
        )
    }
}
