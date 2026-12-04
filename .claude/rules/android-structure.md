---
paths:
  - "android/**"
---

# Android app structure (hexagonal)

Packages under `app.caroule`: one package per domain, each split the same way, plus `shared/`, `ui/` and the
wiring.

```
<domain>/          ride/, account/, contact/ or update/
  model/           immutable data classes
  port/            interfaces the domain needs from the outside (outbound ports)
  usecase/         an action triggered from outside (a screen, an inbound adapter), one class each, named
                   `<Action>UseCase`
  service/         business logic never called from outside: shared by several use cases, or reacting on its own
                   to the ride events
  adapter/
    inbound/       Android entry points that drive the use cases, with no logic of their own
    outbound/      implementations of the ports, flat

ride/              the ride and its tracking
  model/           TrackPoint, TrackPointPacket, RideType, RideInProgress, RideStatus (the ride in progress, its figures and
                   the problem to show, with its transitions: rideStarted, sent, rideEnded…), RideEvent
                   (RideStarted, RideEnded: what happened, delivered once to the objects that react to it), RideStats
  port/            RideApi, RideInProgressStore, LastRideTypeStore, TrackPointPacketQueue, AltitudeProvider
  usecase/         StartRide, ResumeRide, RecordTrackPoint, SendTrackPoints, StopRide, ReportRideProblem
  service/         TrackPointPacketSender (shared by sending and stopping), TrackPointSendSchedule (the first
                   accurate point at once, then every 30 s)
  adapter/inbound/ RideForegroundService (keeps the app alive during a ride, notification), GpsListener (records
                   the GPS positions from RideStarted to RideEnded)
  adapter/outbound/ HttpRideApi, SharedPreferencesRideInProgressStore, SharedPreferencesLastRideTypeStore,
                   FileTrackPointPacketQueue, BarometerAltitudeProvider
account/           Google sign-in and the account signed in on the phone
  model/           Account, User, SignInCheck (signed in, sign-in needed, server unreachable)
  port/            AccountApi, AccountStore
  usecase/         CheckSignIn, SignInWithGoogle
  adapter/outbound/ HttpAccountApi, SharedPreferencesAccountStore, AccountTokenInterceptor (adds the token to
                   the requests of every domain that need it)
contact/           the contacts and the SMS at start
  model/           Contact, SmsDelivery
  port/            ContactStore, SmsSender
  usecase/         AddContact, RemoveContact, NotifyContactsAtStart
  adapter/outbound/ SharedPreferencesContactStore, AndroidSmsSender
update/            the version of the app published by the server
  model/           AppVersion
  port/            AppVersionApi
  usecase/         CheckForUpdate
  adapter/outbound/ HttpAppVersionApi
shared/            what every domain needs, and nothing else
  port/            TokenRejectedException (the server refused the account's token)
  adapter/outbound/ CaRouleHttpClient (server URL, JSON, a 401 as TokenRejectedException, HttpException), used by
                   every HTTP adapter; AccountTokenNeeded marks the requests that need the token
ui/                Compose screens and MainActivity; ui/theme/ the brand theme (colours of track.css, Manrope font).
                   An inbound adapter too, kept apart by Android convention
CaRouleApp.kt      wiring: the only place that creates adapters and plugs them into the ports; it also creates
                   the objects shared by the use cases: the flows they publish (MutableStateFlow<RideStatus>,
                   MutableStateFlow<List<Contact>>, observed as StateFlows by the service and the screens; the
                   MutableSharedFlow<RideEvent>, collected by the objects that react to rides), the Mutex the ride
                   use cases hold while calling the server, and the single OkHttp client of the HTTP adapters
```

Dependency rules:
- Everything but `adapter/` (`model`, `port`, `usecase`, `service`: the domain logic) imports only the domain
  logic of the app, the Kotlin/Java standard library and kotlinx.coroutines. Never `android.*`, `androidx.*`,
  OkHttp, kotlinx.serialization, or an `adapter`/`ui` package.
- A domain depends on `shared/` and on as few other domains as possible, never both ways: today only `account/`
  reads the ride status (no server call during a ride; a refused token cleared on signing in again).
- No interface for a use case: the `…UseCase` classes are the inbound ports.
- An outbound adapter implements a port and is named after its technology and the port: `<Tech><Port>`
  (`HttpRideApi`, `FileTrackPointPacketQueue`, `SharedPreferencesRideInProgressStore`). Its DTOs and JSON details
  stay private to it.
- A domain model is never serialized as is: each adapter that reads or writes JSON (the API, a stored file) has
  its own private `@Serializable` DTOs, every field named with `@SerialName` (the JSON name of `docs/api.md`, the
  property a full name: `@SerialName("alt") val altitude`), and converts them to and from the models. A new field
  of the API therefore shows in the adapter's DTO, in `docs/api.md` and in the adapter's test with the exact JSON.
- State lives in the ports (the ride and its points in RideInProgressStore, the signed-in account in
  AccountStore) or in the published RideStatus, never in a use case: a use case keeps nothing between two calls. Inbound adapters
  drive the use cases and the UI observes the status. The domain reports problems as types (`RideProblem`), the
  UI turns them into texts.
- `ui` never touches a port: it calls the use cases and observes the flows they publish, all taken from
  `CaRouleApp`. The only adapter it may touch is an Android entry point it has to start
  (`RideForegroundService.start/stop`).
- No new port without a need; no interface for a single class that is not a port.

Tests:
- The domain logic is tested in plain JVM unit tests with in-memory fakes of the ports, declared in the test file, or in
  a shared file of the test package when several tests use them (`TrackingTestWiring` for the ride, `AccountFakes` for the account).
- Each adapter has its own test where possible (MockWebServer for HTTP, a temp dir for files); this is where
  the JSON format of the API is checked.
- Test packages mirror the main ones.

Resources:
- No user-facing text in Kotlin: every text is in `res/values/strings.xml` (`<plurals>` for counts), read with
  `stringResource`/`pluralStringResource` in Compose or `getString`/`getQuantityString` elsewhere.
- Keys are `snake_case`, prefixed by where they are shown: `tracking_…`, `signin_…`, `notification_…`
  (`app_name` is the only exception). One key per place, even if the English text is the same elsewhere.
- Group keys by screen in the file under a comment; comment any `%s`/`%d` whose meaning is not obvious.
