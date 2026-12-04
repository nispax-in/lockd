# Lockd build and verification status

Snapshot date: 4 December 2026

## Current verified source

- Main branch source commit: `08f91b54110d281556fe6c8dce8e3c1cbfa4edac`
- CI workflow: [Lockd Android CI #65](https://github.com/nispax-in/lockd/actions/runs/47316842763)
- Result: **success**.
- Passed: `lintDebug`, `testDebugUnitTest` (24 tests), `assembleDebug`, `lintUsageAccess`, `testUsageAccessUnitTest` (24 tests), and `assembleUsageAccess`.
- Passed: merged-manifest and DEX isolation checks proving the Usage Access APK contains its monitor service and required permissions, while the Accessibility service declaration and class are absent.
- Separate artifacts uploaded: Accessibility debug APK, Usage Access debug APK and verification reports. These CI artifacts expire on 18 December 2026.
- Both APKs use the automatically generated debug signing configuration. They are test builds, not release-signed APKs.

## Recovery changes in this build

- A fresh Usage Access monitoring session clears process-local authentication and all persisted background grace windows before monitoring.
- A sticky foreground-service restart reinitializes foreground state from up to 24 hours of recent Usage Events. The historical scan is skipped while the display is off or keyguard is showing.
- The next user launch checks Android process exit history and explains when Android previously stopped or dismissed Lockd.
- A test covers historical foreground reconstruction; separate tests cover the recovery-window policy and screen/keyguard guards.

## Platform boundary

Android 13+ Active apps → Stop is an explicit OS action: Android terminates the app process and removes its foreground-service notification without sending an app callback. Lockd cannot reliably restart itself immediately after that action. When the user next opens Lockd, the existing consent, protection setting and special-access permissions are used to reconnect monitoring. The user should wait for the active notification before opening protected apps.

## Physical-device validation still required

CI does not prove Android framework scheduling, overlay timing or OEM lifecycle behaviour. Test on the Motorola Edge 50 Pro / Android 16:

- Process kill and sticky-service restart while a protected app remains open.
- Active apps → Stop, manual relaunch, recovery notice and protection reconnection.
- Recents swipe, battery optimisation, screen-off/on, keyguard, split-screen and permission revocation.
- Correct/incorrect PIN, biometric flow and lock-shield timing / first-frame exposure.

Lockd remains an experimental app-lock prototype, not an OS security boundary. The Usage Access backend is not proven equivalent to the Accessibility backend until those physical-device checks pass.
