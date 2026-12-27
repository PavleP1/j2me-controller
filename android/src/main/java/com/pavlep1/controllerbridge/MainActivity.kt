package com.pavlep1.controllerbridge

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.BufferedWriter
import java.io.OutputStreamWriter
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.roundToInt

class MainActivity : Activity() {
    companion object {
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        private const val REQUEST_BT = 41
        private const val SERVICE_NAME = "J2ME Controller Bridge"
    }

    private val handler = Handler(Looper.getMainLooper())
    private val running = AtomicBoolean(false)
    private val pressed = HashSet<Int>()
    private var serverSocket: BluetoothServerSocket? = null
    private var clientSocket: BluetoothSocket? = null
    private var writer: BufferedWriter? = null
    private var sequence = 0
    private var lx = 0
    private var ly = 0
    private var rx = 0
    private var ry = 0
    private var lt = 0
    private var rt = 0
    private var statusText: TextView? = null
    private var inputText: TextView? = null
    private var deviceText: TextView? = null
    private var logText: TextView? = null
    private var lastKey = "No controller input received"
    private var bluetoothStatus = "Bluetooth server stopped"

    private val refresh = object : Runnable {
        override fun run() {
            render()
            if (running.get()) handler.postDelayed(this, 100)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
        render()
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 18, 20, 18)
        }
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val title = TextView(this).apply {
            text = "J2ME CONTROLLER BRIDGE"
            textSize = 22f
            setPadding(0, 0, 0, 12)
        }
        statusText = TextView(this).apply { textSize = 16f }
        deviceText = TextView(this).apply { textSize = 14f; setPadding(0, 8, 0, 8) }
        inputText = TextView(this).apply { textSize = 15f; setPadding(0, 12, 0, 12) }
        val start = Button(this).apply {
            text = "Start Bluetooth server"
            setOnClickListener { requestBluetoothAndStart() }
        }
        val stop = Button(this).apply {
            text = "Stop server"
            setOnClickListener { stopBridge() }
        }
        val refreshDevices = Button(this).apply {
            text = "Refresh connected input devices"
            setOnClickListener { showInputDevices() }
        }
        logText = TextView(this).apply { textSize = 12f; setPadding(0, 12, 0, 0) }
        content.addView(title)
        content.addView(statusText)
        content.addView(deviceText)
        content.addView(start)
        content.addView(stop)
        content.addView(refreshDevices)
        content.addView(inputText)
        content.addView(logText)
        scroll.addView(content)
        root.addView(scroll)
        setContentView(root)
        showInputDevices()
    }

    private fun hasBluetoothPermissions(): Boolean {
        return android.os.Build.VERSION.SDK_INT < 31 ||
            (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED &&
             checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
             checkSelfPermission(Manifest.permission.BLUETOOTH_ADVERTISE) == PackageManager.PERMISSION_GRANTED)
    }

    private fun requestBluetoothAndStart() {
        if (android.os.Build.VERSION.SDK_INT >= 31 && !hasBluetoothPermissions()) {
            requestPermissions(
                arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_ADVERTISE),
                REQUEST_BT
            )
            return
        }
        val discoverable = android.content.Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
        discoverable.putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300)
        startActivityForResult(discoverable, 42)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 42) {
            if (resultCode == Activity.RESULT_OK) startBridge()
            else setStatus("Discoverability was declined; the Nokia may not find this phone")
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_BT && grantResults.isNotEmpty() &&
            grantResults.all { it == PackageManager.PERMISSION_GRANTED }) {
            requestBluetoothAndStart()
        } else if (requestCode == REQUEST_BT) {
            setStatus("Bluetooth permissions were not granted")
        }
    }

    private fun startBridge() {
        if (running.get()) return
        val adapter = BluetoothAdapter.getDefaultAdapter()
        if (adapter == null) {
            setStatus("This Android device has no Bluetooth adapter")
            return
        }
        if (!adapter.isEnabled) {
            setStatus("Turn Bluetooth on in Android settings, then start the server again")
            return
        }
        running.set(true)
        bluetoothStatus = "Opening Bluetooth Classic SPP server…"
        handler.post(refresh)
        thread(name = "SPP-server") {
            try {
                val server = adapter.listenUsingRfcommWithServiceRecord(SERVICE_NAME, SPP_UUID)
                serverSocket = server
                postStatus("Waiting for Nokia E72 to connect. Pair the devices first.")
                while (running.get()) {
                    val socket = server.accept()
                    if (!running.get()) {
                        socket.close()
                        break
                    }
                    closeClient()
                    clientSocket = socket
                    writer = BufferedWriter(OutputStreamWriter(socket.outputStream, Charsets.US_ASCII))
                    val peer = try { socket.remoteDevice.name ?: socket.remoteDevice.address } catch (_: Exception) { "Nokia" }
                    postStatus("Connected to $peer")
                    sendLine("HELLO|1|Android-Controller-Bridge")
                    streamStates(socket)
                    closeClient()
                }
            } catch (e: Exception) {
                if (running.get()) postStatus("Bluetooth error: ${e.message ?: e.javaClass.simpleName}")
            } finally {
                closeClient()
                try { serverSocket?.close() } catch (_: Exception) {}
                serverSocket = null
                running.set(false)
                postStatus("Bluetooth server stopped")
            }
        }
    }

    private fun streamStates(socket: BluetoothSocket) {
        while (running.get() && socket.isConnected) {
            val line = synchronized(this) {
                sequence++
                val bits = pressed.fold(0L) { acc, key -> acc or bitForKey(key) }
                String.format(
                    Locale.US, "STATE|%d|%08X|%d|%d|%d|%d|%d|%d",
                    sequence, bits, lx, ly, rx, ry, lt, rt
                )
            }
            try {
                sendLine(line)
                Thread.sleep(50)
            } catch (_: Exception) {
                break
            }
        }
    }

    private fun sendLine(line: String) {
        synchronized(this) {
            try {
                writer?.apply {
                    write(line)
                    write("\n")
                    flush()
                }
            } catch (_: Exception) {}
        }
    }

    private fun closeClient() {
        synchronized(this) {
            try { writer?.close() } catch (_: Exception) {}
            writer = null
            try { clientSocket?.close() } catch (_: Exception) {}
            clientSocket = null
        }
    }

    private fun stopBridge() {
        running.set(false)
        try { serverSocket?.close() } catch (_: Exception) {}
        closeClient()
        setStatus("Bluetooth server stopped")
    }

    private fun setStatus(value: String) {
        bluetoothStatus = value
        statusText?.post { statusText?.text = "Bluetooth: $value" }
    }

    private fun postStatus(value: String) = runOnUiThread { setStatus(value) }

    private fun showInputDevices() {
        val names = ArrayList<String>()
        for (id in InputDevice.getDeviceIds()) {
            val device = InputDevice.getDevice(id)
            if (device != null) {
                names.add("${device.name} (id $id, sources=0x${device.sources.toString(16)})")
            }
        }
        deviceText?.text = if (names.isEmpty()) "Input devices: none detected" else "Input devices:\n" + names.joinToString("\n")
    }

    private fun normalizeStick(value: Float): Int {
        val v = if (abs(value) < 0.12f) 0f else value.coerceIn(-1f, 1f)
        return (v * 1000f).roundToInt()
    }

    private fun normalizeTrigger(value: Float): Int =
        (value.coerceIn(0f, 1f) * 1000f).roundToInt()

    private fun updateMotion(event: MotionEvent) {
        val device = event.device ?: return
        if ((device.sources and (InputDevice.SOURCE_GAMEPAD or InputDevice.SOURCE_JOYSTICK)) == 0) return
        synchronized(this) {
            lx = normalizeStick(event.getAxisValue(MotionEvent.AXIS_X))
            ly = normalizeStick(event.getAxisValue(MotionEvent.AXIS_Y))
            rx = normalizeStick(event.getAxisValue(MotionEvent.AXIS_Z).takeIf { it != 0f }
                ?: event.getAxisValue(MotionEvent.AXIS_RX))
            ry = normalizeStick(event.getAxisValue(MotionEvent.AXIS_RZ).takeIf { it != 0f }
                ?: event.getAxisValue(MotionEvent.AXIS_RY))
            lt = normalizeTrigger(event.getAxisValue(MotionEvent.AXIS_LTRIGGER))
            rt = normalizeTrigger(event.getAxisValue(MotionEvent.AXIS_RTRIGGER))
            if (lt == 0) lt = normalizeTrigger(event.getAxisValue(MotionEvent.AXIS_BRAKE))
            if (rt == 0) rt = normalizeTrigger(event.getAxisValue(MotionEvent.AXIS_GAS))
        }
        lastKey = "Motion input from ${device.name}"
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN || event.action == KeyEvent.ACTION_UP) {
            val isDown = event.action == KeyEvent.ACTION_DOWN
            synchronized(this) {
                if (isDown) pressed.add(event.keyCode) else pressed.remove(event.keyCode)
            }
            val label = KeyEvent.keyCodeToString(event.keyCode)
            lastKey = "${if (isDown) "DOWN" else "UP"}: $label"
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_MOVE) {
            updateMotion(event)
            return true
        }
        return super.onGenericMotionEvent(event)
    }

    private fun bitForKey(code: Int): Long = when (code) {
        KeyEvent.KEYCODE_BUTTON_A -> 1L shl 0
        KeyEvent.KEYCODE_BUTTON_B -> 1L shl 1
        KeyEvent.KEYCODE_BUTTON_X -> 1L shl 2
        KeyEvent.KEYCODE_BUTTON_Y -> 1L shl 3
        KeyEvent.KEYCODE_BUTTON_L1 -> 1L shl 4
        KeyEvent.KEYCODE_BUTTON_R1 -> 1L shl 5
        KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BACK -> 1L shl 6
        KeyEvent.KEYCODE_BUTTON_START -> 1L shl 7
        KeyEvent.KEYCODE_BUTTON_THUMBL -> 1L shl 8
        KeyEvent.KEYCODE_BUTTON_THUMBR -> 1L shl 9
        KeyEvent.KEYCODE_DPAD_UP -> 1L shl 10
        KeyEvent.KEYCODE_DPAD_DOWN -> 1L shl 11
        KeyEvent.KEYCODE_DPAD_LEFT -> 1L shl 12
        KeyEvent.KEYCODE_DPAD_RIGHT -> 1L shl 13
        KeyEvent.KEYCODE_BUTTON_MODE -> 1L shl 14
        KeyEvent.KEYCODE_HOME -> 1L shl 15
        else -> 0L
    }

    private fun render() {
        statusText?.text = "Bluetooth: $bluetoothStatus"
        inputText?.text = buildString {
            append("CONTROLLER INPUT\n")
            append("Buttons: " + synchronized(this@MainActivity) {
                pressed.map { KeyEvent.keyCodeToString(it).removePrefix("KEYCODE_") }.sorted().joinToString(", ")
                    .ifEmpty { "none" }
            })
            append("\nLeft stick:  X ${lx}   Y ${ly}")
            append("\nRight stick: X ${rx}   Y ${ry}")
            append("\nTriggers:    L ${lt}   R ${rt}")
            append("\nLast event: $lastKey")
            append("\n\nShare-button support depends on how Android exposes the controller key event.")
        }
    }

    override fun onResume() {
        super.onResume()
        showInputDevices()
        if (running.get()) handler.post(refresh)
    }

    override fun onPause() {
        handler.removeCallbacks(refresh)
        super.onPause()
    }

    override fun onDestroy() {
        stopBridge()
        super.onDestroy()
    }
}
