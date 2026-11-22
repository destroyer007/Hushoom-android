# Hushroom Android & Backend Performance Optimization Plan

This document outlines the strategy, technical implementations, measurement tools, and architecture required to achieve **low latency**, **zero message loss**, **real-time high-quality calling**, and **10,000 Requests Per Second (10k RPS)** scaling across Hushroom.

---

## 🎯 Target Performance Benchmarks

| Metric / Flow | Target Benchmark | Current Bottleneck / Status |
| :--- | :--- | :--- |
| **Login Latency** | $< 150 \text{ ms}$ (p95) | Password hashing CPU load & non-cached session checks |
| **Profile Fetch** | $< 50 \text{ ms}$ (p95) | Direct DB queries per request without Redis caching |
| **Profile Picture Display** | Instant ($< 30 \text{ ms}$ cached) | Full-size original images downloaded without CDN / WebP thumbnails |
| **Message Delivery** | $< 100 \text{ ms}$ end-to-end | Memory-only StateFlow buffer; socket drops cause message loss |
| **Message Loss Rate** | **0% (Zero Drop)** | Lacks client-side SQLite/Room queue & server ACK retry loop |
| **Audio/Video Call Quality** | Real-Time ($< 150 \text{ ms}$ latency), HD Opus | Raw PCM audio streamed over Socket.IO/TCP causes jitter & lag |
| **System Throughput** | **10,000+ RPS per operation** | Single node limits, synchronous DB writes, unindexed queries |

---

## 📐 Phase 1: Measuring Network Latency & Response Size in Android

### 1.1 Custom OkHttp `PerformanceInterceptor`
Implement an interceptor in `ApiClient.kt` to measure exact latency (in milliseconds), request size, and response payload size in real-time.

```kotlin
package com.hushroom.app.data.remote

import android.util.Log
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

class PerformanceInterceptor : Interceptor {
    @Throws(IOException::class)
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val requestBody = request.body
        val requestSize = requestBody?.contentLength() ?: 0L

        val startTime = System.nanoTime()
        val response: Response
        try {
            response = chain.proceed(request)
        } catch (e: Exception) {
            val failedMs = (System.nanoTime() - startTime) / 1_000_000.0
            Log.e("NetworkPerf", "FAILED: ${request.method} ${request.url} [${failedMs} ms]", e)
            throw e
        }

        val durationMs = (System.nanoTime() - startTime) / 1_000_000.0

        val responseBody = response.body
        val contentLength = responseBody?.contentLength() ?: -1L
        
        val responseSize = if (contentLength != -1L) {
            contentLength
        } else {
            val peekSource = responseBody?.source()
            peekSource?.request(Long.MAX_VALUE)
            peekSource?.buffer?.size ?: 0L
        }

        Log.i(
            "NetworkPerf",
            """
            ┌────────────────────────────────────────────────────────
            │ Endpoint: ${request.method} ${request.url}
            │ Status: ${response.code}
            │ Latency: %.2f ms
            │ Request Payload: $requestSize bytes
            │ Response Payload: $responseSize bytes (${responseSize / 1024} KB)
            └────────────────────────────────────────────────────────
            """.trimIndent().format(durationMs)
        )

        return response
    }
}
```

### 1.2 Socket & Connection Timing (`EventListener`)
Track DNS resolution, TCP connect, and TLS handshake times:

```kotlin
import okhttp3.Call
import okhttp3.EventListener
import android.util.Log
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy

class NetworkTimingListener : EventListener() {
    private var dnsStart: Long = 0
    private var connectStart: Long = 0

    override fun dnsStart(call: Call, domainName: String) {
        dnsStart = System.nanoTime()
    }

    override fun dnsEnd(call: Call, domainName: String, inetAddressList: List<InetAddress>) {
        val dnsMs = (System.nanoTime() - dnsStart) / 1_000_000.0
        Log.d("NetworkTiming", "DNS Lookup: ${dnsMs} ms for $domainName")
    }

    override fun connectStart(call: Call, inetSocketAddress: InetSocketAddress, proxy: Proxy) {
        connectStart = System.nanoTime()
    }

    override fun connectEnd(call: Call, inetSocketAddress: InetSocketAddress, proxy: Proxy, protocol: okhttp3.Protocol?) {
        val connectMs = (System.nanoTime() - connectStart) / 1_000_000.0
        Log.d("NetworkTiming", "TCP/TLS Connection: ${connectMs} ms [$protocol]")
    }
}
```

---

## 📞 Phase 2: High-Quality Real-Time Calling Optimization

