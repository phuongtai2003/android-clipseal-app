package app.clipseal.trials

sealed interface StepResult {
    data object Ok : StepResult

    data class Failed(val reason: String) : StepResult
}
