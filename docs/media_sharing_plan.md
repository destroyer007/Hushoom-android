# Implementation Plan & Architecture - Hushroom End-to-End Image & Video Sharing with Background Processing

This document details the end-to-end implementation of image and video sharing in Hushroom chat. It encompasses the mobile UI (Jetpack Compose), direct presigned MinIO upload architecture, media auto-download priority queue (`P0`/`P1`/`P2`), video frame thumbnail caching, custom aesthetic video player controls, PostgreSQL transactional outbox pattern, BullMQ + Redis background workers, queue recovery/reconciliation, and developer IP auto-sync tooling.

---

## Architecture Overview

```
 +-----------------------------------------------------------------------------------------+
 |                                    ANDROID CLIENT                                       |
 |                                                                                         |
 |  [Gallery / Camera] ---> [Pre-process & Hash] ---> 1. POST /api/v1/media/prepare         |
 |                                               ---> 2. PUT direct to MinIO presigned URL |
 |                                               ---> 3. POST /api/v1/media/confirm        |
 |                                               ---> 4. Socket.IO SEND_MESSAGE (mediaId)  |
 +-----------------------------------------------------------------------------------------+
                                    |                               |
                   HTTP Presigned   |                               | Socket.IO
                      MinIO PUT     v                               v
                     +--------------------+               +------------------+
                     |    MinIO Bucket    |               |  API Server /    |
                     | (Encrypted Blobs)  |               | Socket Controller|
                     +--------------------+               +------------------+
                                                                    |
                                                          PostgreSQL Transaction
                                                          (app.media + app.media_outbox)
                                                                    |
                                                                    v
                                                          +------------------+
                                                          |  Outbox          |
                                                          |  Publisher       |
                                                          +------------------+
                                                                    |
                                                             BullMQ Enqueue
                                                                    v
                                                          +------------------+
                                                          |  Redis (BullMQ)  |
                                                          +------------------+
                                                                    |
                                                    +---------------+---------------+
                                                    |                               |
                                                    v                               v
                                          +-------------------+           +-------------------+
                                          | Image Worker      |           | Video Worker      |
                                          | (Sharp Thumbnails)|           | (FFmpeg Poster)   |
                                          +-------------------+           +-------------------+
                                                    |                               |
                                                    +---------------+---------------+
                                                                    |
                                                      1. Save Thumbnail to MinIO
                                                      2. Update DB (processing_status=READY)
                                                      3. Socket emit MEDIA_PROCESSED
```

---

## Key Requirements & Architectural Guidelines

> [!IMPORTANT]
> **Auto-Download Priority Queue (`P0`, `P1`, `P2`)**:
> - `P0_ACTIVE_CHAT` (Highest): Media in the currently viewed chat room is auto-enqueued and downloaded immediately upon entering `ChatRoomScreen`.
> - `P1_RECENT_CHAT` (Medium): Unread or recent background chat attachments.
> - `P2_HISTORY` (Low): Pre-fetching older chat history media.
>
> **Video Frame Thumbnail Caching**: Video previews in chat bubbles automatically extract frame 0 using `MediaMetadataRetriever` and cache it as `thumb_mediaId.jpg`. This guarantees video previews render crisp frame thumbnails instead of blank gray boxes.
>
> **Developer IP Auto-Sync Tooling**: `npm run update-ip` / `make update-ip` auto-detects the host PC's active Wi-Fi IPv4 address (filtering out virtual WSL/Docker interfaces) and updates `.env`, `.env.dev`, `docker-compose.dev.yml`, and `Hushroom-Android/local.properties`.

---

## Detailed Components

### Component 1: PostgreSQL Schema & Database Layer (Backend)

Extend PostgreSQL schema to support processing states, outbox events, and media metadata indexing.

