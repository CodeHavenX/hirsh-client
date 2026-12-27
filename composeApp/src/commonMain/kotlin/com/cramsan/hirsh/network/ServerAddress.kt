package com.cramsan.hirsh.network

import io.ktor.http.Url
import io.ktor.http.hostWithPortIfSpecified
import io.ktor.http.parseUrl

private const val HTTPS = "https"
private const val HTTP = "http"
private val LOCAL_HOSTS = setOf("localhost", "127.0.0.1")

/** The `scheme://host[:port]` of an http(s) [url], or null when it isn't one. Any path is dropped. */
fun serverOrigin(url: String): String? = parseServerUrl(url)?.let { "${it.protocol.name}://${it.hostWithPortIfSpecified}" }

/**
 * The origins a typed address may mean, in the order to try them. People type a bare name or IP, so
 * without a scheme HTTPS is tried before plain HTTP. Empty when it isn't an address at all.
 */
fun serverCandidates(input: String): List<String> {
    val address = input.trim()
    val urls = if ("://" in address) listOf(address) else listOf("$HTTPS://$address", "$HTTP://$address")
    return urls.mapNotNull(::serverOrigin)
}

/** Whether traffic to [origin] can be read on the network; a server on this same machine never reaches it. */
fun isUnencrypted(origin: String): Boolean {
    val url = parseServerUrl(origin) ?: return false
    return url.protocol.name == HTTP && url.host !in LOCAL_HOSTS
}

/** Whether both have the same scheme and host, whatever their ports. */
fun isSameHost(origin: String, other: String): Boolean {
    val url = parseServerUrl(origin) ?: return false
    val otherUrl = parseServerUrl(other) ?: return false
    return url.protocol == otherUrl.protocol && url.host.equals(otherUrl.host, ignoreCase = true)
}

private fun parseServerUrl(value: String): Url? {
    val trimmed = value.trim()
    if (trimmed.any { it.isWhitespace() }) return null
    val scheme = trimmed.substringBefore("://", "").lowercase()
    if (scheme != HTTP && scheme != HTTPS) return null
    return parseUrl("$scheme://${trimmed.substringAfter("://")}")?.takeIf { it.host.isNotBlank() }
}
