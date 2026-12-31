package app.clipseal.architecture

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.lemonappdev.konsist.api.container.KoScope
import com.lemonappdev.konsist.api.declaration.KoClassDeclaration
import com.lemonappdev.konsist.api.declaration.KoPropertyDeclaration
import com.lemonappdev.konsist.api.ext.list.withNameEndingWith
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private val mutableType = Regex("""Mutable(State|SharedFlow|LiveData)|mutable\w*StateOf""")
private val untypedAlias = Regex("""\bval\s+\w+\s*(get\(\)\s*)?=\s*_\w+\s*$""")
private val otherStateChange =
    Regex("""\.value\s*([-+*/%]?=(?!=)|\+\+|--)|\b_state\.(emit|tryEmit|compareAndSet|getAndUpdate|updateAndGet)\b""")

class ViewModelRulesTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `a ViewModel has no public mutable state`() {
        assertWithMessage("Expose a read-only StateFlow with asStateFlow().")
            .that(publicMutableState(productionCode)).isEmpty()
    }

    @Test
    fun `public mutable state of a ViewModel is found`() {
        plant(
            "Clean",
            """
                private val _state = MutableStateFlow(ClipsUiState())
                val state = _state.asStateFlow()
                val typed: StateFlow<ClipsUiState> = _state
                private var job: Job? = null
            """,
        )
        plant(
            "Open",
            """
                private val _state = MutableStateFlow(ClipsUiState())
                val flow = MutableStateFlow(ClipsUiState())
                internal val shared: MutableSharedFlow<Int> = MutableSharedFlow()
                val alias = _state
                var count = 0
                var name by mutableStateOf("")
            """,
        )

        assertThat(publicMutableState(folder.plantedCode())).containsExactly(
            "OpenViewModel.flow",
            "OpenViewModel.shared",
            "OpenViewModel.alias",
            "OpenViewModel.count",
            "OpenViewModel.name",
        )
    }

    @Test
    fun `the only public function of a ViewModel is onIntent`() {
        assertWithMessage("Take each action through onIntent(intent), and make the other functions private.")
            .that(otherPublicFunctions(productionCode)).isEmpty()
    }

    @Test
    fun `another public function of a ViewModel is found`() {
        plant(
            "Clean",
            """
                fun onIntent(intent: ClipsIntent) {}
                override fun onCleared() {}
                private fun load() {}
            """,
        )
        plant(
            "Open",
            """
                fun onIntent(intent: ClipsIntent) {}
                fun onTap() {}
                suspend fun <T> load(value: T) = value
            """,
        )

        assertThat(otherPublicFunctions(folder.plantedCode()))
            .containsExactly("OpenViewModel.onTap", "OpenViewModel.load")
    }

    @Test
    fun `state changes only with update`() {
        assertWithMessage("Use _state.update { }. Other ways can lose one of two changes at the same time.")
            .that(viewModelsThatSetState(productionCode)).isEmpty()
    }

    @Test
    fun `a state change without update is found`() {
        plant("Clean", "fun onIntent(intent: ClipsIntent) { if (_state.value == old) _state.update { it.copy() } }")
        plant("Assigns", "fun onIntent(intent: ClipsIntent) { _state.value = ClipsUiState() }")
        plant("Adds", "fun onIntent(intent: ClipsIntent) { _count.value += 1 }")
        plant("Counts", "fun onIntent(intent: ClipsIntent) { _count.value++ }")
        plant("Emits", "fun onIntent(intent: ClipsIntent) { _state.tryEmit(ClipsUiState()) }")

        assertThat(viewModelsThatSetState(folder.plantedCode()))
            .containsExactly("AssignsViewModel", "AddsViewModel", "CountsViewModel", "EmitsViewModel")
    }

    private fun plant(name: String, body: String) = folder.plant(
        "app-companion/src/main/kotlin/${name}ViewModel.kt",
        "package planted\n\nclass ${name}ViewModel : ViewModel() {\n${body.trimIndent()}\n}",
    )
}

private fun viewModels(scope: KoScope): List<KoClassDeclaration> = scope.classes().withNameEndingWith("ViewModel")

private fun publicMutableState(scope: KoScope): List<String> = viewModels(scope).flatMap { viewModel ->
    viewModel.properties(includeNested = false)
        .filterNot { it.hasPrivateModifier }
        .filter(::isMutable)
        .map { "${viewModel.name}.${it.name}" }
}

private fun isMutable(property: KoPropertyDeclaration): Boolean = property.isVar ||
    mutableType.containsMatchIn(property.text) ||
    untypedAlias.containsMatchIn(property.text)

private fun otherPublicFunctions(scope: KoScope): List<String> = viewModels(scope).flatMap { viewModel ->
    viewModel.functions(includeNested = false, includeLocal = false)
        .filter { it.hasPublicOrDefaultModifier && !it.hasOverrideModifier }
        .filterNot { it.name == "onIntent" }
        .map { "${viewModel.name}.${it.name}" }
}

private fun viewModelsThatSetState(scope: KoScope): List<String> = viewModels(scope)
    .filter { otherStateChange.containsMatchIn(it.text) }
    .map { it.name }