#### [NEW] [1790000000000_enhance_media_and_outbox.sql](file:///D:/development/hushroom/Hushroom-BE/db/migrations/1790000000000_enhance_media_and_outbox.sql)
- Add `processing_status` column to `app.media`: `'PENDING'`, `'PROCESSING'`, `'READY'`, `'FAILED'`.
- Create `app.media_outbox` table: `id`, `media_id`, `moment_id`, `event_type`, `payload` (JSONB), `status` (`'PENDING'`, `'PUBLISHED'`, `'FAILED'`), `created_at`, `processed_at`.
- Add performance indexes on `app.media(processing_status)` and `app.media_outbox(status, created_at)`.

#### [MODIFY] [MediaRepository.ts](file:///D:/development/hushroom/Hushroom-BE/src/repositories/MediaRepository.ts)
- Add methods for atomic confirmation with transactional outbox (`confirmUploadWithOutbox`).
- Add methods to update `processing_status`, `thumbnail_key`, and processing dimensions.
- Add queries for stuck media recovery and reconciliation.

#### [NEW] [MediaOutboxRepository.ts](file:///D:/development/hushroom/Hushroom-BE/src/repositories/MediaOutboxRepository.ts)
- Operations to fetch pending outbox records, mark outbox records `PUBLISHED`, and retry failed outbox events.

---

### Component 2: BullMQ Queue Infrastructure & Outbox Publisher (Backend)

#### [MODIFY] [package.json](file:///D:/development/hushroom/Hushroom-BE/package.json)
- Add dependencies: `bullmq`, `ioredis`, `fluent-ffmpeg`, `concurrently`.
- Add scripts: `dev:all`, `worker:image`, `worker:video`, `worker:cleanup`, `outbox:publisher`, `queue:reconcile`, `update-ip`.

#### [MODIFY] [app.config.ts](file:///D:/development/hushroom/Hushroom-BE/src/shared/config/app.config.ts)
- Add Redis configuration properties (`REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD`, `REDIS_DB`).

#### [NEW] [telemetry.ts](file:///D:/development/hushroom/Hushroom-BE/src/shared/utils/telemetry.ts)
- Centralized telemetry & structured logging abstraction (`ITelemetryService`).
- Standardized metadata tracking: `requestId`, `mediaId`, `jobId`, `workerName`, `durationMs`.

#### [NEW] [queueManager.ts](file:///D:/development/hushroom/Hushroom-BE/src/queues/queueManager.ts)
- Initialize BullMQ Queues: `image-processing`, `video-processing`, `media-cleanup`.
- Configure retry options (exponential backoff: 5 attempts starting at 2s), `removeOnComplete` (age: 1 hour, count: 1000), `removeOnFail` (age: 24 hours).

#### [NEW] [outboxPublisher.ts](file:///D:/development/hushroom/Hushroom-BE/src/outbox/outboxPublisher.ts)
- Independent outbox publisher process.
- Polls `app.media_outbox` for `PENDING` events.
- Enqueues jobs to BullMQ with deterministic job IDs (`media-proc-${mediaId}`).
- Marks outbox row `PUBLISHED` in a Postgres query.

#### [NEW] [QueueReconciliationService.ts](file:///D:/development/hushroom/Hushroom-BE/src/services/QueueReconciliationService.ts)
- Reconciliation worker that scans DB for media stuck in `PENDING` processing status for > 2 minutes.

---

### Component 3: Background Worker Processes (Backend)

#### [NEW] [imageProcessingWorker.ts](file:///D:/development/hushroom/Hushroom-BE/src/workers/imageProcessingWorker.ts)
- Subscribes to `image-processing` queue.
- Fetches raw image from MinIO, generates compressed thumbnail using `sharp`, and updates DB `processing_status = 'READY'`.
- Broadcasts Socket.IO `MEDIA_PROCESSED` event to moment room.

#### [NEW] [videoProcessingWorker.ts](file:///D:/development/hushroom/Hushroom-BE/src/workers/videoProcessingWorker.ts)
- Subscribes to `video-processing` queue.
- Extracts video poster frame via `fluent-ffmpeg` / sharp poster fallback.
- Uploads poster thumbnail to MinIO and updates `app.media`.

---

### Component 4: Mobile Auto-Download & Caching Engine (Android)

