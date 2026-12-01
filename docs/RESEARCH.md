# Research notes and external references

Research performed on 1 December 2026. Open-source repositories were inspected read-only; their implementation code has not been copied into Lockd.

## Android platform documentation

- [Android app architecture](https://developer.android.com/topic/architecture): layered UI/data architecture, unidirectional data flow, state holders, coroutines and flows.
- [Android architecture recommendations](https://developer.android.com/topic/architecture/recommendations): repositories as data-layer entry points, lifecycle-aware state collection, Compose and ViewModels.
- [Activity security and background activity launch restrictions](https://developer.android.com/guide/components/activities/secure-bal): system limits on starting Activities from background; must validate the actual start path.
- [AccessibilityService API](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService): platform service lifecycle and access behavior.
- [AccessibilityServiceInfo API](https://developer.android.com/reference/android/accessibilityservice/AccessibilityServiceInfo): `TYPE_WINDOWS_CHANGED` requires interactive-window retrieval; the relevant flag is ignored unless `canRetrieveWindowContent=true`. Lockd deliberately avoids that broader capability and listens only for `TYPE_WINDOW_STATE_CHANGED`.
- [WindowManager.LayoutParams](https://developer.android.com/reference/android/view/WindowManager.LayoutParams): documents `TYPE_ACCESSIBILITY_OVERLAY` as a window type for a connected AccessibilityService.
- [BiometricPrompt](https://developer.android.com/reference/androidx/biometric/BiometricPrompt): standard Android biometric/device-credential prompt.
- [Android graphics shading language](https://developer.android.com/develop/ui/views/graphics/agsl): RuntimeShader/AGSL for the API 33+ Velvet Haze port; API 26–32 use a Compose gradient fallback.
- [RuntimeShader API](https://developer.android.com/reference/android/graphics/RuntimeShader): API 33+ runtime shader entry point, Canvas coordinate system, and typed uniform APIs.
- [Package visibility](https://developer.android.com/training/package-visibility): narrow package query declarations rather than unnecessary broad visibility.

## Open-source app lockers inspected

- [chamalkalakshan/App-Locker](https://github.com/chamalkalakshan/App-Locker) — MIT; modern Kotlin + Compose example with an AccessibilityService, explicit package tracking, PIN/BiometricPrompt, a short-lived unlock model, and overlay/Activity handoff. The transient System UI and launcher handling is particularly relevant to false relocks during gesture navigation.
- [aload0/AppLock](https://github.com/aload0/AppLock) — MIT; larger multi-backend implementation including Accessibility, UsageStats and Shizuku, lock overlays, app repository, and settings. Useful breadth reference; its more permissive permissions and polling backend are not adopted wholesale.
- [iammert/AppLocker](https://github.com/iammert/AppLocker) — Apache-2.0; older modular sample with Room and dependency injection. Useful for architectural comparison, not a current dependency template.
- [jz35/AppLock](https://github.com/jz35/AppLock) — source reference for a compact Compose app/service/data split and time-window lock policies.
- [MalicKAbdullah/openlock](https://github.com/MalicKAbdullah/openlock) — MIT; cross-check on a Flutter UI with native Android enforcement components; Lockd remains native Kotlin/Compose.
- [EtashTyagi/SelfLock](https://github.com/EtashTyagi/SelfLock) — Compose/MVVM/Clean-style reference with multiple Android backends; inspected for feature decomposition, not adopted as-is.

## Google Play Accessibility policy

- [Use of the AccessibilityService API](https://support.google.com/googleplay/android-developer/answer/16558241): non-accessibility apps need a prominent in-app disclosure, affirmative user consent, a Play Console declaration, and listing documentation. Only apps whose core purpose directly supports people with disabilities may designate themselves as accessibility tools.
- [Permissions and APIs that access sensitive information](https://support.google.com/googleplay/android-developer/answer/16558241): further summary of declaration and prohibited uses.

## Conclusions

The chosen first prototype is event-driven AccessibilityService detection rather than high-frequency UsageStats polling. This is only a candidate architecture until foreground detection, background Activity launch, overlay behavior and lifecycle recovery pass physical-device tests. A public app locker's promises must remain narrower than Android's platform-level security guarantees.

## Build toolchain compatibility

- Android Gradle Plugin 8.13.2 with Gradle 8.13 is used for API 36.1 support.
- Kotlin 2.3.21 is paired with AGP 8.13.x so the bundled R8 supports Kotlin 2.3 bytecode. Kotlin 2.4.x would require a newer R8/AGP pairing.
- AndroidX Core 1.18.0 is built against compile SDK 36.1; the build script uses AGP 8.13's minor API level DSL.
