# Milestone 0 plan: trials with one phone and emulators
Status: Approved, 31 December 2026, with one real phone in place of two

A small trial app answers the risky questions of the brief. Only the answers reach `main`, never the app.

## Who plays what

| Part | Played by | Why |
|---|---|---|
| Camera | The developer's vivo iQOO Z9 Turbo, Android 16 | Real radio, real heat, a phone maker's battery limits |
| Companion, radio side | The developer's Mac | An emulator's Bluetooth and Wi-Fi are simulated and never reach a real phone |
| Companion, app side | The `Clipseal` emulator, Android 17 | The Android code for joining and loading, and the local network permission |

## Questions

| # | Question | Answered with yes when |
|---|---|---|
| Q-1 | Can the phone advertise over BLE and be connected to? | The Mac finds it by the service UUID, connects and reads a random number that the phone shows |
| Q-2 | Can the phone start a local-only hotspot and be joined? | The Mac joins it, and the phone never asked for location |
| Q-3 | Does Ktor on the phone answer over the hotspot? | The Mac loads a page with the phone's random number, then 50 MB |
| Q-4 | Can the phone record for 10 minutes with the screen off? | Off the charger, the file is 10 minutes long, plays to the end, and has picture and sound in its first, middle and last minute |
| Q-5 | Does the companion's Android code join a Wi-Fi network and load a page from it while mobile data stays the default? | On the emulator, with `WifiNetworkSpecifier`, and an HTTPS request over mobile data succeeds while it is joined |
| Q-6 | What happens to local traffic without `ACCESS_LOCAL_NETWORK`? | Written down for the camera denied and for the companion denied: page loaded, or which error after how many seconds |

**Stays open until there is a second Android phone:**

- **O-1** A real companion phone joins the hotspot, and its mobile data stays on.
- **O-2** Whether Android 17 counts a local-only hotspot as local network, unless two emulators can answer it.

## Approach

**Where the code lives:** its own Gradle project in `trials/`, on the branch `milestone-0/trials`. The branch is pushed but never gets a pull request and is never merged. It is deleted when Milestone 2 is finished, because until then it is a working example to look things up in. `trials/` has its own `settings.gradle.kts`, reads the versions from `gradle/libs.versions.toml` and uses nothing else of the project.

**One app for both roles,** `app.clipseal.trials`, with buttons for camera and for companion. A borrowed phone can then answer O-1 without new code.

The other shape, trial buttons in the debug builds of the two real apps, lost. It has to follow the architecture rules and leaves code to clean up.

**How answers are recorded:** the app writes each step with its time and result to a log on the screen and to a file, which is copied from the phone with `adb`. The first line has the model, the Android version and what the phone says it supports (advertising, hotspot beside Wi-Fi). The password of the hotspot is shown on the screen and never logged. Logs and videos stay in `evidence/`, which git ignores.

## The trial app

- **BLE:** the camera advertises the service UUID of the brief, with 8 random bytes in the scan response. The companion scans, connects, asks for MTU 517 and reads the Info characteristic once. No bonding, queue, reconnect or state machine.
- **Hotspot:** the camera shows name, password and security type. They are typed into the companion, so Q-2 doesn't depend on Q-1.
- **Page:** built as section 6 of the brief describes: `camera.internal`, the `socketFactory` of the joined network, the DHCP server as address, plain HTTP for that name only. The request over mobile data goes to `https://www.gstatic.com/generate_204` over the default network.
- **Recording:** a foreground service with the types `camera`, `microphone` and `connectedDevice` starts while the app is visible. The recorder starts 20 seconds later, when the screen is already off, and CameraX ends it after 10 minutes. A wake lock covers only the 20 seconds, so the trial also shows whether a recording keeps the phone awake. Each minute the log gets length, size and whether Android silenced the microphone.
- `minSdk` 33 and `targetSdk` 37, as in the product. Compose for the buttons. No Hilt.

**On the Mac,** in `trials/mac/`: a Swift script with CoreBluetooth for Q-1, and a shell script for Q-2 and Q-3. The Mac is offline while it is on the hotspot, so the shell script needs nobody: it joins, loads the page and the 50 MB, forgets the hotspot and goes back to the usual Wi-Fi, after 60 seconds at the latest and also after an error.

## Issues

### 1. Build the trial app and try it on emulators
Depends on: no other issue

- [ ] 1. Project, screen, permissions and log: `trials/` (new). Check: `./gradlew -p trials assembleDebug`
- [ ] 2. BLE, hotspot, page and recording, each in its own file. Same check
- [ ] 3. The two scripts in `trials/mac/`. Check: the shell script against a wrong hotspot name ends on the usual Wi-Fi, with the developer's OK first
- [ ] 4. On two copies of the `Clipseal` emulator, started with `-read-only -no-snapshot`:
  - Q-5: the companion joins the virtual access point with `WifiNetworkSpecifier`. `adb forward` lets the Mac stand in at its DHCP address `10.0.2.2`, so `camera.internal` leads to Ktor on the other emulator
  - Q-6: the permission removed with `adb shell pm revoke`, first on the camera, then on the companion, with both on the shared virtual Wi-Fi
  - One minute of recording with the screen off
  - Once each: BLE between the two, and the hotspot of one joined by the other. Google promises neither. If the hotspot works, Q-6 on it answers O-2

