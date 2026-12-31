package app.clipseal.architecture

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.lemonappdev.konsist.api.container.KoScope
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private val allowedDependencies = mapOf(
    ":app-camera" to setOf(":domain", ":camera-server", ":protocol", ":evidence"),
    ":app-companion" to setOf(":domain", ":link-ble", ":link-wifi", ":downloader", ":evidence", ":simulator"),
    ":link-ble" to setOf(":domain", ":protocol"),
    ":link-wifi" to setOf(":domain"),
    ":downloader" to setOf(":evidence"),
    ":camera-server" to setOf(":evidence"),
    ":simulator" to setOf(":domain", ":camera-server"),
    ":domain" to emptySet(),
    ":protocol" to emptySet(),
    ":evidence" to emptySet(),
    ":architecture-test" to emptySet(),
)

private val plainKotlinModules =
    setOf("domain", "protocol", "evidence", "downloader", "camera-server", "simulator")

private val includedModule = Regex(""""(:[\w:-]+)"""")
private val projectDependency = Regex("""\bprojects\.([\w.]+)|\bproject\([^")]*"(:[\w:-]+)"""")
private val simulatorDependency = Regex("""\bprojects\.simulator\b|\bproject\([^")]*":simulator"""")
private val demoSimulatorDependency =
    Regex("""\bdemoImplementation"?\((projects\.simulator\b|project\([^")]*":simulator")""")
private val apiDependency = Regex("""\b(api|\w+Api)\s*\(|"(api|\w+Api)"""")

class ModuleRulesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val modules = includedModules(File(projectRoot, "settings.gradle.kts").readText())
    private val moduleBuildFiles = modules.associateWith { module ->
        File(projectRoot, "${module.drop(1).replace(':', '/')}/build.gradle.kts").readText()
    }
    private val buildLogicFiles = File(projectRoot, "build-logic/convention").walkTopDown()
        .onEnter { it.name != "build" }
        .filter { it.isFile }
        .associate { it.name to it.readText() }

    @Test
    fun `every module is in the table`() {
        assertThat(modules).containsAtLeast(":app-camera", ":app-companion")
        assertWithMessage("Add the module to the table here and to the one in conventions.md.")
            .that(modulesMissingInTable(modules)).isEmpty()
    }

    @Test
    fun `a module that is missing in the table is found`() {
        val settings = """
            include(":domain")
            include(":feature-clips", ":link-ble")
        """

        assertThat(modulesMissingInTable(includedModules(settings))).containsExactly(":feature-clips")
    }

    @Test
    fun `each module depends only on what the table allows`() {
        assertWithMessage("The table in conventions.md says which module may use which.")
            .that(forbiddenDependencies(moduleBuildFiles)).isEmpty()
    }

    @Test
    fun `a dependency that the table does not allow is found`() {
        val buildFiles = mapOf(
            ":app-camera" to "implementation(projects.cameraServer)\nimplementation(projects.linkBle)",
            ":link-ble" to "implementation(project(\":domain\"))\nimplementation(project(path = \":evidence\"))",
            ":domain" to "testImplementation(projects.simulator)",
            ":link-wifi" to "implementation(projects.domain)",
        )

        assertThat(forbiddenDependencies(buildFiles))
            .containsExactly(":app-camera > :link-ble", ":link-ble > :evidence", ":domain > :simulator")
    }

    @Test
    fun `no build file uses api`() {
        assertThat(buildLogicFiles).isNotEmpty()
        assertWithMessage("Use implementation, so that a module hides what it uses.")
            .that(filesWithApi(moduleBuildFiles + buildLogicFiles)).isEmpty()
    }

    @Test
    fun `a build file with api is found`() {
        val buildFiles = mapOf(
            "plain" to "api(projects.domain)",
            "quoted" to "\"api\"(lib(\"timber\"))",
            "flavor" to "demoApi(projects.simulator)",
            "added" to "add(\"compileOnlyApi\", libs.timber)",
            "clean" to "implementation(projects.domain)\nimplementation(libs.api.client)",
        )

        assertThat(filesWithApi(buildFiles)).containsExactly("plain", "quoted", "flavor", "added")
    }

    @Test
    fun `the simulator is in the demo flavor only`() {
        assertWithMessage("Use \"demoImplementation\"(projects.simulator).")
            .that(modulesWithSimulatorOutsideDemo(moduleBuildFiles)).isEmpty()
    }

    @Test
    fun `the simulator outside the demo flavor is found`() {
        val buildFiles = mapOf(
            "everywhere" to "implementation(projects.simulator)",
            "debug" to "debugImplementation(project(\":simulator\"))",
            "both" to "\"demoImplementation\"(projects.simulator)\nimplementation(projects.simulator)",
            "demo" to "\"demoImplementation\"(projects.simulator)",
            "without" to "implementation(projects.domain)",
        )

        assertThat(modulesWithSimulatorOutsideDemo(buildFiles)).containsExactly("everywhere", "debug", "both")
    }

    @Test
    fun `plain Kotlin modules name nothing of Android`() {
        assertWithMessage("Move code that needs Android to an app or a link.")
            .that(plainKotlinThatNamesAndroid(productionCode)).isEmpty()
    }

    @Test
    fun `Android in a plain Kotlin module is found`() {
        plant("domain", "NamesAndroid", "import android.util.Log")
        plant("camera-server", "NamesAndroidInFull", "val tag = android.util.Log.DEBUG")
        plant("evidence", "NamesAndroidx", "import androidx.annotation.Keep")
        plant("simulator", "Clean", "import java.io.File")
        plant("link-ble", "Link", "import android.util.Log")

        assertThat(plainKotlinThatNamesAndroid(folder.plantedCode()))
            .containsExactly("NamesAndroid", "NamesAndroidInFull", "NamesAndroidx")
    }

    private fun plant(module: String, name: String, line: String) =
        folder.plant("$module/src/main/kotlin/$name.kt", "package planted\n\n$line")
}

private fun includedModules(settings: String): List<String> =
    includedModule.findAll(settings).map { it.groupValues[1] }.toList()

private fun modulesMissingInTable(modules: List<String>): List<String> = modules - allowedDependencies.keys

private fun forbiddenDependencies(buildFiles: Map<String, String>): List<String> =
    buildFiles.flatMap { (module, buildFile) ->
        (dependenciesOn(buildFile) - allowedDependencies[module].orEmpty()).map { "$module > $it" }
    }

private fun dependenciesOn(buildFile: String): Set<String> = projectDependency.findAll(buildFile)
    .map { match -> match.groupValues[2].ifEmpty { modulePath(match.groupValues[1]) } }
    .toSet()

private fun modulePath(accessor: String): String =
    ":" + accessor.replace('.', ':').replace(Regex("[A-Z]")) { "-${it.value.lowercase()}" }

private fun filesWithApi(buildFiles: Map<String, String>): List<String> =
    buildFiles.filterValues(apiDependency::containsMatchIn).keys.toList()

private fun modulesWithSimulatorOutsideDemo(buildFiles: Map<String, String>): List<String> = buildFiles
    .filterValues { simulatorDependency.findAll(it).count() > demoSimulatorDependency.findAll(it).count() }
    .keys
    .toList()

private fun plainKotlinThatNamesAndroid(scope: KoScope): List<String> = scope.files
    .filter { it.module in plainKotlinModules }
    .filter { it.names("android") || it.names("androidx") }
    .map { it.name }
