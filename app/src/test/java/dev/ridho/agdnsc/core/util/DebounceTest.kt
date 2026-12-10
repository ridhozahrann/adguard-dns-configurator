package dev.ridho.agdnsc.core.util

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DebounceTest {

    @Test
    fun `tiga perubahan cepat hanya memicu satu eksekusi`() = runTest {
        var runs = 0
        val debouncer = Debouncer(backgroundScope, 350)

        debouncer.schedule { runs++ }
        advanceTimeBy(100)
        debouncer.schedule { runs++ }
        advanceTimeBy(100)
        debouncer.schedule { runs++ }

        advanceTimeBy(349)
        assertEquals(0, runs)

        advanceTimeBy(2)
        assertEquals(1, runs)
    }
}
