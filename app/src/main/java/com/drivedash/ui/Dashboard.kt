@file:OptIn(ExperimentalMaterial3Api::class)
package com.drivedash.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.drivedash.data.LocationProvider
import com.drivedash.domain.*
import com.drivedash.util.*

@Composable
fun DashboardScreen(s: AppState, refreshing: Boolean, onRefresh: () -> Unit, go: (String) -> Unit) {
    Scaffold(topBar = {
        TopAppBar(title = { Text("DriveDash", fontWeight = FontWeight.SemiBold) },
            actions = { IconButton(onRefresh) { Icon(Icons.Filled.Refresh, "Refresh") } })
    }) { pad ->
        Column(Modifier.padding(pad)) {
            if (refreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item { StatusBanner(s.snapshot, onRefresh) }
                item { VehicleCard(s.vehicle) { go("vehicle") } }
                item { PlacesRow(s, go) }
                item { DrivingCard(s) }
                item { EconomyCard(s) { go("efficiency") } }
                item { WeatherCard(s.snapshot) { go("weather") } }
                item { MenuCard(go) }
            }
        }
    }
}

@Composable
private fun StatusBanner(snap: Snapshot, onRefresh: () -> Unit) {
    val ctx = LocalContext.current
    var perm by remember { mutableStateOf(LocationProvider.hasPermission(ctx)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        perm = LocationProvider.hasPermission(ctx); if (perm) onRefresh()
    }
    val gps = LocationProvider.gpsOn(ctx)
    if (!perm) {
        AppCard {
            Text("Location access", style = MaterialTheme.typography.titleMedium)
            Note("DriveDash uses your location only to pick Home/Work, fetch traffic and weather. It takes a one-off fix per refresh and doesn't keep a location history.")
            Spacer(Modifier.height(8.dp))
            Button({ launcher.launch(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION)) }) { Text("Allow location") }
        }
    } else if (!gps) {
        AppCard { Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Filled.Warning, null); Spacer(Modifier.width(8.dp)); Text("GPS is off – showing last known data") } }
    } else if (snap.notice != null) {
        AppCard { Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Filled.Warning, null); Spacer(Modifier.width(8.dp)); Text(snap.notice) } }
    }
}

@Composable
private fun VehicleCard(v: Vehicle?, onClick: () -> Unit) {
    AppCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(width = 120.dp, height = 80.dp).clip(RoundedCornerShape(18.dp))
                    .background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary.copy(alpha = .25f), MaterialTheme.colorScheme.surfaceContainerHigh))),
                contentAlignment = Alignment.Center,
            ) {
                var imageFailed by remember(v?.imageUrl) { mutableStateOf(false) }
                if (v?.imageUrl != null && !imageFailed) {
                    AsyncImage(v.imageUrl, v.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                        onError = { imageFailed = true })
                } else Icon(Icons.Filled.DirectionsCar, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(v?.title ?: "No vehicle", style = MaterialTheme.typography.titleLarge)
                if (v != null) {
                    Text(listOfNotNull(v.year.toString(), v.fuel.label, v.engine, v.transmission).joinToString(" · "),
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (v.imageSource != null) Note("Photo: ${v.imageSource}")
                }
            }
        }
    }
}

@Composable
private fun PlacesRow(s: AppState, go: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        PlaceChip(Icons.Filled.Home, "Home", s.home?.name, s.snapshot.dest == Dest.HOME, Modifier.weight(1f)) { go("places") }
        PlaceChip(Icons.Filled.Work, "Work", s.work?.name, s.snapshot.dest == Dest.WORK, Modifier.weight(1f)) { go("places") }
    }
}

