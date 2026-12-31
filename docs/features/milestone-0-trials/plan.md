# Milestone 0 plan: trials with two phones and emulators
Status: Approved, 31 December 2026, and 1 January 2027 with two real phones

A small trial app answers the risky questions of the brief. Only the answers reach `main`, never the app.

## Who plays what

| Part | Played by | Why |
|---|---|---|
| Camera | The developer's camera phone, Android 16, on the cable | Real radio, real heat, a phone maker's battery limits |
| Companion | The developer's companion phone, Android 17, with mobile data, over wireless debugging | Real radio, and the only phone that enforces the local network permission |
| Both, before a phone is used | Two copies of the `Clipseal` emulator, Android 17 | What fails there costs no time on a phone |

## Questions

| # | Question | Answered with yes when |
|---|---|---|
| Q-1 | Can the camera advertise over BLE and be connected to? | The companion phone finds it by the service UUID, connects and reads a random number that the camera phone shows |
| Q-2 | Can the camera start a local-only hotspot and be joined? | The companion phone joins it, and the camera phone never asked for location |
| Q-3 | Does Ktor on the camera answer over the hotspot? | The companion phone loads a page with that number, then 50 MB |
| Q-4 | Can the camera record for 10 minutes with the screen off? | Off the charger, the file is 10 minutes long, plays to the end, and has picture and sound in its first, middle and last minute |
| Q-5 | Does the companion join a Wi-Fi network and load a page from it while mobile data stays the default? | With `WifiNetworkSpecifier`, first on the emulator, then on the companion phone: an HTTPS request over mobile data succeeds while it is joined |
| Q-6 | What happens to local traffic without `ACCESS_LOCAL_NETWORK`? | Written down for the camera denied and for the companion denied: page loaded, or which error after how many seconds |
| Q-7 | Does Android 17 count a local-only hotspot as local network? | The same for the companion phone on the hotspot of the camera phone |

**Stays open:** **O-1** whether a camera with Android 17 may serve its own hotspot without the permission. The camera phone has Android 16 and doesn't enforce it. Two emulators may answer it.

## Approach

**Where the code lives:** its own Gradle project in `trials/`, on the branch `milestone-0/trials`. The branch is pushed but never gets a pull request and is never merged. It is deleted when Milestone 2 is finished, because until then it is a working example to look things up in. `trials/` has its own `settings.gradle.kts`, reads the versions from `gradle/libs.versions.toml` and uses nothing else of the project.

**One app for both roles,** `app.clipseal.trials`, with buttons for camera and for companion. The phones can swap roles without new code.

The other shape, trial buttons in the debug builds of the two real apps, lost. It has to follow the architecture rules and leaves code to clean up.

**How answers are recorded:** the app writes each step with its time and result to a log on the screen and to a file, which is copied from the phone with `adb`. The first line has the Android version, never the model, and what the phone says it supports (advertising, hotspot beside Wi-Fi, a second Wi-Fi network for one app). The password of the hotspot is shown on the screen and never logged. Logs and videos stay in `evidence/`, which git ignores.

## The trial app

- **BLE:** the camera advertises the service UUID of the brief, with 8 random bytes in the scan response. The companion scans, connects, asks for MTU 517 and reads the Info characteristic once. No bonding, queue, reconnect or state machine.
- **Hotspot:** the camera shows name, password and security type. They are typed into the companion, so Q-2 doesn't depend on Q-1.
- **Page:** built as section 6 of the brief describes: `camera.internal`, the `socketFactory` of the joined network, the DHCP server as address, plain HTTP for that name only. The request over mobile data goes to `https://www.gstatic.com/generate_204` over the default network.
- **Recording:** a foreground service with the types `camera`, `microphone` and `connectedDevice` starts while the app is visible. The recorder starts 20 seconds later, when the screen is already off, and CameraX ends it after 10 minutes. A wake lock covers only the 20 seconds, so the trial also shows whether a recording keeps the phone awake. Each minute the log gets length, size and whether Android silenced the microphone.
- `minSdk` 33 and `targetSdk` 37, as in the product. Compose for the buttons. No Hilt.
- **"Run all" on the companion:** joining the hotspot can take the phone off the Wi-Fi that wireless debugging uses. So one button runs everything without `adb`: Bluetooth, join, page, 50 MB, mobile data, leave. A failed step is logged and the next one runs. The log stays on the phone and is collected afterwards.

