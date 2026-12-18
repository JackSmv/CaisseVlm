package com.caisse.vlm.ui.settings

import androidx.compose.material3.Surface
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Science
import androidx.activity.compose.LocalActivity
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.caisse.vlm.R
import com.caisse.vlm.data.SyncConfig
import com.caisse.vlm.i18n.AppLanguage
import com.caisse.vlm.i18n.L10n
import com.caisse.vlm.sync.SyncResult
import com.caisse.vlm.sync.SyncScheduler
import com.caisse.vlm.ui.AppViewModelProvider
import com.caisse.vlm.ui.Nav
import com.caisse.vlm.ui.components.ScreenHeader
import com.caisse.vlm.ui.components.SectionCard
import com.caisse.vlm.ui.theme.Cash
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun SettingsScreen(nav: Nav, viewModel: SettingsViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    val context = LocalContext.current
    val toast: (String) -> Unit = { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ScreenHeader(stringResource(R.string.tab_settings), subtitle = stringResource(R.string.settings_subtitle))
        AboutCard()
        SyncSection(viewModel, toast)
        SectionCard(title = stringResource(R.string.lists_title)) {
            LinkRow(Icons.Outlined.Category, stringResource(R.string.classifications), stringResource(R.string.classifications_help)) {
                nav.classifications()
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            LinkRow(Icons.Outlined.Event, stringResource(R.string.events), stringResource(R.string.events_help)) { nav.events() }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            LinkRow(Icons.Outlined.Science, stringResource(R.string.simulations), stringResource(R.string.simulations_subtitle)) { nav.simulations() }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            LinkRow(Icons.Outlined.History, stringResource(R.string.history), stringResource(R.string.history_help)) { nav.history() }
        }
        LanguageSection()
        ThemeSection()
    }
}

@Composable
private fun LinkRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LanguageSection() {
    val activity = LocalActivity.current
    SectionCard(title = stringResource(R.string.language)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppLanguage.entries.forEach { lang ->
                FilterChip(
                    selected = L10n.language == lang,
                    onClick = { if (L10n.language != lang && activity != null) L10n.change(activity, lang) },
                    label = { Text(lang.nativeName) },
                )
            }
        }
    }
}

@Composable
private fun SyncSection(viewModel: SettingsViewModel, onMessage: (String) -> Unit) {
    val context = LocalContext.current
    val config by viewModel.syncConfig.collectAsStateWithLifecycle()
    val status by viewModel.syncStatus.collectAsStateWithLifecycle()
    val pending by viewModel.pendingCount.collectAsStateWithLifecycle()
    val deviceName by viewModel.deviceName.collectAsStateWithLifecycle()
    var manual by remember { mutableStateOf(false) }
    var editDevice by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    var confirmDisconnect by remember { mutableStateOf(false) }

    val report: (SyncResult) -> Unit = { r ->
        if (r is SyncResult.Success) SyncScheduler.schedulePeriodic(context)
        onMessage(
            when (r) {
                is SyncResult.Success -> L10n.string(R.string.synced_result, r.sent, r.received)
                is SyncResult.Failure -> L10n.string(R.string.refresh_failed, r.message)
                SyncResult.NotConfigured -> L10n.string(R.string.sync_not_configured)
            }
        )
    }

    SectionCard(title = stringResource(R.string.sync_title)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val (icon, color, text) = when {
                !config.isConfigured -> Triple(Icons.Outlined.CloudOff, MaterialTheme.colorScheme.onSurfaceVariant, stringResource(R.string.sync_state_not_configured))
                status.running -> Triple(Icons.Outlined.CloudSync, MaterialTheme.colorScheme.primary, stringResource(R.string.sync_state_running))
                status.offline -> Triple(Icons.Outlined.CloudOff, MaterialTheme.colorScheme.secondary, stringResource(R.string.sync_offline))
                status.lastError != null -> Triple(Icons.Outlined.ErrorOutline, Cash.colors.expense, status.lastError!!)
                pending > 0 -> Triple(Icons.Outlined.CloudSync, MaterialTheme.colorScheme.primary, stringResource(R.string.sync_state_pending, pending))
                else -> Triple(Icons.Outlined.CloudDone, Cash.colors.income, stringResource(R.string.sync_state_up_to_date))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (status.running) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
                else Icon(icon, null, tint = color)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = color)
                    if (config.isConfigured) {
                        val last = if (status.lastSyncAt > 0) {
                            Instant.ofEpochMilli(status.lastSyncAt).atZone(ZoneId.systemDefault())
                                .format(DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", L10n.locale))
                        } else stringResource(R.string.never)
                        Text(
                            stringResource(R.string.last_sync, last), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (config.isConfigured && status.outdatedScript) {
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.tertiaryContainer) {
                    Text(stringResource(R.string.sync_outdated_script), Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
                }
            }
            if (!config.isConfigured) {
                Text(stringResource(R.string.sync_help), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(
                    onClick = {
                        scanConnectionCode(context) { c, error ->
                            if (c != null) viewModel.connect(c, report) else if (error != null) onMessage(error)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Outlined.QrCodeScanner, null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.scan_qr))
                }
                OutlinedButton(onClick = { manual = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.paste_code))
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { viewModel.syncNow(report) }, enabled = !status.running, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.Sync, null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.sync_now), maxLines = 1)
                    }
                    OutlinedButton(onClick = { sharing = true }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.QrCode2, null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.share_short), maxLines = 1)
                    }
                }
                TextButton(onClick = { confirmDisconnect = true }) {
                    Text(stringResource(R.string.disconnect), color = MaterialTheme.colorScheme.error)
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Row(
                Modifier.fillMaxWidth().clickable { editDevice = true }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.PhoneAndroid, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.device_name), style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(deviceName, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.device_name_help), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    if (manual) ManualConnectDialog(onDismiss = { manual = false }) { c ->
        manual = false
        viewModel.connect(c, report)
    }
    if (sharing) ShareConnectionDialog(config) { sharing = false }
    if (editDevice) {
        com.caisse.vlm.ui.edit.NameDialog(
            title = stringResource(R.string.device_name), initial = deviceName,
            onDismiss = { editDevice = false },
            onConfirm = { viewModel.setDeviceName(it); editDevice = false },
        )
    }
    if (confirmDisconnect) {
        AlertDialog(
            onDismissRequest = { confirmDisconnect = false },
            title = { Text(stringResource(R.string.disconnect)) },
            text = { Text(stringResource(R.string.disconnect_text)) },
            confirmButton = {
                TextButton(onClick = { confirmDisconnect = false; viewModel.connect(SyncConfig()) {} }) {
                    Text(stringResource(R.string.disconnect), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDisconnect = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** Connection by pasting the code given by the sheet (or typing the URL and the key). */
@Composable
private fun ManualConnectDialog(onDismiss: () -> Unit, onConnect: (SyncConfig) -> Unit) {
    var code by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var key by remember { mutableStateOf("") }
    val fromCode = SyncConfig.fromConnectionCode(code)
    val typed = SyncConfig(url, key).takeIf { url.trim().startsWith("https://") && key.isNotBlank() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.paste_code)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(code, { code = it }, label = { Text(stringResource(R.string.connection_code)) }, maxLines = 3)
                Text(stringResource(R.string.or_type_url_key), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(url, { url = it }, label = { Text(stringResource(R.string.script_url)) }, singleLine = true)
                OutlinedTextField(
                    key, { key = it }, label = { Text(stringResource(R.string.secret_key)) }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { (fromCode ?: typed)?.let(onConnect) }, enabled = fromCode != null || typed != null) {
                Text(stringResource(R.string.connect))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
