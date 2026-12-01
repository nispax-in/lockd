# Lockd device validation plan

This plan is required before Lockd should be considered reliable. Passing pure JVM tests does not validate Android window, AccessibilityService, BiometricPrompt, or OEM lifecycle behaviour.

## Setup and consent

- Fresh install: no app is monitored before the disclosure is accepted and the service is enabled.
- Decline / leave the disclosure unchecked: Android Accessibility Settings must not be opened by the primary action.
- Accept: the disclosure is visible before the system settings hand-off.
- Enable Lockd in Android Accessibility Settings and return: the service state updates without restarting the process.
- Revoke from Lockd: protection stops immediately; the UI returns to the disclosure state. Confirm no subsequent package event is enqueued while consent is false.
- Disable Lockd in Android Settings: shield disappears and the app reports protection inactive.

## Main lock path

- Set a 4-digit PIN and a 12-digit PIN; reject fewer than 4 digits and mismatched confirmation.
- Lock a test app, then launch it from the launcher, Recents, and a notification.
- Verify the privacy shield appears before app content can be interacted with.
- Verify Lock Activity appears when permitted. If Android blocks the background launch, verify the shield remains touchable and the inline Lockd PIN works.
- Enter correct and incorrect PINs; check error state and persistent retry delay.
- Confirm device biometric and device credential can unlock only via AndroidX BiometricPrompt, where supported.
- Press Back on the Lock Activity; it must not reveal the protected app.

## Foreground transition edge cases

- Switch between two protected apps and between protected and unprotected apps.
- Return to the same app after opening its own dialog, a permission controller, notification shade, keyboard, and System UI surfaces.
- Use the Home gesture, three-button navigation, Back gesture, Recents, split-screen, and picture-in-picture.
- Open a second Activity within the protected app; it must not relock unexpectedly.
- Open the same protected app after leaving it; the temporary unlock must be cleared.
- Turn screen off/on and verify the app requires authentication again.

## Lifecycle and OEM behaviour

- Force-stop Lockd and relaunch; verify protection fails closed and recovers only after the service reconnects.
- Reboot the phone; verify no lock is assumed active until the service reconnects.
- Test Motorola battery optimisation / adaptive battery settings and OEM background process management.
- Test API 26, 29, 30, 33, 35, 36, and 36.1 emulators or devices where available.
- Inspect Logcat for background-activity-launch denial, AccessibilityService disconnection, overlay BadTokenException, and crashes.

## Accessibility and adaptive UI

- Verify all interactive controls expose at least a 48 dp touch target and a meaningful TalkBack label/role/state.
- Test 1.0×, 1.3× and 2.0× font scale without clipped labels or hidden actions.
- Test the numeric keyboard, IME Done action, focus traversal, keyboard dismissal, and scroll behaviour while the keyboard is visible.
- Test left/right-handed reach, gesture navigation insets, cutouts, compact height, landscape and split-screen.

## Security / privacy

- Confirm the service XML keeps `canRetrieveWindowContent=false`.
- Confirm no `AccessibilityNodeInfo`, event text, input text, or device screen-lock credential is read or persisted.
- Capture the lock screen and Recents snapshot; verify `FLAG_SECURE` and screenshot suppression on supported API levels.
- Verify no network permissions, telemetry, analytics SDK, or remote endpoint is present.
- Change the device wall clock and reboot around a lockout; document whether the persisted time-based lockout can be shortened by clock manipulation.

## Release gates

- Android Gradle build and unit tests pass with the pinned toolchain.
- Instrumented tests pass on real Motorola hardware.
- Accessibility disclosure and Play Console declaration are reviewed against the current policy.
- App locker limitations and the fact that users can disable/uninstall Lockd remain documented.