### Current Bottleneck (`AudioCallManager.kt`)
- Streamed raw 16kHz 16-bit PCM byte arrays over Socket.IO (`audioChunkFlow`).
- **Network Overhead**: 32 KB/sec per participant of uncompressed audio.
- **TCP Retransmission Stutter**: TCP guarantees delivery by retransmitting lost packets, introducing severe lag and buffer underruns during network jitter.

### Action Plan
- [ ] **Migrate to WebRTC (UDP/SRTP)**: WebRTC drops out-of-date audio frames instead of stalling playback.
- [ ] **Adopt Opus Audio Codec**: Dynamically adapts bitrate between 6 kbps and 510 kbps with built-in Forward Error Correction (FEC).
- [ ] **Deploy a Server-Side SFU (Selective Forwarding Unit)**: Use an SFU like LiveKit, Mediasoup, or Janus to route calling streams efficiently instead of peer-to-peer or WebSocket streaming.

---

## 💬 Phase 3: Guaranteed Chat Message Delivery (Zero Message Loss)

### Current Bottleneck (`SocketService.kt`)
- Messages are held in-memory via Kotlin `StateFlow`. Socket disconnects or app process kills lead to lost messages.

### Action Plan
- [ ] **Local Persistent Offline Queue (Room Database)**:
  - Save all outgoing messages to Room DB first with status `PENDING`.
  - Display instantly in UI (Optimistic UI updates).
- [ ] **Message Lifecycle & Server ACK**:
  ```
  [UI Input] ──> Save Room (PENDING) ──> Socket Send (UUID) ──> Backend ACK ──> Update Room (SENT)
  ```
- [ ] **Retry Engine with Exponential Backoff**:
  - Automatically re-queue `PENDING` messages on socket reconnection.
- [ ] **Backend Idempotency**:
  - Backend deduplicates incoming messages by unique `UUID` to prevent duplicate deliveries on network retries.

---

## 🖼️ Phase 4: Fast Profile Download & Instant Image Display

### Action Plan
- [ ] **Coil Downsampling & Cache Setup (`ProfileScreen.kt` / `HomeScreen.kt`)**:
  ```kotlin
  AsyncImage(
      model = ImageRequest.Builder(LocalContext.current)
          .data(profileUrl)
          .size(120, 120) // Match UI bounds exactly to avoid memory bloat
          .crossfade(true)
          .diskCachePolicy(CachePolicy.ENABLED)
          .memoryCachePolicy(CachePolicy.ENABLED)
          .build(),
      contentDescription = "Avatar"
  )
  ```
- [ ] **WebP/AVIF Image Compression**: Serve WebP formatted avatars from backend to reduce image size by up to 70%.
- [ ] **CDN Edge Caching**: Serve static assets via Cloudflare / CloudFront CDN with long `Cache-Control: public, max-age=31536000` headers.

---

## ⚡ Phase 5: 10,000 RPS Backend Architecture (`Hushroom-BE`)

To support **10,000 requests per second per operation**, the backend infrastructure must be scaled horizontally:

### 1. Authentication (10k RPS Login)
- **Problem**: BCrypt / Argon2 CPU load limits single server throughput.
- **Solution**: Offload password verification to dedicated auth microservices and return stateless JWTs. Use Redis to cache token revocations.

### 2. User Profile Fetch (10k RPS Profile)
- **Problem**: Direct SQL queries will exhaust database connection pools.
- **Solution**: Cache profile JSON payloads in **Redis**. Serve profile requests directly from memory with fallback to DB on cache miss.

### 3. Real-Time Chat Clustering (10k RPS Messages)
- **Problem**: Single Node WebSocket connection limits (~10k-50k open sockets max).
- **Solution**: Deploy a cluster of WebSocket servers behind a **Nginx / HAProxy load balancer**, connected by a **Redis Pub/Sub** or **NATS** broker to route messages across nodes.

### 4. Database Persistence at Scale
- **Problem**: Synchronous DB writes per message at 10k RPS creates database lock contention.
- **Solution**: Buffer incoming messages into **Apache Kafka** or **RabbitMQ**. Return an instant WebSocket ACK to the sender, and flush messages to the database asynchronously in batch workers.

---

## 📋 Implementation Checklist

- [ ] Add `PerformanceInterceptor` to `ApiClient.kt`
- [ ] Set up Android Studio Network Inspector profiling baseline
- [ ] Implement Room DB offline persistence for chat messages in `Hushroom-Android`
- [ ] Implement WebSocket ACK & retry queue in `SocketService.kt`
- [ ] Replace Socket.IO PCM raw audio streaming with WebRTC + Opus codec
- [ ] Configure Coil avatar downsampling & cache rules across screens
- [ ] Implement Redis caching for profile endpoints on `Hushroom-BE`
- [ ] Setup S3 + CDN for static image uploads
