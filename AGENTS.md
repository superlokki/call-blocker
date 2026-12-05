# AGENTS.md

This file provides guidance to coding agents when working with code in this
repository.

## Project Overview

Android call blocker app (Kotlin) for Google Pixel 9. Blocks incoming calls from non-contact numbers
using Android's `CallScreeningService` API. French-language UI with Material 3 Dynamic Color.
Single-module project targeting Android 15+ (minSdk 35, compileSdk/targetSdk 37).

## Build & Test Commands

```bash
# Build
./gradlew assembleDebug

# Run all unit tests (local JVM)
./gradlew test

# Run a single test class
./gradlew testDebugUnitTest --tests "com.example.callblocker.data.BlockedCallTest"

# Run instrumented tests (requires device/emulator)
./gradlew connectedAndroidTest

# Lint
./gradlew lint

# Release build (requires keystore.properties)
./gradlew assembleRelease
```

## Architecture

MVVM with three layers under `app/src/main/java/com/example/callblocker/`:

- **`data/`** — Room database (`AppDatabase`, `BlockedCallDao`, `BlockedCall` entity,
  `Converters`) + DataStore preferences (`SettingsRepository`) + `DatabaseKeyManager` (SQLCipher key
  via Android Keystore AES-256-GCM)
- **`service/`** — `CallBlockerService` (extends `CallScreeningService`) + `CallScreener` (pure
  stateless logic) + `CallResponseSpec` (response value object) + `ContactsHelper` (contacts
  lookup) + `CallLogHelper` (system call log cleanup)
- **`ui/`** — Jetpack Compose UI (`MainScreen`, `OnboardingScreen`, `PrivacyPolicyDialog`),
  `MainViewModel` with `StateFlow`, Material 3 theme

### Call Processing Flow

`CallBlockerService.onScreenCall()` launches a coroutine with a 4.5s timeout:

1. Skip non-incoming calls (outgoing/unknown direction)
2. Check if blocking is enabled (DataStore, cached via StateFlow)
3. Extract phone number from `Call.Details.handle`
4. Query contacts via `ContactsHelper.isContact()`
5. Delegate to `CallScreener.evaluate()` (pure logic):
    - Contact → allow
    - STIR/SHAKEN verified (if setting enabled) → allow
    - Otherwise → block with configured mode
6. Blocked → log to Room DB, optionally notify, clean system call log, reject call

**Safety principle:** Any failure (permission denied, query error, timeout) defaults to **allowing**
the call.

### Blocking Modes

`BlockingAction` enum: `SILENT` (silently decline on device + suppress system and app notifications),
`NOTIFY` (silently decline on device + show app notification), `VOICEMAIL` (actively reject/disconnect
call — routes to voicemail immediately, behavior varies by OEM/carrier).

## Key Technical Details

- **Annotation processing:** KSP (not kapt) for Room code generation
- **State management:** `SettingsRepository` exposes `Flow<T>`, ViewModel converts to `StateFlow`
  with `stateIn(WhileSubscribed(5000))`, Compose UI collects via `collectAsStateWithLifecycle()`
- **Testing:** MockK for mocking, Turbine for Flow testing, in-memory Room DB for DAO tests. Unit
  test config: `returnDefaultValues = true`
- **Strings:** All in `res/values/strings.xml`, marked `translatable="false"` (French only)
- **Release build:** R8 enabled with resource shrinking. Debug logs (Log.d/Log.v) stripped via
  ProGuard. Log.w/e/i preserved for diagnostics
- **Notifications:** Lock screen visibility PRIVATE (phone numbers hidden)
- **Database:** Room + SQLCipher encryption. Key managed by `DatabaseKeyManager` via Android
  Keystore — key never leaves hardware-backed storage
- **History management:** 90-day retention pruning on app launch, 200-call UI display cap for
  Compose performance
- **Package:** namespace `com.example.callblocker`, applicationId `com.superlokki.callblocker`

## Conventions

- `ContactsHelper` and `CallLogHelper` are `object` singletons with static-style methods
- Composable functions use PascalCase
- Room entity uses `BlockingAction` enum directly (stored as string by Room)
- DataStore accessed via `Context.dataStore` extension property
- Coroutine error handling uses `CoroutineExceptionHandler` + `SupervisorJob`
- Sealed classes for type-safe decisions (`ScreeningDecision.Allow` / `Block`)
