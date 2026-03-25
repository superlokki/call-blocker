# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

Android call blocker app (Kotlin) for Google Pixel 9. Blocks incoming calls from non-contact numbers using Android's `CallScreeningService` API. French-language UI with Material 3 Dynamic Color.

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

- **`data/`** — Room database (`AppDatabase`, `BlockedCallDao`, `BlockedCall` entity, `Converters`) + DataStore preferences (`SettingsRepository`) + `DatabaseKeyManager` (SQLCipher key generation/storage via Android Keystore)
- **`service/`** — `CallBlockerService` (extends `CallScreeningService`) + `CallScreener` (pure logic, testable) + `CallResponseSpec` (response value object) + `ContactsHelper` (contacts lookup) + `CallLogHelper` (system call log cleanup)
- **`ui/`** — Jetpack Compose UI (`MainScreen`, `OnboardingScreen`, `PrivacyPolicyDialog`), `MainViewModel` with `StateFlow`, Material 3 theme

### Call Processing Flow

`CallBlockerService.onScreenCall()` filters outgoing calls, then launches a coroutine with a 4.5s timeout:
1. Reject non-incoming calls immediately (outgoing/unknown direction)
2. Check if blocking is enabled (DataStore)
3. Extract phone number from `Call.Details.handle`
4. Query contacts via `ContactsHelper.isContact()`
5. Delegate decision to `CallScreener.evaluate()` (pure logic):
   - Contact → allow
   - STIR/SHAKEN verified (if setting enabled) → allow
   - Caller ID present (if setting enabled) → allow
   - Otherwise → block with configured mode
6. Non-contact blocked → log to Room DB, optionally notify, reject call

**Safety principle:** Any failure (permission denied, query error, timeout) defaults to **allowing** the call.

### Blocking Modes

`BlockingAction` enum: `SILENT` (reject + suppress system notification), `NOTIFY` (reject + app notification), `VOICEMAIL` (silently decline — routes to voicemail on most devices, but behavior varies by OEM/carrier).

## Key Technical Details

- **Min SDK:** 35, **Compile/Target SDK:** 36 — uses `CallScreeningService` (API 29+) and `RoleManager` for call screening role
- **Annotation processing:** KSP (not kapt) for Room code generation
- **State management:** `SettingsRepository` exposes `Flow<T>`, ViewModel converts to `StateFlow` with `stateIn(WhileSubscribed(5000))`
- **Testing:** MockK for mocking, Turbine for Flow testing, in-memory Room DB for DAO tests. Unit test config: `returnDefaultValues = true`
- **Strings:** All in `res/values/strings.xml`, marked `translatable="false"` (French only)
- **Release build:** R8 enabled (`isMinifyEnabled = true`, `isShrinkResources = true`). Debug logs (Log.d/Log.v) stripped via ProGuard rules. Log.w/e/i are preserved for operational diagnostics
- **Notifications:** Lock screen visibility set to PRIVATE (phone numbers hidden)
- **Database encryption:** Room DB encrypted via SQLCipher. `DatabaseKeyManager` generates/stores the key in Android Keystore — the key never leaves hardware-backed storage

## Conventions

- `ContactsHelper` is an `object` (singleton) with static-style methods
- Composable functions use PascalCase
- Room entity uses `BlockingAction` enum directly (stored as string by Room)
- DataStore accessed via `Context.dataStore` extension property
- Coroutine error handling uses `CoroutineExceptionHandler` + `SupervisorJob`
