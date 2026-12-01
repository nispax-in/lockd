# Lockd architecture

## Design principles

1. **Narrow observation:** only observe package identifiers from app-window-state transition events. Do not request node-tree or text access.
2. **User control:** Accessibility monitoring is off until the user sees a standalone disclosure, accepts it, and enables the service in Android Settings. Never block the user from disabling the service or uninstalling Lockd.
3. **Local-first:** no account, network client, telemetry, or remote service is present in this prototype.
4. **Layer boundaries:** Compose screens render state; `LockdViewModel` coordinates UI work; repositories own DataStore and package-manager access; the service handles platform events; pure reducers/security primitives are independently testable.
5. **Honest security boundary:** an app locker overlays other apps; it does not have the authority of Android's lock screen or a managed-device policy controller.

## Product flow and UX decisions

- Primary journey: create a Lockd PIN → review the Accessibility disclosure → explicitly accept → enable Lockd in Android Settings → choose protected apps.
- Runtime journey: detect a protected package → shield content → authenticate with the Lockd PIN or Android BiometricPrompt/device credential → resume the same app.
- The app has one primary destination (the protected-app manager), not multiple peer destinations; tabs or a bottom navigation bar would add navigation without adding useful destinations.
- The visual language is restrained dark Material 3 with a flat/editorial hierarchy and the user-supplied Velvet Haze motion background. Functional controls remain standard Compose components; the shader never carries essential text or status information.
- PIN forms use the numeric password keyboard, explicit field labels, inline validation, and scroll/IME accommodation. Lock actions have a visible Home escape and consent can be revoked from the main screen.

## Components

```text
MainActivity (Compose host)
  └── LockdViewModel
       ├── LockdRepository ── Preferences DataStore
       └── AppCatalogRepository ── PackageManager launcher query

Android AccessibilityService
  ├── AccessibilityEvent packageName only
  ├── ForegroundTracker (pure state reducer)
  ├── LockSession (one protected-app session)
  ├── TYPE_ACCESSIBILITY_OVERLAY privacy shield
  └── LockActivity (Compose + BiometricPrompt + Lockd PIN)
       └── LockdRepository.verifyPin()
```

## App-detection flow

1. User explicitly agrees to the Accessibility disclosure and turns on Lockd's service in system settings.
2. Service listens only for `TYPE_WINDOW_STATE_CHANGED`. It deliberately does not request `FLAG_RETRIEVE_INTERACTIVE_WINDOWS`: Android requires that broader window-retrieval capability for `TYPE_WINDOWS_CHANGED`, and the prototype keeps `canRetrieveWindowContent=false`.
3. Event package names enter a serialized channel; the service never reads event text or `AccessibilityNodeInfo`.
4. `ForegroundTracker` ignores Lockd itself and transient System UI / keyboard windows, tracks real app changes, and treats the launcher as an exit boundary. Android Settings, System UI, package installers, permission controllers, Lockd itself, and home-screen launchers are never offered as lock targets, preserving access to system control and uninstall paths.
5. When the user leaves a previously unlocked protected app, its temporary unlock is cleared.
6. If the new package is locked and has not been unlocked in the current session, Lockd adds a touchable accessibility shield and requests `LockActivity`.
7. If Android blocks the background Activity launch, the shield remains fully interactive: the user can enter the Lockd PIN directly in the shield, retry the Activity for biometric/device authentication, or go Home. This path is an explicit physical-device test requirement.
8. A successful Lockd PIN or system BiometricPrompt unlock grants a process-local session for that package. Switching away, returning Home, screen-off, or service interruption clears it.

## Security implementation

- PIN: 4–12 ASCII numeric digits; random 128-bit salt; PBKDF2-HMAC-SHA-256 with 180,000 iterations; 256-bit derived verifier; constant-time `MessageDigest.isEqual` comparison.
- Monitoring consent is stored separately from the protection toggle. The service fails closed and does not enqueue package events unless both are enabled; revoking consent disables protection and clears the active session/shield.
- Failed attempts: persisted in DataStore; after the fifth failure a backoff begins at 30 seconds and doubles to a one-hour cap.
- Device authentication: AndroidX `BiometricPrompt`. On API 30+, allow `BIOMETRIC_STRONG | DEVICE_CREDENTIAL`; earlier versions use biometric strong authentication with the independent Lockd PIN as fallback.
- Lock UI: `FLAG_SECURE`, excluded from Recents, no device credential extraction.
- Persistence: DataStore in app-private storage, `allowBackup=false`; no cloud sync.

## Deliberate exclusions from the first version

- `QUERY_ALL_PACKAGES` (use a launcher `ACTION_MAIN` / `CATEGORY_LAUNCHER` query instead).
- `SYSTEM_ALERT_WINDOW` (use `TYPE_ACCESSIBILITY_OVERLAY` while the service is enabled).
- UsageStats polling and a permanent foreground service (defer until an alternative backend is justified and measured).
- Shizuku, root, Device Admin, anti-uninstall, force-close prevention, hidden APIs, and settings manipulation.
- Cloud accounts, analytics, telemetry, and network permissions.

## Open issues before production

- Verify that the service can reliably get the correct foreground package on supported Motorola builds and current Android releases.
- Validate background activity launch behavior. A blocked launch may not throw a catchable exception; inspect Logcat and confirm the overlay click path.
- Handle Recents, split-screen, picture-in-picture, notification shade, app dialogs, IME overlays, multi-window and OEM launcher transitions.
- Persist or reconstruct unlock sessions correctly across process death; the current in-memory session deliberately fails closed after a process restart.
- Add safe recovery flow, PIN change, setup migration, service-disabled warning state, and robust lockout UX.
- Add instrumentation tests on API 26, 29, 30, 33, 35, 36 and Motorola hardware.
- Validate Play Console Accessibility declaration, prominent disclosure, listing note, and distribution strategy before any Play release.
- Profile VelvetHaze's AGSL animation on real hardware; the first port preserves the drifting haze, folds, shadow mass, color layers, vignette and grain, but does not yet include the original WebGL pointer lens, drag smear, or click ripples. API 26–32 use a static gradient fallback. The original WebGL TSX file remains separate and unchanged in the Lockd GitHub repository.
- Time-based retry lockouts use wall-clock time so that they survive process restarts; changing the device clock may shorten a lockout. Revisit with a boot-aware elapsed-realtime design before release.
