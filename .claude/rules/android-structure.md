---
paths:
  - "android/**"
---

# Android app structure (hexagonal)

Packages under `app.caroule`:

```
domain/            the app's logic, plain Kotlin
  model/           data classes: TrackPoint, TrackPointPacket, ActiveRide, User, ServerSettings, TrackingStatus, RideStats,
                   Contact, SmsDelivery
  port/            interfaces the domain needs from the outside: RideServer, RideStore, TrackPointPacketQueue, SettingsStore,
                   ContactStore, SmsSender
  usecase/         use cases, one class each, named `<Action>UseCase`: NotifyContactsAtStartUseCase, the SMS sent
                   at start
  TrackingEngine   owns the tracking state and publishes it as a StateFlow (to be split into use cases)
adapter/           implementations of the ports and Android entry points
  http/            RideServer over OkHttp (HttpRideServer)
  storage/         SharedPreferences, files, Keystore (PrefsRideStore, FileTrackPointPacketQueue, PrefsSettingsStore,
                   PrefsContactStore)
  android/         Android components driving the domain (TrackingService: GPS, timers, notification; AndroidSmsSender)
ui/                Compose screens and MainActivity; ui/theme/ the brand theme (colours of track.css, Manrope font)
CaRouleApp.kt      wiring: the only place that creates adapters and plugs them into the ports
```

Dependency rules:
- `domain` imports only `domain`, the Kotlin/Java standard library, kotlinx.coroutines and kotlinx.serialization
  annotations. Never `android.*`, `androidx.*`, OkHttp, or `adapter`/`ui`.
- An adapter implements a port and is named after its technology and the port: `<Tech><Port>` (`HttpRideServer`,
  `FileTrackPointPacketQueue`, `PrefsRideStore`). Its DTOs and JSON details stay private to it.
- State lives in the domain: adapters drive the use cases and the UI observes their status; no state singleton
  shared between an adapter and the UI. The domain reports problems as types (`TrackingProblem`), the UI turns
  them into texts.
- `ui` uses `domain` and gets its objects from `CaRouleApp`. The only adapter it may touch is an Android entry
  point it has to start (`TrackingService.start/stop`).
- No new port without a need; no interface for a single class that is not a port.

Tests:
- `domain` is tested in plain JVM unit tests with in-memory fakes of the ports, declared in the test file.
- Each adapter has its own test where possible (MockWebServer for HTTP, a temp dir for files); this is where
  the JSON format of the API is checked.
- Test packages mirror the main ones.

Resources:
- No user-facing text in Kotlin: every text is in `res/values/strings.xml` (`<plurals>` for counts), read with
  `stringResource`/`pluralStringResource` in Compose or `getString`/`getQuantityString` elsewhere.
- Keys are `snake_case`, prefixed by where they are shown: `tracking_…`, `settings_…`, `notification_…`
  (`app_name` is the only exception). One key per place, even if the English text is the same elsewhere.
- Group keys by screen in the file under a comment; comment any `%s`/`%d` whose meaning is not obvious.
