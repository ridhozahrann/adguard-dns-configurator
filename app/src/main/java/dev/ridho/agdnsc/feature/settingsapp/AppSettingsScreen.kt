package dev.ridho.agdnsc.feature.settingsapp

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ridho.agdnsc.BuildConfig
import dev.ridho.agdnsc.domain.model.ThemeMode
import dev.ridho.agdnsc.ui.components.ConfirmDialog
import dev.ridho.agdnsc.ui.components.KeyValueRow
import dev.ridho.agdnsc.ui.components.SectionCard
import dev.ridho.agdnsc.ui.components.ToggleRow

@Composable
fun AppSettingsScreen(
    viewModel: AppSettingsViewModel,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme by viewModel.themeMode.collectAsStateWithLifecycle()
    val advanced by viewModel.advancedMode.collectAsStateWithLifecycle()
    val session by viewModel.session.collectAsStateWithLifecycle()
    var confirmSignOut by remember { mutableStateOf(false) }

    val data = session.data

    if (confirmSignOut) {
        ConfirmDialog(
            title = "Sign out?",
            text = "The API key is deleted from this device. Your AdGuard DNS configuration stays the same.",
            confirmLabel = "Sign out",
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
            SectionCard(title = "Appearance", subtitle = "Applies to the whole app.") {
                Text(
                    "Theme",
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
                        androidx.compose.material3.FilterChip(
                            selected = theme == mode,
                            onClick = { viewModel.setTheme(mode) },
                            label = { Text(themeLabel(mode)) }
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "Dynamic color follows your wallpaper on Android 12 and newer.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            SectionCard(
                title = "Mode",
                subtitle = "Simple hides technical options; Advanced shows everything."
            ) {
                ToggleRow(
                    title = "Advanced mode",
                    subtitle = "Show IP logging, auto-connect, and access settings.",
                    checked = advanced,
                    onCheckedChange = viewModel::setAdvanced
                )
            }
        }

        item {
            SectionCard(title = "Account", subtitle = "Session on this device.") {
                KeyValueRow("Email", data?.email ?: "—")
                KeyValueRow("Plan", data?.license?.type?.name ?: "—")
                KeyValueRow("Access", data?.accessLevel?.name ?: "—")
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(onClick = { confirmSignOut = true }) { Text("Sign out") }
                }
            }
        }

        item {
            SectionCard(title = "About", subtitle = "AdGuard DNS Configurator") {
                KeyValueRow("Version", BuildConfig.VERSION_NAME)
                Spacer(Modifier.height(6.dp))
                Text(
                    "This app is not affiliated with AdGuard. It changes configuration only through " +
                        "the official AdGuard DNS API.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun themeLabel(mode: ThemeMode): String = when (mode) {
    ThemeMode.SYSTEM -> "System"
    ThemeMode.LIGHT -> "Light"
    ThemeMode.DARK -> "Dark"
}
