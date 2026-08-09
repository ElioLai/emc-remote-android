package com.elios.emcremote

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

class RemoteController(private val context: Context) {
    private val store = TokenStore(context)
    private val executor = Executors.newSingleThreadScheduledExecutor()
    private var polling: ScheduledFuture<*>? = null
    private var lastDiscoveryAttemptMs = 0L
    var ui by mutableStateOf(UiState())
        private set

    fun autoConnect() {
        val url = store.readBaseUrl()
        val token = store.read()
        if (url != null && token != null) connect(url, token, persist = false, discoverFallback = true) else setDemo(false)
    }

    /** Re-verify the saved endpoint after a Wi-Fi roam or a transient link loss. */
    fun reconnect() {
        if (ui.isDemo) return
        val url = store.readBaseUrl()
        val token = store.read()
        if (url == null || token == null) {
            ui = ui.copy(error = "请先连接控制室服务", statusMessage = "请先连接控制室服务")
            return
        }
        polling?.cancel(false)
        connect(url, token, persist = false, discoverFallback = true)
    }

    fun connect(rawUrl: String, token: String, persist: Boolean = true, discoverFallback: Boolean = false) = run {
        val url = rawUrl.trim().trimEnd('/')
        ui = ui.copy(isWorking = true, error = null, statusMessage = "正在验证控制室服务…")
        executor.execute {
            try {
                val api = RemoteApi(url, token)
                try {
                    api.verifyHealth()
                } catch (_: RemoteException) {
                    throw RemoteException(null, "找不到 Windows 遥控服务，请确认同一 Wi‑Fi、地址和端口")
                }
                api.authCheck()
                api.isRecognizedService()
                val state = api.state()
                if (persist) { store.saveBaseUrl(url); store.save(token) }
                ui = UiState("已连接", state, if (state.busy) "EMC64 正在运行，远程控制已锁定" else "已到位", false, false, url)
                startPolling()
            } catch (e: RemoteException) {
                if (discoverFallback && discoverAndRestore(token)) return@execute
                ui = ui.copy(isWorking = false, error = e.message, statusMessage = e.message)
            } catch (_: Exception) {
                if (discoverFallback && discoverAndRestore(token)) return@execute
                ui = ui.copy(isWorking = false, error = "连接失败", statusMessage = "连接失败")
            }
        }
    }

    fun discover(onResult: (String?) -> Unit) = executor.execute { onResult(LanDiscovery.discover(context)) }

    /** QR pairing is independent of UDP discovery: persist the scanned local endpoint, then verify it directly. */
    fun pairFromQr(payload: PairingPayload) {
        store.saveBaseUrl(payload.baseUrl)
        store.save(payload.token)
        connect(payload.baseUrl, payload.token, persist = false)
    }

    fun setDemo(enabled: Boolean) {
        polling?.cancel(false)
        ui = if (enabled) UiState(
            connectionLabel = "演示模式",
            state = RemoteState(connection = "connected", mode = "demo", displayAzimuthDeg = 180, rePolarization = "H", rehfPolarization = "V", lastAction = "demo", lastResult = "OK"),
            statusMessage = "演示模式：不会连接现场设备",
            isDemo = true
        )
        else UiState()
    }

    fun polarization(tower: String, pol: String) = command("正在切换 ${tower} 天线塔至${if (pol == "H") "水平" else "垂直"}") { api -> api.polarization(tower, pol) }
    fun azimuth(deg: Int) {
        if (deg !in 0..360) {
            ui = ui.copy(error = "请输入 0–360 之间的整数", statusMessage = "目标方位超出范围")
            return
        }
        command("正在移动至 ${deg}°") { api -> api.azimuth(deg) }
    }

