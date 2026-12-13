package dev.ridho.agdnsc.feature.devices

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ridho.agdnsc.R
import dev.ridho.agdnsc.domain.model.Device
import dev.ridho.agdnsc.domain.model.DeviceType
import dev.ridho.agdnsc.feature.home.PrivateDnsInspector
import dev.ridho.agdnsc.feature.home.PrivateDnsMatch
import dev.ridho.agdnsc.ui.components.Badge
import dev.ridho.agdnsc.ui.components.Banner
import dev.ridho.agdnsc.ui.components.ConfirmDialog
import dev.ridho.agdnsc.ui.components.ScreenTopBar
import dev.ridho.agdnsc.ui.components.SectionCard
import dev.ridho.agdnsc.ui.components.ToggleRow

@Composable
fun DevicesScreen(
    viewModel: DevicesViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onMessage: (String) -> Unit = {}
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(state.error) {
        state.error?.let {
            onMessage(it)
            viewModel.clearError()
        }
    }

    val message = state.message
    val messageLabel = message?.let { messageText(it) }
    LaunchedEffect(messageLabel) {
        if (messageLabel != null) {
            onMessage(messageLabel)
            viewModel.clearMessage()
        }
    }

    if (state.selected != null) {
        // Tombol back sistem kembali ke daftar perangkat, bukan keluar ke Home.
        BackHandler { viewModel.closeDevice() }
        DeviceDetailScreen(
            state = state,
            viewModel = viewModel,
            onBack = viewModel::closeDevice,
            modifier = modifier
        )
    } else {
        DeviceListScreen(
            state = state,
            viewModel = viewModel,
            onBack = onBack,
            modifier = modifier
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeviceListScreen(
    state: DevicesUiState,
    viewModel: DevicesViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var creating by remember { mutableStateOf(false) }

    if (creating) {
        CreateDeviceDialog(
            busy = state.busy,
            onDismiss = { creating = false },
            onConfirm = { name, type ->
                viewModel.create(name, type)
                creating = false
            }
        )
    }

    Column(modifier = modifier.fillMaxWidth()) {
        ScreenTopBar(
            title = stringResource(R.string.devices_title),
            onBack = onBack
        ) {
            if (!state.loading) {
                TextButton(onClick = { creating = true }, enabled = !state.readOnly) {
                    Text(stringResource(R.string.devices_new))
                }
            }
        }

        PullToRefreshBox(
            isRefreshing = state.loading,
            onRefresh = viewModel::refresh,
            modifier = Modifier.fillMaxWidth()
        ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Text(
                    stringResource(R.string.devices_subtitle, state.devices.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (state.readOnly) {
                item { Banner(stringResource(R.string.read_only)) }
            }

            item {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = viewModel::setQuery,
                    label = { Text(stringResource(R.string.devices_search)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (state.devices.isEmpty() && !state.loading) {
                item {
                    Column {
                        Text(
                            stringResource(R.string.devices_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            stringResource(R.string.devices_empty_steps),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
            }

            if (state.visible.isEmpty() && state.devices.isNotEmpty()) {
                item {
                    Text(
                        stringResource(R.string.devices_no_match),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            items(items = state.visible, key = { it.id }) { device ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.openDevice(device.id) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            device.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            stringResource(
                                device.type?.let { typeName(it) } ?: R.string.devices_unknown_type
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (device.id in state.pending) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Switch(
                            checked = device.protectionEnabled,
                            onCheckedChange = { checked ->
                                viewModel.setProtection(device.id, checked)
                            },
                            enabled = !state.readOnly
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun CreateDeviceDialog(
    busy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(DeviceType.ANDROID) }
    var menu by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.devices_new)) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(64) },
                    label = { Text(stringResource(R.string.device_name_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Box {
                    TextButton(onClick = { menu = true }) {
                        Text(
                            stringResource(
                                R.string.device_type_value,
                                stringResource(typeName(type.apiValue))
                            )
                        )
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DeviceType.entries.forEach { entry ->
                            DropdownMenuItem(
                                text = { Text(stringResource(typeName(entry.apiValue))) },
                                onClick = {
                                    type = entry
                                    menu = false
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name, type.apiValue) },
                enabled = name.isNotBlank() && !busy
            ) { Text(stringResource(R.string.device_create)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
private fun DeviceDetailScreen(
    state: DevicesUiState,
    viewModel: DevicesViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val device = state.selected ?: return
    val clipboard = LocalClipboardManager.current
    var confirmDelete by remember { mutableStateOf(false) }
    var name by remember(device.id, device.name) { mutableStateOf(device.name) }
    var ipv4 by remember { mutableStateOf("") }
    val profileKind = remember { mutableStateOf(true) }

    val profileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/x-apple-aspen-config")
    ) { uri ->
        uri?.let { viewModel.downloadProfile(profileKind.value, it) }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(R.string.device_delete_title),
            text = stringResource(R.string.device_delete_text, device.name),
            confirmLabel = stringResource(R.string.device_delete),
            danger = true,
            onConfirm = {
                confirmDelete = false
                viewModel.deleteDevice(device.id)
            },
            onDismiss = { confirmDelete = false }
        )
    }

    Column(modifier = modifier.fillMaxWidth()) {
        ScreenTopBar(title = device.name, onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
        Text(
            stringResource(
                device.type?.let { typeName(it) } ?: R.string.devices_unknown_type
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (state.readOnly) {
            Banner(stringResource(R.string.read_only))
        }

        SectionCard(
            title = stringResource(R.string.device_settings_title),
            subtitle = stringResource(R.string.device_settings_sub)
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(64) },
                label = { Text(stringResource(R.string.device_name_hint)) },
                singleLine = true,
                enabled = !state.readOnly,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = { viewModel.saveName(name) },
                    enabled = !state.readOnly && name.isNotBlank() && name.trim() != device.name && !state.busy
                ) { Text(stringResource(R.string.save)) }
            }
            ToggleRow(
                title = stringResource(R.string.protection_title),
                subtitle = stringResource(R.string.device_protection_sub),
                checked = device.protectionEnabled,
                enabled = !state.readOnly,
                pending = device.id in state.pending,
                onCheckedChange = { viewModel.setProtection(device.id, it) }
            )
        }

        SectionCard(
            title = stringResource(R.string.device_connection),
            subtitle = stringResource(R.string.device_connection_sub)
        ) {
            if (device.addresses.isEmpty) {
                Text(
                    stringResource(R.string.device_no_address),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                AddressRow(stringResource(R.string.device_doh), device.addresses.doh) {
                    clipboard.setText(AnnotatedString(it))
                }
                AddressRow(stringResource(R.string.device_dot), device.addresses.dot) {
                    clipboard.setText(AnnotatedString(it))
                }
                AddressRow(stringResource(R.string.device_doq), device.addresses.doq) {
                    clipboard.setText(AnnotatedString(it))
                }
            }
            Spacer(Modifier.height(8.dp))
            val ctx = LocalContext.current
            val dnsState = remember(device.id) { PrivateDnsInspector.inspect(ctx) }
            val match = PrivateDnsInspector.matchDeviceDot(dnsState.hostname, device.addresses.dot)
            if (match != PrivateDnsMatch.NONE) {
                val badgeText = when (match) {
                    PrivateDnsMatch.EXACT -> stringResource(R.string.private_dns_match_exact)
                    PrivateDnsMatch.REVERSED -> stringResource(R.string.private_dns_match_reversed)
                    PrivateDnsMatch.MISMATCH -> stringResource(
                        R.string.private_dns_match_other,
                        dnsState.hostname.orEmpty()
                    )
                    PrivateDnsMatch.NONE -> ""
                }
                Badge(
                    text = badgeText,
                    color = if (match == PrivateDnsMatch.MISMATCH) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(6.dp))
            }
            Text(
                stringResource(R.string.device_private_dns_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = {
                    runCatching {
                        ctx.startActivity(
                            android.content.Intent(android.provider.Settings.ACTION_WIRELESS_SETTINGS)
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }) {
                    Text(stringResource(R.string.open_network_settings))
                }
            }
        }

        SectionCard(
            title = stringResource(R.string.device_doh_auth),
            subtitle = stringResource(R.string.device_doh_auth_sub)
        ) {
            ToggleRow(
                title = stringResource(R.string.device_doh_auth_enable),
                subtitle = stringResource(R.string.device_doh_auth_enable_sub),
                checked = device.dohAuthEnabled,
                enabled = !state.readOnly && !state.busy,
                onCheckedChange = { enabled ->
                    if (enabled) viewModel.enableDohAuth() else viewModel.disableDohAuth()
                }
            )
            ToggleRow(
                title = stringResource(R.string.device_doh_auth_only),
                subtitle = stringResource(R.string.device_doh_auth_only_sub),
                checked = device.detectDohAuthOnly,
                enabled = !state.readOnly && device.dohAuthEnabled && !state.busy,
                onCheckedChange = viewModel::setDetectDohAuthOnly
            )
            AddressRow(stringResource(R.string.device_doh_auth_url), device.addresses.dohAuth) {
                clipboard.setText(AnnotatedString(it))
            }
            if (device.dohAuthEnabled && device.addresses.dohAuth == null) {
                Text(
                    stringResource(R.string.device_auth_url_missing),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = viewModel::resetDohPassword,
                    enabled = device.dohAuthEnabled && !state.readOnly && !state.busy
                ) { Text(stringResource(R.string.device_reset_password)) }
            }
        }

        SectionCard(
            title = stringResource(R.string.device_ios_profile),
            subtitle = stringResource(R.string.device_ios_profile_sub)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = {
                        profileKind.value = true
                        profileLauncher.launch("${device.name}-doh.mobileconfig")
                    },
                    enabled = !state.busy
                ) { Text(stringResource(R.string.device_profile_doh)) }
                TextButton(
                    onClick = {
                        profileKind.value = false
                        profileLauncher.launch("${device.name}-dot.mobileconfig")
                    },
                    enabled = !state.busy
                ) { Text(stringResource(R.string.device_profile_dot)) }
            }
        }

        if (state.dedicatedLimit > 0) {
            SectionCard(
                title = stringResource(R.string.device_dedicated),
                subtitle = stringResource(R.string.device_dedicated_sub)
            ) {
                if (state.dedicatedIpv4.isEmpty()) {
                    Text(
                        stringResource(R.string.device_dedicated_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    state.dedicatedIpv4.forEach { ip ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                ip,
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { viewModel.unlinkDedicatedIpv4(ip) },
                                enabled = !state.readOnly && !state.busy
                            ) { Text(stringResource(R.string.device_unlink)) }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = ipv4,
                    onValueChange = { ipv4 = it.take(45) },
                    label = { Text(stringResource(R.string.device_dedicated_hint)) },
                    singleLine = true,
                    enabled = !state.readOnly,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = {
                            viewModel.linkDedicatedIpv4(ipv4)
                            ipv4 = ""
                        },
                        enabled = !state.readOnly && ipv4.isNotBlank() && !state.busy
                    ) { Text(stringResource(R.string.device_link)) }
                }
            }
        }

        SectionCard(
            title = stringResource(R.string.device_danger),
            subtitle = stringResource(R.string.device_danger_sub)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(
                    onClick = { confirmDelete = true },
                    enabled = !state.readOnly && !state.busy
                ) { Text(stringResource(R.string.device_delete)) }
            }
        }
        }
    }
}

@Composable
private fun AddressRow(label: String, value: String?, onCopy: (String) -> Unit) {
    if (value.isNullOrBlank()) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                value,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
            )
        }
        TextButton(onClick = { onCopy(value) }) {
            Text(stringResource(R.string.device_copy))
        }
    }
}

@Composable
private fun messageText(code: String): String = stringResource(
    when (code) {
        DeviceMessages.CREATED -> R.string.device_created
        DeviceMessages.DELETED -> R.string.device_deleted
        DeviceMessages.PROFILE_SAVED -> R.string.device_profile_saved
        DeviceMessages.DOH_AUTH_ON -> R.string.device_doh_auth_on
        DeviceMessages.DOH_AUTH_OFF -> R.string.device_doh_auth_off
        DeviceMessages.PASSWORD_RESET -> R.string.device_password_reset
        else -> R.string.device_saved
    }
)

private fun typeName(apiValue: String): Int = when (apiValue.uppercase()) {
    "ANDROID" -> R.string.device_type_android
    "IOS" -> R.string.device_type_ios
    "WINDOWS" -> R.string.device_type_windows
    "MAC" -> R.string.device_type_mac
    "LINUX" -> R.string.device_type_linux
    "ROUTER" -> R.string.device_type_router
    "SMART_TV" -> R.string.device_type_tv
    "GAME_CONSOLE" -> R.string.device_type_console
    else -> R.string.devices_unknown_type
}
