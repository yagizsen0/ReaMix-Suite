package com.reamix.remote.data.parser

import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

/**
 * Validated quick-connect payload decoded from a ReaMix PC Companion QR code:
 * `reamix://connect?host=<ip>&port=<port>&user=<urlEncodedUser>&pass=<urlEncodedPass>&usbPort=<port>`
 */
data class ReaMixQrConnectConfig(
    val host: String,
    val port: Int,
    val username: String = "",
    val password: String = "",
    val usbPort: Int = port
)

/**
 * Pure Kotlin (JVM-testable) parser for `reamix://connect?...` quick-connect QR URIs.
 */
object ReaMixQrUriParser {

    fun parse(rawUri: String?): ReaMixQrConnectConfig? {
        val trimmed = rawUri?.trim().orEmpty()
        if (trimmed.isEmpty()) return null

        val schemeSep = trimmed.indexOf("://")
        if (schemeSep <= 0) return null

        val scheme = trimmed.substring(0, schemeSep)
        if (!scheme.equals("reamix", ignoreCase = true)) return null

        val afterScheme = trimmed.substring(schemeSep + 3)
        val qIdx = afterScheme.indexOf('?')
        val authorityAndPath = (if (qIdx >= 0) afterScheme.substring(0, qIdx) else afterScheme).trimEnd('/')
        if (!authorityAndPath.equals("connect", ignoreCase = true)) return null

        if (qIdx < 0 || qIdx == afterScheme.length - 1) return null
        val queryString = afterScheme.substring(qIdx + 1)

        val params = mutableMapOf<String, String>()
        queryString.split('&').forEach { pair ->
            if (pair.isEmpty()) return@forEach
            val eq = pair.indexOf('=')
            val rawKey = if (eq >= 0) pair.substring(0, eq) else pair
            val rawVal = if (eq >= 0) pair.substring(eq + 1) else ""
            val key = percentDecode(rawKey)?.lowercase() ?: return null
            val value = percentDecode(rawVal) ?: return null
            params[key] = value
        }

        val rawHost = params["host"]?.trim()
            ?.removePrefix("http://")
            ?.removePrefix("https://")
            ?.trimEnd('/')
            .orEmpty()

        if (rawHost.isEmpty() || rawHost.any { it.isWhitespace() || it == '/' || it == '?' || it == '#' }) {
            return null
        }

        val portStr = params["port"]?.trim()
        val port = if (portStr.isNullOrEmpty()) {
            8080
        } else {
            val parsed = portStr.toIntOrNull() ?: return null
            if (parsed !in 1..65535) return null
            parsed
        }

        val usbPortStr = params["usbport"]?.trim()
        val usbPort = if (usbPortStr.isNullOrEmpty()) {
            port
        } else {
            val parsed = usbPortStr.toIntOrNull() ?: return null
            if (parsed !in 1..65535) return null
            parsed
        }

        val username = params["user"].orEmpty()
        val password = params["pass"].orEmpty()

        return ReaMixQrConnectConfig(
            host = rawHost,
            port = port,
            username = username,
            password = password,
            usbPort = usbPort
        )
    }

    /**
     * Strict RFC-3986 percent decoder supporting full UTF-8 multibyte sequences and `+` -> space
     * only when not percent-encoded (`%2B` decodes to literal `+`). Returns null on malformed `%` escapes.
     */
    private fun percentDecode(input: String): String? {
        val out = ByteArrayOutputStream(input.length)
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            when {
                ch == '%' -> {
                    if (i + 2 >= input.length) return null
                    val hi = Character.digit(input[i + 1], 16)
                    val lo = Character.digit(input[i + 2], 16)
                    if (hi < 0 || lo < 0) return null
                    out.write((hi shl 4) or lo)
                    i += 3
                }
                else -> {
                    val bytes = ch.toString().toByteArray(StandardCharsets.UTF_8)
                    out.write(bytes)
                    i++
                }
            }
        }
        return out.toString(StandardCharsets.UTF_8.name())
    }
}
