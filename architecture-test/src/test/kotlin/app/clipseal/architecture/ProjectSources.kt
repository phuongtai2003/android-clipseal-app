package app.clipseal.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.container.KoScope
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import java.io.File
import org.junit.rules.TemporaryFolder

private val sourceFolder = Regex("""([^/]+)/src/\w+/(?:kotlin|java)/.*""")

internal val projectRoot: File = generateSequence(File("").absoluteFile) { it.parentFile }
    .first { File(it, "gradlew").exists() }

internal val productionCode: KoScope by lazy {
    Konsist.scopeFromProduction().also { scope ->
        val modules = scope.files.map { it.module }
        check(modules.containsAll(listOf("app-camera", "app-companion"))) {
            "The rules must read both apps, but they found only the modules ${modules.distinct()}."
        }
    }
}

internal val KoFileDeclaration.pathFromModule: String
    get() = checkNotNull(sourceFolder.find(path)) { "$path is in no source folder of a module." }.value

internal val KoFileDeclaration.module: String
    get() = pathFromModule.substringBefore('/')

internal fun KoFileDeclaration.isIn(packageName: String): Boolean =
    "${packagee?.name}.".startsWith("$packageName.")

internal fun KoFileDeclaration.names(packageName: String): Boolean =
    Regex("""(?<![\w.])${Regex.escape("$packageName.")}""").containsMatchIn(text)

internal fun TemporaryFolder.plant(path: String, source: String) {
    val file = File(root, path)
    file.parentFile.mkdirs()
    file.writeText(source)
}

internal fun TemporaryFolder.plantedCode(): KoScope = Konsist.scopeFromExternalDirectory(root.absolutePath)
