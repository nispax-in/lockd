# Lockd build and verification status

Snapshot date: 2 December 2026

## Build variants

- `debug`: original AccessibilityService implementation, application ID `com.nispax.lockd.debug`.
- `usageAccess`: isolated Usage Access + application-overlay test backend, application ID `com.nispax.lockd.usage`; default debug signing only.

## Verified CI run

- Workflow run: [Lockd Android CI #22](https://github.com/nispax-in/lockd/actions/runs/46911279467)
- Source commit: `3053379afb12d3041440606ac6f01fcab5f1c7d0`
- Passed: `lintDebug`, `testDebugUnitTest`, `assembleDebug`, `lintUsageAccess`, `testUsageAccessUnitTest`, `assembleUsageAccess`.
- Passed: additional merged-manifest and DEX checks proving the Usage Access manifest contains the Usage Access monitor service and its required special-access/foreground-service permissions, while the Accessibility service declaration and class are absent from the Usage Access APK.
- Separate artifacts uploaded: Accessibility debug APK, Usage Access debug APK and verification reports.
- Both APK variants use the automatically generated debug signing configuration. No upload/release keystore is present or needed for this test build.

## Usage Access runtime status

CI verifies compilation, lint, unit tests, APK packaging and variant isolation. It does **not** verify how the Android framework schedules UsageEvents, whether the overlay covers app content quickly enough, foreground-service survival or Motorola-specific behaviour.

Still requires physical-device testing on the Motorola Edge 50 Pro / Android 16:

- Fresh install and side-by-side install with the Accessibility debug variant.
- Grant Usage Access, Display over other apps and notification permission.
- Start/stop the service, notification Stop action, permission revocation and process restart.
- Lock-screen overlay timing, correct/incorrect PIN, app switching, Home/Recents, screen-off/on, keyboard, split-screen and Motorola battery management.
- Measure first-frame exposure. Usage Access is polled, not an immediate callback; this backend is not yet proven to provide the same lock-before-content behaviour as Accessibility.
- Google Play policy acceptance for the `specialUse` foreground-service use case is not verified.

A green CI run is not a substitute for physical-device verification. The Usage Access backend remains experimental until those tests pass.