    fun stop() {
        if (ui.isDemo) {
            ui = ui.copy(state = ui.state.copy(busy = false, lastAction = "stop", lastResult = "OK"), statusMessage = "演示：转台已停止", isWorking = false)
            return
        }
        val url = store.readBaseUrl(); val token = store.read()
        if (url == null || token == null) return
        ui = ui.copy(isWorking = true, statusMessage = "正在停止转台…", error = null)
        executor.execute {
            try { updateFrom(RemoteApi(url, token).stop(), "转台已停止") }
            catch (e: RemoteException) { ui = ui.copy(isWorking = false, error = e.message, statusMessage = e.message) }
        }
    }

    fun clearPairing() { polling?.cancel(false); store.clear(); ui = UiState(statusMessage = "已清除配对信息") }
    fun close() { polling?.cancel(true); executor.shutdownNow() }

    private fun command(progress: String, action: (RemoteApi) -> RemoteState) {
        if (ui.isWorking || ui.state.busy) return
        if (ui.isDemo) {
            val newState = if (progress.contains("移动")) ui.state.copy(displayAzimuthDeg = progress.filter { it.isDigit() }.toIntOrNull(), lastAction = "move_azimuth", lastResult = "OK")
                           else if (progress.contains("REHF")) ui.state.copy(rehfPolarization = if (progress.contains("水平")) "H" else "V", lastAction = "polarization_rehf", lastResult = "OK")
                           else ui.state.copy(rePolarization = if (progress.contains("水平")) "H" else "V", lastAction = "polarization_re", lastResult = "OK")
            ui = ui.copy(state = newState, statusMessage = "演示：动作完成")
            return
        }
        val url = store.readBaseUrl(); val token = store.read()
        if (url == null || token == null) { ui = ui.copy(error = "请先连接控制室服务"); return }
        ui = ui.copy(isWorking = true, statusMessage = progress, error = null)
        executor.execute {
            try { updateFrom(action(RemoteApi(url, token)), "已到位") }
            catch (e: RemoteException) { ui = ui.copy(isWorking = false, error = e.message, statusMessage = e.message) }
        }
    }

    private fun updateFrom(state: RemoteState, message: String) {
        // A successful state read is also the authoritative proof that a roaming
        // connection has recovered. Without resetting this label, buttons remain
        // disabled after Wi-Fi briefly disconnects until the user kills the app.
        ui = ui.copy(connectionLabel = "已连接", state = state, isWorking = false, statusMessage = if (state.busy) "EMC64 正在运行，远程控制已锁定" else message, error = null)
    }

    private fun startPolling() {
        polling?.cancel(false)
        polling = executor.scheduleWithFixedDelay({
            if (!ui.isWorking && !ui.isDemo) {
                try { updateFrom(RemoteApi(store.readBaseUrl()!!, store.read()!!).state(), "已到位") }
                catch (_: Exception) {
                    if (!discoverAndRestore(store.read()!!)) {
                        ui = ui.copy(connectionLabel = "连接中断", statusMessage = "无法读取状态，正在等待网络恢复…")
                    }
                }
            }
        }, 1, 2, TimeUnit.SECONDS)
    }

    /**
     * The service advertises its current URL by UDP broadcast. This is used only
     * after a saved direct endpoint fails, so routine state polling remains fast.
     */
    private fun discoverAndRestore(token: String): Boolean {
        val now = System.currentTimeMillis()
        if (now - lastDiscoveryAttemptMs < DISCOVERY_COOLDOWN_MS) return false
        lastDiscoveryAttemptMs = now
        val discoveredUrl = LanDiscovery.discover(context)?.trimEnd('/') ?: return false
        return try {
            val api = RemoteApi(discoveredUrl, token)
            api.verifyHealth()
            api.authCheck()
            val state = api.state()
            store.saveBaseUrl(discoveredUrl)
            ui = UiState("已连接", state, if (state.busy) "EMC64 正在运行，远程控制已锁定" else "已自动重新连接", false, false, discoveredUrl)
            true
        } catch (_: Exception) {
            false
        }
    }

    private companion object {
        const val DISCOVERY_COOLDOWN_MS = 10_000L
    }
}
