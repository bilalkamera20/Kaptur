package com.kaptur.kokpit

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * ELM327 Bluetooth Classic (SPP) OBD-II köprüsü.
 *
 * Gerçek araç verisi için Bluetooth ELM327 adaptörü ve eşleşmiş cihaz gerekir.
 * Adaptör yoksa bağlantı kurulamaz ve arayüz bunu "not_connected" olarak gösterir.
 * Simülasyon değerleri (demo sürüş) bu köprüden ayrıdır.
 */
object ObdManager {

    private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    @Volatile
    var isConnected: Boolean = false
        private set

    private var socket: BluetoothSocket? = null
    private var input: InputStream? = null
    private var output: OutputStream? = null
    private var poller: ScheduledExecutorService? = null

    private fun hasConnectPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context, Manifest.permission.BLUETOOTH_CONNECT
        ) == PackageManager.PERMISSION_GRANTED
    }

    /** Eşleşmiş Bluetooth cihazlarını JSON olarak döner: [{"name":"...","address":"..."}] */
    fun pairedDevicesJson(context: Context): String {
        return try {
            val adapter = BluetoothAdapter.getDefaultAdapter() ?: return "[]"
            if (!hasConnectPermission(context)) return "[]"
            val list = adapter.bondedDevices?.map { dev ->
                JSONObject()
                    .put("name", dev.name ?: "Bilinmeyen")
                    .put("address", dev.address ?: "")
            } ?: emptyList()
            JSONObject().put("devices", org.json.JSONArray(list)).toString()
        } catch (e: Exception) {
            "[]"
        }
    }

    fun connect(
        context: Context,
        address: String,
        onStatus: (String) -> Unit,
        onData: (String) -> Unit
    ) {
        Thread {
            try {
                val adapter = BluetoothAdapter.getDefaultAdapter()
                if (adapter == null) {
                    onStatus("no_bluetooth"); return@Thread
                }
                if (!hasConnectPermission(context)) {
                    onStatus("permission_denied"); return@Thread
                }
                val device: BluetoothDevice = if (address.isNotBlank()) {
                    adapter.getRemoteDevice(address)
                } else {
                    adapter.bondedDevices?.firstOrNull { d ->
                        val n = (d.name ?: "").uppercase()
                        n.contains("ELM") || n.contains("OBD") || n.contains("V-LINK") || n.contains("KIWI")
                    } ?: adapter.bondedDevices?.firstOrNull()
                        ?: run { onStatus("no_paired_device"); return@Thread }
                }

                disconnectInternal()
                val sock = device.createRfcommSocketToServiceRecord(SPP_UUID)
                sock.connect()
                socket = sock
                input = sock.inputStream
                output = sock.outputStream

                // ELM327 başlangıç komutları
                sendCommand("ATZ")   // reset
                Thread.sleep(600)
                sendCommand("ATE0")  // echo kapalı
                sendCommand("ATL0")  // satır besleme kapalı
                sendCommand("ATS0")  // boşluksuz hex

                isConnected = true
                onStatus("connected")

                poller = Executors.newSingleThreadScheduledExecutor().apply {
                    scheduleAtFixedRate({
                        try {
                            if (!isConnected) return@scheduleAtFixedRate
                            val data = pollAll()
                            if (data.length() > 0) onData(data.toString())
                        } catch (e: Exception) {
                            onStatus("error")
                        }
                    }, 0, 700, TimeUnit.MILLISECONDS)
                }
            } catch (e: Exception) {
                isConnected = false
                onStatus("connect_failed")
            }
        }.start()
    }

    fun disconnect() {
        disconnectInternal()
        isConnected = false
    }

    private fun disconnectInternal() {
        try { poller?.shutdownNow() } catch (_: Exception) {}
        poller = null
        try { socket?.close() } catch (_: Exception) {}
        socket = null; input = null; output = null
        isConnected = false
    }

    private fun sendCommand(cmd: String): String {
        val out = output ?: return ""
        out.write((cmd + "\r\n").toByteArray())
        out.flush()
        return readResponse()
    }

    private fun readResponse(): String {
        val inp = input ?: return ""
        val sb = StringBuilder()
        val buf = ByteArray(256)
        val start = System.currentTimeMillis()
        while (System.currentTimeMillis() - start < 1200) {
            if (inp.available() > 0) {
                val n = inp.read(buf)
                if (n > 0) {
                    sb.append(String(buf, 0, n))
                    if (sb.contains(">")) break
                }
            } else {
                Thread.sleep(20)
            }
        }
        return sb.toString().replace(">", "").trim()
    }

    private fun queryPid(pid: String): Int? {
        val resp = sendCommand("01$pid")
        val hex = resp.filter { it.isDigit() || it.uppercaseChar() in 'A'..'F' }
        // Yanıt: 41 PID XX...
        val idx = hex.indexOf("41$pid")
        if (idx < 0) return null
        val tail = hex.substring(idx + 4)
        if (tail.length < 2) return null
        return try {
            tail.substring(0, 2).toInt(16)
        } catch (e: Exception) { null }
    }

    private fun pollAll(): JSONObject {
        val obj = JSONObject()
        queryPid("0C")?.let { obj.put("rpm", it * 64) }            // RPM: (A*256+B)/4 -> yaklaşık A*64
        queryPid("0D")?.let { obj.put("speed", it) }               // km/s
        queryPid("05")?.let { obj.put("coolant", it - 40) }        // °C
        queryPid("0F")?.let { obj.put("intakeTemp", it - 40) }     // °C
        queryPid("04")?.let { obj.put("engineLoad", it * 100 / 255) } // %
        queryPid("11")?.let { obj.put("throttle", it * 100 / 255) }   // %
        queryPid("0B")?.let { obj.put("map", it) }                 // kPa
        obj.put("source", "obd")
        obj.put("timestamp", System.currentTimeMillis())
        return obj
    }
}
