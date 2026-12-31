# Project overview

Two apps in three layers: presentation, domain and data. Presentation and data depend on domain. What the apps do and what comes next: [clipseal.md](clipseal.md).

## Modules

```mermaid
graph TD
    cam[":app-camera"] --> dom[":domain"]
    cam --> srv[":camera-server"]
    cam --> proto[":protocol"]
    cam --> evi[":evidence"]
    comp[":app-companion"] --> dom
    comp --> ble[":link-ble"]
    comp --> wifi[":link-wifi"]
    comp --> dl[":downloader"]
    comp --> evi
    comp -. demo only .-> sim[":simulator"]
    ble --> dom
    ble --> proto
    wifi --> dom
    dl --> evi
    srv --> evi
    sim --> dom
    sim --> srv
```

| Module | What it holds |
|---|---|
| `:app-camera` | Android app: recording, GATT server, hotspot, foreground service |
| `:app-companion` | Android app: screens, playback, database. Flavors `standard` and `demo` |
| `:link-ble` | Android: GATT client, connection state machine |
| `:link-wifi` | Android: joining the hotspot, HTTP client for that network |
| `:domain` | Models, use cases, `CameraLink` and the repository interfaces |
| `:protocol` | `.proto` files, pieces of BLE messages, pairing maths |
| `:evidence` | Hashes, manifests, the check of the chain |
| `:downloader` | Downloads that resume |
| `:camera-server` | HTTP routes for clips and preview |
| `:simulator` | A simulated camera that can fail on purpose |
| `:architecture-test` | Konsist rules |
| `build-logic` | Convention plugins |

Only the two apps, `:architecture-test` and `build-logic` have code so far. The other modules are empty until their milestone.

## Where to find things

| I want to change... | Go to |
|---|---|
| A screen or its ViewModel | `ui/<screen>` in the app |
| A business rule | `:domain` |
| Where data comes from | `data/<subject>` in the app, `:link-ble`, `:link-wifi`, `:downloader` |
| A message between the phones | `:protocol` |
| What the simulated camera does | `:simulator` |
| A library version | `gradle/libs.versions.toml` |
| SDK versions, build settings | `build-logic` |

## Testing strategy

| Level | What | Tools | Runs on |
|---|---|---|---|
| Unit | Logic modules, ViewModels, connection state machine | JUnit 4, Truth, Turbine, `kotlinx-coroutines-test` | Computer |
| Integration | The real `:camera-server` and `:downloader`, cut off at random bytes | MockWebServer, Ktor | Computer |
| Android code | Code that needs Android | Robolectric | Computer |
| Screenshot | Every screen in its main states, light and dark, large font | Roborazzi | Computer |
| Architecture | Who may use whom, naming | Konsist | Computer |
| Coverage | 85% of lines and 75% of branches in logic modules, 60% of lines overall | Kover | Computer |
| End to end | Pair, record, download and check against the simulator, from milestone 1 | UI Automator | Emulator |
| By hand | BLE range, screen off, 30 minutes of recording, both phones swapped | None | Two phones |

Rules:

- **Fakes, no mocking library.** The simulated camera covers most needs.
- **Check state, not calls.**
- **Coverage is a lower limit, not a goal.** It counts only tests on the computer. `:link-ble` will score low, because real GATT callbacks need real phones. Don't leave it out of the report.
- **A bug fix starts with a failing test.**
- **Record a new screenshot baseline only for an intended change.**

There is no CI. All checks run on the computer before each pull request. Commands are in `.claude/rules/conventions.md`.

## Known gaps

- **Kotlin is held at 2.4.21.** Hilt 2.61 can't read classes from Kotlin 2.5.0. A Dagger release that can would end it ([issue 5415](https://github.com/google/dagger/issues/5415)).
- **Release APKs are not signed,** so they can't be installed as they are.
- **Architecture rules go by known names.** Reflection or text built at runtime gets past them.
