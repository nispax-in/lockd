# Lockd build and verification status

Snapshot date: 2 December 2026

## Build variants

- debug: original AccessibilityService implementation.
- usageAccess: isolated Usage Access + application-overlay test backend; separate application ID; default debug signing only.

## CI configuration

GitHub Actions workflow: Android CI.

On pushes to main and the Usage Access feature branch, pull requests targeting main, or manual dispatch, the workflow:

1. Sets up JDK 17 and Android SDK Platform 36.1 / Build Tools 36.0.0.
2. Provisions Gradle 8.13 (the repository does not yet include the Gradle wrapper JAR/scripts).
3. Runs lint, unit tests and APK builds for both debug and usageAccess.
4. Uploads separate debug APK artifacts and test/lint reports.

## Workspace checks completed before the Usage Access branch

- Pure PIN-verifier, foreground-state reducer, temporary-unlock session, and system-package exclusion sources were compiled with the locally available Kotlin compiler (1.9.0).
- Standalone smoke checks covered PIN success/failure, distinct salts, ASCII-only PIN validation, foreground transitions, package-scoped unlock state, and system-package exclusions.
- Android XML resources and the manifest's narrow permission declarations were statically inspected.
- A previous CI run for the Accessibility build passed lintDebug, testDebugUnitTest (Gradle reported FROM-CACHE) and assembleDebug.

## Usage Access branch verification status

Not yet verified on this snapshot:

- Kotlin/Compose type-checking, lint, unit tests, debug APK generation for the new usageAccess build type.
- Manifest merger output proving the Accessibility service is removed and the Usage Access service/permissions are present.
- Runtime UsageStats event delivery, FGS startup on Android 16, overlay attachment, keyboard focus, PIN entry and session transitions.
- First-frame exposure timing, Motorola battery management, Recents, screen-off/on, split-screen and permission revocation.
- Google Play policy acceptance for the specialUse foreground-service use case.

A successful CI build will prove compilation and packaging, not foreground detection reliability or the app-lock security timing on the Motorola device. The Usage Access backend remains experimental until physical-device tests pass.
