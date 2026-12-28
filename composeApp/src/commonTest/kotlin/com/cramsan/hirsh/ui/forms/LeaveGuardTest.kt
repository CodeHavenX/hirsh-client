package com.cramsan.hirsh.ui.forms

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LeaveGuardTest {

    private val guard = LeaveGuard()
    private var left = 0

    @Test
    fun `a form with nothing to lose is left at once`() {
        guard.leave { left++ }

        assertEquals(1, left)
        assertFalse(guard.isAsking)
    }

    @Test
    fun `unsaved changes are only left once confirmed`() {
        guard.hasUnsavedChanges = true

        guard.leave { left++ }
        assertTrue(guard.isAsking)
        assertEquals(0, left)

        guard.confirm()
        assertFalse(guard.isAsking)
        assertEquals(1, left)
    }

    @Test
    fun `staying forgets what was asked`() {
        guard.hasUnsavedChanges = true
        guard.leave { left++ }

        guard.stay()
        guard.confirm()

        assertFalse(guard.isAsking)
        assertEquals(0, left)
    }
}
