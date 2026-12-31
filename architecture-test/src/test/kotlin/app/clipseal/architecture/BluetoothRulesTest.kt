package app.clipseal.architecture

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.lemonappdev.konsist.api.container.KoScope
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private val packagesWithBluetooth = listOf("app.clipseal.link.ble", "app.clipseal.camera.data")

class BluetoothRulesTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `only the BLE link and the data of the camera app name Android's Bluetooth`() {
        assertWithMessage("Reach the camera through CameraLink of :domain.")
            .that(otherFilesThatNameBluetooth(productionCode)).isEmpty()
    }

    @Test
    fun `Android's Bluetooth in another package is found`() {
        plant("Link", "app.clipseal.link.ble", "import android.bluetooth.BluetoothGatt")
        plant("CameraData", "app.clipseal.camera.data.gatt", "import android.bluetooth.BluetoothGattServer")
        plant("Screen", "app.clipseal.companion.ui.pair", "import app.clipseal.domain.CameraLink")
        plant("ScreenWithBluetooth", "app.clipseal.companion.ui.pair", "import android.bluetooth.BluetoothGatt")
        plant("WifiWithBluetooth", "app.clipseal.link.wifi", "val name = android.bluetooth.BluetoothGatt::class")
        plant("CameraUi", "app.clipseal.camera.ui.record", "import android.bluetooth.le.AdvertiseData")

        assertThat(otherFilesThatNameBluetooth(folder.plantedCode()))
            .containsExactly("ScreenWithBluetooth", "WifiWithBluetooth", "CameraUi")
    }

    private fun plant(name: String, packageName: String, line: String) =
        folder.plant("planted/src/main/kotlin/$name.kt", "package $packageName\n\n$line")
}

private fun otherFilesThatNameBluetooth(scope: KoScope): List<String> = scope.files
    .filterNot { file -> packagesWithBluetooth.any(file::isIn) }
    .filter { it.names("android.bluetooth") }
    .map { it.name }
