package app.clipseal.trials

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.content.Context
import android.os.ParcelUuid
import java.util.UUID
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

val serviceUuid: UUID = UUID.fromString("3e800000-2cf4-4f19-b596-b426e2d90053")
val infoUuid: UUID = UUID.fromString("3e800001-2cf4-4f19-b596-b426e2d90053")

class BleCamera(
    private val context: Context,
    private val scope: CoroutineScope,
    private val log: TrialLog,
    number: String,
) {
    private val manager = context.getSystemService(BluetoothManager::class.java)
    private val info = number.toByteArray(Charsets.US_ASCII)
    private val deviceId = Random.nextBytes(8)

    @Volatile
    private var server: BluetoothGattServer? = null

    fun start() {
        if (server != null) {
            log.add("Bluetooth camera is already started")
            return
        }
        try {
            openServer()
        } catch (e: SecurityException) {
            log.add("Bluetooth camera refused: ${describe(e)}")
            stop()
        }
    }

    fun stop() {
        try {
            manager.adapter?.bluetoothLeAdvertiser?.stopAdvertising(advertiseCallback)
            server?.close()
            log.add("Bluetooth camera stopped")
        } catch (e: SecurityException) {
            log.add("Stopping the Bluetooth camera refused: ${describe(e)}")
        }
        server = null
    }

    private fun openServer() {
        val opened = manager.openGattServer(context, serverCallback)
        if (opened == null) {
            log.add("GATT server did not open. Is Bluetooth on?")
            return
        }
        server = opened
        val service = BluetoothGattService(serviceUuid, BluetoothGattService.SERVICE_TYPE_PRIMARY)
        service.addCharacteristic(
            BluetoothGattCharacteristic(
                infoUuid,
                BluetoothGattCharacteristic.PROPERTY_READ,
                BluetoothGattCharacteristic.PERMISSION_READ,
            ),
        )
        if (!opened.addService(service)) {
            log.add("GATT service was not accepted")
            stop()
        }
    }

    private fun advertise() {
        if (server == null) return
        val advertiser = manager.adapter?.bluetoothLeAdvertiser
        if (advertiser == null) {
            log.add("The phone offers no BLE advertiser")
            stop()
            return
        }
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
            .setConnectable(true)
            .build()
        val advertisement = AdvertiseData.Builder()
            .setIncludeDeviceName(false)
            .addServiceUuid(ParcelUuid(serviceUuid))
            .build()
        val scanResponse = AdvertiseData.Builder()
            .setIncludeDeviceName(false)
            .addServiceData(ParcelUuid(serviceUuid), deviceId)
            .build()
        try {
            advertiser.startAdvertising(settings, advertisement, scanResponse, advertiseCallback)
        } catch (e: SecurityException) {
            log.add("Advertising refused: ${describe(e)}")
            stop()
        }
    }

    private val advertiseCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings) {
            log.add("Advertising started with device ID ${deviceId.toHexString()}")
        }

        override fun onStartFailure(errorCode: Int) {
            log.add("Advertising failed with error $errorCode")
            stop()
        }
    }

    private val serverCallback = object : BluetoothGattServerCallback() {
        override fun onServiceAdded(status: Int, service: BluetoothGattService) {
            log.add("GATT service added with status $status")
            scope.launch { if (status == BluetoothGatt.GATT_SUCCESS) advertise() else stop() }
        }

        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
            val state = if (newState == BluetoothProfile.STATE_CONNECTED) "connected" else "disconnected"
            log.add("A companion $state with status $status")
        }

        override fun onMtuChanged(device: BluetoothDevice, mtu: Int) {
            log.add("MTU is now $mtu")
        }

        override fun onCharacteristicReadRequest(
            device: BluetoothDevice,
            requestId: Int,
            offset: Int,
            characteristic: BluetoothGattCharacteristic,
        ) {
            val isValid = offset <= info.size
            val status = if (isValid) BluetoothGatt.GATT_SUCCESS else BluetoothGatt.GATT_INVALID_OFFSET
            val value = if (isValid) info.copyOfRange(offset, info.size) else null
            try {
                val isSent = server?.sendResponse(device, requestId, status, offset, value)
                log.add("Info was read, answer sent: $isSent")
            } catch (e: SecurityException) {
                log.add("Answering the read refused: ${describe(e)}")
            }
        }
    }
}
