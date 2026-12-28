package com.cramsan.hirsh.model

/**
 * [roles] is display-only (the backend's own `UserProfile`/`MeResponse` doc comments: "roles is
 * only there for display... prefer permissions in client code") -- [permissions] is what every
 * gating decision must use, via [can]. Neither is typed as [Permission] directly: the raw string
 * form is what the API actually returns, and a code this client doesn't yet know about (a future
 * addition to the backend's catalog) should fail closed (no matching [Permission] entry) rather
 * than fail to parse the whole session.
 */
data class Session(
    val username: String,
    val displayName: String,
    val roles: List<String> = emptyList(),
    val permissions: Set<String> = emptySet(),
    /** CMP number, which signing takes besides [Permission.DOCUMENT_SIGN]. */
    val medicalLicense: String? = null,
    /** The password is one an administrator set: the backend refuses everything until it is changed. */
    val mustChangePassword: Boolean = false,
)

fun Session.can(permission: Permission): Boolean = permissions.contains(permission.name)

val Session.canSign: Boolean get() = can(Permission.DOCUMENT_SIGN) && !medicalLicense.isNullOrBlank()

/** Their role signs, but the backend refuses a signature from an account without a CMP number. */
val Session.needsLicenseToSign: Boolean get() = can(Permission.DOCUMENT_SIGN) && medicalLicense.isNullOrBlank()
