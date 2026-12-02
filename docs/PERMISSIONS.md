# Permission and policy decisions

Lockd now has two separately built monitoring backends. Only the selected backend's manifest is merged into its APK.

| Capability | Accessibility build | Usage Access test build | Reason |
|---|---|---|---|
| AccessibilityService | Declared; explicit opt-in | Removed from merged manifest | Original event-driven foreground package detection. |
| PACKAGE_USAGE_STATS | Not declared | Declared; user grants Usage Access in Settings | Read recent foreground activity transition events. |
| SYSTEM_ALERT_WINDOW | Not requested | Declared; user grants Display over other apps | Show a full-screen PIN shield without Accessibility overlay privileges. |
| Foreground service | Not declared | specialUse foreground service | Keep polling while user-enabled app protection is active. |
| FOREGROUND_SERVICE_SPECIAL_USE | Not declared | Declared | Android 14+ requirement for the special-use foreground-service type. |
| POST_NOTIFICATIONS | Not declared | Declared and requested on Android 13+ | Make the ongoing monitoring notification visible in the notification drawer. |
| USE_BIOMETRIC | Declared | Inherited from base manifest | BiometricPrompt is present in the shared application; Usage Access overlay currently unlocks with Lockd PIN. |
| Launcher package query | Narrow queries intent | Same | Find apps with launcher activities without requesting broad installed-package visibility. |
| Network / telemetry | None | None | Both implementations remain local-only. |
| Device Admin / anti-uninstall | Not requested | Not requested | Lockd must remain under the device owner's control. |

## Accessibility build disclosure

The disclosure is shown before Android Accessibility Settings. It explains that Lockd observes only the foreground app's package identifier to show a lock screen, does not inspect screen text/window content, and does not transmit that information off-device. The user must affirmatively check the consent box and press the continuation action.

For Google Play distribution, this is not sufficient by itself: the developer must complete the Play Console Accessibility declaration and document the use in the Play listing. Lockd is not an accessibility tool and must not set isAccessibilityTool=true.

## Usage Access test build disclosure

The in-app disclosure explains that Usage Access reads recent app-activity events to identify the foreground package, while Display over other apps is used to present the PIN shield. The service retains package-transition state in memory and does not read window text, notification content, input text or Accessibility nodes. There is no network permission or telemetry.

The foreground service uses specialUse and declares a service-level subtype explanation. Android 14+ requires the corresponding manifest type and permission. Google Play requires foreground-service type declarations and policy review; the test build's declaration does not guarantee approval. Overlay and Usage Access are separate special-access settings which the user can revoke at any time.

The Usage Access backend is experimental. Its polling interval creates a possible first-frame exposure, and the foreground service/overlay path needs real-device validation before any release decision.
