package dev.ridho.agdnsc.domain.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ViewerReadOnlyTest {

    @Test
    fun `viewer tidak boleh mengubah`() {
        assertFalse(AccessLevel.from("VIEWER").canEdit)
    }

    @Test
    fun `owner dan admin boleh mengubah`() {
        assertTrue(AccessLevel.from("OWNER").canEdit)
        assertTrue(AccessLevel.from("ADMIN").canEdit)
        assertTrue(AccessLevel.from("owner").canEdit)
    }

    @Test
    fun `level tak dikenal diperlakukan read-only`() {
        assertFalse(AccessLevel.from("AUDITOR").canEdit)
        assertFalse(AccessLevel.from(null).canEdit)
        assertFalse(AccessLevel.UNKNOWN.canEdit)
    }
}
