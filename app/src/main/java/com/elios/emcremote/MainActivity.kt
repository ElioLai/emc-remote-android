package com.elios.emcremote

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.net.URI

class MainActivity : ComponentActivity() {
    private lateinit var controller: RemoteController
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        controller = RemoteController(applicationContext)
        setContent { EmcRemoteApp(controller) }
        controller.autoConnect()
    }
    override fun onDestroy() { controller.close(); super.onDestroy() }
}

private val Blue = Color(0xFF2563EB)
private val Purple = Color(0xFF7C3AED)
private val Green = Color(0xFF059669)
private val Red = Color(0xFFE53232)
private val Surface = Color(0xFFF3F7FC)
private val CardOutline = Color(0xFFE0E8F4)
private val CardShape = RoundedCornerShape(20.dp)

@Composable
fun EmcRemoteApp(controller: RemoteController) {
    val ui = controller.ui
    var showConnect by remember { mutableStateOf(false) }
    var manualAzimuthInput by remember { mutableStateOf("") }
    var manualAzimuthError by remember { mutableStateOf<String?>(null) }
    val controlsEnabled = !ui.isWorking && !ui.state.busy && connected(ui)
    val manualAzimuth = manualAzimuthInput.toIntOrNull()
    val manualAzimuthValid = manualAzimuth != null && manualAzimuth in 0..360

    fun moveToManualAzimuth() {
        if (!manualAzimuthValid) {
            manualAzimuthError = "请输入 0–360 之间的整数"
            return
        }
        controller.azimuth(manualAzimuth!!)
    }

    MaterialTheme(colorScheme = lightColorScheme(primary = Blue, error = Red, surface = Surface)) {
        Scaffold(containerColor = Color.Transparent) { padding ->
            Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFF8FBFF), Surface))).padding(padding).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Header(ui, onConnect = { showConnect = true })
                StatusCard(ui, onReconnect = controller::reconnect)
                TowerControls("RE 天线塔", ui.state.rePolarization, !ui.isWorking && !ui.state.busy && connected(ui), onPolarization = { pol -> controller.polarization("RE", pol) })
                TowerControls("REHF 天线塔", ui.state.rehfPolarization, !ui.isWorking && !ui.state.busy && connected(ui), onPolarization = { pol -> controller.polarization("REHF", pol) })
                GlassCard {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionTitle("转台方位控制", Green)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0, 90, 180).forEach { deg ->
                                ActionButton("${deg}°", ui.state.displayAzimuthDeg == deg, controlsEnabled, accent = Green, buttonHeight = 56.dp) { controller.azimuth(deg) }
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(270, 360).forEach { deg ->
                                ActionButton("${deg}°", ui.state.displayAzimuthDeg == deg, controlsEnabled, accent = Green, buttonHeight = 56.dp) { controller.azimuth(deg) }
                            }
                            OutlinedTextField(
                                value = manualAzimuthInput,
                                onValueChange = { value ->
                                    val digitsOnly = value.filter(Char::isDigit).take(3)
                                    manualAzimuthInput = digitsOnly
                                    manualAzimuthError = if (digitsOnly.isNotEmpty() && digitsOnly.toIntOrNull() !in 0..360) "范围 0–360°" else null
                                },
                                modifier = Modifier.weight(1f).height(56.dp),
                                enabled = !ui.isWorking && !ui.state.busy,
                                singleLine = true,
                                isError = manualAzimuthError != null,
                                textStyle = LocalTextStyle.current.copy(textAlign = TextAlign.Center, fontSize = 18.sp, fontWeight = FontWeight.Bold),
                                placeholder = { Text("输入 0–360°", maxLines = 1, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Green,
                                    unfocusedBorderColor = Green.copy(alpha = 0.45f),
                                    errorBorderColor = Red,
                                    focusedLabelColor = Green,
                                    unfocusedLabelColor = Color(0xFF5F6368)
                                )
                            )
                        }
                        if (manualAzimuthError != null) {
                            Text(manualAzimuthError!!, color = Red, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp))
                        }
                        Button(
                            onClick = ::moveToManualAzimuth,
                            enabled = controlsEnabled && manualAzimuthValid,
                            modifier = Modifier.fillMaxWidth().height(56.dp),
                            shape = RoundedCornerShape(14.dp),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 3.dp, pressedElevation = 1.dp, disabledElevation = 0.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Green, contentColor = Color.White, disabledContainerColor = Color(0xFF8B8B8B), disabledContentColor = Color.White)
                        ) { Text("定位转台", fontSize = 20.sp, fontWeight = FontWeight.Bold) }
                        StopBar(enabled = ui.isDemo || ui.connectionLabel == "已连接" || ui.isWorking, onStop = controller::stop)
                    }
                }
            }
        }
        if (showConnect) ConnectDialog(controller, onDismiss = { showConnect = false })
    }
}

