package com.elios.emcremote

import android.content.Context
import android.net.wifi.WifiManager
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

object LanDiscovery {
    private const val PORT = 35491
    private const val PROBE = "EMC_REMOTE_DISCOVER_V1"

    fun discover(context: Context): String? {
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val lock = wifi.createMulticastLock("emc-remote-discovery").apply { setReferenceCounted(false); acquire() }
        return try {
            DatagramSocket().use { socket ->
                socket.broadcast = true
                socket.soTimeout = 2_500
                val probe = PROBE.toByteArray(Charsets.UTF_8)
                socket.send(DatagramPacket(probe, probe.size, InetAddress.getByName("255.255.255.255"), PORT))
                val buffer = ByteArray(1_024)
                val response = DatagramPacket(buffer, buffer.size)
                socket.receive(response)
                val json = JSONObject(String(response.data, 0, response.length, Charsets.UTF_8))
                json.optString("base_url").takeIf { json.optString("service") == "emc-remote" }
            }
        } catch (_: Exception) {
            null
        } finally {
            lock.release()
        }
    }
}
