package dev.ridho.agdnsc.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ridho.agdnsc.domain.model.BlockingMode
import dev.ridho.agdnsc.domain.model.ServerSettings
import dev.ridho.agdnsc.ui.components.Banner
import dev.ridho.agdnsc.ui.components.Divider
import dev.ridho.agdnsc.ui.components.KeyValueRow
import dev.ridho.agdnsc.ui.components.SectionCard
import dev.ridho.agdnsc.ui.components.ToggleRow

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings = state.settings
    var showTtlDialog by remember { mutableStateOf(false) }

    LaunchedEffect(state.error) {
        state.error?.let {
            onMessage(it)
            viewModel.clearError()
        }
    }

    if (showTtlDialog && settings != null) {
        TtlDialog(
            initial = settings.blockTtlSeconds,
            onDismiss = { showTtlDialog = false },
            onConfirm = {
                viewModel.setBlockTtlSeconds(it)
                showTtlDialog = false
            }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (state.offline) item { Banner("Mode offline: perubahan tidak dapat disimpan.") }
        if (state.readOnly) item { Banner("Akun ini hanya bisa dilihat (read-only).") }
        if (state.stale) item { Banner("Menampilkan data tersimpan, sedang menyegarkan...") }

        item {
            SectionCard(
                title = state.serverName.ifBlank { "Pengaturan server" },
                subtitle = "Perubahan langsung dikirim ke AdGuard DNS."
            ) {
                ToggleRow(
                    title = "Mode lanjutan",
                    subtitle = "Tampilkan opsi teknis: IP logging, auto-connect, access settings.",
                    checked = state.advanced,
                    onCheckedChange = viewModel::setAdvanced
                )
            }
        }

        if (settings == null) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    if (state.loading) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Pengaturan belum tersedia.", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            return@LazyColumn
        }

        item {
            ProtectionSection(
                settings = settings,
                readOnly = state.readOnly,
                pending = state.pending,
                onToggle = viewModel::setBoolean,
                onEditTtl = { showTtlDialog = true }
            )
        }

        item {
            PrivacySection(
                settings = settings,
                advanced = state.advanced,
                readOnly = state.readOnly,
                pending = state.pending,
                onToggle = viewModel::setBoolean
            )
        }

        item {
            SafebrowsingSection(
                settings = settings,
                readOnly = state.readOnly,
                pending = state.pending,
                onToggle = viewModel::setBoolean,
                onModeChange = viewModel::setBlockingMode
            )
        }

        item {
            FilterSection(
                settings = settings,
                readOnly = state.readOnly,
                pending = state.pending,
                onToggle = viewModel::setBoolean
            )
        }

        item {
            ParentalSection(
                settings = settings,
                readOnly = state.readOnly,
                pending = state.pending,
                onToggle = viewModel::setBoolean
            )
        }

        item {
            UserRulesSection(
                settings = settings,
                readOnly = state.readOnly,
                pending = state.pending,
                onToggle = viewModel::setBoolean
            )
        }

        if (state.advanced) {
            item {
                AccessSection(
                    settings = settings,
                    readOnly = state.readOnly,
                    pending = state.pending,
                    onToggle = viewModel::setBoolean
                )
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            Text(
                "Editor daftar filter, aturan pengguna, jadwal parental, dan access list tersedia di rilis berikutnya.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ProtectionSection(
    settings: ServerSettings,
    readOnly: Boolean,
    pending: Set<String>,
    onToggle: (String, Boolean) -> Unit,
    onEditTtl: () -> Unit
) {
    SectionCard(title = "Proteksi", subtitle = "Sakelar utama dan perilaku respons blokir.") {
        ToggleRow(
            title = "Blokir iklan & pelacak",
            subtitle = "Sakelar utama untuk server ini.",
            checked = settings.protectionEnabled,
            enabled = !readOnly,
            pending = "protection_enabled" in pending,
            badge = "Penting",
            onCheckedChange = { onToggle("protection_enabled", it) }
        )
        Divider()
        KeyValueRow("TTL respons blokir", "${settings.blockTtlSeconds} detik")
        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = onEditTtl, enabled = !readOnly) { Text("Ubah TTL") }
        }
    }
}

@Composable
private fun PrivacySection(
    settings: ServerSettings,
    advanced: Boolean,
    readOnly: Boolean,
    pending: Set<String>,
    onToggle: (String, Boolean) -> Unit
) {
    SectionCard(
        title = "Privasi & koneksi",
        subtitle = "Memblokir mekanisme pengumpulan data dari browser dan sistem."
    ) {
        ToggleRow(
            title = "Blokir Chrome prefetch",
            subtitle = "Cegah Chrome memuat tautan sebelum diklik.",
            checked = settings.blockChromePrefetch,
            enabled = !readOnly,
            pending = "block_chrome_prefetch" in pending,
            onCheckedChange = { onToggle("block_chrome_prefetch", it) }
        )
        ToggleRow(
            title = "Blokir Firefox Canary",
            subtitle = "Blokir domain telemetri eksperimental Firefox.",
            checked = settings.blockFirefoxCanary,
            enabled = !readOnly,
            pending = "block_firefox_canary" in pending,
            onCheckedChange = { onToggle("block_firefox_canary", it) }
        )
        ToggleRow(
            title = "Blokir Private Relay",
            subtitle = "Cegah penggunaan Apple Private Relay.",
            checked = settings.blockPrivateRelay,
            enabled = !readOnly,
            pending = "block_private_relay" in pending,
            onCheckedChange = { onToggle("block_private_relay", it) }
        )
        if (advanced) {
            Divider()
            ToggleRow(
                title = "Catat IP klien",
                subtitle = "Menyimpan IP di query log. Matikan untuk privasi lebih baik.",
                checked = settings.ipLogEnabled,
                enabled = !readOnly,
                pending = "ip_log_enabled" in pending,
                badge = "Advanced",
                onCheckedChange = { onToggle("ip_log_enabled", it) }
            )
            ToggleRow(
                title = "Auto-connect device",
                subtitle = "Izinkan perangkat terhubung otomatis lewat tautan.",
                checked = settings.autoConnectDevicesEnabled,
                enabled = !readOnly,
                pending = "auto_connect_devices_enabled" in pending,
                badge = "Advanced",
                onCheckedChange = { onToggle("auto_connect_devices_enabled", it) }
            )
        }
    }
}

@Composable
private fun SafebrowsingSection(
    settings: ServerSettings,
    readOnly: Boolean,
    pending: Set<String>,
    onToggle: (String, Boolean) -> Unit,
    onModeChange: (BlockingMode) -> Unit
) {
    val safe = settings.safebrowsing
    SectionCard(title = "Safebrowsing", subtitle = "Perlindungan dari domain berbahaya dan penipuan.") {
        ToggleRow(
            title = "Aktifkan safebrowsing",
            subtitle = "Sakelar induk untuk semua opsi keamanan di bawah.",
            checked = safe.enabled,
            enabled = !readOnly,
            pending = "safebrowsing_settings.enabled" in pending,
            onCheckedChange = { onToggle("safebrowsing_settings.enabled", it) }
        )
        ToggleRow(
            title = "Blokir domain berbahaya",
            subtitle = "Phishing, malware, dan scam.",
            checked = safe.blockDangerousDomains,
            enabled = safe.enabled && !readOnly,
            pending = "safebrowsing_settings.block_dangerous_domains" in pending,
            onCheckedChange = { onToggle("safebrowsing_settings.block_dangerous_domains", it) }
        )
        ToggleRow(
            title = "Blokir domain baru (NRD)",
            subtitle = "Domain yang baru terdaftar sering dipakai untuk penipuan.",
            checked = safe.blockNrd,
            enabled = safe.enabled && !readOnly,
            pending = "safebrowsing_settings.block_nrd" in pending,
            onCheckedChange = { onToggle("safebrowsing_settings.block_nrd", it) }
        )
        ToggleRow(
            title = "Proteksi homoglyph (IDN)",
            subtitle = "Cegah domain yang menyerupai huruf/karakter lain.",
            checked = safe.homoglyph,
            enabled = safe.enabled && !readOnly,
            pending = "safebrowsing_settings.homoglyph_protection_enabled" in pending,
            onCheckedChange = { onToggle("safebrowsing_settings.homoglyph_protection_enabled", it) }
        )
        ToggleRow(
            title = "Proteksi typosquatting",
            subtitle = "Cegah domain salah ketik yang mirip situs populer.",
            checked = safe.typosquatting,
            enabled = safe.enabled && !readOnly,
            pending = "safebrowsing_settings.typosquatting_protection_enabled" in pending,
            onCheckedChange = { onToggle("safebrowsing_settings.typosquatting_protection_enabled", it) }
        )

        Divider()
        Text(
            "Mode pemblokiran",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(top = 4.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BlockingMode.entries
                .filter { it != BlockingMode.UNKNOWN && it != BlockingMode.CUSTOM_IP }
                .forEach { mode ->
                    FilterChip(
                        selected = settings.blockingMode.mode == mode,
                        onClick = { onModeChange(mode) },
                        enabled = !readOnly,
                        label = { Text(blockingModeLabel(mode)) }
                    )
                }
        }
    }
}

private fun blockingModeLabel(mode: BlockingMode): String = when (mode) {
    BlockingMode.NONE -> "Nonaktif"
    BlockingMode.NULL_IP -> "Null IP"
    BlockingMode.REFUSED -> "Refused"
    BlockingMode.NXDOMAIN -> "NXDOMAIN"
    BlockingMode.CUSTOM_IP -> "Custom IP"
    BlockingMode.UNKNOWN -> "—"
}

@Composable
private fun FilterSection(
    settings: ServerSettings,
    readOnly: Boolean,
    pending: Set<String>,
    onToggle: (String, Boolean) -> Unit
) {
    val filters = settings.filterLists
    val active = filters.filters.count { it.enabled }
    SectionCard(title = "Filter lists", subtitle = "Daftar filter yang aktif di server ini.") {
        ToggleRow(
            title = "Aktifkan semua filter",
            subtitle = "Sakelar induk untuk daftar filter.",
            checked = filters.enabled,
            enabled = !readOnly,
            pending = "filter_lists_settings.enabled" in pending,
            onCheckedChange = { onToggle("filter_lists_settings.enabled", it) }
        )
        Divider()
        KeyValueRow("Filter terpasang", "${filters.filters.size}")
        KeyValueRow("Filter aktif", "$active")
        if (filters.filters.isEmpty()) {
            Text(
                "Belum ada filter terpasang. Pengelolaan daftar filter hadir di rilis berikutnya.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}

@Composable
private fun ParentalSection(
    settings: ServerSettings,
    readOnly: Boolean,
    pending: Set<String>,
    onToggle: (String, Boolean) -> Unit
) {
    val parental = settings.parental
    SectionCard(title = "Parental control", subtitle = "Kontrol konten dan safe search.") {
        ToggleRow(
            title = "Aktifkan parental control",
            subtitle = "Sakelar induk untuk semua opsi di bawah.",
            checked = parental.enabled,
            enabled = !readOnly,
            pending = "parental_control_settings.enabled" in pending,
            onCheckedChange = { onToggle("parental_control_settings.enabled", it) }
        )
        ToggleRow(
            title = "Blokir konten dewasa",
            subtitle = "Memblokir situs untuk usia 18+.",
            checked = parental.blockAdult,
            enabled = parental.enabled && !readOnly,
            pending = "parental_control_settings.block_adult_websites_enabled" in pending,
            onCheckedChange = { onToggle("parental_control_settings.block_adult_websites_enabled", it) }
        )
        ToggleRow(
            title = "Safe search mesin pencari",
            subtitle = "Memaksa hasil pencarian aman pada mesin pencari yang didukung.",
            checked = parental.enginesSafeSearch,
            enabled = parental.enabled && !readOnly,
            pending = "parental_control_settings.engines_safe_search_enabled" in pending,
            onCheckedChange = { onToggle("parental_control_settings.engines_safe_search_enabled", it) }
        )
        ToggleRow(
            title = "Safe search YouTube",
            subtitle = "Menyaring video yang tidak sesuai untuk anak.",
            checked = parental.youtubeSafeSearch,
            enabled = parental.enabled && !readOnly,
            pending = "parental_control_settings.youtube_safe_search_enabled" in pending,
            onCheckedChange = { onToggle("parental_control_settings.youtube_safe_search_enabled", it) }
        )
        if (parental.blockedServices.isNotEmpty()) {
            Divider()
            KeyValueRow("Layanan diblokir", "${parental.blockedServices.count { it.enabled }}")
        }
        if (parental.schedule.isNotEmpty()) {
            KeyValueRow("Jadwal aktif", "Diatur")
        }
    }
}

@Composable
private fun UserRulesSection(
    settings: ServerSettings,
    readOnly: Boolean,
    pending: Set<String>,
    onToggle: (String, Boolean) -> Unit
) {
    SectionCard(title = "Aturan pengguna", subtitle = "Blokir/izinkan domain khusus (syntax AdGuard).") {
        ToggleRow(
            title = "Aktifkan aturan pengguna",
            subtitle = "Matikan sementara tanpa menghapus aturan.",
            checked = settings.userRules.enabled,
            enabled = !readOnly,
            pending = "user_rules_settings.enabled" in pending,
            onCheckedChange = { onToggle("user_rules_settings.enabled", it) }
        )
        Divider()
        KeyValueRow("Jumlah aturan", "${settings.userRules.rules.size}")
        Text(
            "Editor aturan hadir di rilis berikutnya (M2).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp)
        )
    }
}

@Composable
private fun AccessSection(
    settings: ServerSettings,
    readOnly: Boolean,
    pending: Set<String>,
    onToggle: (String, Boolean) -> Unit
) {
    val access = settings.access
    SectionCard(
        title = "Access settings",
        subtitle = "Batasi klien yang boleh memakai server ini."
    ) {
        ToggleRow(
            title = "Aktifkan access settings",
            subtitle = "Atur daftar klien yang diizinkan/diblokir.",
            checked = access.enabled,
            enabled = !readOnly,
            pending = "access_settings.enabled" in pending,
            onCheckedChange = { onToggle("access_settings.enabled", it) }
        )
        ToggleRow(
            title = "Blokir scanner dikenal",
            subtitle = "Tolak permintaan dari pemindai DNS publik.",
            checked = access.blockKnownScanners,
            enabled = access.enabled && !readOnly,
            pending = "access_settings.block_known_scanners" in pending,
            onCheckedChange = { onToggle("access_settings.block_known_scanners", it) }
        )
        Divider()
        KeyValueRow("Allowed clients", "${access.allowedClients.size}")
        KeyValueRow("Blocked clients", "${access.blockedClients.size}")
        KeyValueRow("Blocked domain rules", "${access.blockedDomainRules.size}")
    }
}

@Composable
private fun TtlDialog(
    initial: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    var value by remember { mutableStateOf(initial.toString()) }
    val parsed = value.toIntOrNull()
    val valid = parsed != null && parsed in 0..3600

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("TTL respons blokir") },
        text = {
            Column {
                Text(
                    "Berapa detik respons blokir disimpan di cache klien (0–3600).",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it.filter(Char::isDigit).take(5) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = !valid,
                    label = { Text("Detik") }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { parsed?.let(onConfirm) }, enabled = valid) { Text("Simpan") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
