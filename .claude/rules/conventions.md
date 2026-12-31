# Conventions

Brief: `docs/clipseal.md`. Modules, testing strategy and known gaps: `docs/project-overview.md`. The developer's own rules: `preferences.md`.

## Commands

| What | Command |
|---|---|
| Build, release build | `./gradlew assembleDebug`, `./gradlew assembleRelease` |
| Unit tests | `./gradlew test` |
| Tests of one module | `./gradlew :domain:test`, `:link-ble:testDebugUnitTest`, `:app-camera:testDebugUnitTest`, `:app-companion:testDemoDebugUnitTest` (`--rerun` to run again) |
| Architecture rules | `./gradlew :architecture-test:test` |
| Coverage limits, merged report | `./gradlew koverVerifyCoverage`, `./gradlew :koverHtmlReportCoverage` |
| Format | `./gradlew spotlessApply` |
| Full check: format, lint, tests, architecture, coverage | `./gradlew check` |

Before a change is done: the tests of each changed module, `spotlessApply`, `:architecture-test:test`, and `koverVerifyCoverage` when a logic module changed. Before a pull request: `./gradlew check`. For changes in `*.md` only, run nothing.

## Architecture

| Module | May depend on |
|---|---|
| `:app-camera` | `:domain`, `:camera-server`, `:protocol`, `:evidence` |
| `:app-companion` | `:domain`, `:link-ble`, `:link-wifi`, `:downloader`, `:evidence`, and `:simulator` in the `demo` flavor only |
| `:link-ble` | `:domain`, `:protocol` |
| `:link-wifi` | `:domain` |
| `:downloader`, `:camera-server` | `:evidence` |
| `:simulator` | `:domain`, `:camera-server` |
| `:domain`, `:protocol`, `:evidence` | No module of the project |

- Logic modules are `:domain`, `:protocol`, `:evidence`, `:downloader` and `:camera-server`. They and `:simulator` are plain Kotlin and import nothing from Android.
- `:domain` imports only `kotlin`, `kotlinx.coroutines`, `java.time`, `javax.inject` and itself.
- The package is the module path with dots: `:link-ble` is `app.clipseal.link.ble`. The apps are `app.clipseal.camera` and `app.clipseal.companion`.
- A new module gets a plugin from `build-logic`, a line in `settings.gradle.kts`, one in the table above, one in `ModuleRulesTest` and one in `docs/project-overview.md`.

Folders in both apps:

```
ui/<screen>/                  data/<subject>/       di/
├── XxxContract.kt            ├── repositories      └── XxxModule.kt
├── XxxViewModel.kt           └── mappers
├── XxxScreen.kt
├── XxxPreview.kt
└── component/
```

- `ui` uses `:domain` only. `data` implements the interfaces of `:domain`. `di` is the only package that sees both.
- A contract and a ViewModel import nothing from `component/`.
- A folder holds at most 12 production files. Small modules stay flat.

## Code

There is no reference feature yet. The first screen of milestone 1 becomes it.

- **Camera access:** the companion's UI talks to `CameraLink` in `:domain`, never to Bluetooth. `:link-ble` and `:simulator` implement it.
- **Protobuf:** the generated classes stay in `:protocol`. `:link-ble` and the camera's `data` turn them into the classes of `:domain`.
- **Nav key:** `@Serializable XxxNavKey` beside its screen, with ids only.
- **Screen:** `XxxScreen(viewModel, callbacks)` collects state and effects. `XxxContent(state, onIntent)` only draws.
- **Preview:** `XxxPreview.kt` beside the screen draws `XxxContent` with a filled state.
- **ViewModel:** `@HiltViewModel`, `_state.update { }` on one immutable `XxxUiState`, one public `onIntent(XxxIntent)`, and `effects` for one-off events: an `XxxEffect` from a buffered `Channel`, sent with `trySend`. Navigation is an effect.
- **Repository:** an interface in `:domain`, an `internal` class in `data`, named after its source (`RoomClipRepository`).
- **Use case:** a class with one public function, `operator fun invoke`, named as a verb phrase with `UseCase` at the end, only when it holds logic.
- **Errors:** sealed result types. Never catch `CancellationException`. A failed action sends an effect, and the screen shows it.
- **Bluetooth:** only `:link-ble` and the camera's `data` name `android.bluetooth`. No callback calls UI code.
- **Libraries that look alike:** Room 3 (`androidx.room3`), not `androidx.room`. Navigation 3, not `navigation-compose`.
- **Logs:** Timber. Never a secret, token, key or the hotspot password.
- **Texts:** in `strings.xml` of the app.
- **Theme:** colors and text styles from `MaterialTheme`.
- **Gradle:** versions only in `libs.versions.toml`, `implementation` only, typesafe accessors.
- **Skills:** `.claude/skills/` comes from `github.com/android/skills` (commit `c3391a1f`) and stays unmodified. These rules win over it.

## Tests

The strategy is in `docs/project-overview.md`.

- Name: `XxxTest`, with sentences in backticks. JUnit 4 and Truth.
- ViewModel tests call `Dispatchers.setMain` and `resetMain`.
- `XxxScreenshotTest` for pictures.
- A rule that code can check goes into `architecture-test`, with a test that plants a fault.
- Every row of "Failure cases" in `docs/clipseal.md` needs a test or a written manual check.

## Avoid

- A mocking library.
- Colors or texts written directly in a composable.
- Anything on the "Do not build" list of `docs/clipseal.md`.
- Workarounds: a wait or retry that hides a race, an error caught and forgotten, reflection, a suppressed warning, a loosened test, a library held back. Fix the cause instead. When it lies in a library or a phone, ask first, keep the workaround in one place with a test, and list it under "Known gaps" in `docs/project-overview.md` with what would end it.
