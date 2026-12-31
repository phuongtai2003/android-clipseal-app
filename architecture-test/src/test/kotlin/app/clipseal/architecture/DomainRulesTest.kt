package app.clipseal.architecture

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.lemonappdev.konsist.api.container.KoScope
import com.lemonappdev.konsist.api.declaration.KoClassDeclaration
import com.lemonappdev.konsist.api.ext.list.withNameEndingWith
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private val allowedImports =
    listOf("kotlin.", "kotlinx.coroutines.", "java.time.", "javax.inject.", "app.clipseal.domain.")

class DomainRulesTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `domain imports only Kotlin, coroutines, time, inject and itself`() {
        assertWithMessage("Keep :domain free of other libraries and modules.")
            .that(otherImportsOfDomain(productionCode)).isEmpty()
    }

    @Test
    fun `another import in domain is found`() {
        plant(
            "domain",
            """
                import app.clipseal.domain.model.Clip
                import app.clipseal.evidence.Manifest
                import java.io.File
                import java.time.Instant
                import javax.inject.Inject
                import kotlin.time.Duration
                import kotlinx.coroutines.flow.Flow
                import kotlinx.serialization.Serializable
            """,
        )
        plant("downloader", "import java.net.URI")

        assertThat(otherImportsOfDomain(folder.plantedCode()))
            .containsExactly("app.clipseal.evidence.Manifest", "java.io.File", "kotlinx.serialization.Serializable")
    }

    @Test
    fun `a repository in domain is an interface`() {
        assertWithMessage("Keep the interface in :domain and put the class into data.")
            .that(repositoriesWithCode(productionCode)).isEmpty()
    }

    @Test
    fun `a repository in domain that is no interface is found`() {
        plant(
            "domain",
            """
                interface ClipRepository
                class FileRepository
                abstract class BaseRepository
                object SettingsRepository
            """,
        )
        plant("app-companion", "internal class RoomClipRepository : ClipRepository")

        assertThat(repositoriesWithCode(folder.plantedCode()))
            .containsExactly("FileRepository", "BaseRepository", "SettingsRepository")
    }

    @Test
    fun `a use case has one public function, invoke`() {
        assertWithMessage("Give a use case one public function, operator fun invoke.")
            .that(useCasesWithOtherFunctions(productionCode)).isEmpty()
    }

    @Test
    fun `a use case with another public function or without invoke is found`() {
        plant(
            "domain",
            """
                class CheckClipUseCase {
                    operator fun invoke(): Int {
                        fun local() = 1
                        return local() + hidden()
                    }

                    private fun hidden() = 1
                }

                class TwoFunctionsUseCase {
                    operator fun invoke() = 1
                    fun more() = 2
                }

                class OtherNameUseCase {
                    fun execute() = 1
                }

                class NoOperatorUseCase {
                    fun invoke() = 1
                }

                class EmptyUseCase
            """,
        )

        assertThat(useCasesWithOtherFunctions(folder.plantedCode()))
            .containsExactly("TwoFunctionsUseCase", "OtherNameUseCase", "NoOperatorUseCase", "EmptyUseCase")
    }

    private fun plant(module: String, code: String) =
        folder.plant("$module/src/main/kotlin/Planted.kt", "package planted\n\n${code.trimIndent()}")
}

private fun otherImportsOfDomain(scope: KoScope): List<String> = scope.files
    .filter { it.module == "domain" }
    .flatMap { it.imports }
    .map { it.name }
    .filterNot { name -> allowedImports.any(name::startsWith) }

private fun repositoriesWithCode(scope: KoScope): List<String> = scope.files
    .filter { it.module == "domain" }
    .flatMap { it.classes() + it.objects() }
    .withNameEndingWith("Repository")
    .map { it.name }

private fun useCasesWithOtherFunctions(scope: KoScope): List<String> = scope.classes()
    .withNameEndingWith("UseCase")
    .filterNot(::hasOnlyInvoke)
    .map { it.name }

private fun hasOnlyInvoke(useCase: KoClassDeclaration): Boolean {
    val publicFunction = useCase.functions(includeNested = false, includeLocal = false)
        .filter { it.hasPublicOrDefaultModifier }
        .singleOrNull()
    return publicFunction?.name == "invoke" && publicFunction.hasOperatorModifier
}
