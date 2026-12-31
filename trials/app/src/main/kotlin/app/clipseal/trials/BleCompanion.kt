package app.clipseal.trials

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.ParcelUuid
import android.os.SystemClock
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

class BleCompanion(private val context: Context, private val log: TrialLog) {
    private val manager = context.getSystemService(BluetoothManager::class.java)

    suspend fun findCamera(): StepResult {
        val scanStart = SystemClock.elapsedRealtime()
        val logStep = { text: String ->
            log.add("Bluetooth after ${formatSeconds(SystemClock.elapsedRealtime() - scanStart)}: $text")
        }
        return try {
            val found = scan(logStep)
            val number = readInfo(found.device, logStep)
            logStep("Info says $number")
            StepResult.Ok
        } catch (e: BluetoothStepException) {
            logStep(e.reason)
            StepResult.Failed(e.reason)
        } catch (e: SecurityException) {
            logStep("refused: ${describe(e)}")
            StepResult.Failed(describe(e))
        }
    }

    private suspend fun scan(logStep: (String) -> Unit): ScanResult {
        val scanner = manager.adapter?.bluetoothLeScanner
            ?: throw BluetoothStepException("no scanner. Is Bluetooth on?")
        val firstResult = CompletableDeferred<ScanResult>()
        val callback = FirstResultCallback(firstResult)
        val filter = ScanFilter.Builder().setServiceUuid(ParcelUuid(serviceUuid)).build()
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        logStep("scan started")
        scanner.startScan(listOf(filter), settings, callback)
        val found = try {
            withTimeoutOrNull(STAGE_LIMIT) { firstResult.await() }
        } finally {
            manager.adapter?.bluetoothLeScanner?.stopScan(callback)
        }
        if (found == null) throw BluetoothStepException("no camera found within $STAGE_LIMIT")
        val deviceId = found.scanRecord?.getServiceData(ParcelUuid(serviceUuid))?.toHexString()
        logStep("camera found with signal ${found.rssi} dBm and device ID $deviceId")
        return found
    }

    private suspend fun readInfo(device: BluetoothDevice, logStep: (String) -> Unit): String {
        val info = CompletableDeferred<String>()
        val gatt = device.connectGatt(context, false, InfoReader(info, logStep), BluetoothDevice.TRANSPORT_LE)
            ?: throw BluetoothStepException("connecting was not possible")
        return try {
            withTimeoutOrNull(STAGE_LIMIT) { info.await() }
                ?: throw BluetoothStepException("Info was not read within $STAGE_LIMIT")
        } finally {
            gatt.close()
        }
    }
}

private val STAGE_LIMIT = 30.seconds
private const val WANTED_MTU = 517

private class BluetoothStepException(val reason: String) : Exception(reason)

private class FirstResultCallback(private val firstResult: CompletableDeferred<ScanResult>) : ScanCallback() {
    override fun onScanResult(callbackType: Int, result: ScanResult) {
        firstResult.complete(result)
    }

    override fun onScanFailed(errorCode: Int) {
        firstResult.completeExceptionally(BluetoothStepException("scan failed with error $errorCode"))
    }
}

private class InfoReader(
    private val info: CompletableDeferred<String>,
    private val logStep: (String) -> Unit,
) : BluetoothGattCallback() {
    private var isDiscoveryStarted = false

    override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
        if (newState == BluetoothProfile.STATE_CONNECTED) {
            logStep("connected")
            startNext("asking for the MTU") { gatt.requestMtu(WANTED_MTU) }
        } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
            fail("disconnected with status $status")
        }
    }

    override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
        logStep("MTU is $mtu with status $status")
        if (isDiscoveryStarted) return
        isDiscoveryStarted = true
        startNext("discovering services") { gatt.discoverServices() }
    }

    override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
        logStep("services discovered with status $status")
        val characteristic = gatt.getService(serviceUuid)?.getCharacteristic(infoUuid)
        if (characteristic == null) {
            fail("the camera has no Info")
            return
        }
        startNext("reading Info") { gatt.readCharacteristic(characteristic) }
    }

    override fun onCharacteristicRead(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        value: ByteArray,
        status: Int,
    ) {
        if (status == BluetoothGatt.GATT_SUCCESS) {
            info.complete(value.toString(Charsets.US_ASCII))
        } else {
            fail("reading Info failed with status $status")
        }
    }

    private fun startNext(action: String, start: () -> Boolean) {
        try {
            if (!start()) fail("$action did not start")
        } catch (e: SecurityException) {
            fail("$action refused: ${describe(e)}")
        }
    }

    private fun fail(reason: String) {
        info.completeExceptionally(BluetoothStepException(reason))
    }
}
