package com.example.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.SheetSyncStatus
import com.example.data.prefs.BoothSettings
import com.example.domain.ConnectionMode
import com.example.domain.CooldownEngine
import com.example.ui.SheetSetupState

@Composable
fun SheetSyncScreen(
    settings: BoothSettings,
    syncStatus: SheetSyncStatus,
    setupState: SheetSetupState,
    hasGoogleToken: Boolean,
    onAuthorizeGoogle: (Activity) -> Unit,
    onCreateNewSheet: (title: String) -> Unit,
    onConnectExistingSheet: (urlOrId: String, tabName: String) -> Unit,
    onConnectAppsScriptBridge: (url: String, label: String) -> Unit,
    onSyncNow: () -> Unit,
    onDisconnectSheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? Activity

    var newSheetTitle by rememberSaveable { mutableStateOf("SampleGuard Booth 2026") }
    var existingSheetUrlOrId by rememberSaveable { mutableStateOf(settings.spreadsheetId) }
    var existingTabName by rememberSaveable { mutableStateOf(settings.sheetTabName.ifBlank { "Scans" }) }
    var bridgeUrlInput by rememberSaveable { mutableStateOf(settings.appsScriptUrl) }
    var bridgeLabelInput by rememberSaveable { mutableStateOf("Shared Booth Sheet") }
    var showAppsScriptGuide by rememberSaveable { mutableStateOf(false) }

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
                text = "Google Sheet Database",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )

            // Hero Artwork Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .clip(RoundedCornerShape(20.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_booth_sync_hero),
                    contentDescription = "Multi-phone Google Sheet sync illustration",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Current Connection Status Card
            CurrentSyncStatusCard(
                settings = settings,
                syncStatus = syncStatus,
                onCopyId = { id ->
                    copyToClipboard(context, "Google Sheet ID", id)
                },
                onSyncNow = onSyncNow,
                onDisconnect = onDisconnectSheet
            )

            if (!setupState.message.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (setupState.isError) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    border = BorderStroke(
                        1.dp,
                        if (setupState.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (setupState.isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                        }
                        Text(
                            text = setupState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (setupState.isError) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            }
                        )
                    }
                }
            }

            // Option 1: Direct Google Account OAuth 2.0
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
                            imageVector = Icons.Rounded.TableChart,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Option 1 · Direct Google Sheets OAuth",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Text(
                        text = "Sign in with your Google Account to create a new SampleGuard Sheet or connect an existing spreadsheet URL across all crew phones.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Button(
                        onClick = { activity?.let(onAuthorizeGoogle) },
                        enabled = !setupState.isBusy && activity != null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("authorize_google_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Login,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (hasGoogleToken) {
                                val email = settings.connectedUserEmail.ifBlank { "Google Account" }
                                "Authorized ($email) · Refresh"
                            } else {
                                "Authorize Google Sheets"
                            }
                        )
                    }

                    OutlinedTextField(
                        value = newSheetTitle,
                        onValueChange = { newSheetTitle = it },
                        label = { Text("New Sheet Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    FilledTonalButton(
                        onClick = { onCreateNewSheet(newSheetTitle) },
                        enabled = hasGoogleToken && !setupState.isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("create_new_sheet_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddCircleOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Create & Link New SampleGuard Sheet")
                    }

                    Spacer(Modifier.height(2.dp))

                    OutlinedTextField(
                        value = existingSheetUrlOrId,
                        onValueChange = { existingSheetUrlOrId = it },
                        label = { Text("Or Paste Existing Google Sheet URL / ID") },
                        placeholder = { Text("https://docs.google.com/spreadsheets/d/...") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("existing_sheet_input")
                    )

                    OutlinedTextField(
                        value = existingTabName,
                        onValueChange = { existingTabName = it },
                        label = { Text("Sheet Tab Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedButton(
                        onClick = { onConnectExistingSheet(existingSheetUrlOrId, existingTabName) },
                        enabled = hasGoogleToken && existingSheetUrlOrId.isNotBlank() && !setupState.isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("connect_existing_sheet_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Connect Existing Sheet")
                    }
                }
            }

            // Option 2: Apps Script Booth Bridge (for loaner crew phones)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Option 2 · Booth Bridge URL",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        TextButton(
                            onClick = { showAppsScriptGuide = true },
                            modifier = Modifier.testTag("apps_script_guide_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Code,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Script")
                        }
                    }

                    Text(
                        text = "Ideal for loaner crew phones without Google logins: paste a deployed Google Apps Script Web App URL.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = bridgeUrlInput,
                        onValueChange = { bridgeUrlInput = it },
                        label = { Text("Apps Script Web App URL (HTTPS)") },
                        placeholder = { Text("https://script.google.com/macros/s/.../exec") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bridge_url_input")
                    )

                    OutlinedTextField(
                        value = bridgeLabelInput,
                        onValueChange = { bridgeLabelInput = it },
                        label = { Text("Booth Sheet Label") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    FilledTonalButton(
                        onClick = { onConnectAppsScriptBridge(bridgeUrlInput, bridgeLabelInput) },
                        enabled = bridgeUrlInput.isNotBlank() && !setupState.isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("connect_bridge_button")
                    ) {
                        Text("Connect Booth Bridge")
                    }
                }
            }
        }
    }

    if (showAppsScriptGuide) {
        AppsScriptGuideDialog(
            onCopyScript = {
                copyToClipboard(context, "SampleGuard Apps Script", APPS_SCRIPT_TEMPLATE)
            },
            onDismiss = { showAppsScriptGuide = false }
        )
    }
}

