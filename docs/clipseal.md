# Clipseal

Two Android apps that work together without a backend. One phone is a body-worn camera. The other pairs with it, controls it, downloads its footage and proves that nobody changed it.

This is the brief. Build one milestone at a time, in order. Rules: `.claude/rules/`. Modules, tests and known gaps: `docs/project-overview.md`.

| App | Name on the phone | App ID | Job |
|---|---|---|---|
| Camera | Clipseal Cam | `app.clipseal.camera` | Records, answers commands over BLE, serves clips over its own hotspot |
| Companion | Clipseal | `app.clipseal.companion` | Pairs, shows status, starts and stops recording, downloads, checks and plays clips |

## Progress

- [x] Project base: modules, rules, checks
- [x] 0: prove the risky parts on two phones
- [ ] 1: pairing and control
- [ ] 2: footage transfer
- [ ] 3: integrity
- [ ] 4: live preview (optional)

## 1. Decisions

| Topic | Decision |
|---|---|
| Audience | A portfolio project. Not for real police use |
| Platform | Android only. `minSdk` 33, so the hotspot needs no location permission. `targetSdk` 37 |
| Control | BLE, written directly on `BluetoothGatt`. It stays connected while Wi-Fi is off |
| Footage | Local-only hotspot of the camera phone, HTTP with `Range`, served by Ktor with its CIO engine. BLE is too slow for video |
| Without two phones | A simulated camera in the `demo` build of the companion app |
| Libraries | Those in `gradle/libs.versions.toml` |
| Dependency injection | Hilt |
| Navigation, storage | Navigation 3, Room 3, DataStore |
| Transfers | A foreground service, not WorkManager. The user starts them, and they end with the hotspot |

**Do not build:** a CI pipeline for now, a server, cloud storage, accounts, analytics, web or desktop, several cameras at once, or editing, trimming and redacting of video.

**Still open**

- **Name:** search Google Play and GitHub for "Clipseal". An app ID can't change once the app is on Google Play.
- **Release key:** release APKs are not signed. They need a private key before the first tagged release.
- **Look of the apps:** nothing is designed yet. The apps show only their name.
- **Long recordings:** 4 minutes with the camera phone locked work. Longer ones and heat are not tried yet.

## 2. How it works

1. The camera shows a QR code. The companion scans it, and the two are paired.
2. The companion shows battery, free storage and recording state.
3. **Record** on the companion starts the recorder on the camera. On a locked camera phone that takes about 6.5 seconds, so the companion shows that it is starting.
4. **Download** opens a hotspot on the camera. The companion joins it and fetches the clips.
5. Each clip gets a badge: Verified, Changed or Not checked yet.

| App | Screen | Shows |
|---|---|---|
| Camera | Pair | QR code with a countdown |
| Camera | On duty | Recording, battery, storage, connected phone |
| Companion | Scan | QR scanner, why each permission is needed |
| Companion | Camera | Live status, record button, connection in plain words |
| Companion | Clips | Download progress and badges. Clips missing, when the chain ends too early |
| Companion | Clip detail | Player, result of the check, access log |
| Companion | Live preview | Video and measured delay (milestone 4) |
| Companion | Fault panel | Demo build only: drop BLE, cut Wi-Fi, corrupt a clip |

`CameraLink` in `:domain` is what the companion talks to: `connect`, `send`, `disconnect`, the status, and a state that is Disconnected, Scanning, Connecting, Authenticating, Ready, Reconnecting or Failed.

## 3. Permissions and services

