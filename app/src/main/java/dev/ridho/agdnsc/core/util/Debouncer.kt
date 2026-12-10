package dev.ridho.agdnsc.core.util

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Menunda aksi sampai tidak ada pemicu baru selama [windowMs].
 * Pemicu beruntun hanya menjalankan aksi terakhir satu kali.
 */
class Debouncer(
    private val scope: CoroutineScope,
    private val windowMs: Long = 350L
) {
    private var job: Job? = null

    fun schedule(action: suspend () -> Unit) {
        job?.cancel()
        job = scope.launch {
            delay(windowMs)
            action()
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
    }
}
