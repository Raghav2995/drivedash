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
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.drivedash.data.LocationProvider
import com.drivedash.domain.*
import com.drivedash.util.*
import com.drivedash.widget.DriveDashWidgetReceiver

@Composable
fun VehicleScreen(s: AppState, onBack: () -> Unit, edit: () -> Unit, retryPhoto: () -> Unit) = Page("Vehicle", onBack) {
    val v = s.vehicle
    var imageFailed by remember(v?.imageUrl) { mutableStateOf(false) }
    var autoRetryUsed by remember(v?.brand, v?.model) { mutableStateOf(false) }
    if (v?.imageUrl != null && !imageFailed) {
        AsyncImage(
            model = v.imageUrl,
            contentDescription = v.title,
            modifier = Modifier.fillMaxWidth().height(210.dp).clip(RoundedCornerShape(20.dp)),
            contentScale = ContentScale.Crop,
            onError = {
                imageFailed = true
                if (!autoRetryUsed) {
                    autoRetryUsed = true
                    retryPhoto()
                }
            },
        )
    } else if (v != null) {
        AppCard {
            Text(
                if (imageFailed) "The saved photo could not be loaded" else "No matching car photo has been found yet",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
    AppCard {
        if (v == null) Text("No vehicle configured") else {
            Text(v.title, style = MaterialTheme.typography.titleLarge)
            InfoRow("Brand / model", "${v.brand} ${v.model}")
            InfoRow("Year", v.year.toString()); InfoRow("Fuel", v.fuel.label)
            InfoRow("Engine", v.engine ?: "—"); InfoRow("Transmission", v.transmission ?: "—")
            InfoRow("Peak-traffic mileage", v.peakTrafficEfficiency?.let { "${fmtEff(it)} ${v.fuel.unit}" } ?: "—")
            InfoRow("Best mileage", v.bestEfficiency?.let { "${fmtEff(it)} ${v.fuel.unit}" } ?: "—")
            InfoRow("Factory ARAI", v.claimedEfficiency?.let { "${fmtEff(it)} ${v.fuel.unit}" } ?: "—")
            if (v.fuel == FuelType.PETROL || v.fuel == FuelType.HYBRID_PETROL) InfoRow("Ethanol blend", "E${v.ethanolBlendPercent.toInt()}")
            InfoRow("Online reference", v.realWorldEfficiency?.let { "${fmtEff(it)} ${v.fuel.unit}" } ?: "Not available")
            v.source?.let { InfoRow("Reference source", it) }
            InfoRow("Photo source", v.imageSource ?: "No photo loaded")
        }
    }
    OutlinedButton(retryPhoto, Modifier.fillMaxWidth()) { Text("Find another car photo") }
    Button(edit, Modifier.fillMaxWidth()) { Text("Edit vehicle") }
}

@Composable
fun PricesScreen(s: AppState, onBack: () -> Unit, onSave: (Map<FuelType, Double>) -> Unit, onRefreshLive: () -> Unit) {
    val keys = listOf(FuelType.PETROL, FuelType.DIESEL, FuelType.CNG, FuelType.LPG, FuelType.ELECTRIC)
    val fields = remember(s.prices, s.livePrices) {
        mutableStateMapOf<FuelType, String>().apply { keys.forEach { put(it, (s.prices[it.name]?.value ?: s.livePrices[it.name]?.value)?.toString() ?: "") } }
    }
    val ctx = LocalContext.current
    Page("Fuel prices", onBack) {
        AppCard {
            Label("Live fuel prices")
            Note("Petrol and diesel prices are fetched for your city when available. If unavailable, Delhi prices are shown as a fallback. Other fuels and tariffs can be added below as optional manual prices.")
            Text(s.livePriceCity ?: s.snapshot.locName ?: "No live city price loaded", style = MaterialTheme.typography.titleMedium)
            if (s.livePriceRefreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
            s.livePriceStatus?.let { Note(it) }
            keys.take(2).forEach { fuel ->
                val price = s.livePrices[fuel.name]
                InfoRow(fuel.label, price?.let { "${fmtAmount(it.value)} ${fuel.priceUnit}" } ?: "Unavailable")
                if (price != null) Note("${price.source} · updated ${fmtAgo(price.updated)}")
            }
            Spacer(Modifier.height(6.dp))
            OutlinedButton(onRefreshLive, Modifier.fillMaxWidth(), enabled = !s.livePriceRefreshing) {
                Text(if (s.livePriceRefreshing) "Refreshing…" else "Refresh live prices")
            }
        }
        Note("Manual prices are optional. Saved manual prices take priority. “Use live prices” clears overrides and shows the latest fetched values in these fields; save them to make a manual override.")
        keys.forEach { k ->
            OutlinedTextField(fields[k] ?: "", { fields[k] = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("${k.label} (${k.priceUnit})") },
                supportingText = { Text(s.prices[k.name]?.let { "Manual override · updated ${fmtAgo(it.updated)}" } ?: "Optional · live price used when available") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({
                val m = fields.mapNotNull { (k, t) ->
                    t.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }?.let { k to it }
                }.toMap()
                onSave(m)
                Toast.makeText(ctx, "Manual prices saved", Toast.LENGTH_SHORT).show()
            }, Modifier.fillMaxWidth()) { Text("Save manual prices") }
            OutlinedButton({
                onSave(emptyMap())
                Toast.makeText(ctx, "Using live prices where available", Toast.LENGTH_SHORT).show()
            }, Modifier.fillMaxWidth(), enabled = s.livePrices.isNotEmpty()) { Text("Use live prices") }
        }
    }
}

@Composable
fun EfficiencyScreen(s: AppState, onBack: () -> Unit) = Page("Vehicle efficiency", onBack) {
    val t = s.snapshot.trip; val v = s.vehicle
    AppCard {
        Label("Predicted for the current trip")
        if (t == null || v == null) Text("No prediction yet.") else {
            Text("${fmtEff(t.predictedEff)} ${v.fuel.unit}", style = MaterialTheme.typography.displayMedium)
            t.effLow?.let { lo -> InfoRow("Likely range", "${fmtEff(lo)}–${fmtEff(t.effHigh ?: lo)} ${v.fuel.unit}") }
            InfoRow("Baseline used", "${fmtEff(t.baselineEff)} ${v.fuel.unit}")
            InfoRow("Baseline source", t.baselineKind)
            InfoRow("Route adjustment", "${(100.0 * t.predictedEff / t.baselineEff).toInt()}% of baseline")
            InfoRow("Manufacturer claimed", v.claimedEfficiency?.let { "${fmtEff(it)} ${v.fuel.unit}" } ?: "Not provided")
            InfoRow("Average trip speed", "${t.avgSpeedKmh.toInt()} km/h")
            s.snapshot.route?.let { InfoRow("Traffic delay", "${(it.durationMin - it.staticMin).coerceAtLeast(0.0).toInt()} min (${it.traffic.label})") }
        }
    }
    AppCard {
        Label("How this is estimated")
            Note("This is an estimate, not a live measurement from the engine. DriveDash models fuel burnt while moving, fuel burnt while crawling or idling in traffic, and the cost of each stop-start, using this route's speed and TomTom's traffic delay. It is anchored to your own data: tank-to-tank mileage from your fill-up log first, then your peak-traffic and best readings, then your saved average or a reference figure. AC, hills, load, driving style and tyre pressure still matter.")
        if (FuelLog.measured(s.fillUps) == null) Note("Tip: log two full-tank fill-ups (Dashboard → Fill-up log) to calibrate predictions to your car. This is the biggest single accuracy gain.")
    }
}

@Composable
fun CostScreen(s: AppState, onBack: () -> Unit, openPrices: () -> Unit) = Page("Trip cost", onBack) {
    val t = s.snapshot.trip; val r = s.snapshot.route; val v = s.vehicle
    AppCard {
        Label("Estimated cost of this journey")
        if (t == null || r == null || v == null) Text("No trip estimate yet.") else {
            Text(t.cost?.let(::fmtRupees) ?: "Price not set", style = MaterialTheme.typography.displayMedium)
            InfoRow("Distance", fmtKm(r.distanceKm))
            InfoRow("Predicted mileage", "${fmtEff(t.predictedEff)} ${v.fuel.unit}")
            InfoRow("${v.fuel.consumptionUnit} needed", fmtAmount(t.consumption))
            InfoRow("Price", t.priceUsed?.let { "${fmtAmount(it)} ${v.fuel.priceUnit}" } ?: "Not set")
            t.priceSource?.let { InfoRow("Price source", it) }
            t.priceUpdated?.let {
                InfoRow("Price updated", fmtAgo(it))
                if (System.currentTimeMillis() - it > 30L * 86_400_000) Note("This price is over 30 days old — consider updating it.")
            }
            Note("Cost = distance ÷ predicted mileage × price. Trip cost only, not total vehicle spend.")
        }
    }
    OutlinedButton(openPrices, Modifier.fillMaxWidth()) { Text("Update fuel price") }
}

@Composable
fun WeatherScreen(s: AppState, onBack: () -> Unit) = Page("Weather", onBack) {
    val w = s.snapshot.weather
    AppCard {
        if (w == null) Text("No weather data yet.") else {
            Text("${w.emoji} ${w.tempC.toInt()}°C", style = MaterialTheme.typography.displayMedium)
            Text(w.label, style = MaterialTheme.typography.titleLarge)
            InfoRow("Humidity", "${w.humidity}%"); InfoRow("Wind", "${w.windKmh.toInt()} km/h")
            InfoRow("Rain probability", w.rainPct?.let { "$it%" } ?: "n/a")
            Note("Updated ${fmtAgo(w.fetchedAt)} · Data: Open-Meteo.com")
        }
    }
    val ctx = LocalContext.current
    OutlinedButton({
        if (!Launchers.openWeather(ctx)) Toast.makeText(ctx, "No weather app found on this device", Toast.LENGTH_SHORT).show()
    }, Modifier.fillMaxWidth()) { Text("Open device weather app") }
}

@Composable
fun WidgetScreen(s: AppState, onBack: () -> Unit, setEta: (Boolean) -> Unit) = Page("Widget", onBack) {
    val ctx = LocalContext.current
    var bg by remember { mutableStateOf(LocationProvider.hasBackground(ctx)) }
    val bgLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { bg = it }
    AppCard {
        Label("Add to home screen")
        Note("Long-press your home screen → Widgets → DriveDash (2×2 tiles). The refresh icon updates the widget on demand; each tile opens its own destination.")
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

@Composable
fun AppearanceScreen(
    s: AppState,
    onBack: () -> Unit,
    setMode: (ThemeMode) -> Unit,
    setPalette: (ThemePalette) -> Unit,
    setWidgetStyle: (WidgetStyle) -> Unit,
) = Page("Appearance", onBack) {
    AppCard {
        Label("Light and dark mode")
        Note("Automatic follows your device appearance and switches when your system changes between light and dark.")
        listOf(ThemeMode.SYSTEM to "Automatic", ThemeMode.LIGHT to "Light", ThemeMode.DARK to "Dark").forEach { (mode, label) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(label, modifier = Modifier.weight(1f))
                RadioButton(selected = s.settings.themeMode == mode, onClick = { setMode(mode) })
            }
        }
    }
    AppCard {
        Label("Color palette")
        Note("Each preset pairs two accent colors and is adjusted for both light and dark mode.")
        listOf(
            ThemePalette.OCEAN to ("Ocean" to (Color(0xFF007BA2) to Color(0xFF16A77C))),
            ThemePalette.EMBER to ("Ember" to (Color(0xFFC66A16) to Color(0xFFC34D65))),
        ).forEach { (palette, namedColors) ->
            val (label, colors) = namedColors
            FilterChip(
                selected = s.settings.palette == palette,
                onClick = { setPalette(palette) },
                label = { Text(label) },
                leadingIcon = {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(Modifier.size(14.dp).clip(CircleShape).background(colors.first))
                        Box(Modifier.size(14.dp).clip(CircleShape).background(colors.second))
                    }
                },
            )
        }
    }
    AppCard {
        Label("Widget style")
        Note("Choose how the home-screen widget looks. The data and tap targets are the same in both styles; Minimal also follows your palette and light/dark choice.")
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            WidgetStyle.entries.forEach { style ->
                WidgetStyleOption(style, s.settings.widgetStyle == style) { setWidgetStyle(style) }
            }
        }
    }
}

@Composable
fun SourcesScreen(onBack: () -> Unit) = Page("Data sources", onBack) {
    val rows = listOf(
        "Traffic, routes" to "TomTom Routing API traffic-aware travelTimeInSeconds is used for ETA. Routes are refreshed on manual refresh and cached for up to 3 minutes while the app is active; widget background updates are about every 15 minutes and Android may delay them. ETA can differ from Google Maps because route choice, traffic coverage and update timing differ.",
        "Place search" to "TomTom Search API. Navigation itself opens in the Google Maps app (no key needed).",
        "Weather" to "Open-Meteo.com (free tier is for non-commercial use; a commercial plan or another provider is required for a commercial release).",
        "Vehicle list" to "Bundled starter list of brands, models and approximate years. It has no mileage figures; the optional public lookup can add a reference when the vehicle matches.",
        "Mileage" to "Predictions use an idle-burn + speed + stop-start model anchored to your fill-up log, or to your peak-traffic and best readings, or to your saved average. Optional ARAI input and an approximate ethanol-blend adjustment set the starting point when you have no personal data. FuelEconomy.gov provides US owner reports or EPA ratings when an exact match exists; other vehicles use the wizard inputs.",
        "Vehicle photo" to "Wikipedia and Wikimedia Commons thumbnails are fetched through Coil. Results are best effort; use Find another car photo in Vehicle settings to retry with a different Commons image.",
        "Fuel prices" to "Live city petrol/diesel: API Mitra with an optional API key; PPAC-sourced fallback for Delhi, Mumbai, Chennai and Kolkata. Manual fuel prices are optional overrides. Other fuels may need a local tariff.",
    )
    rows.forEach { (title, description) -> AppCard { Label(title); Text(description) } }
}

@Composable
fun AboutScreen(onBack: () -> Unit) = Page("About", onBack) {
    AppCard {
        Text("DriveDash 1.0.0", style = MaterialTheme.typography.titleLarge)
        Note("Mileage and cost figures are estimates for planning only. Traffic and weather come from third-party services and can be wrong or delayed. Don't operate your phone while driving.")
    }
}
