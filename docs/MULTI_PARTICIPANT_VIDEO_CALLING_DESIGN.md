# Hushroom – Multi-Participant Video & Audio Calling: Production Technical Architecture & Feature Specification

## Executive Summary & Architectural Review Response Matrix

This document presents the technical architecture for integrating multi-participant real-time video and audio calling into **Hushroom**, an ephemeral social communication platform built around temporary groups called **Moments**.

Following a thorough architectural review, this specification aligns the mobile client strictly with Hushroom's **Native Android (Kotlin)** stack, and details the production deployment, security, audio management, and distributed media topology.

### Architectural Summary

| # | Topic | Technical Choice | Engineering Justification |
|---|---|---|---|
| **1** | **Communication Channels** | Separated REST (Auth/Session), Socket.IO (App Events), and LiveKit WSS (WebRTC Signaling & Media). | Prevents duplicate signaling protocols and establishes LiveKit SDK as the sole WebRTC signaling manager. |
| **2** | **Redis Responsibilities** | Separated Application Redis (Rate limiting/Session cache) from LiveKit Redis (SFU node discovery/Room mapping). | Eliminates cross-plane resource contention and isolates media cluster state from application caching. |
| **3** | **Reconnection Strategy** | Defined ICE restarts, TURN fallback, network switching logic, and client-driven session recovery timeouts. | Reflects realistic mobile WebRTC network behavior across cell towers and backgrounding state transitions. |
| **4** | **Latency Objectives** | Separated Media Transport (<150ms P95), Room Join (<800ms P95), and Reconnection (<2s P95) with network variables. | Sets realistic SLA expectations based on geographic distance, TURN relaying, and network quality. |
| **5** | **Android Audio Routing** | Designed `AudioRouteController` wrapping Android `AudioManager`, `setCommunicationDevice`, `AudioFocusRequest`, and telephony interruptions. | Ensures compliance with Android 12+ (API 31+) audio device routing contracts and handles system interruptions safely. |
| **6** | **Mobile Tech Stack** | Native Android (Kotlin, Jetpack Compose, `livekit-android` SDK, ViewModel, StateFlow). | Aligns 100% with Hushroom's existing Kotlin codebase (`com.hushroom.app`). |
| **7** | **Video Quality Policy** | Enforced **Equal-Quality Policy**: All visible participants receive high quality matching tile bounds when bandwidth permits; active speaker is UI-highlighted only. | Complies strictly with Hushroom's egalitarian video philosophy without penalizing silent participants. |
| **8** | **Distributed SFU Topology** | Documented room-to-node pinning on single SFU instance, node draining, Redis hash mapping, and client-reconnection failover. | Accurately reflects self-hosted LiveKit architecture where room instances reside on a single SFU node. |
| **9** | **Security & E2EE** | Delineated DTLS-SRTP transport security from SFrame Insertable Streams E2EE; explicitly disabled media recording to enforce ephemerality. | Protects user privacy while documenting technical trade-offs of E2EE vs server-side media processing. |
| **10** | **Session Consistency** | Established LiveKit Room Events as instant UI source of truth; Webhooks serve as async database audit log with Redis deduplication. | Eliminates UI latency caused by webhook network round-trips while maintaining PostgreSQL durability. |

---

## 1. Product Context & Operational Scope

Hushroom is a real-time, ephemeral communication platform designed around temporary spaces called **Moments** and **Groups**.

The video calling subsystem integrates into active Moments:
- **Participation**: Low friction, instant join/leave from active Moment screens.
- **Platform Scope**: Android Native application (`Kotlin`, API 26+) communicating with the Hushroom Node.js/Express backend and a cluster of self-hosted LiveKit SFU media nodes.
- **Concurrency**: Scalable to thousands of simultaneous multi-participant sessions across distributed SFU nodes.

---

## 2. Three-Channel Communication Architecture

```
┌───────────────────────────────────────────────────────────────────────────────────┐
│                               NATIVE ANDROID APP                                  │
│                          (Kotlin / Jetpack Compose)                               │
└───────────────┬───────────────────────────┬───────────────────────────┬───────────┘
                │                           │                           │
  1. REST APIs  │ (HTTPS)     2. Socket.IO  │ (WSS)       3. LiveKit    │ (WSS / WebRTC)
  Auth & Token  │             App Events    │             Signaling     │ & Media
                ▼                           ▼                           ▼
┌───────────────────────────┐ ┌───────────────────────────┐ ┌───────────────────────────┐
│     HUSHROOM BACKEND      │ │   SOCKET.IO GATEWAY       │ │    LIVEKIT SFU CLUSTER    │
│  (Node.js / Express REST) │ │  (App-Level Presence)     │ │   (Media & WebRTC SFU)    │
└───────────────┬───────────┘ └─────────────┬─────────────┘ └─────────────┬─────────────┘
                │                           │                             │
                ▼                           ▼                             ▼
┌───────────────────────────────────────────────────────────────────────────────────┐
│                           BACKEND DATA & CONTROL PLANE                            │
│           (PostgreSQL Primary DB  |  Application & LiveKit Redis Instances)       │
└───────────────────────────────────────────────────────────────────────────────────┘
```

---

## 3. Control Plane vs Media Plane Separation

- **Zero Media Traffic on Backend**: Video and audio RTP packets pass **exclusively** between the Android client and the LiveKit SFU node. Media traffic never touches the Node.js process.
- **Independent Failure Domains**: A total crash or restart of the Node.js application backend does **not** disconnect ongoing active video calls. Connected participants remain communicating on the LiveKit SFU.