@Composable
private fun CurrentSyncStatusCard(
    settings: BoothSettings,
    syncStatus: SheetSyncStatus,
    onCopyId: (String) -> Unit,
    onSyncNow: () -> Unit,
    onDisconnect: () -> Unit
) {
    val isConnected = settings.isSheetConnected
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (isConnected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            1.dp,
            if (isConnected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (isConnected) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                    contentDescription = null,
                    tint = if (isConnected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when (settings.connectionMode) {
                            ConnectionMode.GOOGLE_OAUTH_SHEET -> settings.spreadsheetTitle.ifBlank { "Google Sheet Linked" }
                            ConnectionMode.APPS_SCRIPT_BRIDGE -> settings.spreadsheetTitle.ifBlank { "Booth Bridge Linked" }
                            ConnectionMode.LOCAL_ONLY -> "Local Device Mode"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = when (syncStatus) {
                            is SheetSyncStatus.LiveSynced ->
                                "Synced ${CooldownEngine.formatLocalTime(syncStatus.lastSyncMs)} · ${syncStatus.remoteRowCount} rows"
                            is SheetSyncStatus.Syncing -> "Syncing with Google Sheet…"
                            is SheetSyncStatus.NeedsReauth -> syncStatus.message
                            is SheetSyncStatus.SyncError -> syncStatus.message
                            is SheetSyncStatus.LocalOnly -> "Scans stored locally until a Google Sheet is connected."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (settings.spreadsheetId.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Sheet ID (share with other crew phones)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = settings.spreadsheetId,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(onClick = { onCopyId(settings.spreadsheetId) }) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "Copy Spreadsheet ID"
                            )
                        }
                    }
                }
            }

            if (isConnected) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onSyncNow,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Sync Now")
                    }
                    OutlinedButton(
                        onClick = onDisconnect,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Text("Disconnect")
                    }
                }
            }
        }
    }
}

@Composable
private fun AppsScriptGuideDialog(
    onCopyScript: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Google Apps Script Booth Bridge") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "1. Open your Google Sheet → Extensions → Apps Script.\n2. Paste this script, click Deploy → New deployment → Web app (Execute as: Me, Who has access: Anyone).\n3. Paste the Web App URL into SampleGuard on every crew phone.",
                    style = MaterialTheme.typography.bodySmall
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = APPS_SCRIPT_TEMPLATE,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = onCopyScript) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Copy Script")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
}

private const val APPS_SCRIPT_TEMPLATE = """function getScansSheet() {
  const ss = SpreadsheetApp.getActiveSpreadsheet();
  let sheet = ss.getSheetByName('Scans');
  if (!sheet) {
    sheet = ss.insertSheet('Scans');
    sheet.appendRow(['ScanID','MembershipID','TimestampISO','TimestampMs','BoothName','CrewEmail','Status','Notes']);
  }
  return sheet;
}
function doGet(e) {
  const sheet = getScansSheet();
  const rows = sheet.getDataRange().getValues().map(r => r.map(String));
  return ContentService.createTextOutput(JSON.stringify({
    ok: true,
    sheetTitle: SpreadsheetApp.getActiveSpreadsheet().getName(),
    rows: rows
  })).setMimeType(ContentService.MimeType.JSON);
}
function doPost(e) {
  const p = JSON.parse(e.postData.contents);
  const sheet = getScansSheet();
  sheet.appendRow([p.scanId, p.membershipId, p.timestampIso, String(p.timestampMs), p.boothName, p.crewEmail, p.status, p.notes]);
  return ContentService.createTextOutput(JSON.stringify({ ok: true }))
    .setMimeType(ContentService.MimeType.JSON);
}"""
