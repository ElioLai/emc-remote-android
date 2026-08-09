package com.elios.emcremote

data class RemoteState(
    val connection: String = "disconnected",
    val busy: Boolean = false,
    val mode: String = "",
    val displayAzimuthDeg: Int? = null,
    val rePolarization: String? = null,
    val rehfPolarization: String? = null,
    val lastAction: String = "",
    val lastResult: String = ""
)

data class UiState(
    val connectionLabel: String = "未连接",
    val state: RemoteState = RemoteState(),
    val statusMessage: String = "请连接控制室 Windows 服务",
    val isDemo: Boolean = false,
    val isWorking: Boolean = false,
    val baseUrl: String = "",
    val error: String? = null
)

class RemoteException(val httpCode: Int?, override val message: String) : Exception(message)
