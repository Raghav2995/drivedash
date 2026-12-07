@file:OptIn(ExperimentalMaterial3Api::class)
package com.drivedash.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.drivedash.data.LocationProvider
import com.drivedash.domain.*
import com.drivedash.util.*
import com.drivedash.widget.DriveDashWidgetReceiver

@Composable
fun VehicleScreen(s: AppState, onBack: () -> Unit, edit: () -> Unit) = Page("Vehicle", onBack) {
    val v = s.vehicle
    item {
        AppCard {
            if (v == null) Text("No vehicle configured") else {
                Text(v.title, style = MaterialTheme.typography.titleLarge)
                InfoRow("Brand / model", "${v.brand} ${v.model}")
                InfoRow("Year", v.year.toString()); InfoRow("Fuel", v.fuel.label)
                InfoRow("Engine", v.engine ?: "—"); InfoRow("Transmission", v.transmission ?: "—")
                InfoRow("Your average", v.userEfficiency?.let { "${fmtEff(it)} ${v.fuel.unit}" } ?: "—")
                InfoRow("Claimed", v.claimedEfficiency?.let { "${fmtEff(it)} ${v.fuel.unit}" } ?: "—")
            }
        }
    }
    item { Button(edit, Modifier.fillMaxWidth()) { Text("Edit vehicle") } }
}

@Composable
fun PricesScreen(s: AppState, onBack: () -> Unit, onSave: (Map<FuelType, Double>) -> Unit) {
    val keys = listOf(FuelType.PETROL, FuelType.DIESEL, FuelType.CNG, FuelType.LPG, FuelType.ELECTRIC)
    val fields = remember { mutableStateMapOf<FuelType, String>().apply { keys.forEach { put(it, s.prices[it.name]?.value?.toString() ?: "") } } }
    val ctx = LocalContext.current
    Page("Fuel prices", onBack) {
        item { Note("No reliable free live price API exists for India, so prices are set by you. Enter your local pump / tariff price; the last-updated date is stored and shown.") }
        items(keys.size) { i ->
            val k = keys[i]
            OutlinedTextField(fields[k] ?: "", { fields[k] = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("${k.label} (${k.priceUnit})") },
                supportingText = { Text(s.prices[k.name]?.let { "Last updated ${fmtAgo(it.updated)}" } ?: "Not set") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        }
        item {
            Button({
                val m = fields.mapNotNull { (k, t) -> t.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }?.let { k to it } }.toMap()
                onSave(m); Toast.makeText(ctx, "Saved", Toast.LENGTH_SHORT).show()
            }, Modifier.fillMaxWidth()) { Text("Save prices") }
        }
    }
}

@Composable
fun EfficiencyScreen(s: AppState, onBack: () -> Unit) = Page("Vehicle efficiency", onBack) {
    val t = s.snapshot.trip; val v = s.vehicle
    item {
        AppCard {
            Label("Predicted for the current trip")
            if (t == null || v == null) Text("No prediction yet.") else {
                Text("${fmtEff(t.predictedEff)} ${v.fuel.unit}", style = MaterialTheme.typography.displayMedium)
                InfoRow("Baseline used", "${fmtEff(t.baselineEff)} ${v.fuel.unit}")
                InfoRow("Baseline source", t.baselineKind)
                InfoRow("Manufacturer claimed", v.claimedEfficiency?.let { "${fmtEff(it)} ${v.fuel.unit}" } ?: "Not provided")
                InfoRow("Average trip speed", "${t.avgSpeedKmh.toInt()} km/h")
                s.snapshot.route?.let { InfoRow("Traffic delay", "${(it.durationMin - it.staticMin).coerceAtLeast(0.0).toInt()} min (${it.traffic.label})") }
            }
        }
    }
    item {
        AppCard {
            Label("How this is estimated")
            Note("This is a prediction, not a measurement. Your baseline mileage is scaled by the trip's average speed, a stop-and-go penalty from the traffic delay, and a cold-start penalty on short petrol/diesel trips; hybrids and EVs are damped for regenerative braking. Traffic data alone cannot determine real consumption — gradients, load, AC, driving style and tyre pressure all matter.")
        }
    }
}

@Composable
fun CostScreen(s: AppState, onBack: () -> Unit, openPrices: () -> Unit) = Page("Trip cost", onBack) {
    val t = s.snapshot.trip; val r = s.snapshot.route; val v = s.vehicle
    item {
        AppCard {
            Label("Estimated cost of this journey")
            if (t == null || r == null || v == null) Text("No trip estimate yet.") else {
                Text(t.cost?.let(::fmtRupees) ?: "Price not set", style = MaterialTheme.typography.displayMedium)
                InfoRow("Distance", fmtKm(r.distanceKm))
                InfoRow("Predicted mileage", "${fmtEff(t.predictedEff)} ${v.fuel.unit}")
                InfoRow("${v.fuel.consumptionUnit} needed", fmtAmount(t.consumption))
                InfoRow("Price", t.priceUsed?.let { "${fmtAmount(it)} ${v.fuel.priceUnit}" } ?: "Not set")
                t.priceUpdated?.let {
                    InfoRow("Price updated", fmtAgo(it))
                    if (System.currentTimeMillis() - it > 30L * 86_400_000) Note("This price is over 30 days old — consider updating it.")
                }
                Note("Cost = distance ÷ predicted mileage × price. Trip cost only, not total vehicle spend.")
            }
        }
    }
    item { OutlinedButton(openPrices, Modifier.fillMaxWidth()) { Text("Update fuel price") } }
}

@Composable
fun WeatherScreen(s: AppState, onBack: () -> Unit) = Page("Weather", onBack) {
    val w = s.snapshot.weather
    item {
        AppCard {
            if (w == null) Text("No weather data yet.") else {
                Text("${w.emoji} ${w.tempC.toInt()}°C", style = MaterialTheme.typography.displayMedium)
                Text(w.label, style = MaterialTheme.typography.titleLarge)
                InfoRow("Humidity", "${w.humidity}%"); InfoRow("Wind", "${w.windKmh.toInt()} km/h")
                InfoRow("Rain probability", w.rainPct?.let { "$it%" } ?: "n/a")
                Note("Updated ${fmtAgo(w.fetchedAt)} · Data: Open-Meteo.com")
            }
        }
    }
    item {
        val ctx = LocalContext.current
        OutlinedButton({
            if (!Launchers.openWeather(ctx)) Toast.makeText(ctx, "No weather app found on this device", Toast.LENGTH_SHORT).show()
        }, Modifier.fillMaxWidth()) { Text("Open device weather app") }
    }
}

@Composable
fun WidgetScreen(s: AppState, onBack: () -> Unit, setEta: (Boolean) -> Unit) = Page("Widget", onBack) {
    item {
        val ctx = LocalContext.current
        var bg by remember { mutableStateOf(LocationProvider.hasBackground(ctx)) }
        val bgLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { bg = it }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AppCard {
                Label("Add to home screen")
                Note("Long-press your home screen → Widgets → DriveDash (4×2). Each of the four sections opens its own destination.")
                Spacer(Modifier.height(8.dp))
                Button({
                    val mgr = AppWidgetManager.getInstance(ctx)
                    if (mgr.isRequestPinAppWidgetSupported)
                        mgr.requestPinAppWidget(ComponentName(ctx, DriveDashWidgetReceiver::class.java), null, null)
                    else Toast.makeText(ctx, "Your launcher doesn't support pinning – add it from the widget picker", Toast.LENGTH_LONG).show()
                }) { Text("Add widget") }
            }
            AppCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) { Text("Show ETA clock time"); Note("Off shows the usual (no-traffic) duration instead.") }
                    Switch(s.settings.showEta, setEta)
                }
            }
            AppCard {
                Label("Background updates")
                Note("The widget refreshes about every 15 minutes via WorkManager (Android doesn't allow reliable 10-minute background tasks, and Doze or battery saver can delay it). Opening the app also refreshes immediately.")
                Spacer(Modifier.height(8.dp))
                Note(if (bg) "Background location is allowed, so the widget can update from your current position while the app is closed."
                     else "Without \"Allow all the time\" location, background refreshes can only use your last known position; the widget still updates when you open the app. This permission is optional.")
                if (!bg) Button({
                    if (Build.VERSION.SDK_INT >= 30) ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
                    else bgLauncher.launch(android.Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                }) { Text("Allow background location") }
            }
        }
    }
}