#### [NEW] [MediaDownloadManager.kt](file:///D:/development/hushroom/Hushroom-Android/app/src/main/java/com/hushroom/app/data/manager/MediaDownloadManager.kt)
- Priority Queue (`P0_ACTIVE_CHAT`, `P1_RECENT_CHAT`, `P2_HISTORY`).
- 3 concurrent IO worker coroutines processing media downloads to `cacheDir/media_cache/`.
- Tracks active chat group ID (`setActiveGroup(groupId)`).
- Automatic JPEG Video Frame Extraction: uses `MediaMetadataRetriever` to extract frame 0 from downloaded or scanned video files and saves as `thumb_mediaId.jpg`.
- Exposes `downloadProgress` (`StateFlow<Map<String, Float>>`), `cachedFiles`, and `cachedThumbnails`.

#### [MODIFY] [ApiClient.kt](file:///D:/development/hushroom/Hushroom-Android/app/src/main/java/com/hushroom/app/data/remote/ApiClient.kt)
- `dynamicHostInterceptor`: Preserves S3 / MinIO presigned URL host and port `9000` (does not overwrite to API port `8000`), and bypasses auth header injection for direct S3 uploads.

#### [MODIFY] [MediaRepository.kt](file:///D:/development/hushroom/Hushroom-Android/app/src/main/java/com/hushroom/app/data/repository/MediaRepository.kt)
- `getDownloadUrl()` sanitizes returned URLs with `ImageUtils.sanitizeImageUrl()`, updating any outdated host to the active Wi-Fi IP while preserving port `9000`.

---

### Component 5: Chat UI – Auto-Download, Progress & Video Player (Android)

#### [MODIFY] [ChatRoomScreen.kt](file:///D:/development/hushroom/Hushroom-Android/app/src/main/java/com/hushroom/app/ui/screens/ChatRoomScreen.kt)
- Auto-registers `momentId` with `MediaDownloadManager` on launch (`DisposableEffect`).
- Enqueues all media attachments in the active chat with `P0_ACTIVE_CHAT` priority.
- `MessageBubble`:
  - Observes `cachedFiles` and `cachedThumbnails`.
  - Visual Progression: Blurred Thumbnail $\rightarrow$ Circular Download Progress Overlay $\rightarrow$ Clean Unblurred Frame Thumbnail.
  - Passes local cached file path and thumbnail path to `MediaViewerDialog` for instant zero-latency opening.

#### [MODIFY] [MediaViewerDialog.kt](file:///D:/development/hushroom/Hushroom-Android/app/src/main/java/com/hushroom/app/ui/components/MediaViewerDialog.kt)
- **Instant Poster & Spinner**: Displays extracted frame poster image + loading indicator while buffering (`!isPrepared`).
- **Dark Letterbox Bars**: Vertical gradient overlays at top and bottom of the screen.
- **Top Control Bar**: Timer position text (`00:05`), interactive timeline seekbar `Slider`, and total duration (`01:30`) placed at `Alignment.TopCenter`.
- **Bottom Control Bar**: Aesthetic circular **Play / Pause** toggle button placed at `Alignment.BottomCenter`.
- **Tap-to-Toggle Visibility**: Tapping anywhere on the video screen toggles top bar, bottom Play/Pause button, and close button visible or invisible seamlessly (`AnimatedVisibility`).

---

## Verification Plan

### Automated Tests
1. **Gradle Build Verification**:
   - `app:assembleDebug` compiled cleanly with zero errors.

### Manual Verification
1. **Auto-Download & Priority Queue**:
   - Open Chat -> Active chat media immediately auto-downloads (`P0`).
   - Observe progressive UI transition: Blur -> Download Spinner -> Clean Thumbnail.
2. **Video Playback & Controls**:
   - Tap video -> Opens instantly from local cache.
   - Poster frame shown while buffering.
   - Top bar displays timer text and seekbar slider; bottom bar displays Play/Pause toggle button.
   - Tapping video toggles controls overlay visibility cleanly.
