# Usage Access monitoring backend — experiment

## Goal

Provide a separate comparison APK that does not declare an AccessibilityService. Preserve the original Accessibility implementation so the two approaches can be tested side by side without changing the existing default app.

## Build isolation

- Custom Gradle build type: usageAccess.
- Application ID: com.nispax.lockd.usage (separate from the Accessibility and debug APKs).
- Variant manifest removes .service.AppLockAccessibilityService using a manifest-merger remove marker.
- Variant manifest adds PACKAGE_USAGE_STATS, SYSTEM_ALERT_WINDOW, FOREGROUND_SERVICE, FOREGROUND_SERVICE_SPECIAL_USE, POST_NOTIFICATIONS, RECEIVE_BOOT_COMPLETED and SCHEDULE_EXACT_ALARM.
- The original debug and release build types retain the Accessibility implementation.

## Runtime flow

1. User accepts the in-app disclosure.
2. Lockd opens Android Usage Access settings. The user must explicitly grant Usage Access.
3. Lockd then opens the per-app Display over other apps setting; the user must grant overlay access.
4. When consent, protection state and both special accesses are active, the Activity starts UsageAccessMonitoringService while the app is visible.
5. The service immediately enters foreground with an ongoing notification and a Stop protection action. Android 14+ starts it using the declared specialUse type and subtype. When Alarms & reminders access is granted, Lockd also arms a one-shot exact recovery alarm.
6. The service runs as a sticky foreground service. On every fresh monitoring session, it clears process-local authentication and persisted background grace windows before monitoring resumes. This applies to system-initiated sticky restarts, delayed watchdog recovery and manual re-enabling.
7. On an ordinary user launch or permission-driven service start, polling begins at the current time; old foreground history is not replayed. A START_STICKY recreation or delayed watchdog recovery replays up to 24 hours of events, rebuilding the final foreground package silently before evaluating one shield. Recovery skips historical replay while the display is off or keyguard is showing.
8. The service polls UsageStatsManager.queryEvents() every 350 ms and consumes only the ACTIVITY_RESUMED (API 29+) / MOVE_TO_FOREGROUND (older APIs) package transitions.
9. UsageForegroundEventReducer feeds the existing pure ForegroundTracker, preserving the package-transition semantics and system/IME exclusions used by the Accessibility backend.
10. When a selected package becomes active, the service adds a touchable TYPE_APPLICATION_OVERLAY shield with Lockd PIN entry. The shield also offers a Lockd-owned Activity for biometric unlock or PIN recovery. A valid Lockd PIN or enrolled strong biometric unlocks only that package's in-memory session. Home, screen-off, app changes and service teardown clear the relevant session state.

## Privacy boundaries

- No AccessibilityService is declared in this APK.
- No Accessibility node tree, screen text, app content, notification content, input text or device screen-lock credential is read by Lockd. For forgotten-PIN recovery only, Lockd asks Android to verify the device credential; the OS handles that check and Lockd never receives the credential itself.
- Usage events are processed locally; there is no network permission, analytics or telemetry.
- Overlay permission is used only to display the lock shield while user-enabled protection is active.
- The foreground notification makes ongoing monitoring visible and exposes a stop action.
- Revoking Usage Access or overlay access stops monitoring.

## Known risks and limits