---

## 4. Native Android Mobile Architecture (Kotlin)

Hushroom's mobile client is built natively in Kotlin using **Jetpack Compose** and the official **LiveKit Android SDK** (`io.livekit:livekit-android`).

1. **`AudioCallManager.kt`**: State machine driving `CallSession` status transitions (`IDLE` -> `CONNECTING` -> `CONNECTED` -> `ENDED`). Manages `Room` instance creation, connects via WSS using backend tokens, listens to `RoomDelegate` events (`onParticipantConnected`, `onTrackSubscribed`, `onReconnecting`, `onReconnected`), and exposes clean `StateFlow` streams.
2. **`CallForegroundService.kt`**: Android Foreground Service bound to `ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE` (API 29+ & API 34+ compliant). Started upon call connection to prevent process kill when the app moves to background. Displays ongoing system notification with Mute/Cut controls.
3. **`AudioRouteController.kt`**: Encapsulates native Android `AudioManager` interactions. Manages audio mode (`MODE_IN_COMMUNICATION`), requests system Audio Focus (`AudioFocusRequest`), and controls routing across Speaker, Earpiece, Bluetooth SCO, and BLE Audio.
4. **Jetpack Compose UI & PIP**: Renders video track views using `VideoTextureView` or standard Compose Surface rendering inside `CallOverlayScreen`. Implements Android Picture-in-Picture (`enterPictureInPictureMode`) when the user presses Home during an active video call.

---

## 5. Video Quality, Bandwidth Optimization & Equal-Quality Policy

- **Equal-Quality Policy**: Active speaker detection is used **exclusively for UI highlighting** (e.g. green border, active speaker badge). Active speakers are **not** given preferential video resolution over silent participants. All visible participants in the UI grid receive video matching their display cell dimensions equally, subject to overall network bandwidth availability.
- **Simulcast**: Every Android publisher encodes 3 spatial layers: High (720p @ 1.2 Mbps), Mid (360p @ 400 kbps), Low (180p @ 100 kbps).
- **Dynacast**: LiveKit SFU detects which layers are actively requested by subscribers and pauses transmission of unused layers to save battery and mobile data.

---

## 6. Database Schema (PostgreSQL)

```sql
-- Video Sessions Table
CREATE TABLE app.video_sessions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    moment_id UUID REFERENCES app.moments(id) ON DELETE CASCADE,
    group_id UUID REFERENCES app.groups(id) ON DELETE CASCADE,
    host_user_id UUID NOT NULL REFERENCES app.users(id),
    livekit_room_name VARCHAR(128) NOT NULL UNIQUE,
    status VARCHAR(20) NOT NULL DEFAULT 'CREATED', -- CREATED, ACTIVE, ENDED
    max_participants INT NOT NULL DEFAULT 16,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    started_at TIMESTAMPTZ,
    ended_at TIMESTAMPTZ,
    end_reason VARCHAR(50),
    CONSTRAINT chk_session_parent CHECK (
        (moment_id IS NOT NULL AND group_id IS NULL) OR
        (moment_id IS NULL AND group_id IS NOT NULL)
    )
);

CREATE INDEX idx_video_sessions_moment ON app.video_sessions(moment_id) WHERE status = 'ACTIVE';
CREATE INDEX idx_video_sessions_group ON app.video_sessions(group_id) WHERE status = 'ACTIVE';

-- Session Participants Table
CREATE TABLE app.session_participants (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id UUID NOT NULL REFERENCES app.video_sessions(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES app.users(id),
    livekit_participant_sid VARCHAR(64),
    status VARCHAR(20) NOT NULL DEFAULT 'JOINING', -- JOINING, CONNECTED, RECONNECTING, LEFT
    role VARCHAR(20) NOT NULL DEFAULT 'PUBLISHER',
    is_muted BOOLEAN NOT NULL DEFAULT FALSE,
    is_video_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    joined_at TIMESTAMPTZ DEFAULT NOW(),
    left_at TIMESTAMPTZ,
    last_ping_at TIMESTAMPTZ DEFAULT NOW(),
    UNIQUE(session_id, user_id)
);

CREATE INDEX idx_session_participants_user ON app.session_participants(user_id, status);

-- Session Event Log Table
CREATE TABLE app.session_event_logs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id UUID NOT NULL REFERENCES app.video_sessions(id) ON DELETE CASCADE,
    event_type VARCHAR(50) NOT NULL,
    payload JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_session_events_session ON app.session_event_logs(session_id, created_at);
```

---

## 7. REST APIs & LiveKit Webhooks

### 7.1 `POST /api/v1/video-sessions/create`
- **Request Payload**: `{ "momentId": "UUID", "title": "String", "maxParticipants": 16 }`
- **Response Payload**: `{ "success": true, "data": { "sessionId": "UUID", "livekitUrl": "wss://livekit.hushroom.app", "token": "JWT_TOKEN", "roomName": "room_UUID" } }`

### 7.2 `POST /api/v1/video-sessions/join`
- **Request Payload**: `{ "sessionId": "UUID" }`
- **Response Payload**: `{ "success": true, "data": { "sessionId": "UUID", "livekitUrl": "wss://livekit.hushroom.app", "token": "JWT_TOKEN", "roomName": "room_UUID" } }`

### 7.3 `POST /api/v1/video-sessions/webhooks/livekit`
- **Security**: Validates header `Authorization: Bearer <sha256_signature>` using Node.js SDK `WebhookReceiver`.
- **Deduplication**: Redis key `livekit_webhook_idempotency:<event_id>` (24h TTL).
