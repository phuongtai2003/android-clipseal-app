# Project base plan
Status: Approved

Clipseal gets Motif's rules, its own short docs and an empty project that builds. No features, no permissions and no milestone 0 experiments. Android only.

## Decisions

The private plan and Motif disagree here. The last column is what gets built.

| # | Topic | Private plan | Motif | Recommendation |
|---|---|---|---|---|
| D-1 | Kotlin | 2.5.0 | 2.4.21 | **2.4.21.** Hilt 2.61 stops at Kotlin 2.5.0 ("maximum supported version is 2.4.0"). The rest of the set builds together |
| D-2 | Dependency injection | Hilt | Koin | **Hilt.** Motif left Hilt only because of iOS |
| D-3 | Modules | 11 flat modules, no feature modules | `api` and `impl` for each feature, a module only when it is needed | **The plan's 11, all now,** so the dependency rules hold from the first class |
| D-4 | Build files | Setup repeated in each module | Convention plugins in `build-logic` | **Motif's** |
| D-5 | ViewModels | One `UiState` | MVI: State, Intent, Effect | **Motif's** |
| D-6 | Architecture tests | One `ArchitectureTest` with Konsist layers | One file for each rule, each proven by a planted fault | **The plan's rules, written Motif's way.** Konsist layers fail while a package is empty |
| D-7 | Coverage | 85% of lines and 75% of branches in logic modules, 60% overall | 80% of lines in domain and data | **The plan's** |
| D-8 | End-to-end test | One with UI Automator against the simulator | None, they take too long | **The plan's one test,** from milestone 1. Nothing now |
| D-9 | Assertions | Truth | `kotlin.test` | **Truth,** with JUnit 4 |
| D-10 | Comments | Some in its examples | None, and no KDoc | **Motif's** |
| D-11 | CI | GitHub Actions | None | **None.** The developer decided it on 31 December 2026. All checks run on the computer before each pull request |
| D-12 | `minSdk` | 33 | 31 | **33.** No location permission for the hotspot |

Also decided:

- **D-13** AGP 9.5.3 in place of 9.5.0, as in Motif. Formatting is Motif's Spotless with ktlint 1.8.0.
- **D-14** Robolectric 4.18.1 runs with SDK 37, so it needs no pin to 36.
- **D-15** The version catalog lists every library of the private plan, because the set was built together once. It is the list of allowed libraries.
- **D-16** `docs/clipseal.md` is public. The private plan stays out of git (`/clipseal.md` in `.gitignore`), and its private notes are not copied.
- **D-17** From Motif's skills only `navigation-3` and `jetpack-compose-performance`. `litert-lm` is for its models, `adaptive` for tablets.
- **D-18** The release APKs are not signed yet. A key is needed before the first tagged release.
- **D-19** The other build flavor of the companion app is called `standard`. `demo` gets the app ID `app.clipseal.companion.demo`, so both fit on one phone.

## Criteria

- **AC-1** Both apps install and open one screen with their name, in the default Material 3 look, as debug and as release build.
- **AC-2** `./gradlew check` passes from scratch. It covers format, lint, unit tests, architecture rules and coverage limits.
- **AC-3** Each architecture rule passes on the project and finds its planted fault.
- **AC-4** The simulator is in the demo build only.
- **AC-5** `./gradlew assembleRelease` builds both apps with R8, and the demo.
- **AC-6** Rules and docs name nothing of Motif's product, iOS or the private notes. No secret, key or serial number is in git.
- **AC-7** `docs/clipseal.md` and `docs/project-overview.md` are no longer than Motif's.

## Approach

`build-logic` is Motif's, cut down to Android and plain Kotlin. Modules without code hold only a `build.gradle.kts`. Wire, Room and the screenshot setup join the build when a milestone first needs them, and their versions are already in the catalog.

An architecture rule is a function that takes a Konsist scope, or the texts of the build files, and returns the names of the offenders. One test calls it with the project and expects none. Another calls it with planted sources in a `TemporaryFolder` and expects their names. The other shape, `assertArchitecture`, lost because of D-6.

