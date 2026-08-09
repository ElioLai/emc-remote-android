package com.elios.emcremote

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URI

class RemoteApi(private val baseUrl: String, private val token: String) {
    init {
        val uri = URI(baseUrl)
        require(uri.scheme == "http") { "只允许 http 局域网服务" }
        require(isLocalHost(uri.host)) { "仅允许局域网或本机地址" }
    }

    fun health() = request("/health", auth = false)
    fun info() = request("/info", auth = false)
    fun authCheck() = request("/auth-check")
    fun state(): RemoteState = parseState(request("/api/v1/state"))
    fun polarization(tower: String, pol: String): RemoteState {
        val path = when (tower) {
            "RE" -> "/api/v1/masts/re/polarization"
            "REHF" -> "/api/v1/masts/rehf/polarization"
            else -> throw RemoteException(422, "不支持的天线塔")
        }
        return parseState(request(path, "{\"pol\":\"$pol\"}"))
    }
    fun azimuth(displayDeg: Int): RemoteState = parseState(request("/api/v1/azimuth", "{\"display_deg\":$displayDeg}"))
    fun stop(): RemoteState = parseState(request("/api/v1/turntable/stop", ""))

    fun verifyHealth() {
        val health = health()
        if (health.optString("status") != "OK") throw RemoteException(null, "找不到 Windows 遥控服务，请确认同一 Wi‑Fi、地址和端口")
    }

    /** Informational only: a QR pairing that passed health and auth must not be blocked by this optional endpoint. */
    fun isRecognizedService(): Boolean = runCatching {
        val info = info()
        info.optString("service") == "emc-remote"
    }.getOrDefault(false)

    private fun request(path: String, body: String? = null, auth: Boolean = true): JSONObject {
        val connection = (URI(baseUrl.trimEnd('/') + path).toURL().openConnection() as HttpURLConnection).apply {
            connectTimeout = 4_000
            readTimeout = 8_000
            requestMethod = if (body == null) "GET" else "POST"
            setRequestProperty("Accept", "application/json")
            if (auth) setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
        }
        return try {
            val code = connection.responseCode
            val content = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw RemoteException(code, errorMessage(code, content))
            JSONObject(if (content.isBlank()) "{}" else content)
        } catch (e: RemoteException) {
            throw e
        } catch (e: Exception) {
            throw RemoteException(null, "无法连接控制室服务")
        } finally {
            connection.disconnect()
        }
    }

    private fun parseState(response: JSONObject): RemoteState {
        val rootState = response.optJSONObject("state") ?: JSONObject()
        val mastPolarizations = rootState.optJSONObject("mast_polarizations")
        return RemoteState(
            connection = rootState.optString("connection", "connected"),
            busy = rootState.optBoolean("busy", false),
            mode = rootState.optString("mode"),
            displayAzimuthDeg = rootState.optDouble("display_azimuth_deg", Double.NaN).takeUnless { it.isNaN() }?.toInt(),
            rePolarization = rootState.optString("re_polarization").ifBlank { mastPolarizations?.optString("RE").orEmpty() }.ifBlank { null },
            rehfPolarization = rootState.optString("rehf_polarization").ifBlank { mastPolarizations?.optString("REHF").orEmpty() }.ifBlank { null },
            lastAction = rootState.optString("last_action"),
            lastResult = rootState.optString("last_result")
        )
    }

    private fun errorMessage(code: Int, content: String): String = when (code) {
        401 -> "Token 无效或已轮换，请在 Windows 端重新扫码"
        409 -> "EMC64 正在运行，远程控制已锁定"
        422 -> "目标方位或极性不被当前控制配置允许"
        503 -> "硬件不可用，请查看控制室电脑日志"
        504 -> "动作超时，请查看控制室电脑日志"
        else -> JSONObject(content).optString("message").ifBlank { "服务请求失败（$code）" }
    }

    private fun isLocalHost(host: String?): Boolean = try {
        val address = InetAddress.getByName(host ?: return false)
        address.isAnyLocalAddress || address.isLoopbackAddress || address.isSiteLocalAddress || address.isLinkLocalAddress
    } catch (_: Exception) { false }
}
