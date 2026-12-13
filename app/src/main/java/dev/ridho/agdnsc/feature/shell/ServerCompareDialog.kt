package dev.ridho.agdnsc.feature.shell

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.ridho.agdnsc.R
import dev.ridho.agdnsc.core.network.ApiResult
import dev.ridho.agdnsc.di.AppContainer
import dev.ridho.agdnsc.domain.model.DnsServer
import dev.ridho.agdnsc.domain.model.ServerSettings
import dev.ridho.agdnsc.feature.presets.PresetCatalog
import dev.ridho.agdnsc.ui.components.Divider
import dev.ridho.agdnsc.ui.components.KeyValueRow

@Composable
fun ServerCompareDialog(
    servers: List<DnsServer>,
    container: AppContainer,
    onDismiss: () -> Unit
) {
    if (servers.size < 2) {
        onDismiss()
        return
    }
    var left by remember { mutableStateOf(servers[0]) }
    var right by remember { mutableStateOf(servers[1]) }
    var leftMenu by remember { mutableStateOf(false) }
    var rightMenu by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var leftSettings by remember { mutableStateOf<ServerSettings?>(null) }
    var rightSettings by remember { mutableStateOf<ServerSettings?>(null) }

    LaunchedEffect(left.id, right.id) {
        loading = true
        val l = container.serverRepository.fetchSettings(left.id)
        val r = container.serverRepository.fetchSettings(right.id)
        leftSettings = (l as? ApiResult.Success)?.data
        rightSettings = (r as? ApiResult.Success)?.data
        loading = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.compare_servers_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        OutlinedButton(
                            onClick = { leftMenu = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(left.name, maxLines = 1)
                        }
                        DropdownMenu(expanded = leftMenu, onDismissRequest = { leftMenu = false }) {
                            servers.forEach { s ->
                                DropdownMenuItem(
                                    text = { Text(s.name) },
                                    onClick = {
                                        left = s
                                        leftMenu = false
                                    }
                                )
                            }
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        OutlinedButton(
                            onClick = { rightMenu = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(right.name, maxLines = 1)
                        }
                        DropdownMenu(expanded = rightMenu, onDismissRequest = { rightMenu = false }) {
                            servers.forEach { s ->
                                DropdownMenuItem(
                                    text = { Text(s.name) },
                                    onClick = {
                                        right = s
                                        rightMenu = false
                                    }
                                )
                            }
                        }
                    }
                }

                Divider()

                if (loading) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else if (leftSettings != null && rightSettings != null) {
                    val a = leftSettings!!
                    val b = rightSettings!!
                    val diffs = PresetCatalog.changes(a, b)
                    val aFilters = a.filterLists.filters.count { it.enabled }
                    val bFilters = b.filterLists.filters.count { it.enabled }
                    val aRules = a.userRules.rules.size
                    val bRules = b.userRules.rules.size

                    KeyValueRow(
                        stringResource(R.string.compare_active_filters),
                        "$aFilters vs $bFilters"
                    )
                    KeyValueRow(
                        stringResource(R.string.compare_user_rules),
                        "$aRules vs $bRules"
                    )
                    Spacer(Modifier.height(4.dp))
                    if (diffs.isEmpty() && aFilters == bFilters && aRules == bRules) {
                        Text(
                            stringResource(R.string.compare_identical),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        diffs.forEach { diff ->
                            Text(
                                "• ${stringResource(diff.labelRes)}: " +
                                    "${stringResource(diff.fromRes)} vs ${stringResource(diff.toRes)}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Normal
                            )
                        }
                    }
                } else {
                    Text(
                        stringResource(R.string.settings_unavailable),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.dismiss))
            }
        }
    )
}
