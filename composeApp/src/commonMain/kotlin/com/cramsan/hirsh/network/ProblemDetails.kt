package com.cramsan.hirsh.network

import io.ktor.http.HttpStatusCode
import kotlinx.serialization.Serializable

/** Mirrors the backend's RFC7807 problem-details error body, plus its own extension fields. */
@Serializable
data class ProblemDetails(
    val type: String? = null,
    val title: String? = null,
    val status: Int? = null,
    val detail: String? = null,
    val errors: List<FieldError>? = null,
    val conflictingResourceId: String? = null,
) {
    @Serializable
    data class FieldError(val field: String, val message: String)
}

/** How the backend's 403 for a temporary password ends its [ProblemDetails.type]. */
private const val PASSWORD_CHANGE_REQUIRED = "password-change-required"

/**
 * Status-code-first mapping, following RFC7807 convention: 401 is always [ApiError.Unauthorized]
 * regardless of body content, 409 is always [ApiError.Conflict] (empty resource id if the backend
 * didn't include one), 404 is always [ApiError.NotFound] (the request's own path already carries
 * the id that wasn't found -- the body has no dedicated field for it), 400/422 map to
 * [ApiError.Validation] only when [ProblemDetails.errors] is actually populated (otherwise there's
 * nothing field-level to surface, so it falls through to [ApiError.Unknown] instead of a
 * [ApiError.Validation] with an empty field map). Only a 403 also takes [ProblemDetails.type] into
 * account, to tell a pending password change from a missing permission.
 */
fun ProblemDetails.toApiError(status: HttpStatusCode): ApiError = when {
    status == HttpStatusCode.Unauthorized -> ApiError.Unauthorized
    status == HttpStatusCode.Forbidden && type?.endsWith("/$PASSWORD_CHANGE_REQUIRED") == true -> ApiError.PasswordChangeRequired
    status == HttpStatusCode.Forbidden -> ApiError.Forbidden
    status == HttpStatusCode.Conflict -> ApiError.Conflict(conflictingResourceId.orEmpty())
    status == HttpStatusCode.NotFound -> ApiError.NotFound()
    (status == HttpStatusCode.BadRequest || status == HttpStatusCode.UnprocessableEntity) && !errors.isNullOrEmpty() ->
        ApiError.Validation(errors.associate { it.field to it.message })
    else -> ApiError.Unknown(detail ?: title)
}