| Permission | Camera | Companion | For |
|---|:---:|:---:|---|
| `BLUETOOTH_CONNECT` | ✓ | ✓ | GATT |
| `BLUETOOTH_ADVERTISE` | ✓ | | Being found |
| `BLUETOOTH_SCAN` (`neverForLocation`) | | ✓ | Finding the camera |
| `NEARBY_WIFI_DEVICES` (`neverForLocation`) | ✓ | | Starting the hotspot |
| `ACCESS_LOCAL_NETWORK`, `INTERNET` | ✓ | ✓ | Any socket, also incoming |
| `CHANGE_WIFI_STATE`, `ACCESS_WIFI_STATE` | ✓ | | Hotspot |
| `CHANGE_NETWORK_STATE`, `ACCESS_NETWORK_STATE` | | ✓ | Joining it |
| `CAMERA`, `RECORD_AUDIO` | ✓ | | Recording |
| `POST_NOTIFICATIONS` | ✓ | ✓ | Notification of the service |

- **`ACCESS_LOCAL_NETWORK`:** Android 17 needs it on both phones, also on the camera's own hotspot. Without it on either one a connection just times out, after 30 seconds in the trials, and the companion can't see the cause. So each app checks its own before the hotspot is used, and the camera tells the companion over BLE when it lacks it.
- **Background battery use:** the camera app asks for it when it goes on duty. Without it the phone can freeze the locked app within seconds, in spite of the running service.
- **Foreground services:** `camera`, `microphone` and `connectedDevice` on the camera, `connectedDevice` on the companion while it downloads. Each type needs its own permission.
- **The camera's service starts with "Go on duty",** while the app is visible, and runs for the whole shift. Android refuses to start a camera service from the background, so a BLE command only starts the recorder inside the running service.
- **No picture when the camera is opened while locked:** close it and open it a second time with a new `Recorder`. A recording counts only when its length grows.

## 4. Pairing and keys

