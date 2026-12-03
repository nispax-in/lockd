# Lockd — Android app locker

Lockd is a native Android app-locker prototype built with Kotlin and Jetpack Compose. This repository contains experimental implementations, not a release-ready security product.

## Current implementations

- Accessibility build: event-driven foreground-package detection using a narrow AccessibilityService configuration. Window-content retrieval is disabled.
- Usage Access test build: isolated alternative using UsageStatsManager, a user-enabled foreground service and a TYPE_APPLICATION_OVERLAY PIN shield. It does not declare the AccessibilityService in its merged manifest.
- Local launchable-app catalogue using a narrow launcher-intent package query.
- Local app-lock preferences using DataStore.
- App-specific 4–12 digit ASCII PIN setup and verification using salted PBKDF2-HMAC-SHA-256 (180,000 iterations, 16-byte random salt, 256-bit output).
- Persistent failed-attempt tracking with escalating temporary lockouts.
- BiometricPrompt for biometric-only app unlocking with the Lockd PIN as fallback. Device-lock authentication is used only to authorize forgotten-PIN recovery; Lockd never reads or stores the device credential.
- Native AGSL Velvet Haze background on Android 13+ with a static Compose fallback on API 26–32.
- Explicit in-app disclosure and affirmative consent.
- Local-only storage; Android backup is disabled in this initial security-sensitive prototype.

## Build variants

Open the repository root as an existing Gradle project. The intended toolchain is Android SDK Platform 36.1, JDK 17, Gradle 8.13, Android Gradle Plugin 8.13.2 and Kotlin 2.3.21.

- assembleDebug — original Accessibility implementation (com.nispax.lockd.debug).
- assembleUsageAccess — isolated Usage Access comparison build (com.nispax.lockd.usage).

Both variants use the automatically generated debug signing configuration. No upload/release keystore is needed or used. The variants have different application IDs and can be installed side-by-side. CI uploads separate APK artifacts for comparison.

## Usage Access test build setup

1. Install the APK named app-usageAccess.apk.
2. Open Lockd, create your Lockd PIN and review the Usage Access disclosure.
3. Grant Usage access in Android Settings.
4. Return to Lockd and grant Display over other apps when prompted.
5. Grant notification permission when prompted so the ongoing protection notification is visible.
6. Turn Protection on and choose the apps to lock.

The test build uses a foreground service with Android's specialUse type because it must observe app transitions continuously while protection is active. The persistent notification includes a Stop protection action that opens Lockd's own authentication screen; protection stops only after the Lockd PIN or an enrolled biometric succeeds. The service stops if Usage Access or overlay permission is revoked.

## Important limitations

Usage Access is polled (350 ms target interval), not an immediate window transition callback. The shield can appear after the target app has started drawing, so this experiment may expose a brief frame before it covers the app. It is not a secure replacement for Accessibility until that timing and OEM reliability are measured on real devices. The Usage Access overlay accepts the Lockd PIN and also offers Lockd's authentication Activity for biometric unlock or PIN recovery. Everyday biometric unlock uses BIOMETRIC_STRONG only; the phone's PIN, pattern or password is not a fallback for ordinary app unlock.

Lockd is not an OS security boundary. Users can disable special access, stop the service, force-stop or uninstall Lockd, and use system-level paths beyond a third-party app's authority. Motorola battery management, screen-off/on, Recents, split-screen, notification shade and app launch paths require physical-device validation. Google Play approval for specialUse foreground service use is not guaranteed.

## Architecture and validation

- docs/ARCHITECTURE.md — app layers, state ownership and Accessibility service design.
- docs/USAGE_ACCESS_BACKEND.md — Usage Access architecture, permission flow and known trade-offs.
- docs/PERMISSIONS.md — permission rationale and privacy boundaries.
- docs/RESEARCH.md — Android platform and open-source implementation research.
- docs/TEST_PLAN.md — required emulator and physical-device validation.
- docs/BUILD_STATUS.md — current verification status.

The original WebGL source remains at src/components/extra/VelvetHaze.tsx. Its native visual port is app/src/main/java/com/nispax/lockd/ui/background/VelvetHazeBackground.kt.