private fun connected(ui: UiState) = ui.isDemo || ui.connectionLabel == "已连接"

@Composable private fun Header(ui: UiState, onConnect: () -> Unit) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Text("EMC远控", modifier = Modifier.weight(1f), fontSize = 23.sp, fontWeight = FontWeight.Bold)
    val isConnected = connected(ui)
    val actionColor = if (isConnected) Green else Red
    OutlinedButton(onClick = onConnect, modifier = Modifier.height(42.dp), shape = RoundedCornerShape(22.dp), border = BorderStroke(1.dp, actionColor.copy(alpha = 0.35f)), colors = ButtonDefaults.outlinedButtonColors(contentColor = actionColor, containerColor = Color.White), elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp, pressedElevation = 1.dp)) { Text(if (isConnected) "连接设置" else "去连接", fontWeight = FontWeight.Bold) }
}

@Composable private fun StatusCard(ui: UiState, onReconnect: () -> Unit) = GlassCard {
    Column(Modifier.padding(horizontal = 14.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("●  ${ui.connectionLabel}", color = if (connected(ui)) Green else Red, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            if (!ui.isDemo && !ui.isWorking) {
                TextButton(onClick = onReconnect, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                    Text("刷新连接", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            } else {
                Text(if (ui.isWorking) "执行中" else if (ui.state.busy) "已锁定" else "›", color = if (ui.isWorking || ui.state.busy) Red else Color(0xFF718096), fontWeight = FontWeight.Bold, fontSize = 20.sp)
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("转台：${ui.state.displayAzimuthDeg?.let { "${it}°" } ?: "—"}", fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1.2f))
            Text("状态：${if (ui.error != null) ui.error else ui.statusMessage}", color = if (ui.error != null) Red else Color(0xFF5F6368), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1.8f))
        }
    }
}

@Composable private fun TowerControls(title: String, polarization: String?, enabled: Boolean, onPolarization: (String) -> Unit) {
    val accent = if (title.startsWith("REHF")) Purple else Blue
    GlassCard {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionTitle(title, accent)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionButton("水平 H", polarization == "H", enabled, accent = accent, buttonHeight = 52.dp) { onPolarization("H") }
                ActionButton("垂直 V", polarization == "V", enabled, accent = accent, buttonHeight = 52.dp) { onPolarization("V") }
            }
        }
    }
}

@Composable private fun GlassCard(content: @Composable ColumnScope.() -> Unit) = Card(Modifier.fillMaxWidth(), shape = CardShape, border = BorderStroke(1.dp, CardOutline), elevation = CardDefaults.cardElevation(defaultElevation = 5.dp, pressedElevation = 3.dp), colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.96f)), content = content)

@Composable private fun SectionTitle(title: String, accent: Color) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
    Box(Modifier.width(3.dp).height(20.dp).background(accent, RoundedCornerShape(2.dp)))
    Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp)
}

@Composable private fun RowScope.ActionButton(label: String, selected: Boolean, enabled: Boolean, accent: Color = Blue, buttonHeight: androidx.compose.ui.unit.Dp = 58.dp, click: () -> Unit) = Button(onClick = click, enabled = enabled, modifier = Modifier.weight(1f).height(buttonHeight), shape = RoundedCornerShape(14.dp), border = if (selected) null else BorderStroke(1.dp, if (enabled) accent.copy(alpha = 0.45f) else Color(0xFFDADCE0)), contentPadding = PaddingValues(horizontal = 2.dp), elevation = ButtonDefaults.buttonElevation(defaultElevation = if (selected) 4.dp else 1.dp, pressedElevation = 1.dp, disabledElevation = 0.dp), colors = ButtonDefaults.buttonColors(containerColor = if (selected) accent else Color.White, contentColor = if (selected) Color.White else Color(0xFF202124), disabledContainerColor = Color(0xFFF0F2F5), disabledContentColor = Color(0xFF9AA0A6))) { Text(label, fontWeight = FontWeight.Bold, fontSize = 18.sp, maxLines = 1) }

@Composable private fun ActionButton(label: String, selected: Boolean, enabled: Boolean, click: () -> Unit) = Button(onClick = click, enabled = enabled, modifier = Modifier.fillMaxWidth().height(58.dp), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = if (selected) Blue else Color.White, contentColor = if (selected) Color.White else Color(0xFF202124), disabledContainerColor = Color(0xFFE8EAED), disabledContentColor = Color(0xFF9AA0A6))) { Text(label, fontWeight = FontWeight.Bold, fontSize = 20.sp) }