## Rules of the architecture tests

| File | Rules |
|---|---|
| `LayerRulesTest` | `ui` names nothing of `data` and no module but `domain`, also not by its full name. `data` names no `ui`. Companion `data` names no `protocol`. Links name no app |
| `ModuleRulesTest` | Each module depends only on what the table in `conventions.md` allows. `implementation` only, never `api`. The simulator only as `demoImplementation`. Plain Kotlin modules import nothing from `android.` or `androidx.` |
| `DomainRulesTest` | `domain` imports only `kotlin.`, `kotlinx.coroutines.`, `java.time.`, `javax.inject.` and itself. A `Repository` is an interface. A `UseCase` has one public function, `operator fun invoke` |
| `ViewModelRulesTest` | No public mutable state. `onIntent` is the only public function. State changes only with `_state.update { }` |
| `BluetoothRulesTest` | `android.bluetooth` only in `app.clipseal.link.ble` and `app.clipseal.camera.data` |
| `FolderRulesTest` | At most 12 production files in a folder |

## Steps

The repository has no commit yet, and a pull request needs a base. So the first commit goes straight to `main` and holds only `.gitignore`.

### Pull request 1: rules and docs, branch `setup/1-rules-and-docs`

- [x] 1. `.gitignore`, `.editorconfig`, `.claude/settings.json`, `.claude/rules/` (`preferences.md`, `conventions.md`, `clean-code.md`) and the two skills (AC-6)
- [x] 2. `docs/clipseal.md`, `docs/project-overview.md` (AC-6, AC-7)

### Pull request 2: project base, branch `setup/2-project-base`

- [x] 3. Gradle 9.6.0 wrapper, `gradle.properties`, `settings.gradle.kts`, `gradle/libs.versions.toml`, `build-logic/` with `clipseal.android.application`, `clipseal.android.library`, `clipseal.jvm.library`, `clipseal.coverage`, `clipseal.coverage.report` and `clipseal.spotless`, and a `build.gradle.kts` for each module. Java 17 as target. Unit tests only in `debug`, for the companion app only in `demoDebug`. Check: `./gradlew assembleDebug`
- [x] 4. The two apps (AC-1, AC-4): `CameraApplication`, `CompanionApplication`, a `MainActivity` each that shows the app's name ("Clipseal Cam", "Clipseal"), manifest without permissions and with backup off. Check: `./gradlew :app-camera:testDebugUnitTest :app-companion:testDemoDebugUnitTest`
- [x] 5. `architecture-test/` with the rules above (AC-3). Check: `./gradlew :architecture-test:test`
- [x] 6. Kover: the variant `coverage` in each module, limits in `domain`, `protocol`, `evidence`, `downloader` and `camera-server`, one merged report, and `koverVerifyCoverage` as part of `check` (AC-2). Check: `./gradlew koverVerifyCoverage`

## Test cases

| ID | Covers | Level | What | Where |
|---|---|---|---|---|
| T-1 | AC-1 | Unit, Robolectric | Each app starts with Hilt and shows its name | `MainActivityTest` in both apps |
| T-2 | AC-3 | Unit | Each rule, on the project and on a planted fault | `architecture-test` |
| T-3 | AC-2, AC-5 | Gradle | `./gradlew clean check assembleRelease` | |
| T-4 | AC-1, AC-4 | Emulator, by hand | Install and open both apps, release builds signed with the debug key of the Mac. No simulator class in the standard APK | |
| T-5 | AC-6, AC-7 | Search, `wc -w` | Names, secrets, length | |

## Needs approval

- The decisions above, D-1 to D-3 and D-8 above all.
- The first commit straight to `main`, with only `.gitignore`.

## Risks

- **Version set:** proven in a throwaway project on 31 December 2026: debug and release builds with R8, unit tests, a screenshot, lint, Room, Wire and Hilt code. Ktor answered on the computer only. Ktor on a phone is milestone 0.

## Checks

- [ ] Testing
- [ ] Approver, for each pull request