The QR code holds `v`, `deviceId` (8 bytes), `secret` (32 random bytes, base64url) and `keyFingerprint` (SHA-256 of the camera's public signing key). It works once, for two minutes. It has no Bluetooth address, because an app can't read its own.

```mermaid
sequenceDiagram
  participant P as Companion
  participant C as Camera
  P->>P: Scan QR
  P->>C: Connect, bond, request MTU 517
  P->>C: Random nonce Np
  C->>P: Random nonce Nc + HMAC(secret, "camera" + Np + Nc)
  P->>P: Wrong camera? Stop
  P->>C: HMAC(secret, "companion" + Nc + Np)
  C->>C: Wrong phone? Disconnect
  C->>P: Public signing key
  P->>P: Compare with keyFingerprint
  Note over P,C: Both derive their keys and delete the secret
```

Later connections repeat this with `linkKey` in place of the secret. All keys are in the Android Keystore.

| Key | Made from | For |
|---|---|---|
| `linkKey` | HMAC-SHA256(secret, "clipseal-link-v1" + deviceId) | Proving identity on each reconnect |
| `wifiKey` | HMAC-SHA256(secret, "clipseal-wifi-v1" + deviceId) | Encrypting the hotspot password with AES-GCM |
| Signing key | EC P-256, made on the camera, can't be exported | Signing manifests |

| Attack | Handled? |
|---|---|
| A stranger's phone sends "start recording" | Yes, by the HMAC check |
| Someone listens to BLE for the Wi-Fi password | Yes, by `wifiKey` |
| Someone edits a clip after the download | Yes, by the signed hash |
| Someone deletes a clip from the middle | Yes, by the hash chain |
| Someone deletes the newest clip | Only when the companion has seen its number (section 7) |
| The camera phone is rooted | No. It can sign fake footage |
| Someone films a screen with fake footage | No |

## 5. BLE

All UUIDs are `3e80000X-2cf4-4f19-b596-b426e2d90053`.

| X | Name | Properties | Content |
|---|---|---|---|
| 0 | Service | | |
| 1 | Info | Read | Protocol version, device ID, model |
| 2 | Auth | Write, indicate | Challenge and response |
| 3 | Command | Write with response, encrypted | `Command` |
| 4 | Result | Indicate, encrypted | `CommandResult` |
| 5 | Status | Read, notify, encrypted | `CameraStatus` |
| 6 | Wi-Fi offer | Indicate, encrypted | Encrypted hotspot details |

- The service UUID is in the advertisement, the device ID in the scan response. Both don't fit into 31 bytes.
- The camera ignores commands from a connection that has not passed the HMAC check.
- **Messages** are Protobuf, package `clipseal.v1`:
  - `Command`: `request_id` and one of `StartRecording`, `StopRecording`, `OpenTransfer`, `CloseTransfer`, `StartPreview`, `StopPreview`.
  - `CommandResult`: `request_id`, `detail` and an outcome: OK, storage full, camera busy, hotspot failed, not on duty, no local network permission.
  - `CameraStatus`: battery, free bytes, recording and since when, clip count, `last_sequence`, `last_manifest_hash`.
- **A command that arrives twice** runs once. The camera remembers the last 64 request IDs with their results and answers with the first result again (`CommandLog` in `:domain`).
- **Long messages** are cut into pieces of MTU minus 3 bytes, each with a 3-byte header: message ID, piece index, piece count.
- **GATT client:** one operation at a time, each with a timeout. `close()` the old `BluetoothGatt` before reconnecting. Reconnect after 1, 2, 4, 8, 16, then every 30 seconds, with a little randomness. Callbacks only send events into a `Channel`.

## 6. Footage transfer

1. `OpenTransfer` over BLE. The camera starts the hotspot and the HTTP server.
2. The camera sends the SSID, password, security type, port and session token over BLE, encrypted.
3. The companion joins with `WifiNetworkSpecifier`. Android asks the user once for each hotspot, so one hotspot serves a whole batch.
4. For each clip: get the manifest, get the content, check it, rename `.part` to `.mp4`.
5. `CloseTransfer` ends the hotspot and the token.

| `GET` | Returns |
|---|---|
| `/v1/clips?after={sequence}` | ID, sequence, size, duration and SHA-256 of each clip |
| `/v1/clips/{id}/manifest` | The exact manifest bytes, signature in `X-Signature` |
| `/v1/clips/{id}/content` | The video, with `Range`, `ETag` = SHA-256 |
| `/v1/preview` (WebSocket) | Live frames (milestone 4) |

- Every request carries `Authorization: Bearer <session token>`.
- There is no delete. Clips are removed only on the camera, which logs it.
- **Right network:** the hotspot has no internet, so Android keeps mobile data as the default. The HTTP client uses the `socketFactory` of the joined `Network`, and its DNS knows only `camera.internal`, the DHCP server of that network.
- **Plain HTTP** is allowed for `camera.internal` only. The hotspot is encrypted with a random password, and every clip is checked against a signed hash.
- **Resume:** ask for `Range: bytes={size of .part}-` with `If-Range: "{sha256}"`. On 206 append, on 200 start again. At the end hash the whole file. If the hash is wrong, the clip is Changed and the file is kept.

## 7. Integrity

- The camera records in segments of 60 seconds and hashes each one after `VideoRecordEvent.Finalize`. An MP4 changes its beginning when it stops, so hashing while recording doesn't work. A killed app loses at most one segment. The small gap between two segments gets measured.
- **Manifest:** JSON with `version`, `deviceId`, `sequence`, `clipId`, `recordingId`, `segment`, `startedAt`, `elapsedRealtimeMs`, `durationMs`, `sizeBytes`, `sha256` and `previousManifestSha256`. The time since boot is there because the user can change the clock.
- The signature (SHA-256 with ECDSA) covers the exact bytes that are stored and sent. Never parse and write them again before checking.
- **Chain:** each manifest has the hash of the one before, the first one 64 zeros, and sequences count up by one from 1. A check says intact, bad signature or broken link, and where.
- **Newest clip deleted:** a shortened chain still looks intact. So each status carries `last_sequence` and `last_manifest_hash`, the companion keeps the highest one, and a chain that ends earlier shows "Clips missing".
- When the camera deletes an old video for space, it keeps the manifest.
- **Access log:** the companion writes each download, check, playback and export into Room. Each row has the hash of the row before.

## 8. Live preview (milestone 4)

CameraX preview, H.264 encoder, WebSocket, decoder, `Surface`. Start with 720p, 2 Mbps and one keyframe a second. One message is one frame with timestamp, keyframe flag and rotation. When the network falls behind, drop frames until the next keyframe. Not every phone can record and encode a preview at once, so check before showing the button. Goal: under 500 ms.

## 9. Failure cases

| What goes wrong | What happens | How to test |
|---|---|---|
| BLE drops while recording | The camera goes on, the companion shows "Reconnecting" | Simulator, then walk away |
| BLE drops after a command | It runs once | `CommandLog` test, simulator |
| Wi-Fi drops during a download | It goes on from the last byte | MockWebServer |
| Companion killed during a download | Offers to resume at the next start | Force-stop |
| Camera killed while recording | The open segment is listed as "Damaged" | Force-stop |
| Storage full | Stops cleanly, seals the last clip, tells the companion | Fake storage reader |
| User declines the Wi-Fi dialog | Says why it is needed, offers a retry | By hand |
| Local network permission missing on either phone | An explanation that names the phone, no endless spinner | `adb shell pm revoke` on each one, with Android 17 |
| Background battery use not allowed | "Go on duty" says why it is needed and asks for it | By hand |
| No picture when the camera opens while locked | It opens a second time, the companion shows that it is starting | Lock the phone, then record |
| Bond removed on one phone | Asks to pair again | Forget the device, on Android 17 and older |
| Downloaded file is corrupted | "Changed" | Fault panel |
| Tethering is on | Asks to turn it off | By hand |
| Camera not on duty | "Open the camera app and tap Go on duty" | By hand |

## 10. Milestones

| # | Build | Done when |
|---|---|---|
| 0 | Throwaway code on two phones: BLE advertising and connecting, hotspot and joining, a page from Ktor while mobile data stays on, 4 minutes of recording with the screen off | All four work. [Answers](features/milestone-0-trials/plan.md#answers) |
| 1 | QR pairing with the HMAC check, live status, start and stop, reconnect, the whole flow in the simulator, the end-to-end test | The camera phone is locked, you walk out of range and back, and stop the recording from the companion |
| 2 | Hotspot, clip list, download with progress, playback, resume | Wi-Fi goes off halfway through a download and on again, and the file is right. A few hundred cuts at random bytes give the right hash |
| 3 | Signed manifests, chain, badges, access log, threat model in the README | One changed byte turns a badge to Changed |
| 4 | Live preview | Recording goes on during the preview, and the delay is measured |

Later ideas: pairing by NFC, an ESP32-CAM as a second camera, fragmented MP4 without gaps, Keystore attestation.

**To measure on real phones:** time to connect, transfer speed, reconnect time after a 10-second drop, gap between segments, battery for one hour of recording with BLE, preview delay.

## 11. Rules for the coding session

- One milestone at a time. Don't start the next without being asked.
- No feature or library that isn't in this file or the version catalog without asking.
- Library docs win over this file. Say what changed.
- No logo, name or look of a real product. Film objects, not strangers.
- Change this file only when a milestone is finished, a decision changes or an open point is settled.

## 12. References

- Local network permission: https://developer.android.com/privacy-and-security/local-network-permission
- Local-only hotspot: https://developer.android.com/develop/connectivity/wifi/localonlyhotspot
- Joining a Wi-Fi network: https://developer.android.com/develop/connectivity/wifi/wifi-bootstrap
- Foreground service types: https://developer.android.com/develop/background-work/services/fgs/service-types
- Starting services from the background: https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start
- Android 17 changes: https://developer.android.com/about/versions/17/behavior-changes-all
- Ktor server engines: https://ktor.io/docs/server-engines.html
