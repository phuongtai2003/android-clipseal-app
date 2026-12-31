package app.clipseal.architecture

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.lemonappdev.konsist.api.container.KoScope
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val MOST_FILES_IN_A_FOLDER = 12

class FolderRulesTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `no folder holds more than 12 production files`() {
        assertWithMessage("Split the folder by subject.").that(crowdedFolders(productionCode)).isEmpty()
    }

    @Test
    fun `a folder with 13 files is found, and one with 12 beside a subfolder is not`() {
        plantFiles("domain/src/main/kotlin/crowded", count = 13)
        plantFiles("domain/src/main/kotlin/full", count = 12)
        plantFiles("domain/src/main/kotlin/full/subfolder", count = 1)

        assertThat(crowdedFolders(folder.plantedCode())).containsExactly("domain/src/main/kotlin/crowded")
    }

    private fun plantFiles(path: String, count: Int) =
        repeat(count) { folder.plant("$path/File$it.kt", "package planted") }
}

private fun crowdedFolders(scope: KoScope): List<String> = scope.files
    .groupingBy { it.pathFromModule.substringBeforeLast('/') }
    .eachCount()
    .filterValues { it > MOST_FILES_IN_A_FOLDER }
    .keys
    .toList()
