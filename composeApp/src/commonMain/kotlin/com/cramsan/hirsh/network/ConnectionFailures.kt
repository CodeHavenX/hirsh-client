package com.cramsan.hirsh.network

import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.HttpResponseValidator
import kotlinx.io.IOException

/**
 * In a browser Ktor reports any failed connection as a plain [Error], which the app's
 * `catch (e: Exception)` blocks let through, crashing it. This makes it an [IOException], as on the
 * other platforms. Subclasses of [Error] are real faults and are left alone.
 */
fun HttpClientConfig<*>.installConnectionFailures() {
    HttpResponseValidator {
        handleResponseExceptionWithRequest { cause, _ ->
            if (cause::class == Error::class) throw IOException(cause.message, cause)
        }
    }
}