@Composable
fun SourcesScreen(onBack: () -> Unit) = Page("Data sources", onBack) {
    val rows = listOf(
        "Traffic, routes" to "TomTom Routing API (live traffic; also returns the no-traffic time used for the delay ratio).",
        "Place search" to "TomTom Search API. Navigation itself opens in the Google Maps app (no key needed).",
        "Weather" to "Open-Meteo.com (free tier is for non-commercial use; a commercial plan or another provider is required for a commercial release).",
        "Vehicle list" to "Bundled starter list of brands, models and approximate years. It contains no mileage figures; you supply them. Verify before relying on it.",
        "Mileage" to "Your own average (highest priority) → a sourced real-world figure if one is added → claimed × 0.85 (clearly labelled). Claimed is never shown as real-world.",
        "Vehicle photo" to "Wikipedia page thumbnail (best effort, may be missing or imprecise; images carry their own licences). A placeholder is used otherwise.",
        "Fuel prices" to "Entered by you. No dependable free live price API exists for India. Last-updated date is stored.",
    )
    items(rows.size) { i -> AppCard { Label(rows[i].first); Text(rows[i].second) } }
}

@Composable
fun AboutScreen(onBack: () -> Unit) = Page("About", onBack) {
    item {
        AppCard {
            Text("DriveDash 1.0.0", style = MaterialTheme.typography.titleLarge)
            Note("Mileage and cost figures are estimates for planning only. Traffic and weather come from third-party services and can be wrong or delayed. Don't operate your phone while driving.")
        }
    }
}
