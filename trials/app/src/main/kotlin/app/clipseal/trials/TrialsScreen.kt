package app.clipseal.trials

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch

private enum class Role { CAMERA, COMPANION }

@Composable
fun TrialsScreen(trials: Trials) {
    var role by rememberSaveable { mutableStateOf(Role.CAMERA) }
    Surface(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
        Column(
            modifier = Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Choice(R.string.role_camera, "role_camera", role == Role.CAMERA) { role = Role.CAMERA }
                Choice(R.string.role_companion, "role_companion", role == Role.COMPANION) { role = Role.COMPANION }
            }
            when (role) {
                Role.CAMERA -> CameraSide(trials)
                Role.COMPANION -> CompanionSide(trials)
            }
            LogLines(trials.log)
        }
    }
}

@Composable
private fun CameraSide(trials: Trials) {
    Text(trials.number, Modifier.testTag("number"), style = MaterialTheme.typography.displayLarge)
    AllowPermissionsButton("allow_camera_permissions", cameraPermissions, trials.log)
    TrialButton(R.string.start_bluetooth, "start_bluetooth", onClick = trials.bleCamera::start)
    TrialButton(R.string.stop_bluetooth, "stop_bluetooth", onClick = trials.bleCamera::stop)
    HotspotDetails(trials.hotspot)
    TrialButton(R.string.start_hotspot, "start_hotspot", onClick = trials.hotspot::start)
    TrialButton(R.string.stop_hotspot, "stop_hotspot", onClick = trials.hotspot::stop)
    TrialButton(R.string.start_page_server, "start_page_server", onClick = trials.pageServer::start)
    TrialButton(R.string.stop_page_server, "stop_page_server", onClick = trials.pageServer::stop)
    RecordButton(R.string.record_4_minutes_open_again, "record_4_open_again", 4, CameraOpening.AGAIN_AFTER_A_FAILURE)
    RecordButton(R.string.record_4_minutes_kept_open, "record_4_kept_open", 4, CameraOpening.KEPT_OPEN)
    RecordButton(R.string.record_1_minute_open_again, "record_1_open_again", 1, CameraOpening.AGAIN_AFTER_A_FAILURE)
    RecordButton(R.string.record_1_minute_kept_open, "record_1_kept_open", 1, CameraOpening.KEPT_OPEN)
    RecordButton(R.string.record_1_minute, "record_1_minute", 1, CameraOpening.ONCE)
    RecordButton(R.string.record_10_minutes, "record_10_minutes", 10, CameraOpening.ONCE)
}

@Composable
private fun RecordButton(@StringRes text: Int, tag: String, minutes: Int, opening: CameraOpening) {
    val context = LocalContext.current
    TrialButton(text, tag) { RecordingService.start(context, minutes, opening) }
}

@Composable
private fun HotspotDetails(hotspot: Hotspot) {
    val state by hotspot.state.collectAsStateWithLifecycle()
    when (val current = state) {
        HotspotState.Off -> Text(stringResource(R.string.hotspot_off))

        HotspotState.Starting -> Text(stringResource(R.string.hotspot_starting))

        is HotspotState.On -> {
            Text(stringResource(R.string.hotspot_name, current.name), Modifier.testTag("hotspot_name"))
            Text(stringResource(R.string.hotspot_password, current.password), Modifier.testTag("hotspot_password"))
            Text(stringResource(R.string.hotspot_security, current.security), Modifier.testTag("hotspot_security"))
        }
    }
}

@Composable
private fun CompanionSide(trials: Trials) {
    val isRunning by trials.companionRun.isRunning.collectAsStateWithLifecycle()
    AllowPermissionsButton("allow_companion_permissions", companionPermissions, trials.log)
    CompanionFields(trials.companionForm)
    RunAllButton(trials, isRunning)
    SingleSteps(trials, isEnabled = !isRunning)
}

@Composable
private fun RunAllButton(trials: Trials, isRunning: Boolean) {
    val form = trials.companionForm
    TrialButton(R.string.run_all, "run_all") { trials.companionRun.start(form.hotspotToJoin(), form.address) }
    if (isRunning) Text(stringResource(R.string.run_all_running), Modifier.keepScreenOn().testTag("run_all_running"))
}

@Composable
private fun SingleSteps(trials: Trials, isEnabled: Boolean) {
    val form = trials.companionForm

    @Composable
    fun StepButton(@StringRes text: Int, tag: String, step: suspend () -> Unit) {
        TrialButton(text, tag, isEnabled) { trials.scope.launch { step() } }
    }
    StepButton(R.string.find_camera, "find_camera") { trials.bleCompanion.findCamera() }
    StepButton(R.string.join_wifi, "join_wifi") { trials.wifiLink.join(form.hotspotToJoin()) }
    StepButton(R.string.use_current_wifi, "use_current_wifi") { trials.wifiLink.useCurrentWifi() }
    StepButton(R.string.leave_wifi, "leave_wifi") { trials.wifiLink.leave() }
    StepButton(R.string.load_page, "load_page") { trials.pageLoader.loadPage(form.address) }
    StepButton(R.string.load_50_mb, "load_50_mb") { trials.pageLoader.load50Mb(form.address) }
    StepButton(R.string.load_over_mobile_data, "load_over_mobile_data") { trials.pageLoader.loadOverMobileData() }
}

@Composable
private fun CompanionFields(form: CompanionForm) {
    TrialField(R.string.field_name, "field_name", form.name) { form.name = it }
    TrialField(R.string.field_password, "field_password", form.password, KeyboardType.Password) {
        form.password = it
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Choice(R.string.security_open, "security_open", form.security == WifiSecurity.OPEN) {
            form.security = WifiSecurity.OPEN
        }
        Choice(R.string.security_wpa2, "security_wpa2", form.security == WifiSecurity.WPA2) {
            form.security = WifiSecurity.WPA2
        }
        Choice(R.string.security_wpa3, "security_wpa3", form.security == WifiSecurity.WPA3) {
            form.security = WifiSecurity.WPA3
        }
    }
    TrialField(R.string.field_address, "field_address", form.address) { form.address = it }
}

@Composable
private fun AllowPermissionsButton(tag: String, permissions: List<String>, log: TrialLog) {
    val launcher = rememberLauncherForActivityResult(RequestMultiplePermissions()) { answers ->
        answers.forEach { (permission, isGranted) ->
            log.add("${permission.substringAfterLast('.')} ${if (isGranted) "granted" else "denied"}")
        }
    }
    TrialButton(R.string.allow_permissions, tag) { launcher.launch(permissions.toTypedArray()) }
}

@Composable
private fun TrialButton(@StringRes text: Int, tag: String, isEnabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick, Modifier.fillMaxWidth().testTag(tag), enabled = isEnabled) { Text(stringResource(text)) }
}

@Composable
private fun Choice(@StringRes text: Int, tag: String, isSelected: Boolean, onClick: () -> Unit) {
    FilterChip(isSelected, onClick, label = { Text(stringResource(text)) }, modifier = Modifier.testTag(tag))
}

@Composable
private fun TrialField(
    @StringRes label: Int,
    tag: String,
    value: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth().testTag(tag),
        label = { Text(stringResource(label)) },
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = keyboardType),
        singleLine = true,
    )
}

@Composable
private fun LogLines(log: TrialLog) {
    val lines by log.lines.collectAsStateWithLifecycle()
    Text(stringResource(R.string.log_title), style = MaterialTheme.typography.titleMedium)
    lines.asReversed().forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
}
