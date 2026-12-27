package com.cramsan.hirsh.network

import kotlinx.browser.document
import kotlinx.browser.window

/** What the page's `hiss-api-base-url` meta tag says; null without the tag. */
private fun configuredApiBaseUrl(): String? =
    document.querySelector("meta[name=hiss-api-base-url]")?.getAttribute("content")

/** The address, if whoever deployed the page wrote one in its tag. */
fun managedApiBaseUrl(): String? = configuredApiBaseUrl()?.ifBlank { null }

/**
 * The dev server's index.html has no `hiss-api-base-url` meta tag, so local web dev keeps
 * calling [ApiConfig.BASE_URL] cross-origin. The deployed image adds a blank one (see
 * `deploy/web.Dockerfile`), which means "this page's own origin", where nginx proxies
 * `/api` to the backend -- which keeps the `SameSite=Lax` session cookie first-party.
 */
fun defaultApiBaseUrl(): String = if (configuredApiBaseUrl() == null) ApiConfig.BASE_URL else window.location.origin
