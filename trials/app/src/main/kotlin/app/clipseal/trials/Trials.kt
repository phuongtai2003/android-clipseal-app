package app.clipseal.trials

import android.content.Context
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class Trials(context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val number = Random.nextInt(1_000_000).toString().padStart(6, '0')
    val log = TrialLog(context)
    val bleCamera = BleCamera(context, scope, log, number)
    val hotspot = Hotspot(context, log)
    val pageServer = PageServer(scope, log, number)
    val bleCompanion = BleCompanion(context, log)
    val wifiLink = WifiLink(context, log)
    val pageLoader = PageLoader(context, wifiLink, log)
    val companionRun = CompanionRun(scope, bleCompanion, wifiLink, pageLoader, log)
    val companionForm = CompanionForm()
}
