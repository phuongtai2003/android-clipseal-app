# Preferences

What the developer wants. These win over `conventions.md`.

**Code**
- Simplicity before clever code. No deep abstraction and no extra classes. A newer person must be able to join.
- No comments and no KDoc. Clear names say what the code does.
- Every ViewModel uses MVI: State, Intent and Effect. Every screen has at least one preview of its happy case. Always `_state.update { }`, never `_state.value = `.
- Libraries: only those in `gradle/libs.versions.toml`. Ask before adding another.
- The GATT queue, the connection state machine and the resume logic are the developer's to write or rewrite. Ask before building one of them.

**Architecture**
- Clean architecture with presentation, domain and data. `domain` is a module of its own and depends on nothing.
- Two apps in one project. No feature modules, the apps are too small for them.
- BLE is written directly on Android's `BluetoothGatt`, without a BLE library.
- A use case is a class in domain.
- Konsist checks the architecture. Build files use `implementation`, not `api`.
- When an architecture test or a coverage limit fails, fix the code. Ask before changing the test or the limit.

**App**
- No backend, accounts, cloud storage or analytics.
- A feature or part that needs a design is proposed with pictures first, and built only after the developer agrees.

**Docs**
- Short and clean. Say each thing once, and only what the code can't say.
- A feature has one folder in `docs/features/` with short requirements and a plan, about 2,500 words at most for each file.
- Test, review and security reports go into the pull request, not into a file.
- A finished feature or pull request changes only the docs in its own feature folder, such as the ticks and the status of its plan.
- Change any other doc or rule file only when it would be wrong otherwise: a new or removed module, a changed command, rule or decision, a finished milestone. Then change only that line. No test numbers, measurements or summaries.

**Tests**
- Unit tests, screenshot tests with Roborazzi, and one end-to-end test against the simulated camera.
- Kover: at least 85% of the lines and 75% of the branches in each logic module, and 60% of the lines overall.
- Test only the plan's test cases and the acceptance criteria. Name other risks, don't test them. A review may write a small test for a risk, and keeps it only when it found a problem.
- Write the test for a bug before fixing it.
- One proof for each criterion, and each check runs once. A failed run gets one retry, then stop and report.
- Look at each new or changed picture once.
- Measure performance once, only when the change draws during a drag or scroll.
- While building, check only the changed modules. At the end of a part, the `testing` phase runs every unit, screenshot and architecture test once from scratch.
- Test on the emulator. A real phone only for what an emulator can't show: BLE, the hotspot, real speed, heat, a phone maker's battery limits. Ask before each such test and keep it short.
- At most 15 minutes on a device for each pull request. Longer tests by hand, such as 30 minutes of recording, come once at the end of a milestone.
