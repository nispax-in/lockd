# Lockd — Android app locker

Lockd is a native Android app-locker prototype built with Kotlin and Jetpack Compose. This repository contains the initial implementation baseline, not a release-ready security product.

## Current implementation

- Native Android application (`com.nispax.lockd`), Kotlin + Jetpack Compose.
- Local launchable-app catalogue using a narrow launcher-intent package query.
- Local app-lock preferences using DataStore.
- App-specific 4–12 digit ASCII PIN setup and verification using salted PBKDF2-HMAC-SHA-256 (180,000 iterations, 16-byte random salt, 256-bit output).
- Persistent failed-attempt tracking with escalating temporary lockouts.
- AccessibilityService prototype that consumes package names from window-state transition events; window-content retrieval is disabled.
- Full-screen `TYPE_ACCESSIBILITY_OVERLAY` privacy shield with inline PIN fallback, plus a dedicated lock Activity for biometric/device authentication.
- BiometricPrompt with device-credential fallback on Android 11+; older supported versions use biometrics with the separate Lockd PIN fallback.
- Native AGSL Velvet Haze background on Android 13+ with a static Compose fallback on API 26–32.
- Explicit in-app Accessibility disclosure and affirmative consent.
- Local-only storage; Android backup is disabled in this initial security-sensitive prototype.

## Open in Android Studio

Open the repository root as an existing Gradle project. The intended toolchain is:

- Android Studio with Android SDK Platform 36.1
- JDK 17
- Gradle 8.13
- Android Gradle Plugin 8.13.2
- Kotlin 2.3.21
- Compose BOM 2026.07.00 (Compose 1.11.x line; compatible with the API 36.1 / AGP 8.13.2 toolchain)
- AndroidX Lifecycle 2.10.0 and Core 1.18.0

The Gradle wrapper JAR and launcher scripts are not included yet. This implementation workspace had no Android SDK or Gradle installation, so Gradle sync, Android compilation, APK generation and physical-device tests have **not** been verified. See [`docs/BUILD_STATUS.md`](docs/BUILD_STATUS.md) before attempting release work.

## Architecture and validation

- [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) — app layers, state ownership and service design.
- [`docs/PERMISSIONS.md`](docs/PERMISSIONS.md) — permission rationale and privacy boundaries.
- [`docs/RESEARCH.md`](docs/RESEARCH.md) — Android platform and open-source implementation research.
- [`docs/TEST_PLAN.md`](docs/TEST_PLAN.md) — required emulator and physical-device validation.

## Important security limitations

Lockd is not an OS security boundary. A user can disable its AccessibilityService, force-stop it, uninstall it, or use system-level paths that Android does not expose to third-party app lockers. App-lock reliability must be tested against real app launches, Recents, Home, gestures, split-screen, notifications, keyboards, screen-off/on, process death and OEM power management.

Starting the lock Activity from an AccessibilityService is subject to Android background-activity-launch policy. Lockd places a touchable accessibility overlay first so the user can reach the fallback if Android blocks an automatic Activity launch. The inline PIN and complete authentication flows require physical-device validation. Google Play distribution also requires an accurate Accessibility API declaration and prominent disclosure/consent; approval is not guaranteed.

The Lockd PIN is a separate app credential. It is not the device's screen-lock credential, and Lockd never reads the device PIN, pattern or password. Recovery, passcode-change, biometric-preference and migration flows are not implemented yet. The native AGSL background is a visual port of the Velvet Haze shader; pointer lens, drag-smear and click-ripple interactions are not ported in this prototype.

## Background source

The original WebGL source remains at [`src/components/extra/VelvetHaze.tsx`](src/components/extra/VelvetHaze.tsx). The native visual port is [`app/src/main/java/com/nispax/lockd/ui/background/VelvetHazeBackground.kt`](app/src/main/java/com/nispax/lockd/ui/background/VelvetHazeBackground.kt).