**Done when** Q-5 and Q-6 have an answer, and Ktor and the one-minute recording work on an emulator. If Ktor fails here, a `ServerSocket` server for `GET` replaces it before the phone is needed.

### 2. Try Bluetooth, the hotspot and the page on the phone
Depends on: issue 1, the developer's OK on the day

- [ ] 5. Q-1, Q-2 and Q-3 with the Mac, once each
- [ ] 6. The companion app on the emulator loads the page from the phone, over the cable with `adb forward`

**Done when** Q-1, Q-2 and Q-3 have an answer.

### 3. Record 10 minutes with the screen off
Depends on: issue 1, the developer's OK on the day

- [ ] 7. Q-4 on the phone

**Done when** Q-4 has an answer.

### 4. Write down the answers and close Milestone 0
Depends on: issues 2 and 3

- [ ] 8. A table "Answers" replaces "Issues" and "What you do" in this file: answer, device with Android version, what changes for the product
- [ ] 9. `docs/clipseal.md`: the tick and the row of Milestone 0, the open point "Ktor" settled, "Local network permission" updated, and O-1 as a new open point that Milestone 2 has to answer

**Done when** both are on `main` in one pull request, with the measured numbers in its text and no trial code.

## What you do

I install the app, start the trials and collect the results from your Mac. Before each session I ask first.

**Once, about 5 minutes:** on the phone turn on developer options and USB debugging. Have a USB cable that carries data.

**Session 1, about 10 minutes, phone on the cable:**
1. Turn tethering off on the phone. Allow USB debugging, the installation, and the permissions the app asks for.
2. Allow Bluetooth if the Mac asks.
3. Don't use the Mac's internet for about one minute while it is on the phone's hotspot.

**Session 2, about 12 minutes, mostly waiting:**
1. Point the phone at a running stopwatch with some sound beside it. Tap "Record with the screen off", pull the cable and lock the phone.
2. Leave it for 11 minutes, then plug it in again.

## If one fails

One retry, then the next step in the table. If nothing in a row helps, I stop and ask you, because the answer changes the brief.

| What fails | Next step | If that fails too |
|---|---|---|
| The phone can't advertise, or the Mac never finds it | Look for it with another Bluetooth scanner, which shows whether the phone or the script is at fault | A borrowed phone as camera. BLE as control channel is open again |
| The hotspot doesn't start | Wi-Fi off on the phone | A borrowed phone as camera, or Wi-Fi Direct, your decision |
| The Mac can't join | Join by hand in the Mac's Wi-Fi menu | A borrowed phone joins |
| Ktor answers on the emulator but not on the phone | The page over the cable, which shows whether Ktor or the hotspot is at fault | The `ServerSocket` server |
| The recording stops, or is black or silent | Allow background power use for the app in the phone's battery settings, and record again. If it works, "Go on duty" has to ask for that in Milestone 1 | Start the recording with the screen on, then lock |

A blocked connection in Q-6 is an answer, not a failure.

## Decisions

- **D-1** The branch is pushed to the public repository, so that it isn't lost. Visitors can see it.
- **D-2** Trial code doesn't follow the rules for MVI, tests, coverage and modules. The rules on secrets, logs and comments still hold.
- **D-3** The GATT queue, the state machine and the resume logic are the developer's, so the app has none of them.
- **D-4** Two things go beyond the brief's questions, because they take almost no phone time and are costly to find out later: the recorder starts with the screen already off, as a BLE command will do in Milestone 1, and Ktor sends 50 MB, not only a page.
- **D-5** Not tried here: bonding, range, reconnecting, resuming, segments, 30 minutes of recording.
- **D-6** Milestone 0 closes with O-1 open, because everything else can be built against the simulated camera.
- No new library.

## Risks

- **Milestones 1 and 2 need a second Android phone for their last check.** "Walk out of range and stop the recording from the companion" can't be shown with an emulator. A borrowed phone for one evening is enough, and it needs Android 13 or later.
- **The phone doesn't enforce the local network permission,** because Android 16 doesn't. Q-6 comes from emulators only.
- **The permission can't be denied alone in Settings.** It is in the group "Nearby devices" with Bluetooth, so allowing Bluetooth allows it too. `adb shell pm revoke` removes it alone, checked on the emulator. Whoever denies the group also has no BLE and never gets to the hotspot, which may change a row in "Failure cases" of the brief.
- **A phone on the cable is charging,** and battery limits don't show. That is why session 2 runs without it.
- **A yes from the Mac is not a yes from an Android phone.** It proves the camera side only.
