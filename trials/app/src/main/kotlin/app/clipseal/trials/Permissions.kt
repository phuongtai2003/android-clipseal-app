package app.clipseal.trials

import android.Manifest.permission.ACCESS_LOCAL_NETWORK
import android.Manifest.permission.BLUETOOTH_ADVERTISE
import android.Manifest.permission.BLUETOOTH_CONNECT
import android.Manifest.permission.BLUETOOTH_SCAN
import android.Manifest.permission.CAMERA
import android.Manifest.permission.NEARBY_WIFI_DEVICES
import android.Manifest.permission.POST_NOTIFICATIONS
import android.Manifest.permission.RECORD_AUDIO
import android.os.Build

private const val ANDROID_17 = 37

private val localNetworkPermissions =
    if (Build.VERSION.SDK_INT >= ANDROID_17) listOf(ACCESS_LOCAL_NETWORK) else emptyList()

val cameraPermissions = listOf(
    BLUETOOTH_CONNECT,
    BLUETOOTH_ADVERTISE,
    NEARBY_WIFI_DEVICES,
    CAMERA,
    RECORD_AUDIO,
    POST_NOTIFICATIONS,
) + localNetworkPermissions

val companionPermissions = listOf(
    BLUETOOTH_CONNECT,
    BLUETOOTH_SCAN,
    POST_NOTIFICATIONS,
) + localNetworkPermissions
