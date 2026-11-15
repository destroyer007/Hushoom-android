# Hushroom Android

Native Android client for **Hushroom**, crafted with **Kotlin**, **Jetpack Compose**, and the **Ephemeral Pulse / Digital Bioluminescence** design system.

---

## 🌟 Highlights

- **Digital Bioluminescence Design System**: OLED deep dark background (`#131316`), Electric Purple accents (`#DDB7FF`), Cyan highlights (`#5DE6FF`), and Neon Green live presence pulses (`#4DE082`).
- **100% Jetpack Compose**: Modern declarative UI with Compose BOM and Material 3.
- **Dynamic Navigation**: Single-activity architecture using AndroidX Navigation Compose.
- **Audio Pulse & Live Waveforms**: Animated bioluminescent frequency bars and live room controls.
- **Modern Gradle Setup**: Gradle Kotlin DSL (`build.gradle.kts`) with version catalog (`libs.versions.toml`).

---

## 📱 Screens & Features

1. **Live Moments Feed (`HomeScreen.kt`)**:
   - Live presence pulse indicator with real-time counter.
   - Horizontal ephemeral friend circle.
   - Active moment cards showing countdown timers, live voice badges, and listener counts.
   - Fluid navigation bar and action button to ignite sparks.

2. **Ignite Moment (`CreateMomentScreen.kt`)**:
   - Ephemeral spark prompt input.
   - Moment type selector: *Live Voice Spark*, *Photo Story*, *Whisper Text*.
   - Expiry selector: 15 Mins, 1 Hour, 6 Hours, 24 Hours.

3. **Live Voice Room (`MomentRoomScreen.kt`)**:
   - Bioluminescent animated audio visualizer waves.
   - Active speaker indicators with pulsing green borders.
   - In-call controls (Mute/Unmute microphone, Leave Room).

4. **Ephemeral Aura Profile (`ProfileScreen.kt`)**:
   - Tiered bioluminescent profile badge.
   - Sparks and room participation metrics.
   - Security, encryption, and privacy toggles.

---

## 🛠️ Tech Stack & Architecture

- **Language**: Kotlin 2.0.21
- **UI Toolkit**: Jetpack Compose (Compose BOM 2024.12.01) & Material 3
- **Navigation**: Jetpack Navigation Compose 2.8.5
- **Build System**: Android Gradle Plugin 8.7.3 / Gradle 8.14.3
- **JDK Requirement**: Java 17+
- **Min SDK**: 26 (Android 8.0) | **Target SDK**: 35 (Android 15)

---

## 🚀 Getting Started

### 1. Open in Android Studio
1. Launch **Android Studio Ladybug** (or later).
2. Choose **Open** and select the folder:
   ```
   D:\development\hushroom\Hushroom-Android
   ```
3. Let Gradle sync dependencies.

### 2. Build via Command Line
```powershell
cd D:\development\hushroom\Hushroom-Android

# Build Debug APK
.\gradlew assembleDebug

# Install on connected device or emulator
.\gradlew installDebug
```
The compiled APK will be generated at:
```
app\build\outputs\apk\debug\app-debug.apk
```
