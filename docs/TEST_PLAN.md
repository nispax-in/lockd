# Lockd device validation plan

This plan is required before Lockd should be considered reliable. Passing pure JVM tests does not validate Android window, AccessibilityService, Usage Access, foreground-service, overlay, BiometricPrompt, or OEM lifecycle behaviour.

## Setup and consent — Accessibility build

- Fresh install: no app is monitored before the disclosure is accepted and the service is enabled.
- Decline / leave the disclosure unchecked: Android Accessibility Settings must not be opened by the primary action.
- Accept: the disclosure is visible before the system Accessibility Settings hand-off.
- Enable Lockd in Android Accessibility Settings and return: the service state updates without restarting the process.
- Revoke from Lockd: protection stops immediately; the UI returns to the disclosure state.
- Disable Lockd in Android Settings: shield disappears and the app reports protection inactive.

## Setup and consent — Usage Access test build

- Install the separate app-usageAccess.apk; confirm it can coexist with the original debug APK.
- Fresh install: verify no monitoring starts before consent and special access are granted.
- Accept the Usage Access disclosure; confirm Lockd opens Usage Access settings first.
- Grant Usage Access and return; confirm the UI reports it as granted and next opens Display over other apps.
- Grant overlay permission and return; confirm both permission states are shown as granted.
- Confirm Android 13+ notification permission is requested and the ongoing foreground notification explains active monitoring.
- Turn Protection off; confirm the notification disappears and the service stops.
- Use the notification Stop protection action; confirm it opens Lockd's authentication screen. Verify an incorrect PIN, cancelled biometric prompt and Back/Home leave protection active. Verify a correct Lockd PIN or strong biometric changes the persisted switch to off and monitoring ends.
- Use the home-screen Protection switch to turn protection off; confirm Lockd authentication is required and cancelling leaves protection active.
- Revoke either Usage Access or overlay permission in Settings; confirm Lockd stops monitoring and removes the shield.

## Main lock path

- Set a 4-digit PIN and a 12-digit PIN; reject fewer than 4 digits and mismatched confirmation.
- Lock a test app, then launch it from the launcher, Recents, and a notification.
- Verify the privacy shield appears before app content can be interacted with.
- For Usage Access, record the visible delay/frame count from app launch to shield; reject the backend if private content is exposed for too long.
- Enter correct and incorrect PINs; check error state and persistent retry delay.
- Confirm everyday biometric unlock offers only enrolled strong biometrics and retains Lockd PIN as fallback; the phone's screen-lock PIN/pattern/password must not unlock protected apps.
- From the Lockd lock screen, choose Forgot PIN. With a secure device lock configured, verify Android's device-credential UI is required; cancel/failure must preserve the current Lockd PIN. Without a secure device lock, verify the direct-recovery warning is shown.
- Leave Lockd while the recovery screen is open, then return; verify the recovery screen is dismissed and device authentication is required again.
- Reset the Lockd PIN and confirm the protected-app list and active protection state are preserved. Remove the Lockd PIN and confirm protection is disabled while the protected-app list remains saved.
- Press Back where the Lock Activity is used; it must not reveal the protected app.

## Foreground transition edge cases

- Switch between two protected apps and between protected and unprotected apps.
- Return to the same app after opening its own dialog, a permission controller, notification shade, keyboard, and System UI surfaces.
- Use the Home gesture, three-button navigation, Back gesture, Recents, split-screen, and picture-in-picture.
- Open a second Activity within the protected app; it must not relock unexpectedly.
- Open the same protected app after leaving it; the temporary unlock must be cleared.
- Turn screen off/on and verify the app requires authentication again.

## Lifecycle and OEM behaviour