@Composable private fun StopBar(enabled: Boolean, onStop: () -> Unit) = Button(onClick = onStop, enabled = enabled, modifier = Modifier.fillMaxWidth().height(60.dp), shape = RoundedCornerShape(14.dp), elevation = ButtonDefaults.buttonElevation(defaultElevation = 3.dp, pressedElevation = 1.dp, disabledElevation = 0.dp), colors = ButtonDefaults.buttonColors(containerColor = Red, contentColor = Color.White, disabledContainerColor = Color(0xFF8B8B8B))) { Text("立即停止转台", fontSize = 21.sp, fontWeight = FontWeight.Bold) }

@Composable private fun ConnectDialog(controller: RemoteController, onDismiss: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val savedEndpoint = remember(controller.ui.baseUrl) { runCatching { URI(controller.ui.baseUrl) }.getOrNull() }
    var host by remember(controller.ui.baseUrl) { mutableStateOf(savedEndpoint?.host.orEmpty()) }
    var port by remember(controller.ui.baseUrl) { mutableStateOf((savedEndpoint?.port?.takeIf { it in 1..65535 } ?: 8786).toString()) }
    var token by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var scannerOpen by remember { mutableStateOf(false) }
    var scanError by remember { mutableStateOf<String?>(null) }
    var pairingCandidate by remember { mutableStateOf<PairingPayload?>(null) }
    val permissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) scannerOpen = true else scanError = "未获得相机权限。你仍可手动填写 IP、端口和 Token 配对。"
    }
    fun startScanner() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) scannerOpen = true
        else permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    if (scannerOpen) {
        QrScannerScreen(onCode = { raw ->
            scannerOpen = false
            when (val result = PairingPayloadParser.parse(raw)) {
                is PairingParseResult.Valid -> pairingCandidate = result.payload
                is PairingParseResult.Invalid -> scanError = result.message
            }
        }, onCancel = { scannerOpen = false })
        return
    }

    pairingCandidate?.let { payload ->
        PairingConfirmDialog(payload = payload, onConfirm = {
            controller.pairFromQr(payload)
            onDismiss()
        }, onRescan = { pairingCandidate = null; startScanner() }, onCancel = { pairingCandidate = null })
        return
    }

    AlertDialog(onDismissRequest = onDismiss, title = { Text("连接控制室服务") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("仅限同一 Wi‑Fi / 手机热点。Token 将使用本机 Android Keystore 加密保存。", fontSize = 13.sp)
            Button(onClick = ::startScanner, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("扫码配对", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
            if (scanError != null) Text(scanError!!, color = Red, fontSize = 13.sp)
            Text("或手动配置", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("Windows 地址 / 局域网主机名") }, placeholder = { Text("192.168.1.23") }, singleLine = true)
            OutlinedTextField(value = port, onValueChange = { port = it.filter(Char::isDigit) }, label = { Text("端口") }, placeholder = { Text("8786") }, singleLine = true)
            OutlinedTextField(value = token, onValueChange = { token = it }, label = { Text("一次性配对 Token") }, singleLine = true)
            TextButton(enabled = !searching, onClick = { searching = true; controller.discover { found ->
                found?.let { discovered -> runCatching { URI(discovered) }.getOrNull()?.let { uri -> host = uri.host.orEmpty(); port = (uri.port.takeIf { it in 1..65535 } ?: 8786).toString() } }
                searching = false
            } }) { Text(if (searching) "正在搜索…" else "搜索局域网服务") }
            TextButton(onClick = { controller.setDemo(true); onDismiss() }) { Text("进入 Demo 模式（不连接设备）") }
        }
    }, confirmButton = { Button(enabled = host.isNotBlank() && (port.toIntOrNull() ?: 0) in 1..65535 && token.isNotBlank(), onClick = { controller.connect("http://${host.trim()}:${port.trim()}", token); onDismiss() }) { Text("配对并连接") } }, dismissButton = { TextButton(onClick = { controller.clearPairing(); onDismiss() }) { Text("清除配对") } })
}

@Composable private fun PairingConfirmDialog(payload: PairingPayload, onConfirm: () -> Unit, onRescan: () -> Unit, onCancel: () -> Unit) = AlertDialog(
    onDismissRequest = onCancel,
    title = { Text("确认配对 Windows 服务") },
    text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Windows 地址：${payload.host}:${payload.port}")
        Text("Token：${payload.maskedToken}")
        Text("确认后将验证服务与 Token；验证成功才会保存。", fontSize = 13.sp, color = Color(0xFF5F6368))
    } },
    confirmButton = { Button(onClick = onConfirm) { Text("确认并连接") } },
    dismissButton = { TextButton(onClick = onRescan) { Text("重新扫描") } }
)