@Composable
private fun PlaceChip(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, name: String?, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    AppCard(modifier, onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = if (active) .30f else .12f)), Alignment.Center) {
                Icon(icon, label, tint = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text(label, fontWeight = FontWeight.SemiBold)
                Text(name ?: "Tap to set", maxLines = 1, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun DrivingCard(s: AppState) {
    val snap = s.snapshot; val r = snap.route; val t = snap.trip; val unit = s.vehicle?.fuel
    AppCard {
        Label("Driving")
        Text("From ${snap.locName ?: "current location"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (r == null) {
            Text("To —", style = MaterialTheme.typography.headlineMedium)
            Note(if (s.home == null || s.work == null) "Set both Home and Work to see your commute." else "Waiting for traffic data…")
            return@AppCard
        }
        val dest = snap.dest?.let { d -> (if (d == Dest.HOME) s.home else s.work)?.name?.let { "${d.label} · $it" } ?: d.label } ?: ""
        Text("To $dest", style = MaterialTheme.typography.titleMedium)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(fmtDur(r.durationMin), style = MaterialTheme.typography.displayMedium)
            Spacer(Modifier.width(12.dp))
            AssistChip({}, label = { Text("${r.traffic.label} traffic") }, modifier = Modifier.padding(bottom = 8.dp))
        }
        Text("TomTom traffic · ${fmtKm(r.distanceKm)} · ETA ${fmtTime(snap.updatedAt + (r.durationMin * 60_000).toLong())} · usually ${fmtDur(r.staticMin)}")
        if (t != null && unit != null) {
            HorizontalDivider(Modifier.padding(vertical = 10.dp))
            InfoRow("Fuel needed", "${fmtAmount(t.consumption)} ${unit.consumptionUnit}")
            InfoRow("Trip cost", t.cost?.let(::fmtRupees) ?: "Set fuel price")
        }
        Note("Updated ${fmtAgo(snap.updatedAt)}")
    }
}

@Composable
private fun EconomyCard(s: AppState, onClick: () -> Unit) {
    val t = s.snapshot.trip; val v = s.vehicle
    AppCard(onClick = onClick) {
        Label("Fuel economy")
        if (t == null || v == null) { Text("A mileage estimate or route is not available yet. You can add your own average, or use a matching public reference when available."); return@AppCard }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(fmtEff(t.predictedEff), style = MaterialTheme.typography.displayMedium)
            Spacer(Modifier.width(8.dp)); Text(v.fuel.unit, Modifier.padding(bottom = 8.dp))
        }
        Text(
            t.effLow?.let { lo -> "Predicted for this trip · ${fmtEff(lo)}–${fmtEff(t.effHigh ?: lo)}" } ?: "Predicted for this trip",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        InfoRow("Your baseline", "${fmtEff(t.baselineEff)} ${v.fuel.unit}")
        InfoRow("Baseline source", t.baselineKind)
        InfoRow("Manufacturer claimed", v.claimedEfficiency?.let { "${fmtEff(it)} ${v.fuel.unit}" } ?: "Not provided")
        InfoRow("Fuel", v.fuel.label)
    }
}

@Composable
private fun WeatherCard(snap: Snapshot, onClick: () -> Unit) {
    val w = snap.weather
    AppCard(onClick = onClick) {
        Label("Weather")
        if (w == null) { Text("No weather data yet"); return@AppCard }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(w.emoji, style = MaterialTheme.typography.displayMedium)
            Spacer(Modifier.width(12.dp))
            Column {
                Text("${w.tempC.toInt()}°C · ${w.label}", style = MaterialTheme.typography.titleLarge)
                Text("Humidity ${w.humidity}% · Wind ${w.windKmh.toInt()} km/h" + (w.rainPct?.let { " · Rain $it%" } ?: ""),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Note("Updated ${fmtAgo(w.fetchedAt)}")
    }
}

@Composable
private fun MenuCard(go: (String) -> Unit) {
    val items = listOf(
        Triple("Vehicle settings", "vehicle", Icons.Filled.DirectionsCar), Triple("Fuel prices", "prices", Icons.Filled.LocalGasStation),
        Triple("Locations", "places", Icons.Filled.Place), Triple("Widget", "widget", Icons.Filled.Widgets),
        Triple("Fill-up log", "fuellog", Icons.Filled.Speed), Triple("Appearance", "appearance", Icons.Filled.Palette),
        Triple("Data sources", "sources", Icons.Filled.Storage), Triple("About", "about", Icons.Filled.Info),
    )
    AppCard {
        items.forEach { (label, route, icon) ->
            ListItem({ Text(label) }, Modifier.clip(RoundedCornerShape(12.dp)).clickableItem { go(route) },
                leadingContent = { Icon(icon, null) }, trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent))
        }
    }
}

private fun Modifier.clickableItem(onClick: () -> Unit) = this.then(Modifier.clickable(onClick = onClick))
