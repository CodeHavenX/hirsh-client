package com.cramsan.hirsh.ui.navigation

import com.cramsan.hirsh.model.Permission
import com.cramsan.hirsh.model.Session
import kotlin.test.Test
import kotlin.test.assertEquals

class HomeRouteTest {

    private fun homeWith(vararg permissions: Permission) =
        homeRoute(Session("user", "User", permissions = permissions.map { it.name }.toSet()))

    @Test
    fun `whoever reads patients lands on their list, even if they also read the access trail`() {
        assertEquals(Routes.PATIENTS, homeWith(Permission.PATIENT_READ))
        assertEquals(Routes.PATIENTS, homeWith(Permission.PATIENT_READ, Permission.AUDIT_READ))
    }

    @Test
    fun `an auditor lands on the access history`() {
        assertEquals(Routes.ACCESS_HISTORY, homeWith(Permission.AUDIT_READ, Permission.REPORT_READ))
    }

    @Test
    fun `everyone else lands on their profile, and nobody on the login page`() {
        assertEquals(Routes.PROFILE, homeWith(Permission.USER_MANAGE))
        assertEquals(Routes.LOGIN, homeRoute(null))
    }

    @Test
    fun `whoever has a temporary password can only change it`() {
        val session = Session("user", "User", permissions = setOf(Permission.PATIENT_READ.name), mustChangePassword = true)
        assertEquals(Routes.NEW_PASSWORD, homeRoute(session))
    }
}
