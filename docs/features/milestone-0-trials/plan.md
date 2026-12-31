# Milestone 0 plan: trials with two phones and emulators
Status: Done, 1 January 2027

A small trial app answers the risky questions of the brief. Only the answers reach `main`, never the app.

## Who plays what

| Part | Played by | Why |
|---|---|---|
| Camera | The developer's camera phone, Android 16, on the cable except for the recording | Real radio, real heat, a phone maker's battery limits |
| Companion | The developer's companion phone, Android 17, with mobile data, over wireless debugging | Real radio, and the only phone that enforces the local network permission |
| Both, before a phone is used | Two copies of the `Clipseal` emulator, Android 17 | What fails there costs no time on a phone |

## Questions

| # | Question | Answered with yes when |
|---|---|---|
| Q-1 | Can the camera advertise over BLE and be connected to? | The companion phone finds it by the service UUID, connects and reads a random number that the camera phone shows |
| Q-2 | Can the camera start a local-only hotspot and be joined? | The companion phone joins it, and the camera phone never asked for location |
| Q-3 | Does Ktor on the camera answer over the hotspot? | The companion phone loads a page with that number, then 50 MB |
| Q-4 | Can the camera record for 4 minutes with the screen off? | Off the charger, the file is 4 minutes long, plays to the end, and has picture and sound in its first, middle and last minute |
| Q-5 | Does the companion join a Wi-Fi network and load a page from it while mobile data stays the default? | With `WifiNetworkSpecifier`, first on the emulator, then on the companion phone: an HTTPS request over mobile data succeeds while it is joined |
| Q-6 | What happens to local traffic without `ACCESS_LOCAL_NETWORK`? | Written down for the camera denied and for the companion denied: page loaded, or which error after how many seconds |
| Q-7 | Does Android 17 count a local-only hotspot as local network? | The same for the companion phone on the hotspot of the camera phone |
| O-1 | Does a camera with Android 17 need the permission to serve its own hotspot? | The same on the hotspot of one emulator, joined by the other |

## Answers

Tried on 1 January 2027: on two emulators with Android 17, then on the camera phone with Android 16 and the companion phone with Android 17, side by side.

| # | Answer | Shown on | For the product |
|---|---|---|---|
| Q-1 | Yes. Found after 0.2 s, number read after 1.6 s, MTU 517 | Both phones | BLE stays the control channel |
| Q-2 | Yes. WPA2 on 2.4 GHz, joined after 3.3 s, without a location permission | Both phones | The companion phone leaves its usual Wi-Fi for the hotspot, the camera phone keeps its own |
| Q-3 | Yes, with Ktor's CIO engine. The page took 0.3 s, 50 MB took 7.4 s | Both phones, once, at close range | Ktor stays. Plan downloads with 6.7 MB/s |
| Q-4 | Yes, with the two conditions below. The developer shortened the trial from 10 minutes to 4 | Camera phone | See "Recording while locked" |
| Q-5 | Yes. An HTTPS request over mobile data took 0.4 s while the hotspot was joined | Companion phone | Mobile data is the companion's only internet during a download |
| Q-6 | The connection times out, whichever side lacks the permission. The camera's server starts as usual and sees no request | Emulators | Each app checks its own permission first. The camera tells the companion over BLE, because the companion can't see the cause |
| Q-7 | Yes. Without the permission Bluetooth, joining and mobile data still work, but the page times out | Companion phone | The companion checks before it joins |
| O-1 | Yes. Once it was granted, the page loaded without a restart | Emulators only | The camera checks before it opens the hotspot |

The timeout came after 30 seconds, the limit set in the trial app's HTTP client. Android names no cause.

### Recording while locked

The camera phone was off the cable and locked before the camera started. The video has 240.0 s of picture and of sound without a gap over 0.2 s, in H.264 and AAC, 99 MB in 720p. It needed two things:

- **Background battery use allowed for the app.** With the usual settings the phone froze the app 6 s after locking, in spite of its foreground service and wake lock. So the camera app asks for it when it goes on duty.
- **A second opening of the camera.** With the screen off, the first opening failed after about 5 s each time, with CameraX 1.7.0. CameraX tried again by itself and got sound but no picture. Unbinding the camera and binding it again with a new `Recorder` works. This is a workaround, so it belongs in one place, with a test and an entry in "Known gaps".

