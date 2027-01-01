package com.alforjadigital.ultimatephone.core.sync

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Turns what the user typed into the address of their Nextcloud, and refuses anything that is not HTTPS. */
object NextcloudEndpoint {
    /** Where the paths of Nextcloud itself start: a pasted address may have them. */
    private val OWN_PATHS = setOf("remote.php", "index.php", "status.php")

    private fun reject(error: SyncError, detail: String): Nothing = throw SyncException(error, detail)

    /**
     * Accepts `cloud.example.com`, `https://cloud.example.com/nextcloud` and an address pasted from the browser or from a
     * WebDAV client. Throws [SyncException] with [SyncError.INSECURE_URL] for `http://` and [SyncError.INVALID_URL] for
     * anything unusable. [requireHttps] is only off in tests.
     */
    fun serverRoot(serverUrl: String, requireHttps: Boolean = true): HttpUrl {
        val typed = serverUrl.trim()
        if (typed.isEmpty()) reject(SyncError.INVALID_URL, "Empty server")
        val withScheme = if (typed.contains("://")) typed else "https://$typed"
        if (requireHttps && withScheme.startsWith("http://", ignoreCase = true)) reject(SyncError.INSECURE_URL, "Only https is allowed")
        val parsed = withScheme.toHttpUrlOrNull() ?: reject(SyncError.INVALID_URL, "Not a URL")
        if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) reject(SyncError.INVALID_URL, "No user name in the address")
        val builder = parsed.newBuilder().query(null).fragment(null).encodedPath("/")
        parsed.pathSegments.filter { it.isNotEmpty() }.takeWhile { it !in OWN_PATHS }.forEach { builder.addPathSegment(it) }
        return builder.build()
    }

    /** The WebDAV root of the files of [userId]. */
    fun davRoot(serverUrl: String, userId: String): HttpUrl {
        if (userId.isBlank()) reject(SyncError.INVALID_URL, "Empty user")
        return serverRoot(serverUrl).newBuilder().addPathSegments("remote.php/dav/files").addPathSegment(userId.trim()).build()
    }
}
