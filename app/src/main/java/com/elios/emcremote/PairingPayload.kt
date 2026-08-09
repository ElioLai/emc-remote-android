package com.elios.emcremote

import java.net.URI
import java.net.URLDecoder

data class PairingPayload(val host: String, val port: Int, val token: String) {
    val baseUrl: String get() = "http://$host:$port"
    val maskedToken: String get() = if (token.length <= 8) "********" else "${token.take(4)}••••${token.takeLast(4)}"
}

sealed interface PairingParseResult {
    data class Valid(val payload: PairingPayload) : PairingParseResult
    data class Invalid(val message: String) : PairingParseResult
}

/** Parses only the fixed local-pairing URI; it never treats QR contents as executable commands. */
object PairingPayloadParser {
    private val allowedKeys = setOf("host", "port", "token", "v")
    private val hostPattern = Regex("^[A-Za-z0-9][A-Za-z0-9.-]*$")

    fun parse(raw: String): PairingParseResult {
        val uri = runCatching { URI(raw.trim()) }.getOrElse { return invalid() }
        if (uri.scheme != "emc-remote" || uri.rawAuthority != "pair" || !uri.path.isNullOrEmpty() || uri.rawFragment != null) return invalid()
        val parameters = parseQuery(uri.rawQuery ?: return invalid()) ?: return invalid()
        if (parameters.keys.any { it !in allowedKeys } || allowedKeys.any { parameters[it]?.size != 1 }) return invalid()

        val host = parameters.getValue("host").single().trim()
        val port = parameters.getValue("port").single().toIntOrNull()
        val token = parameters.getValue("token").single()
        if (!hostPattern.matches(host) || (port ?: 0) !in 1..65535 || token.isBlank() || token.length > 4096 || parameters.getValue("v").single() != "1") return invalid()
        return PairingParseResult.Valid(PairingPayload(host, port!!, token))
    }

    private fun parseQuery(rawQuery: String): Map<String, List<String>>? = runCatching {
        buildMap<String, MutableList<String>> {
            rawQuery.split('&').forEach { pair ->
                val separator = pair.indexOf('=')
                require(separator > 0)
                val key = URLDecoder.decode(pair.substring(0, separator), "UTF-8")
                val value = URLDecoder.decode(pair.substring(separator + 1), "UTF-8")
                getOrPut(key) { mutableListOf() }.add(value)
            }
        }
    }.getOrNull()

    private fun invalid() = PairingParseResult.Invalid("二维码不是有效的 EMC 远控配对码，请在 Windows 端重新生成")
}
