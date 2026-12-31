package app.clipseal.trials

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class CompanionForm {
    var name by mutableStateOf("")
    var password by mutableStateOf("")
    var security by mutableStateOf(WifiSecurity.WPA2)
    var address by mutableStateOf("")

    fun hotspotToJoin() = HotspotToJoin(name.trim(), password, security)
}
