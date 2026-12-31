package app.clipseal.architecture

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.lemonappdev.konsist.api.container.KoScope
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val CAMERA = "app.clipseal.camera"
private const val COMPANION = "app.clipseal.companion"
private const val LINKS = "app.clipseal.link"
private const val PROTOCOL = "app.clipseal.protocol"

private val otherModules =
    listOf(
        LINKS,
        PROTOCOL,
        "app.clipseal.evidence",
        "app.clipseal.downloader",
        "$CAMERA.server",
        "app.clipseal.simulator",
    )

class LayerRulesTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `ui names no data and no module but domain`() {
        assertWithMessage("Use the classes and interfaces of :domain in ui.")
            .that(uiThatNamesMoreThanDomain(productionCode)).isEmpty()
    }

    @Test
    fun `ui that names data or another module than domain is found`() {
        plantUi("ImportsData", "import app.clipseal.companion.data.clips.RoomClipRepository")
        plantUi("NamesDataInFull", "val clips = app.clipseal.companion.data.clips.RoomClipRepository()")
        plantUi("ImportsLink", "import app.clipseal.link.ble.GattCameraLink")
        plantUi("ImportsProtocol", "import app.clipseal.protocol.v1.Command")
        plantUi("ImportsEvidence", "import app.clipseal.evidence.Manifest")
        plantUi("ImportsDownloader", "import app.clipseal.downloader.ClipDownloader")
        plantUi("ImportsServer", "import app.clipseal.camera.server.CameraServer")
        plantUi("ImportsSimulator", "import app.clipseal.simulator.SimulatedCamera")
        plantUi("ImportsDomain", "import app.clipseal.domain.CameraLink")
        plantCompanion("di", "ImportsDataInDi", "import app.clipseal.companion.data.clips.RoomClipRepository")
        folder.plant(
            "app-camera/src/main/kotlin/CameraUi.kt",
            "package app.clipseal.camera.ui.record\n\nimport app.clipseal.camera.data.Recorder",
        )

        assertThat(uiThatNamesMoreThanDomain(folder.plantedCode())).containsExactly(
            "ImportsData",
            "NamesDataInFull",
            "ImportsLink",
            "ImportsProtocol",
            "ImportsEvidence",
            "ImportsDownloader",
            "ImportsServer",
            "ImportsSimulator",
            "CameraUi",
        )
    }

    @Test
    fun `data names no ui`() {
        assertWithMessage("Move what both need to :domain.").that(dataThatNamesUi(productionCode)).isEmpty()
    }

    @Test
    fun `data that names ui is found`() {
        plantCompanion("data.clips", "ImportsUi", "import app.clipseal.companion.ui.clips.ClipsUiState")
        plantCompanion("data.clips", "ImportsDomain", "import app.clipseal.domain.Clip")
        plantCompanion("ui.clips", "ImportsOtherUi", "import app.clipseal.companion.ui.theme.Spacing")

        assertThat(dataThatNamesUi(folder.plantedCode())).containsExactly("ImportsUi")
    }

    @Test
    fun `data of the companion app names no protocol`() {
        assertWithMessage("Let :link-ble turn messages into the classes of :domain.")
            .that(companionDataThatNamesProtocol(productionCode)).isEmpty()
    }

    @Test
    fun `data of the companion app that names protocol is found`() {
        plantCompanion("data.clips", "ImportsProtocol", "import app.clipseal.protocol.v1.Command")
        plantCompanion("data.clips", "ImportsDomain", "import app.clipseal.domain.Clip")
        folder.plant(
            "app-camera/src/main/kotlin/CameraData.kt",
            "package app.clipseal.camera.data\n\nimport app.clipseal.protocol.v1.Command",
        )

        assertThat(companionDataThatNamesProtocol(folder.plantedCode())).containsExactly("ImportsProtocol")
    }

    @Test
    fun `links name no app`() {
        assertWithMessage("A link knows only :domain and :protocol.").that(linksThatNameAnApp(productionCode)).isEmpty()
    }

    @Test
    fun `a link that names an app is found`() {
        plantLink("NamesCompanion", "import app.clipseal.companion.data.clips.RoomClipRepository")
        plantLink("NamesCamera", "val recorder = app.clipseal.camera.data.Recorder()")
        plantLink("ImportsDomain", "import app.clipseal.domain.CameraLink")

        assertThat(linksThatNameAnApp(folder.plantedCode())).containsExactly("NamesCompanion", "NamesCamera")
    }

    private fun plantUi(name: String, line: String) = plantCompanion("ui.clips", name, line)

    private fun plantCompanion(subpackage: String, name: String, line: String) =
        folder.plant("app-companion/src/main/kotlin/$name.kt", "package $COMPANION.$subpackage\n\n$line")

    private fun plantLink(name: String, line: String) =
        folder.plant("link-ble/src/main/kotlin/$name.kt", "package $LINKS.ble\n\n$line")
}

private fun uiThatNamesMoreThanDomain(scope: KoScope): List<String> = filesThatName(
    scope,
    from = listOf("$CAMERA.ui", "$COMPANION.ui"),
    forbidden = otherModules + listOf("$CAMERA.data", "$COMPANION.data"),
)

private fun dataThatNamesUi(scope: KoScope): List<String> = filesThatName(
    scope,
    from = listOf("$CAMERA.data", "$COMPANION.data"),
    forbidden = listOf("$CAMERA.ui", "$COMPANION.ui"),
)

private fun companionDataThatNamesProtocol(scope: KoScope): List<String> =
    filesThatName(scope, from = listOf("$COMPANION.data"), forbidden = listOf(PROTOCOL))

private fun linksThatNameAnApp(scope: KoScope): List<String> =
    filesThatName(scope, from = listOf(LINKS), forbidden = listOf(CAMERA, COMPANION))

private fun filesThatName(scope: KoScope, from: List<String>, forbidden: List<String>): List<String> = scope.files
    .filter { file -> from.any(file::isIn) }
    .filter { file -> forbidden.any(file::names) }
    .map { it.name }
