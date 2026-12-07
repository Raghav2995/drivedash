# DriveDash

Native Android (Kotlin, Jetpack Compose, Material 3, Jetpack Glance) commute dashboard + 2×2 tile home-screen widget:
traffic-aware (TomTom) travel time to the *relevant* destination (Home/Work), predicted mileage, estimated trip cost (₹) and weather.

> **Status:** `:app:compileDebugKotlin` succeeds. The app has not been run on a device or emulator; unit tests were not run for these changes.

## Setup
1. Install Android Studio (latest stable). Open this folder and let Gradle sync.
2. Create a free TomTom developer account (no credit card), copy your API key from the dashboard and make sure Routing and Search are enabled.
   Free quota: 2,500 non-tile requests/day (shared by routing and search). Over the cap, requests return 429 and the app shows cached data.
3. Copy `local.properties.example` to `local.properties` and set `TOMTOM_API_KEY=...`.
4. API Mitra city prices work without a key under its current free endpoint limits; `APIMITRA_API_KEY` is optional if your provider account requires it. A PPAC-sourced fallback covers four metros.
5. (Optional) restrict/rotate API keys in their provider dashboards if offered.
6. Run on a device/emulator (API 26+). First launch → vehicle wizard → grant location → Locations: set Home & Work.
7. Long-press home screen → Widgets → DriveDash (or Dashboard → Widget → Add widget).

Release: `./gradlew assembleRelease` with your own signing config. Tests: `./gradlew test`.

### Key security
Keys in an APK can be extracted. For a public release, run a small backend proxy and set `TOMTOM_BASE_URL` (leave `TOMTOM_API_KEY` empty so no key ships in the app).
Turn-by-turn navigation opens the Google Maps *app* via an intent; no Google API key is used anywhere.

## How it works
- `domain/` – `HomeWorkResolver` (1 km zones, +150 m exit buffer, 500 m flip margin, GPS accuracy gate, persisted last destination),
  `FuelEconomyPredictor` (speed curve + stop-and-go + cold-start, hybrid/EV damping), `FuelCostCalculator`.
- `data/` – DataStore state (`Prefs`), Retrofit APIs (TomTom routing/search, Open-Meteo, Wikipedia, FuelEconomy.gov, fuel prices), `RefreshEngine` (single refresh pipeline), `LocationProvider`.
- `work/` – WorkManager periodic (15 min, network constraint) + one-time refresh.
- `widget/` – Glance widget; four high-contrast tiles in a 2×2 layout, each with a distinct destination, plus a refresh button that shows an animated progress spinner while updating. Maps and weather taps go through `LaunchActivity`, which decides at *tap time*
  (latest Home/Work destination; installed weather app via `CATEGORY_APP_WEATHER` then known packages, else in-app weather page).
- `ui/` – Compose screens (wizard, dashboard, places + map picker, vehicle, prices, efficiency, cost, weather, widget, sources, about).
- Appearance follows the device schedule by default, with Light and Dark overrides and Ocean/Ember two-color palettes in Appearance settings.

### Cost control for Google APIs
Route reuse for 8 min if you moved < 300 m, debounced autocomplete, no calls when offline/unconfigured,
429 handling with cached fallback. The map picker was removed (use current location or address search).

## Honest limitations / decisions
- **10-minute refresh is not achievable reliably.** WorkManager minimum is 15 min; Doze can delay it. Opening the app refreshes immediately.
  Background location is optional; without it, background runs use the last known fix.
- **Vehicle database:** `assets/vehicles.json` contains brands/models/approx. years only, not mileage figures. Setup does not require mileage: it tries [FuelEconomy.gov's voluntary My MPG owner reports](https://www.fueleconomy.gov/feg/ws/index.shtml), then a discounted official EPA rating where available. That database is US-focused and sparse for India-market models. Personal and claimed values are optional haptic sliders with 0.5-unit snap points. If neither the online lookup nor a slider has data, the baseline remains unset rather than guessed; claimed and EPA ratings are discounted ×0.85 and labelled.
- **Vehicle photo:** best-effort Wikipedia summary and image-search thumbnail via Coil's network image loader; a car icon appears if no image loads.
- **Fuel prices:** live petrol/diesel where available. [API Mitra](https://docs.apimitra.in/fuel/overview/) provides city coverage; its current fuel endpoint works without a key. A [PPAC-sourced fallback](https://india-petroleum-api.vercel.app/docs) covers Delhi, Mumbai, Chennai and Kolkata. Users can optionally override prices; other fuels may require local tariffs. Hybrids use petrol/diesel price; EV uses ₹/kWh and km/kWh. CNG uses ₹/kg and km/kg.
- **Trip economy:** the widget estimates the trip value from the chosen baseline and adjusts it for route speed, traffic delay and trip length. It cannot measure actual engine consumption without vehicle telemetry such as OBD data.
- **Weather:** Open-Meteo free tier is non-commercial; switch provider for a commercial release.
- **Room** is not used: all persisted data is one small JSON document in DataStore, which keeps updates atomic between app and worker.
- Prediction curve values are assumptions to calibrate against real trips; output is labelled "predicted".
- Play Store: background location needs a justified declaration; the app works without it.

## Manual test checklist
Permission denied / GPS off / airplane mode / missing API key / 429 / dark & light / small & large launcher grid / battery saver / device reboot (WorkManager persists).
