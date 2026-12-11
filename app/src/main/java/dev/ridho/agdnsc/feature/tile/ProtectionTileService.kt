package dev.ridho.agdnsc.feature.tile

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import dev.ridho.agdnsc.App
import dev.ridho.agdnsc.MainActivity
import dev.ridho.agdnsc.R
import dev.ridho.agdnsc.core.network.ApiResult
import dev.ridho.agdnsc.data.mapper.DnsSettingsPatch
import dev.ridho.agdnsc.domain.model.SessionStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Quick Settings tile untuk toggle proteksi server aktif.
 *
 * Status awal dibaca dari cache (tanpa jaringan saat panel dibuka). Saat ditekan, app
 * membaca settings terbaru agar toggle tidak membalik nilai yang sudah berubah di web.
 */
class ProtectionTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val busy = AtomicBoolean(false)

    override fun onStartListening() {
        super.onStartListening()
        refreshFromCache()
    }

    override fun onClick() {
        super.onClick()
        val container = (application as? App)?.container ?: return
        val session = container.sessionRepository.state.value
        val data = session.data
        if (session.status != SessionStatus.SIGNED_IN || data == null) {
            openApp()
            return
        }
        if (!data.accessLevel.canEdit) {
            render(readOnly = true, enabled = false)
            openApp()
            return
        }

        val serverId = container.sessionRepository.activeServerId.value
        if (serverId == null) {
            openApp()
            return
        }
        if (!busy.compareAndSet(false, true)) return

        scope.launch {
            try {
                when (val current = container.serverRepository.fetchSettings(serverId)) {
                    is ApiResult.Success -> {
                        val next = !current.data.protectionEnabled
                        val patch = DnsSettingsPatch().protectionEnabled(next).build()
                        when (val result = container.serverRepository.patchSettings(serverId, patch)) {
                            is ApiResult.Success -> render(readOnly = false, enabled = next)
                            is ApiResult.Failure -> {
                                Toast.makeText(
                                    this@ProtectionTileService,
                                    R.string.tile_protection_error,
                                    Toast.LENGTH_SHORT
                                ).show()
                                render(readOnly = false, enabled = current.data.protectionEnabled)
                            }
                        }
                    }
                    is ApiResult.Failure -> {
                        Toast.makeText(
                            this@ProtectionTileService,
                            R.string.tile_protection_error,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            } finally {
                busy.set(false)
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun refreshFromCache() {
        val container = (application as? App)?.container ?: return
        val session = container.sessionRepository.state.value
        val data = session.data
        if (session.status != SessionStatus.SIGNED_IN || data == null) {
            renderSignedOut()
            return
        }
        if (!data.accessLevel.canEdit) {
            render(readOnly = true, enabled = false)
            return
        }
        val serverId = container.sessionRepository.activeServerId.value ?: run {
            renderSignedOut()
            return
        }
        val cached = container.serverRepository.cachedSettings(serverId)?.value
        if (cached != null) {
            render(readOnly = false, enabled = cached.protectionEnabled)
        } else {
            scope.launch {
                when (val result = container.serverRepository.fetchSettings(serverId)) {
                    is ApiResult.Success -> render(readOnly = false, enabled = result.data.protectionEnabled)
                    is ApiResult.Failure -> Unit
                }
            }
        }
    }

    private fun renderSignedOut() {
        onMain {
            qsTile?.apply {
                // STATE_INACTIVE tetap bisa diketuk, jadi pengguna bisa membuka app untuk masuk.
                state = Tile.STATE_INACTIVE
                label = getString(R.string.tile_protection_signed_out)
                updateTile()
            }
        }
    }

    private fun render(readOnly: Boolean, enabled: Boolean) {
        onMain {
            qsTile?.apply {
                state = when {
                    readOnly -> Tile.STATE_UNAVAILABLE
                    enabled -> Tile.STATE_ACTIVE
                    else -> Tile.STATE_INACTIVE
                }
                label = getString(
                    when {
                        readOnly -> R.string.tile_protection_read_only
                        enabled -> R.string.tile_protection_on
                        else -> R.string.tile_protection_off
                    }
                )
                updateTile()
            }
        }
    }

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block()
        else Handler(Looper.getMainLooper()).post(block)
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(
                PendingIntent.getActivity(
                    this,
                    0,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
        } else {
            // Overload PendingIntent baru tersedia mulai Android 14.
            startActivityAndCollapse(intent)
        }
    }
}
