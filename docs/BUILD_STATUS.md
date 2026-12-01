# Lockd build and verification status

**Snapshot date:** 2 December 2026

## CI configuration

GitHub Actions workflow: [Android CI](../.github/workflows/android-ci.yml).

On pushes to `main`, pull requests targeting `main`, or manual dispatch, the workflow:

1. Sets up JDK 17 and Android SDK Platform 36.1 / Build Tools 36.0.0.
2. Provisions Gradle 8.13 (the repository does not yet include the Gradle wrapper JAR/scripts).
3. Runs `lintDebug`, `testDebugUnitTest`, and `assembleDebug`.
4. Uploads the debug APK on success and test/lint reports for diagnosis.

## Workspace checks completed before CI

- Pure PIN-verifier, foreground-state reducer, temporary-unlock session, and system-package exclusion sources were compiled with the locally available Kotlin compiler (1.9.0).
- Standalone smoke checks covered PIN success/failure, distinct salts, ASCII-only PIN validation, foreground transitions, package-scoped unlock state, and system-package exclusions.
- Android XML resources and the manifest's narrow permission declarations were statically inspected.
- Full Android type-checking and runtime testing were not available in the authoring workspace because the Android SDK and Gradle were absent.

## Not yet verified

- Android Gradle project configuration, dependency resolution, Kotlin/Compose type-checking, lint, unit tests, debug APK generation, or release shrinking.
- Runtime AGSL shader compilation/rendering on API 33+.
- Accessibility event delivery, overlay input/IME behaviour, biometric prompt integration, background Activity launch, or service survival on an emulator or physical device.
- Motorola-specific behaviour, including battery management, Recents, gesture navigation, split-screen, and screen-off/on.
- Google Play approval for the AccessibilityService use case.

The GitHub Actions run is the first full Android build gate. Its result and logs must be reviewed before calling the source buildable. A successful CI build still does not prove runtime app-lock reliability or Play policy approval.

## Required next gate

After CI passes, install the APK on a Motorola device and complete [TEST_PLAN.md](TEST_PLAN.md). Do not describe the app as production-ready until those device-level gates pass.