## Issues

### 1. Build the trial app and try it on emulators
Depends on: no other issue

- [x] 1. Project, screen, permissions and log: `trials/` (new). Check: `./gradlew -p trials assembleDebug`
- [x] 2. BLE, hotspot, page and recording, each in its own file. Same check
- [x] 3. "Run all" on the companion. Same check
- [x] 4. On two copies of the `Clipseal` emulator, started with `-read-only -no-snapshot`:
  - Q-5: the companion joins the virtual access point with `WifiNetworkSpecifier`. `adb forward` lets the Mac stand in at its DHCP address `10.0.2.2`, so `camera.internal` leads to Ktor on the other emulator
  - Q-6: the permission removed with `adb shell pm revoke`, first on the camera, then on the companion, with both on the shared virtual Wi-Fi
  - "Run all" once, with `adb` used only to start it and to fetch the log
  - One minute of recording with the screen off
  - Once each: BLE between the two, and the hotspot of one joined by the other. Google promises neither. If the hotspot works, Q-6 on it answers O-1

**Done when** Q-5 and Q-6 have an answer, and Ktor and the one-minute recording work on an emulator. If Ktor fails here, a `ServerSocket` server for `GET` replaces it before the phone is needed.

### 2. Try Bluetooth, the hotspot and the page on two phones
Depends on: issue 1, the developer's OK on the day

- [x] 5. "Run all" on the companion phone, once: Q-1, Q-2, Q-3 and Q-5. If it keeps its usual Wi-Fi beside the hotspot, mobile data was not tested, and the run is repeated with the usual Wi-Fi disconnected
- [x] 6. `adb shell pm revoke` for `ACCESS_LOCAL_NETWORK` on the companion phone, then "Run all" again: Q-7

**Done when** Q-1, Q-2, Q-3, Q-5 and Q-7 have an answer, and the app is gone from the companion phone.

### 3. Record 10 minutes with the screen off
Depends on: issue 1, the developer's OK on the day

- [x] 7. Q-4 on the phone, 4 minutes instead of 10

**Done when** Q-4 has an answer.

### 4. Write down the answers and close Milestone 0
Depends on: issues 2 and 3

- [ ] 8. A table "Answers" replaces "Issues" and "What you do" in this file: answer, camera or companion phone with its Android version, what changes for the product
- [ ] 9. `docs/clipseal.md`: the tick and the row of Milestone 0, the open point "Ktor" settled, "Local network permission" updated, and O-1 as a new open point if it has no answer by then

**Done when** both are on `main` in one pull request, with the measured numbers in its text and no trial code.

## Answers from the emulators

Two copies of the `Clipseal` emulator, Android 17, 1 January 2027. The logs are in `evidence/` on the developer's Mac.

| # | Answer |
|---|---|
| Ktor | Works. A page and 50 MB at about 10 MB/s, which says nothing about a real radio |
| Q-5 | Yes. Mobile data stays the default while the app is on the other network, and an HTTPS request over it works |
| Q-6 | A timeout after 30 seconds, whichever side lacks the permission. The camera sees nothing, its server starts as usual, and the internet still works for the companion |
| O-1 | Yes, the camera needs the permission too. On the hotspot of one emulator, joined by the other, each side alone blocks the page. After the camera got it, the page loaded without a restart |
| Q-7 | The same hotspot run says yes: a local-only hotspot counts as local network. The phones still have to confirm it |
| Recording | One minute with the screen off has 60.0 seconds of picture and of sound, nearly silent because the emulator has no real microphone. A first run had only 55.2 seconds of picture, because the emulator stood still for 4.8 seconds when the camera opened |
| Bluetooth | Works between two emulators, with MTU 517 |