The recording starts 6.5 s after the command, so the companion shows that it is starting. `Recorder started` proves nothing: a recording counts only when its length grows.

A camera that stays open while on duty starts recording within about half a second, for more battery and heat. That was tried for 25 s only.

### Still open

Recordings longer than 4 minutes, and heat.

## Approach

**Where the code lives:** its own Gradle project in `trials/`, on the branch `milestone-0/trials`. The branch is pushed but never gets a pull request and is never merged. It is deleted when Milestone 2 is finished, because until then it is a working example to look things up in. `trials/` has its own `settings.gradle.kts`, reads the versions from `gradle/libs.versions.toml` and uses nothing else of the project.

**One app for both roles,** `app.clipseal.trials`, with buttons for camera and for companion. The phones can swap roles without new code.

The other shape, trial buttons in the debug builds of the two real apps, lost. It has to follow the architecture rules and leaves code to clean up.

**How answers are recorded:** the app writes each step with its time and result to a log on the screen and to a file, which is copied from the phone with `adb`. The first line has the Android version, never the model, and what the phone says it supports (advertising, hotspot beside Wi-Fi, a second Wi-Fi network for one app). The password of the hotspot is shown on the screen and never logged. Logs and videos stay in `evidence/`, which git ignores.

## The trial app

- **BLE:** the camera advertises the service UUID of the brief, with 8 random bytes in the scan response. The companion scans, connects, asks for MTU 517 and reads the Info characteristic once. No bonding, queue, reconnect or state machine.
- **Hotspot:** the camera shows name, password and security type. They are typed into the companion, so Q-2 doesn't depend on Q-1.
- **Page:** built as section 6 of the brief describes: `camera.internal`, the `socketFactory` of the joined network, the DHCP server as address, plain HTTP for that name only. The request over mobile data goes to `https://www.gstatic.com/generate_204` over the default network.
- **Recording:** a foreground service with the types `camera`, `microphone` and `connectedDevice` starts while the app is visible. The recorder starts 20 seconds later, when the screen is already off, and CameraX ends it after the chosen minutes. A wake lock is held until the first picture, so the trial also shows whether a recording keeps the phone awake. Each minute the log gets length, size and whether Android silenced the microphone.
- `minSdk` 33 and `targetSdk` 37, as in the product. Compose for the buttons. No Hilt.
- **"Run all" on the companion:** joining the hotspot can take the phone off the Wi-Fi that wireless debugging uses. So one button runs everything without `adb`: Bluetooth, join, page, 50 MB, mobile data, leave. A failed step is logged and the next one runs. The log stays on the phone and is collected afterwards.

## Decisions

- **D-1** The branch is pushed to the public repository, so that it isn't lost. Visitors can see it.
- **D-2** Trial code doesn't follow the rules for MVI, tests, coverage and modules. The rules on secrets, logs and comments still hold.
- **D-3** The GATT queue, the state machine and the resume logic are the developer's, so the app has none of them.
- **D-4** Two things go beyond the brief's questions, because they take almost no phone time and are costly to find out later: the recorder starts with the screen already off, as a BLE command will do in Milestone 1, and Ktor sends 50 MB, not only a page.
- **D-5** Not tried here: bonding, range, reconnecting, resuming, segments, 30 minutes of recording.
- **D-7** No scripts for the Mac. The companion phone does their work, and the Mac never leaves its network.
- **D-8** Phone models and brands are named nowhere, not in this plan, the answers, logs, commits or pull requests.
- No new library.

## Risks

- **Milestones 1 and 2 need the companion phone again,** once each, for their last check. "Walk out of range and stop the recording from the companion" can't be shown with an emulator.
- **The camera phone doesn't enforce the local network permission,** because Android 16 doesn't. For the camera side, Q-6 and O-1 come from emulators only.
- **The permission can't be denied alone in Settings.** It is in the group "Nearby devices" with Bluetooth, so allowing Bluetooth allows it too. `adb shell pm revoke` removes it alone, checked on the emulator. Whoever denies the group also has no BLE and never gets to the hotspot.
- **A phone on the cable is charging,** and battery limits don't show. That is why the recording ran without it.
- **One pair of phones is not every phone.** The answers hold for these two.
