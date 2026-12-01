# Lockd build and verification status

**Snapshot date:** 1 December 2026

## Completed in this workspace

- Created the native Kotlin + Jetpack Compose Android project and documented its architecture, permissions, research basis, and device test plan.
- Compiled the pure PIN-verifier, foreground-state reducer, temporary-unlock session, and system-package exclusion sources with the locally available Kotlin compiler (1.9.0).
- Ran a standalone smoke test for PIN success/failure, distinct salts, ASCII-only PIN validation, foreground transitions, package-scoped unlock state, and system-package exclusions.
- Parsed all five Android XML files and statically checked the manifest for the selected narrow permission set and package-only AccessibilityService configuration.
- Reviewed the Kotlin sources for parser-level syntax errors. Full type-checking was not possible because Android and Compose dependencies were not installed.
- Created and integrity-checked the source ZIP archive.

## Not verified

- Gradle project sync, Android compilation, unit-test task, APK generation, signing, or installation.
- Runtime AGSL shader compilation/rendering on API 33+.
- Accessibility event delivery, overlay input/IME behaviour, biometric prompt integration, background Activity launch, or service survival on any emulator or physical device.
- Motorola-specific behaviour, including battery management, Recents, gesture navigation, split-screen, and screen-off/on.
- Google Play approval for the AccessibilityService use case.

## Why

This workspace has Java and a Kotlin compiler, but no Android SDK, no `android.jar`, no Gradle installation, and no Gradle wrapper JAR/scripts. The project declares the intended Android Studio toolchain in `README.md`; those dependencies must be installed before a genuine Android build can be performed.

## Required next gate

Import the project in Android Studio with the documented toolchain, generate the standard Gradle wrapper, run `assembleDebug` and `testDebugUnitTest`, install on a Motorola device, and complete `TEST_PLAN.md`. Do not describe the app as production-ready until those gates pass.