1. First-frame exposure: Usage Access events are polled. Even at a 350 ms polling interval, Android may have already drawn the target app before Lockd receives the event and attaches its overlay. This cannot currently be eliminated or bounded from source inspection alone. Measure on real Motorola hardware; reject this backend as a security-equivalent replacement if any unacceptable content flash occurs.
2. OEM and lifecycle behaviour: Usage event latency, event retention, battery optimisation, app standby, service restarts, screen-off/on and split-screen can differ by OS/OEM. The FGS is user-started and uses specialUse; Google Play policy acceptance is separate from Android runtime permission.
3. Overlay conflicts: Some apps/system screens use protected windows or may appear above application overlays. Users can revoke overlay access at any time.
4. Biometric and recovery UX: everyday app unlocking uses Android's BiometricPrompt for BIOMETRIC_STRONG only, launched from Lockd's own authentication screen. The Lockd PIN remains the fallback. Forgotten-PIN recovery requires Android device-lock verification when a secure device lock exists; on devices without one, direct reset/removal is allowed with a clear warning.
5. Boot recovery: after BOOT_COMPLETED or MY_PACKAGE_REPLACED, the boot receiver starts monitoring only if the user previously accepted disclosure, protection remains enabled, and Usage Access plus overlay permission are still granted.
6. Android Task Manager's Active apps → Stop action is an explicit OS stop: Android kills the entire app, removes its notification, and sends no callback. When Alarms & reminders access is granted, a pre-scheduled exact alarm survives this Task Manager action and asks Android to restart Usage Access monitoring after about five minutes. The alarm receiver re-checks consent, protection and Usage/overlay permission before starting the service. Doze, battery management and OEM policies can delay it. Settings → Force stop is different and removes the app's scheduled alarms; Lockd does not claim to restart after that action.
7. Stop behaviour: the notification action launches Lockd's own authentication Activity. A correct Lockd PIN or strong biometric disables the persisted protection setting; cancellation, failed authentication or returning Home leaves protection running. The old service-directed stop action is no longer handled, preventing an unauthenticated legacy PendingIntent from disabling protection.

## Acceptance gates

- Build and lint pass for both Accessibility and Usage Access variants.
- Unit tests verify the UsageEvents event filter and reuse of the foreground package reducer.
- Merged Usage Access manifest contains no AccessibilityService declaration.
- Merged Usage Access manifest has the Usage Access, overlay and special-use FGS declarations.
- Manual test on Motorola Edge 50 Pro / Android 16 confirms setup, notification, locked-app launch, correct/incorrect PIN, transient surfaces, Home, screen-off/on, swipe-away, process restart, app permission revocation and battery management.
- Compare the first-frame delay against the Accessibility backend. Do not claim the Usage Access implementation is a safe drop-in replacement unless the device tests support that conclusion.


## Service recovery and current foreground reconstruction

- A normal user launch or permission-driven service start begins Usage Events polling at the current time. It does not replay old foreground events or flash shields for apps used earlier.
- After Android recreates the service through `START_STICKY` with a null start Intent, Lockd replays recent foreground events silently and evaluates only the final foreground package.
- The Usage Access variant restores protection after `BOOT_COMPLETED` and `MY_PACKAGE_REPLACED` only when monitoring consent, protection enablement, Usage Access and overlay permission are still present.
- Android 13+ Task Manager **Active apps → Stop** kills the entire process, clears its task and notification, and sends no callback. A third-party app cannot reliably relaunch itself immediately from that explicit OS stop. Protection resumes when the user next opens Lockd.


## Delayed recovery watchdog

- Android 13+ Task Manager Stop removes the app process and notification without a callback, but Android documents that alarms scheduled before the Stop action still fire.
- While protection is enabled, Lockd schedules a one-shot exact alarm for five minutes later. If the Usage Access service is still alive, the receiver re-arms it. If Task Manager stopped the process, the receiver starts the foreground monitoring service with a recovery action.
- The service treats this as a recovery session and silently reconstructs the final foreground app from recent Usage Events before showing a shield. It does not replay intermediate historical apps.
- Android 12+ requires user-granted Alarms & reminders special access (SCHEDULE_EXACT_ALARM). If access is missing, normal monitoring still works but delayed recovery is not armed. Lockd shows an Enable action in the active-protection screen.
- The exact alarm uses elapsed realtime and does not wake a sleeping device. Doze or OEM battery management can defer delivery; the five-minute interval is therefore approximate.
- Android Settings → Force stop is a different action and removes package alarms; this watchdog does not claim to bypass that explicit force-stop.