- Kill the Usage Access process without an explicit user stop, then verify START_STICKY recreates the service, clears grace windows, replays foreground history and shields a protected app that remained open longer than two seconds.
- While the device is locked or the display is off, restart the Usage Access service; verify history replay is skipped and the lock screen is not mistaken for a protected app.
- On API 33+, use Active apps → Stop (or `adb shell cmd activity stop-app com.nispax.lockd.usage`). Verify Android terminates Lockd and removes its notification without an app callback. Then manually open Lockd, verify the user-stop recovery notice and wait for the protection notification before launching protected apps. Do not expect automatic relaunch after the explicit OS Stop action.
- Reboot the phone; verify no lock is assumed active until the monitoring service reconnects.
- Test Motorola battery optimisation / adaptive battery settings and OEM background process management.
- Test API 26, 29, 30, 33, 35, 36, and 36.1 emulators or devices where available.
- Inspect Logcat for UsageStats permission errors, foreground-service start denial/type exceptions, overlay BadTokenException, keyboard focus issues, service death and crashes.

## Accessibility and adaptive UI

- Verify all interactive controls expose at least a 48 dp touch target and a meaningful TalkBack label/role/state.
- Test 1.0×, 1.3× and 2.0× font scale without clipped labels or hidden actions.
- Test the numeric keyboard, IME Done action, focus traversal, keyboard dismissal, and scroll behaviour while the keyboard is visible.
- Test left/right-handed reach, gesture navigation insets, cutouts, compact height, landscape and split-screen.

## Security / privacy

- Confirm the Accessibility build keeps canRetrieveWindowContent=false.
- Confirm the Usage Access build's merged manifest contains no AccessibilityService declaration.
- Confirm Lockd never reads or stores the device PIN/pattern/password. Recovery may invoke Android's secure device-credential verification UI; only the success/failure result is used. The Usage Access backend also must not read notification or screen content.
- Capture the lock screen and Recents snapshot; verify FLAG_SECURE and screenshot suppression on supported API levels.
- Verify no network permissions, telemetry, analytics SDK, or remote endpoint is present.
- Change the device wall clock and reboot around a lockout; document whether the persisted time-based lockout can be shortened by clock manipulation.

## Release gates

- Android Gradle build, unit tests and lint pass for each supported variant with the pinned toolchain.
- Instrumented tests pass on real Motorola hardware.
- Usage Access first-frame delay is understood and acceptable before considering that backend a replacement.
- Accessibility disclosure and Play Console declaration are reviewed against current policy for the Accessibility build.
- The specialUse foreground-service justification and overlay/Usage Access declarations are reviewed separately for the Usage Access build.
- App locker limitations and the fact that users can disable/uninstall Lockd remain documented.


## Recovery regression checks

- Launch Lockd normally after recently using several protected apps. The home screen must not flash PIN shields for historical apps.
- Recreate the Usage Access service through a system sticky restart while a protected app is foreground. Replay must not show intermediate shields and must evaluate only the final foreground package.
- Reboot with monitoring consent and protection enabled and both required permissions granted. Confirm protection resumes after boot.
- Reboot with protection disabled or either required permission revoked. Confirm the boot receiver does not start monitoring.
- Use Android Task Manager Active apps → Stop. Confirm the process does not claim to restart immediately; manually open Lockd and verify its monitoring notification returns. This is an Android OS boundary, not something to bypass with retry alarms.


## Five-minute recovery alarm tests

- Confirm the Usage Access merged manifest contains SCHEDULE_EXACT_ALARM and a non-exported UsageAccessRecoveryAlarmReceiver.
- On Android 12+, leave Alarms & reminders access denied. Confirm the Enable delayed recovery action opens the correct per-app special-access screen and monitoring remains functional without watchdog claims.
- Grant Alarms & reminders access and return to Lockd. Confirm the next five-minute alarm is armed (inspect dumpsys alarm) and the active-protection screen reports delayed recovery available.
- Use Task Manager Stop while Lockd is foreground and wait for the scheduled alarm. Verify the receiver launches the monitoring FGS, re-arms the next watchdog, and a foreground protected app is reconstructed and shielded after recovery.
- Disable protection or revoke consent. Verify the watchdog alarm is cancelled and cannot restart monitoring.
- Verify Settings → Force stop removes the alarm and does not trigger a delayed restart.
- Repeat with screen-off/Doze and Motorola battery-management settings. Record actual delay; exact-alarm delivery is not a universal five-minute guarantee under power management.
