package app.clipseal.trials

import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class CompanionRun(
    private val scope: CoroutineScope,
    private val bleCompanion: BleCompanion,
    private val wifiLink: WifiLink,
    private val pageLoader: PageLoader,
    private val log: TrialLog,
) {
    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    fun start(hotspot: HotspotToJoin, typedAddress: String) {
        if (_isRunning.value) {
            log.add("Run all is already running")
            return
        }
        _isRunning.update { true }
        scope.launch {
            try {
                runSteps(hotspot, typedAddress)
            } finally {
                _isRunning.update { false }
            }
        }
    }

    private suspend fun runSteps(hotspot: HotspotToJoin, typedAddress: String) {
        log.add("Run started")
        val summary = mutableListOf<String>()
        try {
            summary.runStep("Find camera over Bluetooth") { bleCompanion.findCamera() }
            val join = summary.runStep("Join hotspot") { wifiLink.join(hotspot) }
            if (join is StepResult.Ok) {
                summary.runStep("Load page") { pageLoader.loadPage(typedAddress) }
                summary.runStep("Load 50 MB") { pageLoader.load50Mb(typedAddress) }
            } else {
                summary.skipStep("Load page")
                summary.skipStep("Load 50 MB")
            }
            summary.runStep("Load over mobile data") { pageLoader.loadOverMobileData() }
        } finally {
            summary.runStep("Leave hotspot") {
                wifiLink.leave()
                StepResult.Ok
            }
        }
        summary.runStep("Load over mobile data after leaving") { pageLoader.loadOverMobileData() }
        log.add("Run finished")
        summary.forEach(log::add)
    }

    private suspend fun MutableList<String>.runStep(name: String, step: suspend () -> StepResult): StepResult {
        val start = SystemClock.elapsedRealtime()
        val result = step()
        val outcome = when (result) {
            StepResult.Ok -> "ok"
            is StepResult.Failed -> "failed (${result.reason})"
        }
        add("$name: $outcome, ${formatSeconds(SystemClock.elapsedRealtime() - start)}")
        return result
    }

    private fun MutableList<String>.skipStep(name: String) {
        val line = "$name: skipped, because the hotspot was not joined"
        log.add(line)
        add(line)
    }
}