**What this means for the phones:**
- "Duration limit reached" doesn't prove the length of the picture. Check the video track too.
- The page over `adb forward` loads even when the camera has no permission. It can't show whether the permission is at fault.
- `pm revoke` closes the app, so name and password have to be typed again.
- The emulator records the sound as 8 kHz AMR. Check the format on the camera phone.

**What this means for the product:** the companion can't tell whose permission is missing. The camera has to check its own before it opens the hotspot, and say so over Bluetooth.

## Answers from the two phones

Camera phone with Android 16, companion phone with Android 17, side by side, 1 January 2027. The logs are in `evidence/` on the developer's Mac.

| # | Answer |
|---|---|
| Q-1 | Yes. Found by the service UUID after 0.2 s, and the number read after 1.6 s, with MTU 517 |
| Q-2 | Yes. WPA2 on 2.4 GHz, joined after 3.3 s. The app has no location permission. The camera phone kept its usual Wi-Fi beside the hotspot |
| Q-3 | Yes. The page took 0.3 s, and 50 MB took 7.4 s, 6.7 MB/s |
| Q-5 | Yes. The companion phone left its usual Wi-Fi for the hotspot. Mobile data became the default, and an HTTPS request over it took 0.4 s |
| Q-7 | Yes, a local-only hotspot counts as local network. Without `ACCESS_LOCAL_NETWORK` Bluetooth, joining and mobile data still work, but the page and the 50 MB each end in a `SocketTimeoutException` after 30 seconds, and the camera sees no request |

**What this means for the product:**
- The companion checks `ACCESS_LOCAL_NETWORK` before it joins, because the failure looks like a camera that doesn't answer.
- The companion phone can't stay on its usual Wi-Fi beside the hotspot. During a download its internet comes from mobile data only.
- The camera phone picked 2.4 GHz by itself. 6.7 MB/s is the speed to plan downloads with, measured once and at close range.

### Recording (Q-4)

Camera phone, 1 January 2027. **Yes, with two conditions:** background battery use is allowed for the app, and the camera is opened a second time after the first opening fails. The developer shortened the 10 minutes to 4, so longer recordings are open until Milestone 1.

| Run | Result |
|---|---|
| Without the cable, usual battery settings, locked before the camera starts | No video. The phone froze the app 6 s after locking, in spite of its foreground service and wake lock, and let it go when the screen came on |
| The same with background use allowed | No video. The app kept running, but the camera needed 5.2 s to open. CameraX gave up, opened it again by itself and never got a picture. Only sound came in |
| On the cable, the screen off before the camera starts | The same fault, again after 5.2 s |
| On the cable, locked 7 s after the camera started | Works, 1 minute |
| **Without the cable, background use allowed, locked before the camera starts, the app closes the camera after the failure and opens it again** | **Works, 4 minutes.** 240.0 s of picture and of sound, no gap over 0.2 s, H.264 and AAC with 48 kHz, 99 MB in 720p. A filmed stopwatch agrees with the video from the first to the last minute |

**What this means for the product:**
- "Go on duty" has to ask for background battery use. Without it the camera phone doesn't hear the companion once it is locked.
- With the screen off, the first opening of the camera fails in CameraX 1.7.0 on this phone. The app has to notice it, unbind the camera and bind it again with a new `Recorder`. This is a workaround, so it belongs in one place, with a test and an entry in "Known gaps".
- The recording then starts 6.5 s after the command. The companion has to show that it is starting. A camera that stays open while on duty would start at once, for more battery and heat. It worked for 25 s, not tried for longer.
- `Recorder started` proves nothing. The recording counts only when its length grows.

