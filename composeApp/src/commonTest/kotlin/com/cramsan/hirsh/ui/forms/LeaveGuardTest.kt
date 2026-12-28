package com.cramsan.hirsh.ui.forms

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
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

    @Test
    fun `the app has something to lose while any form does`() {
        val app = UnsavedForms()
        val admission = LeaveGuard(app)
        val note = LeaveGuard(app)
        assertFalse(app.any)

        admission.hasUnsavedChanges = true
        note.hasUnsavedChanges = true
        assertTrue(app.any)

        note.hasUnsavedChanges = false
        assertTrue(app.any)

        admission.hasUnsavedChanges = false
        assertFalse(app.any)
    }

    @Test
    fun `a form whose page is gone has nothing left to lose`() {
        val app = UnsavedForms()
        val page = ViewModelStore()
        val guards = viewModelFactory { initializer { LeaveGuard(app) } }
        ViewModelProvider.create(page, guards)[LeaveGuard::class].hasUnsavedChanges = true
        assertTrue(app.any)

        page.clear()

        assertFalse(app.any)
    }
}
