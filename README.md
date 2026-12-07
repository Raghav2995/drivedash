# DriveDash

Native Android (Kotlin, Jetpack Compose, Material 3, Jetpack Glance) commute dashboard + 4×2 home-screen widget:
traffic-aware (TomTom) travel time to the *relevant* destination (Home/Work), predicted mileage, estimated trip cost (₹) and weather.

> **Status:** written without access to an Android SDK or network, so it has **not been compiled or run**.
> Expect to fix a few compile errors / bump library versions on first sync. Unit tests for the Home/Work logic,
> prediction and cost maths are in `app/src/test`.

## Setup
1. Install Android Studio (latest stable). Open this folder → let it sync (it will generate the Gradle wrapper).
2. Create a free TomTom developer account (no credit card), copy your API key from the dashboard and make sure Routing and Search are enabled.
   Free quota: 2,500 non-tile requests/day (shared by routing and search). Over the cap, requests return 429 and the app shows cached data.
3. Copy `local.properties.example` to `local.properties` and set `TOMTOM_API_KEY=...`
4. (Optional) restrict/rotate the key in the TomTom dashboard if offered.
5. Run on a device/emulator (API 26+). First launch → vehicle wizard → grant location → Locations: set Home & Work.
6. Long-press home screen → Widgets → DriveDash (or Dashboard → Widget → Add widget).

Release: `./gradlew assembleRelease` with your own signing config. Tests: `./gradlew test`.

### Key security
Keys in an APK can be extracted. For a public release, run a small backend proxy and set `TOMTOM_BASE_URL` (leave `TOMTOM_API_KEY` empty so no key ships in the app).
Turn-by-turn navigation opens the Google Maps *app* via an intent; no Google API key is used anywhere.

## How it works
- `domain/` – `HomeWorkResolver` (1 km zones, +150 m exit buffer, 500 m flip margin, GPS accuracy gate, persisted last destination),
  `FuelEconomyPredictor` (speed curve + stop-and-go + cold-start, hybrid/EV damping), `FuelCostCalculator`.
- `data/` – DataStore state (`Prefs`), Retrofit APIs (TomTom routing/search, Open-Meteo, Wikipedia), `RefreshEngine` (single refresh pipeline), `LocationProvider`.
- `work/` – WorkManager periodic (15 min, network constraint) + one-time refresh.
- `widget/` – Glance widget; four tiles with distinct deep links. Maps and weather taps go through `LaunchActivity`, which decides at *tap time*
  (latest Home/Work destination; installed weather app via `CATEGORY_APP_WEATHER` then known packages, else in-app weather page).
- `ui/` – Compose screens (wizard, dashboard, places + map picker, vehicle, prices, efficiency, cost, weather, widget, sources, about).

### Cost control for Google APIs
Route reuse for 8 min if you moved < 300 m, debounced autocomplete, no calls when offline/unconfigured,
429 handling with cached fallback. The map picker was removed (use current location or address search).

## Honest limitations / decisions
- **10-minute refresh is not achievable reliably.** WorkManager minimum is 15 min; Doze can delay it. Opening the app refreshes immediately.
  Background location is optional; without it, background runs use the last known fix.
- **Vehicle database:** `assets/vehicles.json` is a *starter list* of brands/models/approx. years only, with **no mileage figures**; I did not
  want to invent specs. Users enter their own average (and optionally the claimed figure). Claimed values are discounted ×0.85 and always labelled.
  To add sourced real-world data, extend `Vehicle.realWorldEfficiency` entries with a `source`.
- **Vehicle photo:** best-effort Wikipedia thumbnail; may be missing/imprecise.
- **Fuel prices:** manual (with last-updated date); no reliable free live API for India. Hybrids use petrol/diesel price; EV uses ₹/kWh and km/kWh. CNG uses ₹/kg and km/kg.
- **Weather:** Open-Meteo free tier is non-commercial; switch provider for a commercial release.
- **Room** is not used: all persisted data is one small JSON document in DataStore, which keeps updates atomic between app and worker.
- Prediction curve values are assumptions to calibrate against real trips; output is labelled "predicted".
- Play Store: background location needs a justified declaration; the app works without it.

## Manual test checklist
Permission denied / GPS off / airplane mode / missing API key / 429 / dark & light / small & large launcher grid / battery saver / device reboot (WorkManager persists).
