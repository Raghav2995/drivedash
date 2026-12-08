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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Traffic
import androidx.compose.material.icons.filled.Route
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
fun EfficiencyScreen(s: AppState, onBack: () -> Unit) = Page("Vehicle Efficiency", onBack) {
    val trip = s.snapshot.trip
    val vehicle = s.vehicle
    if (trip == null || vehicle == null) {
        AppCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                    Icon(Icons.Filled.Speed, null, Modifier.padding(12.dp), tint = MaterialTheme.colorScheme.primary)
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Efficiency estimate", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("Add a vehicle and a destination to see its expected mileage.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        return@Page
    }

    val peak = vehicle.peakTrafficEfficiency?.takeIf { it > 0.0 } ?: (trip.baselineEff * .65)
    val claimed = vehicle.claimedEfficiency?.takeIf { it > peak }
        ?: vehicle.bestEfficiency?.takeIf { it > peak }
        ?: maxOf(trip.baselineEff, peak + .1)
    val score = ((trip.predictedEff - peak) / (claimed - peak).coerceAtLeast(.1)).coerceIn(0.0, 1.0)
    val red = Color(0xFFE64B4B)
    val yellow = Color(0xFFF1C453)
    val green = Color(0xFF32A875)
    val scoreColor = if (score < .5) lerp(red, yellow, (score * 2).toFloat())
        else lerp(yellow, green, ((score - .5) * 2).toFloat())
    val scoreLabel = when {
        score >= .85 -> "Excellent"
        score >= .65 -> "Good"
        score >= .35 -> "Average"
        else -> "Low"
    }
    val rangeText = if (trip.effLow != null && trip.effHigh != null)
        "${fmtEff(trip.effLow)}–${fmtEff(trip.effHigh)} ${vehicle.fuel.unit}"
    else "Unavailable"
    val route = s.snapshot.route
    val trafficDelay = route?.let { (it.durationMin - it.staticMin).coerceAtLeast(0.0).toInt() }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Box(
            Modifier.fillMaxWidth()
                .background(Brush.linearGradient(listOf(
                    MaterialTheme.colorScheme.primary.copy(alpha = .22f),
                    MaterialTheme.colorScheme.surfaceContainerHigh,
                    MaterialTheme.colorScheme.surfaceContainerLow,
                )))
                .padding(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Label("Vehicle efficiency")
                        Text(vehicle.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text("${vehicle.brand} · ${vehicle.year} · ${vehicle.fuel.label}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                        Icon(Icons.Filled.Speed, "Efficiency", Modifier.padding(13.dp).size(25.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("ESTIMATED MILEAGE", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(fmtEff(trip.predictedEff), style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.Bold, color = scoreColor)
                            Text(vehicle.fuel.unit, modifier = Modifier.padding(bottom = 9.dp), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Surface(shape = CircleShape, color = scoreColor.copy(alpha = .14f)) {
                        Text(scoreLabel, Modifier.padding(horizontal = 12.dp, vertical = 8.dp), color = scoreColor, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                }
                LinearProgressIndicator(
                    progress = { score.toFloat().coerceIn(.04f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape),
                    color = scoreColor,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Peak traffic", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = red)
                    VerticalDivider(Modifier.height(15.dp), thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    Text("Company claim", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = green, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                }
            }
        }
    }

    AppCard {
        Label("Trip snapshot")
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            EfficiencyMetricTile(Icons.Filled.Timeline, "LIKELY RANGE", rangeText, Modifier.weight(1f))
            EfficiencyMetricTile(Icons.Filled.Speed, "BASELINE", "${fmtEff(trip.baselineEff)} ${vehicle.fuel.unit}", Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            EfficiencyMetricTile(Icons.Filled.Traffic, "TRAFFIC DELAY", trafficDelay?.let { "$it min" } ?: "Unavailable", Modifier.weight(1f))
            EfficiencyMetricTile(Icons.Filled.Route, "ROUTE FACTOR", "${(100.0 * trip.predictedEff / trip.baselineEff.coerceAtLeast(.1)).toInt()}% of baseline", Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .55f))
        Spacer(Modifier.height(8.dp))
        InfoRow("Baseline source", trip.baselineKind)
        InfoRow("Average trip speed", "${trip.avgSpeedKmh.toInt()} km/h")
        InfoRow("Manufacturer claimed", vehicle.claimedEfficiency?.let { "${fmtEff(it)} ${vehicle.fuel.unit}" } ?: "Not provided")
        InfoRow("Fuel-stop count", route?.fuelStopsWithinFiveMinDetour?.toString() ?: "Unavailable")
    }

    AppCard {
        Label("How DriveDash estimates mileage")
        Spacer(Modifier.height(8.dp))
        Text(
            "This is a route-based estimate, not a live engine reading. DriveDash accounts for moving fuel use, crawling and idling in traffic, and stop-starts using this route’s speed and traffic delay.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "The estimate is anchored to your own data first: tank-to-tank fill-ups, then peak-traffic and best readings, followed by your saved average or a reference figure. Air conditioning, hills, load, driving style, and tyre pressure can still change real-world results.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    AppCard {
        val measured = FuelLog.measured(s.fillUps)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                Icon(Icons.Filled.LocalGasStation, null, Modifier.padding(9.dp).size(19.dp), tint = MaterialTheme.colorScheme.primary)
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(if (measured == null) "Improve your estimate" else "Your car is calibrated", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    if (measured == null) "Log two full-tank fill-ups to tune predictions to your car."
                    else "Recent fill-up data is being used to personalize this trip estimate.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun EfficiencyMetricTile(icon: ImageVector, label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(icon, null, Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary)
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2)
        }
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
