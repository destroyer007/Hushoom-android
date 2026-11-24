# Audio Call Subsystem Architecture & Design Document

**Project:** Hushroom Android & Backend  
**Module:** Real-time Audio Calls (1-on-1 & Group)  
**Date:** November 2026  
**Status:** Approved & Implemented  

---

## 1. Executive Summary

The Audio Call subsystem provides end-to-end real-time voice communication for Hushroom across 1-on-1 direct messages and group moments. The architecture leverages **Socket.IO** for low-latency signaling, **LiveKit WebRTC SFU** for media delivery, and Jetpack Compose for state-driven UI overlays.

The design ensures strict compliance with Android foreground service requirements (API 29–35+), robust thread safety for native audio hardware (`AudioTrack` / `AudioRecord`), and network fault tolerance with automatic WebRTC reconnect grace periods.

---

## 2. High-Level Architecture Diagram

```mermaid
sequenceDiagram
    autonumber
    actor UserA as Caller (User A)
    participant AppA as Android App A (AudioCallManager)
    participant Backend as Hushroom Signaling & LiveKit Server
    participant AppB as Android App B (AudioCallManager)
    actor UserB as Callee (User B)

    UserA->>AppA: Tap Call Button
    AppA->>AppA: Check RECORD_AUDIO Permission
    AppA->>Backend: Socket: INITIATE_CALL / CALL_INITIATED
    Backend-->>AppB: Socket: INCOMING_CALL / CALL_INCOMING
    AppB->>AppB: Start Incoming Ringtone & Show Call Overlay Dialog
    AppB->>Backend: Socket: CALL_DELIVERED & CALL_RINGING
    Backend-->>AppA: Socket: CALL_DELIVERED & CALL_RINGING
    AppA->>AppA: Start Outgoing Ringtone

    UserB->>AppB: Tap Accept Button
    AppB->>AppB: Stop Ringtone & Request RECORD_AUDIO if missing
    AppB->>Backend: Socket: ACCEPT_CALL / CALL_ACCEPTED
    Backend-->>AppA: Socket: CALL_ACCEPTED
    AppA->>AppA: Stop Outgoing Ringtone

    par Media Connection Setup
        AppA->>Backend: REST POST /api/v1/calls/token
        Backend-->>AppA: Return LiveKit JWT Token & WSS URL
        AppA->>Backend: LiveKit WSS Connect & Enable Microphone
        and
        AppB->>Backend: REST POST /api/v1/calls/token
        Backend-->>AppB: Return LiveKit JWT Token & WSS URL
        AppB->>Backend: LiveKit WSS Connect & Enable Microphone
    end

    AppA->>AppA: Start CallForegroundService & Audio Timer
    AppB->>AppB: Start CallForegroundService & Audio Timer
    Note over AppA,AppB: Active Encrypted Audio Stream via LiveKit SFU

    alt User Hangs Up (Cut Call)
        UserA->>AppA: Tap Cut Call
        AppA->>Backend: Socket: END_CALL / CALL_ENDED
        AppA->>AppA: Stop Service, Disconnect & Release LiveKit Room
        Backend-->>AppB: Socket: CALL_ENDED
        AppB->>AppB: Stop Service, Disconnect & Release LiveKit Room
    end
```

---

## 3. Core Components

### 3.1 `AudioCallManager` ([utils/AudioCallManager.kt](file:///D:/development/hushroom/Hushroom-Android/app/src/main/java/com/hushroom/app/utils/AudioCallManager.kt))
Central state machine and orchestrator for audio calls.
- **State Tracking**: Exposes `StateFlow<CallSession?>` observed by `CallOverlayScreen`.
- **Signaling Integration**: Subscribes to `SocketService` flows (`incomingCallFlow`, `callAcceptedFlow`, `callEndedFlow`, `participantStatusFlow`).
- **Media Room Management**: Manages LiveKit `Room` instance creation, connection, and full lifecycle teardown (`setMicrophoneEnabled(false)` $\rightarrow$ `disconnect()` $\rightarrow$ `release()`).
- **Network Resilience**: Employs an 8–10 second grace period timer (`handleParticipantDisconnectedWithGracePeriod` & `handleRoomDisconnectedWithGracePeriod`) during temporary WebRTC network disconnects/renegotiations to prevent unwanted call drops.
- **Ringtone Safety**: Manages incoming ringtones and outgoing ringback tones on `Dispatchers.IO` using thread-safe `synchronized` blocks and `Job` cancellations to prevent `AudioTrack` write race conditions.

