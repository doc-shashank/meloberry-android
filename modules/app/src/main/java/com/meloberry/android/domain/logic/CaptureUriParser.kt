package com.meloberry.android.domain.logic

import com.meloberry.android.domain.model.CaptureQrData
import java.net.URI
import java.net.URLDecoder

object CaptureUriParser {
    private val hex64Regex = Regex("""^[0-9a-f]{64}$""")
    private val ticketRegex = Regex("""^[A-Za-z0-9_-]{8,128}$""")

    fun parse(rawUri: String): CaptureQrData? {
        if (rawUri.isBlank()) return null
        val uri = runCatching { URI(rawUri.trim()) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        val params = parseQuery(uri.rawQuery.orEmpty())

        if (scheme == "http" || scheme == "https") {
            val host = uri.host?.trim().orEmpty()
            if (host.isEmpty()) return null
            val path = uri.path.orEmpty().trim('/')
            val parts = path.split('/')
            if (parts.size < 2 || !parts[0].equals("capture", ignoreCase = true)) return null
            val ticketId = parts[1].trim()
            if (!ticketRegex.matches(ticketId)) return null

            val tlsPort = params["tls"]?.trim()?.toIntOrNull()
                ?: if (scheme == "https" && uri.port in 1..65535) uri.port else return null
            if (tlsPort !in 1..65535) return null

            val fp = params["fp"]?.trim()?.lowercase().orEmpty()
            if (!hex64Regex.matches(fp)) return null

            return CaptureQrData(
                host = host,
                tlsPort = tlsPort,
                ticketId = ticketId,
                certFingerprintSha256 = fp
            )
        }

        if (scheme == "meloberry" && uri.host.equals("capture", ignoreCase = true)) {
            val host = params["host"]?.trim().orEmpty()
            val tlsPort = params["tls"]?.trim()?.toIntOrNull() ?: params["port"]?.trim()?.toIntOrNull() ?: return null
            val ticketId = params["ticket"]?.trim().orEmpty()
            val fp = params["fp"]?.trim()?.lowercase().orEmpty()
            if (host.isEmpty() || tlsPort !in 1..65535 || !ticketRegex.matches(ticketId) || !hex64Regex.matches(fp)) {
                return null
            }
            return CaptureQrData(
                host = host,
                tlsPort = tlsPort,
                ticketId = ticketId,
                certFingerprintSha256 = fp
            )
        }

        return null
    }

    private fun parseQuery(rawQuery: String): Map<String, String> {
        if (rawQuery.isBlank()) return emptyMap()
        val result = linkedMapOf<String, String>()
        for (pair in rawQuery.split('&')) {
            if (pair.isEmpty()) continue
            val eq = pair.indexOf('=')
            if (eq <= 0) continue
            val key = URLDecoder.decode(pair.substring(0, eq), Charsets.UTF_8.name())
            val value = URLDecoder.decode(pair.substring(eq + 1), Charsets.UTF_8.name())
            result[key] = value
        }
        return result
    }
}
