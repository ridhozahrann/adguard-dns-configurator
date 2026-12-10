package dev.ridho.agdnsc.core.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionCompareTest {

    @Test
    fun `newer minor version`() {
        assertTrue(VersionCompare.isNewer("1.1.0", "1.0.0"))
    }

    @Test
    fun `older minor version`() {
        assertFalse(VersionCompare.isNewer("1.0.0", "1.1.0"))
    }

    @Test
    fun `equal versions are not newer`() {
        assertFalse(VersionCompare.isNewer("1.0.0", "1.0.0"))
    }

    @Test
    fun `strips v prefix`() {
        assertTrue(VersionCompare.isNewer("v1.2.0", "1.1.9"))
    }

    @Test
    fun `ignores pre-release suffix`() {
        assertTrue(VersionCompare.isNewer("1.1.0-rc1", "1.0.9"))
    }
}
