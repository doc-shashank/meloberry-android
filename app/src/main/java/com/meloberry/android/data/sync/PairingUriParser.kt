package com.meloberry.android.data.sync

import java.net.URI
import java.net.URLDecoder

data class PairingQrData(
    val host: String,
    val port: Int,
    val pin: String,
    val certFingerprintSha256: String,
    val serverName: String
)

object PairingUriParser {
    private val hex64Regex = Regex("""^[0-9a-f]{64}$""")
    private val pin6Regex = Regex("""^\d{6}$""")

    fun parse(rawUri: String): PairingQrData? {
        if (rawUri.isBlank()) return null
        val uri = runCatching { URI(rawUri.trim()) }.getOrNull() ?: return null
        if (!uri.scheme.equals("meloberry", ignoreCase = true)) return null
        if (!uri.host.equals("pair", ignoreCase = true)) return null

        val params = parseQuery(uri.rawQuery ?: return null)
        val host = params["host"]?.trim().orEmpty()
        if (host.isEmpty()) return null

        val port = params["port"]?.trim()?.toIntOrNull() ?: return null
        if (port !in 1..65535) return null

        val pin = params["pin"]?.trim().orEmpty()
        if (!pin6Regex.matches(pin)) return null

        val fp = params["fp"]?.trim()?.lowercase().orEmpty()
        if (!hex64Regex.matches(fp)) return null

        val name = params["name"]?.trim()?.takeIf { it.isNotEmpty() } ?: "Meloberry Studio"

        return PairingQrData(
            host = host,
            port = port,
            pin = pin,
            certFingerprintSha256 = fp,
            serverName = name
        )
    }

    private fun parseQuery(rawQuery: String): Map<String, String> {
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