## What you do

I install the app, start the trials and collect the results from your Mac. Before each session I ask first.

The companion phone is paired with the Mac over wireless debugging since 1 January 2027, on their usual Wi-Fi. The camera phone goes on the cable, with USB debugging on.

**Session 1, about 10 minutes, both phones side by side:**
1. Turn tethering off on the camera phone. Allow the permissions the app asks for on both phones.
2. On the companion phone tap "Connect" when Android asks whether the app may join the hotspot. It asks up to three times.
3. Leave the app open until it says "Run finished".

Afterwards I remove the app from the companion phone, and you turn off its wireless debugging and developer options.

**Session 2, about 12 minutes, mostly waiting, only the camera phone:**
1. Point it at a running stopwatch with some sound beside it. Tap "Record 10 minutes with the screen off", pull the cable and lock the phone.
2. Leave it for 11 minutes, then plug it in again.

## If one fails

One retry, then the next step in the table. If nothing in a row helps, I stop and ask you, because the answer changes the brief.

| What fails | Next step | If that fails too |
|---|---|---|
| The camera phone can't advertise, or the companion phone never finds it | Look for it with another Bluetooth scanner, which shows which side is at fault | Swap the roles. BLE as control channel is open again |
| The hotspot doesn't start | Wi-Fi off on the camera phone | Swap the roles, or Wi-Fi Direct, your decision |
| The companion phone can't join | Join by hand in its Wi-Fi settings | The emulator loads the page over the cable, so that at least Q-3 has an answer |
| Ktor answers on the emulator but not on the camera phone | The page over the cable with `adb forward`, which shows whether Ktor or the hotspot is at fault | The `ServerSocket` server |
| Wireless debugging doesn't come back after a run | Turn it off and on again on the phone | A cable for the log |
| The recording stops, or is black or silent | Allow background power use for the app in the phone's battery settings, and record again. If it works, "Go on duty" has to ask for that in Milestone 1 | Start the recording with the screen on, then lock |

A blocked connection in Q-6 or Q-7 is an answer, not a failure.

## Decisions

- **D-1** The branch is pushed to the public repository, so that it isn't lost. Visitors can see it.
- **D-2** Trial code doesn't follow the rules for MVI, tests, coverage and modules. The rules on secrets, logs and comments still hold.
- **D-3** The GATT queue, the state machine and the resume logic are the developer's, so the app has none of them.
- **D-4** Two things go beyond the brief's questions, because they take almost no phone time and are costly to find out later: the recorder starts with the screen already off, as a BLE command will do in Milestone 1, and Ktor sends 50 MB, not only a page.
- **D-5** Not tried here: bonding, range, reconnecting, resuming, segments, 30 minutes of recording.
- **D-6** Milestone 0 may close with O-1 open. Asking for the permission on both phones is safe either way.
- **D-7** No scripts for the Mac. The companion phone does their work, and the Mac never leaves its network.
- **D-8** Phone models and brands are named nowhere, not in this plan, the answers, logs, commits or pull requests.
- No new library.

## Risks

- **Milestones 1 and 2 need the companion phone again,** once each, for their last check. "Walk out of range and stop the recording from the companion" can't be shown with an emulator. The developer has agreed to one session so far.
- **The camera phone doesn't enforce the local network permission,** because Android 16 doesn't. For the camera side, Q-6 comes from emulators only.
- **The permission can't be denied alone in Settings.** It is in the group "Nearby devices" with Bluetooth, so allowing Bluetooth allows it too. `adb shell pm revoke` removes it alone, checked on the emulator. Whoever denies the group also has no BLE and never gets to the hotspot, which may change a row in "Failure cases" of the brief.
- **A phone on the cable is charging,** and battery limits don't show. That is why session 2 runs without it.
- **One pair of phones is not every phone.** The answers hold for these two.
