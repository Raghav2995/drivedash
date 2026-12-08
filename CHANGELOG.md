# Changelog

All notable changes to DriveDash are documented here.
Format based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [Unreleased]

### Added
- **Minimal widget style.** A second widget design, selectable in *Appearance → Widget style* (Classic stays the default).
  One flat surface with a large commute time, a thin bar showing the share of the trip lost to traffic, and three quiet
  stats (mileage, trip cost, weather) separated by whitespace. Uses a single accent colour from the chosen palette,
  follows the forced light/dark mode when one is set, has a compact layout under 180 dp tall, and keeps the same four tap
  targets and refresh button as Classic. Includes preview thumbnails in the settings screen.
- **Fill-up log** (Dashboard → Fill-up log). Log odometer + amount at full-tank fill-ups; DriveDash computes your real
  tank-to-tank mileage (latest six intervals, volume-weighted, typo-guarded, part-fills supported) and calibrates predictions
  to it. Fill-ups are cleared automatically if you switch to a different vehicle.
- **Likely range** next to the predicted mileage (dashboard and efficiency page). The range is tighter when calibrated to
  fill-ups, wider when only a reference or ARAI-derived figure is available.
- `FuelModel`: new consumption model for ICE, CNG/LPG, hybrid and electric vehicles (see *Changed*).
- Unit tests for the model, the fill-up maths and engine-size parsing.

### Changed
- **Fuel-economy prediction rewritten.** Replaced the speed-curve multiplier with a per-km model of
  idle burn ÷ speed + rolling cost + aerodynamic drag + cost per stop-start + cold start, so crawling traffic is penalised the
  way it is in reality. Stops per km come from TomTom's delay ratio. Hybrids burn less at a standstill and recover energy when
  braking; EVs use kWh with regeneration. Idle burn scales with engine size when it can be read from the "Engine" field.
- Anchoring order is now: measured fill-ups → peak-traffic + best readings (these now *fit* the idle-burn and per-km terms
  instead of being interpolated) → saved average / reference → ARAI × 0.85.
- Efficiency page explains the model and nudges you to log fill-ups when none exist.
- Changing the colour palette or light/dark mode now also refreshes the widget so the Minimal style follows it.

### Notes
- The model's constants (idle burn per litre of engine, aero and stop-start terms, reference conditions) are engineering
  assumptions, not measurements. Accuracy should be judged against your own tank-to-tank numbers; expect the first
  predictions before any fill-up data to remain approximate.
- Saved data is backward compatible: all new fields have defaults, so existing installs keep their settings and vehicle.
