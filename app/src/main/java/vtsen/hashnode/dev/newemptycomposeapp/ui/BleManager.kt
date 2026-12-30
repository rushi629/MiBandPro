package vtsen.hashnode.dev.newemptycomposeapp.ui
import android.annotation.SuppressLint
import android.bluetooth.*
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec
@SuppressLint("MissingPermission")
class MiBand6BleManager(private val context: Context) {
    private val svcAuth = UUID.fromString("0000fee1-0000-1000-8000-00805f9b34fb")
    private val chrAuth = UUID.fromString("00000009-0000-3512-2118-0009af100700")
    private val svcHr = UUID.fromString("0000180d-0000-1000-8000-00805f9b34fb")
    private val chrHr = UUID.fromString("00002a37-0000-1000-8000-00805f9b34fb")
    private val chrHrCtrl = UUID.fromString("00002a39-0000-1000-8000-00805f9b34fb")
    private val svcHuami = UUID.fromString("0000fee0-0000-1000-8000-00805f9b34fb")
    private val chrSteps = UUID.fromString("00000007-0000-3512-2118-0009af100700")
    private val svcAlert = UUID.fromString("00001811-0000-1000-8000-00805f9b34fb")
    private val chrAlert = UUID.fromString("00002a46-0000-1000-8000-00805f9b34fb")
    private val cccd = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    private var gatt: BluetoothGatt? = null; private var keyBytes = ByteArray(16); private var lastSteps = -1
    private val _status = MutableStateFlow("Disconnected"); val status: StateFlow<String> get() = _status
    private val _liveBpm = MutableStateFlow(0); val liveBpm: StateFlow<Int> get() = _liveBpm
    var onSampleRecorded: ((MinuteSample) -> Unit)? = null
    fun connect(mac: String, hexKey: String) {
        val clean = hexKey.trim().replace("0x", "")
        if (clean.length != 32) { _status.value = "Key must be 32 chars"; return }
        keyBytes = clean.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val dev = (context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter?.getRemoteDevice(mac.trim().uppercase())
        if (dev == null) { _status.value = "Invalid MAC"; return }
        _status.value = "Connecting..."
        gatt = dev.connectGatt(context, false, cb, BluetoothDevice.TRANSPORT_LE)
    }
    fun disconnect() { gatt?.disconnect(); gatt?.close(); gatt = null; _status.value = "Disconnected" }
    fun sendWristAlert(msg: String) {
        val c = gatt?.getService(svcAlert)?.getCharacteristic(chrAlert) ?: return
        c.value = byteArrayOf(0x05, 0x01) + msg.take(50).toByteArray(Charsets.UTF_8); gatt?.writeCharacteristic(c)
    }
    private val cb = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, s: Int, state: Int) {
            if (state == BluetoothProfile.STATE_CONNECTED) { _status.value = "Discovering..."; g.discoverServices() }
            else if (state == BluetoothProfile.STATE_DISCONNECTED) _status.value = "Disconnected"
        }
        override fun onServicesDiscovered(g: BluetoothGatt, s: Int) {
            if (s == BluetoothGatt.GATT_SUCCESS) { _status.value = "Authenticating..."; notify(g, svcAuth, chrAuth) }
        }
        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, s: Int) {
            if (d.characteristic.uuid == chrAuth) g.getService(svcAuth)?.getCharacteristic(chrAuth)?.apply { value = byteArrayOf(0x02, 0x00); g.writeCharacteristic(this) }
            else if (d.characteristic.uuid == chrHr) { g.getService(svcHr)?.getCharacteristic(chrHrCtrl)?.apply { value = byteArrayOf(0x15, 0x01, 0x01); g.writeCharacteristic(this) }; notify(g, svcHuami, chrSteps) }
        }
        @Deprecated("Deprecated in Java")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            val d = c.value ?: return
            if (c.uuid == chrAuth && d.size >= 19 && d[0] == 0x10.toByte() && d[1] == 0x02.toByte()) {
                val cipher = Cipher.getInstance("AES/ECB/NoPadding").apply { init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES")) }
                val enc = cipher.doFinal(d.copyOfRange(3, 19))
                g.getService(svcAuth)?.getCharacteristic(chrAuth)?.apply { value = byteArrayOf(0x03, 0x00) + enc; g.writeCharacteristic(this) }
            } else if (c.uuid == chrAuth && d.size >= 3 && d[1] == 0x03.toByte() && d[2] == 0x01.toByte()) {
                _status.value = "Live & Synced"; notify(g, svcHr, chrHr)
            } else if (c.uuid == chrHr && d.size >= 2) {
                val bpm = if ((d[0].toInt() and 1) == 0) d[1].toInt() and 0xFF else ((d[2].toInt() and 0xFF) shl 8) or (d[1].toInt() and 0xFF)
                _liveBpm.value = bpm; if (bpm > 0) onSampleRecorded?.invoke(MinuteSample(System.currentTimeMillis(), bpm, 0))
            } else if (c.uuid == chrSteps && d.size >= 5) {
                val steps = (d[1].toInt() and 0xFF) or ((d[2].toInt() and 0xFF) shl 8) or ((d[3].toInt() and 0xFF) shl 16) or ((d[4].toInt() and 0xFF) shl 24)
                val delta = if (lastSteps >= 0) (steps - lastSteps).coerceAtLeast(0) else 0; lastSteps = steps
                if (_liveBpm.value > 0) onSampleRecorded?.invoke(MinuteSample(System.currentTimeMillis(), _liveBpm.value, delta))
            }
        }
    }
    private fun notify(g: BluetoothGatt, s: UUID, c: UUID) {
        val ch = g.getService(s)?.getCharacteristic(c) ?: return; g.setCharacteristicNotification(ch, true)
        ch.getDescriptor(cccd)?.apply { value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE; g.writeDescriptor(this) }
    }
}
