package dev.ridho.agdnsc.feature.settingsapp

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ridho.agdnsc.BuildConfig
import dev.ridho.agdnsc.R
import dev.ridho.agdnsc.domain.model.ThemeMode
import dev.ridho.agdnsc.feature.backup.BackupViewModel
import dev.ridho.agdnsc.ui.components.ConfirmDialog
import dev.ridho.agdnsc.ui.components.KeyValueRow
import dev.ridho.agdnsc.ui.components.SectionCard
import dev.ridho.agdnsc.ui.components.ToggleRow

@Composable
fun AppSettingsScreen(
    viewModel: AppSettingsViewModel,
    backupViewModel: BackupViewModel,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme by viewModel.themeMode.collectAsStateWithLifecycle()
    val advanced by viewModel.advancedMode.collectAsStateWithLifecycle()
    val session by viewModel.session.collectAsStateWithLifecycle()
    val backup by backupViewModel.state.collectAsStateWithLifecycle()
    var confirmSignOut by remember { mutableStateOf(false) }

    val data = session.data

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let(backupViewModel::writeExport) }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(backupViewModel::readImport) }
    val backupFileName = stringResource(R.string.backup_file_name)

    backup.pendingRestore?.let {
        ConfirmDialog(
            title = stringResource(R.string.backup_restore_title),
            text = stringResource(R.string.backup_restore_text),
            confirmLabel = stringResource(R.string.backup_apply),
            danger = true,
            onConfirm = backupViewModel::applyRestore,
            onDismiss = backupViewModel::dismissRestore
        )
    }

    if (confirmSignOut) {
        ConfirmDialog(
            title = stringResource(R.string.sign_out_title),
            text = stringResource(R.string.sign_out_text),
            confirmLabel = stringResource(R.string.sign_out),
            danger = true,
            onConfirm = {
                confirmSignOut = false
                onSignOut()
            },
            onDismiss = { confirmSignOut = false }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(
                title = stringResource(R.string.appearance),
                subtitle = stringResource(R.string.appearance_sub)
            ) {
                Text(
                    stringResource(R.string.theme),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = theme == mode,
                            onClick = { viewModel.setTheme(mode) },
                            label = { Text(stringResource(themeLabel(mode))) }
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.dynamic_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            SectionCard(
                title = stringResource(R.string.mode_section),
                subtitle = stringResource(R.string.mode_section_sub)
            ) {
                ToggleRow(
                    title = stringResource(R.string.advanced_mode),
                    subtitle = stringResource(R.string.advanced_mode_sub),
                    checked = advanced,
                    onCheckedChange = viewModel::setAdvanced
                )
            }
        }

        item {
            SectionCard(
                title = stringResource(R.string.account),
                subtitle = stringResource(R.string.account_sub)
            ) {
                KeyValueRow(stringResource(R.string.email), data?.email ?: stringResource(R.string.no_value))
                KeyValueRow(
                    stringResource(R.string.plan),
                    data?.license?.type?.name ?: stringResource(R.string.no_value)
                )
                KeyValueRow(
                    stringResource(R.string.access_level),
                    data?.accessLevel?.name ?: stringResource(R.string.no_value)
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(onClick = { confirmSignOut = true }) {
                        Text(stringResource(R.string.sign_out))
                    }
                }
            }
        }

        item {
            SectionCard(
                title = stringResource(R.string.backup_title),
                subtitle = stringResource(R.string.backup_sub)
            ) {
                if (backup.working) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = { exportLauncher.launch(backupFileName) },
                        enabled = !backup.working
                    ) { Text(stringResource(R.string.backup_export)) }
                    TextButton(
                        onClick = { importLauncher.launch(arrayOf("application/json", "text/plain")) },
                        enabled = !backup.working
                    ) { Text(stringResource(R.string.backup_import)) }
                }
                Text(
                    stringResource(R.string.backup_warning),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val restored = backup.message?.split(":")
                when {
                    restored != null && restored.size == 5 -> Text(
                        stringResource(
                            R.string.backup_restored,
                            restored[1].toIntOrNull() ?: 0,
                            restored[2].toIntOrNull() ?: 0,
                            restored[3].toIntOrNull() ?: 0,
                            restored[4].toIntOrNull() ?: 0
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    backup.message == "export_ok" -> Text(
                        stringResource(R.string.backup_exported),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                backup.error?.let { code ->
                    Text(
                        when (code) {
                            "export_failed" -> stringResource(R.string.backup_export_failed)
                            else -> stringResource(R.string.backup_parse_failed)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        item {
            SectionCard(
                title = stringResource(R.string.about),
                subtitle = stringResource(R.string.app_name)
            ) {
                KeyValueRow(stringResource(R.string.version), BuildConfig.VERSION_NAME)
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(R.string.about_text),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun themeLabel(mode: ThemeMode): Int = when (mode) {
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.DARK -> R.string.theme_dark
}
