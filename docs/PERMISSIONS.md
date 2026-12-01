# Permission and policy decisions

| Capability | Current choice | Reason |
|---|---|---|
| AccessibilityService | Explicit user opt-in | Event-driven detection of the foreground package; the XML disables window-content retrieval. |
| `USE_BIOMETRIC` | Declared | Allows AndroidX BiometricPrompt. |
| Launcher package query | Narrow `<queries>` intent | Find apps with launcher activities without requesting broad installed-package visibility. |
| `SYSTEM_ALERT_WINDOW` | Not requested | A connected AccessibilityService can use its accessibility overlay window type. |
| `PACKAGE_USAGE_STATS` | Not requested | Avoid polling and special Usage Access in the initial path. |
| Foreground service | Not declared | Do not claim an inapplicable FGS type or run an unnecessary keep-alive service. |
| Device Admin / anti-uninstall | Not requested | Lockd must remain under the device owner's control. |
| Network / telemetry | None | Initial build is local-only. |

## User-facing disclosure

The disclosure is shown in the app before the system Accessibility Settings screen. It explains that Lockd observes the foreground app's package identifier to show a lock screen, does not inspect screen text/window content, and does not transmit that information off-device. The user must affirmatively check the consent box and press the continuation action.

For Google Play distribution, this is not sufficient by itself: the developer must complete the Play Console Accessibility declaration and document the use in the Play listing. Lockd is not an accessibility tool and must not set `isAccessibilityTool=true`.