### 3.2 `CallForegroundService` ([service/CallForegroundService.kt](file:///D:/development/hushroom/Hushroom-Android/app/src/main/java/com/hushroom/app/service/CallForegroundService.kt))
Android Foreground Service managing call notifications and microphone process priority.
- **Android OS Contract**: Always executes `startForeground()` at the start of `onStartCommand()`, satisfying Android 8.0+ (API 26+) strict service startup contracts and preventing `ForegroundServiceDidNotStartInTimeException`.
- **Runtime Permission Aware**: Validates `RECORD_AUDIO` permission before requesting `ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE` (API 29+). Includes a fallback mechanism to basic foreground notifications if type registration fails.
- **Interactive Notification**: Provides notification actions to Mute/Unmute microphone or End Call directly from the system tray.

### 3.3 `AudioRouteManager` ([utils/AudioRouteManager.kt](file:///D:/development/hushroom/Hushroom-Android/app/src/main/java/com/hushroom/app/utils/AudioRouteManager.kt))
Controls system audio hardware modes and routing.
- Sets `AudioManager.MODE_IN_COMMUNICATION` during active calls.
- Switches dynamically between **Earpiece**, **Speakerphone**, and **Bluetooth SCO / BLE Headsets** (`AudioDeviceInfo.TYPE_BLUETOOTH_SCO`, `TYPE_BLE_HEADSET`).
- Resets audio mode back to `AudioManager.MODE_NORMAL` and clears communication devices on teardown.

### 3.4 `CallOverlayScreen` ([ui/screens/CallOverlayScreen.kt](file:///D:/development/hushroom/Hushroom-Android/app/src/main/java/com/hushroom/app/ui/screens/CallOverlayScreen.kt))
Compose overlay dialog rendered atop the activity window in [MainActivity.kt](file:///D:/development/hushroom/Hushroom-Android/app/src/main/java/com/hushroom/app/MainActivity.kt).
- Renders state-driven views:
  - `IncomingCallContent` (Accept / Decline actions with runtime permission launcher).
  - `OutgoingCallContent` (Initiating / Ringing state with Cut action).
  - `ConnectingCallContent` (Establishing LiveKit media stream).
  - `ActiveCallContent` (Call duration timer, connected participants list, Mute toggle, Speaker toggle, Cut Call button).
  - `EndedCallContent` (Brief 1-second "Call Ended" banner before dismiss).
  - `FailedCallContent` (Connection error notice).

---

## 4. Call Session States (`CallStatus`)

```
   [IDLE]
     │
     ├─── (Outgoing Call) ───────► [INITIATING] ──► [RINGING_OUTGOING]
     │                                                     │
     └─── (Incoming Call) ───────► [RINGING_INCOMING]      │
                                         │                 │
                                  (Accept Call)      (Call Accepted)
                                         │                 │
                                         └───► [CONNECTING] ◄──┘
                                                    │
                                            (LiveKit Connected)
                                                    │
                                            [CONNECTED]
                                                    │
                                         (Hang up / Disconnect)
                                                    │
                                            [ENDED] ──(1s)──► [IDLE]
```

---

## 5. Network Resilience & Grace Period Logic

To prevent call drops during temporary Wi-Fi/Cellular handoffs or packet loss:
1. When LiveKit emits `RoomEvent.ParticipantDisconnected`:
   - Participant status is set to `ParticipantStatus.RECONNECTING`.
   - A 10-second timer (`participantDisconnectJobs`) is initiated.
   - If the participant reconnects within 10 seconds, status reverts to `CONNECTED` and the timer is cancelled.
   - If the 10-second timer expires without reconnection, status updates to `LEFT`, automatically invoking `endCall()`.
2. When LiveKit emits `RoomEvent.Disconnected`:
   - An 8-second timer (`roomDisconnectJob`) is initiated.
   - If WebRTC reconnects, the job is cancelled. Otherwise, `endCall()` executes.
3. Explicit `CALL_ENDED` socket signals (e.g. tapping "Cut Call") bypass grace periods and terminate the call immediately.

---

## 6. Permissions & Security

| Permission | Purpose | Enforcement Point |
| :--- | :--- | :--- |
| `RECORD_AUDIO` | Required to record voice stream | Verified via Compose UI launchers in `ChatRoomScreen`, `FriendProfileScreen`, and `CallOverlayScreen` before initiating/accepting call. |
| `FOREGROUND_SERVICE` | Keeps call service alive in background | Declared in `AndroidManifest.xml`. |
| `FOREGROUND_SERVICE_MICROPHONE` | Android 14+ (API 34) required FGS type | Checked at runtime in `CallForegroundService.onStartCommand()`. |
| `POST_NOTIFICATIONS` | Displays ongoing call notification | Requested on Android 13+ (API 33). |

---

## 7. Build & Verification Summary

- **Compilation**: Clean build verified via `./gradlew app:assembleDebug`.
- **Backend Sync**: Database migration `1789000000000_create_call_sessions_and_outbox.sql` and voice routes implemented and committed in repository `D:\development\hushroom\Hushroom-BE`.
