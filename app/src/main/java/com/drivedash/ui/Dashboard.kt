@file:OptIn(ExperimentalMaterial3Api::class)
package com.drivedash.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.drivedash.data.LocationProvider
import com.drivedash.domain.*
import com.drivedash.util.*

@Composable
fun DashboardScreen(s: AppState, refreshing: Boolean, onRefresh: () -> Unit, go: (String) -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.size(34.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), Alignment.Center) {
                            Icon(Icons.Filled.DirectionsCar, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                        Text("DriveDash", fontWeight = FontWeight.SemiBold)
                    }
                },
                actions = {
                    IconButton(onRefresh) {
                        AnimatedContent(targetState = refreshing, label = "refresh-state") { isRefreshing ->
                            if (isRefreshing) {
                                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Filled.Refresh, "Refresh")
                            }
                        }
                    }
                },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad)) {
            if (refreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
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
        perm = LocationProvider.hasPermission(ctx)
        if (perm) onRefresh()
    }
    val gps = LocationProvider.gpsOn(ctx)
    if (!perm) {
        AppCard {
            Text("Location access", style = MaterialTheme.typography.titleMedium)
            Note("DriveDash uses your location to pick Home/Work, fetch traffic and weather. It takes a one-off fix per refresh.")
            Spacer(Modifier.height(8.dp))
            Button({ launcher.launch(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION)) }) {
                Text("Allow location")
            }
        }
    } else if (!gps) {
        AppCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Warning, null)
                Spacer(Modifier.width(8.dp))
                Text("GPS is off – showing last known data")
            }
        }
    } else if (snap.notice != null) {
        AppCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Warning, null)
                Spacer(Modifier.width(8.dp))
                Text(snap.notice)
            }
        }
    }
}

@Composable
private fun VehicleCard(v: Vehicle?, onClick: () -> Unit) {
    AppCard(
        modifier = Modifier.animateContentSize(spring(stiffness = Spring.StiffnessMediumLow)),
        onClick = onClick,
    ) {
        Box(
            Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(22.dp))
                .background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary.copy(alpha = .5f), MaterialTheme.colorScheme.surfaceContainerHigh))),
        ) {
            var imageFailed by remember(v?.imageUrl) { mutableStateOf(false) }
            if (v?.imageUrl != null && !imageFailed) {
                AsyncImage(
                    model = v.imageUrl,
                    contentDescription = v.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    onError = { imageFailed = true },
                )
            } else {
                Icon(
                    Icons.Filled.DirectionsCar,
                    null,
                    Modifier.align(Alignment.Center).size(68.dp),
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = .72f),
                )
            }
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .78f)), startY = 60f),
                ),
            )
            if (v != null) {
                Row(
                    Modifier.align(Alignment.BottomStart).padding(16.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    BrandLogoBadge(v)
                    Column(Modifier.weight(1f)) {
                        Text(
                            v.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            listOf(v.brand, v.year.toString(), v.fuel.label).distinct().joinToString(" · "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = .86f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White)
                }
            } else {
                Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                    Text("Your vehicle", style = MaterialTheme.typography.titleLarge, color = Color.White)
                    Text("Add a car to personalize your estimates", color = Color.White.copy(alpha = .85f))
                }
            }
        }
    }
}

@Composable
private fun BrandLogoBadge(v: Vehicle) {
    var failed by remember(v.brandLogoUrl) { mutableStateOf(false) }
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(Color.White),
        contentAlignment = Alignment.Center,
    ) {
        if (v.brandLogoUrl != null && !failed) {
            AsyncImage(
                model = v.brandLogoUrl,
                contentDescription = v.brand + " logo",
                modifier = Modifier.fillMaxSize().padding(5.dp),
                contentScale = ContentScale.Fit,
                onError = { failed = true },
            )
        } else {
            val monogram = v.brand.split(" ").mapNotNull { it.firstOrNull()?.uppercase() }.take(2).joinToString("")
            Text(monogram.ifBlank { "車" }, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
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
private fun PlaceChip(
    icon: ImageVector,
    label: String,
    name: String?,
    active: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    AppCard(modifier, onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(38.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = if (active) .24f else .10f)),
                Alignment.Center,
            ) {
                Icon(icon, label, tint = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(label, fontWeight = FontWeight.SemiBold)
                Text(
                    name ?: "Tap to set",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DrivingCard(s: AppState) {
    val snap = s.snapshot
    val route = snap.route
    val trip = snap.trip
    val fuel = s.vehicle?.fuel
    AppCard(
        modifier = Modifier.animateContentSize(spring(stiffness = Spring.StiffnessMediumLow)),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Label("Your commute")
                val destination = snap.dest?.let { d ->
                    (if (d == Dest.HOME) s.home else s.work)?.name ?: d.label
                } ?: "Saved destination"
                Text("To " + destination, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Filled.Route, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
        }
        if (route == null) {
            Spacer(Modifier.height(6.dp))
            Text("Route not ready", style = MaterialTheme.typography.titleMedium)
            Note(if (s.home == null || s.work == null) "Set both Home and Work to see your commute." else "Waiting for traffic data…")
            return@AppCard
        }

        val level = trafficLevel(route.traffic)
        val tint = levelColor(level)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Estimated drive", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                RollingDigits(fmtDur(route.durationMin), MaterialTheme.typography.displayMedium, tint)
            }
            SignalPill(route.traffic.label + " traffic", level, Icons.Filled.Traffic)
        }
        val arrival = snap.updatedAt + (route.durationMin * 60_000).toLong()
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            CompactMetric(Icons.Filled.Schedule, "Arrive", fmtTime(arrival), tint)
            CompactMetric(Icons.Filled.Straighten, "Distance", fmtKm(route.distanceKm), MaterialTheme.colorScheme.primary)
            CompactMetric(Icons.Filled.Timeline, "Usual", fmtDur(route.staticMin), MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TrafficFactors(route, snap.weather)
        if (trip != null && fuel != null) {
            HorizontalDivider(Modifier.padding(vertical = 10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Fuel needed", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(fmtAmount(trip.consumption) + " " + fuel.consumptionUnit, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
                Column(Modifier.weight(1f)) {
                    Text("Trip cost", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(trip.cost?.let(::fmtRupees) ?: "Add a fuel price", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Note("Traffic updated " + fmtAgo(route.fetchedAt))
    }
}

@Composable
private fun TrafficFactors(route: RouteInfo, weather: WeatherInfo?) {
    val factors = mutableListOf<Factor>()
    factors += Factor("Congestion", Icons.Filled.Traffic, levelColor(trafficLevel(route.traffic)))
    if ("ROAD_CLOSURE" in route.incidentTypes) factors += Factor("Lane closure", Icons.Filled.Block, levelColor(IndicatorLevel.POOR))
    if ("ROAD_WORK" in route.incidentTypes) factors += Factor("Road work", Icons.Filled.Construction, levelColor(IndicatorLevel.LOW))
    if ("OTHER" in route.incidentTypes) factors += Factor("Road incident", Icons.Filled.Warning, levelColor(IndicatorLevel.MODERATE))
    val visibility = weather?.visibilityMeters
    if (visibility != null && visibility < 1000.0) factors += Factor("Low visibility", Icons.Filled.VisibilityOff, levelColor(IndicatorLevel.POOR))
    val raining = weather?.label?.contains("rain", ignoreCase = true) == true || (weather?.rainPct ?: 0) >= 60
    if (raining) factors += Factor("Rain", Icons.Filled.WaterDrop, levelColor(IndicatorLevel.MODERATE))
    if ((weather?.windKmh ?: 0.0) >= 40.0) factors += Factor("Strong wind", Icons.Filled.Air, levelColor(IndicatorLevel.LOW))
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        factors.forEach { FactorChip(it.label, it.icon, it.color) }
    }
}

private data class Factor(val label: String, val icon: ImageVector, val color: Color)

@Composable
private fun FactorChip(label: String, icon: ImageVector, color: Color) {
    Surface(color = color.copy(alpha = .12f), shape = RoundedCornerShape(14.dp)) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(icon, null, modifier = Modifier.size(16.dp), tint = color)
            Text(label, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1)
        }
    }
}

@Composable
private fun CompactMetric(icon: ImageVector, label: String, value: String, color: Color) {
    Row(Modifier.widthIn(max = 130.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icon, null, modifier = Modifier.size(17.dp), tint = color)
        Column {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = color, maxLines = 1)
        }
    }
}

@Composable
private fun EconomyCard(s: AppState, onClick: () -> Unit) {
    val trip = s.snapshot.trip
    val vehicle = s.vehicle
    AppCard(
        modifier = Modifier.animateContentSize(spring(stiffness = Spring.StiffnessMediumLow)),
        onClick = onClick,
    ) {
        Label("Estimated mileage")
        if (trip == null || vehicle == null) {
            Text("Mileage estimate appears when your vehicle and route are ready.")
            return@AppCard
        }
        val ratio = trip.predictedEff / trip.baselineEff.coerceAtLeast(0.1)
        val level = efficiencyLevel(ratio)
        val tint = levelColor(level)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RollingDigits(fmtEff(trip.predictedEff), MaterialTheme.typography.displayMedium, tint)
            Text(vehicle.fuel.unit, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            SignalPill(level.label, level, Icons.Filled.Speed)
        }
        LinearProgressIndicator(
            progress = { (ratio / 1.15).toFloat().coerceIn(.05f, 1f) },
            modifier = Modifier.fillMaxWidth().padding(top = 5.dp),
            color = tint,
            trackColor = tint.copy(alpha = .15f),
        )
        val range = if (trip.effLow != null && trip.effHigh != null)
            fmtEff(trip.effLow) + "–" + fmtEff(trip.effHigh) + " " + vehicle.fuel.unit
        else "Range unavailable"
        Text("Likely range  " + range, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun WeatherCard(snap: Snapshot, onClick: () -> Unit) {
    val weather = snap.weather
    AppCard(onClick = onClick) {
        if (weather == null) {
            Label("Weather")
            Text("No weather data yet")
            return@AppCard
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Label("Weather")
                Text(weather.tempC.toInt().toString() + "°C · " + weather.label, style = MaterialTheme.typography.titleLarge)
                Text(
                    "Humidity " + weather.humidity + "% · Wind " + weather.windKmh.toInt() + " km/h" +
                        (weather.visibilityMeters?.let { " · Visibility " + (it / 1000.0).let { km -> fmtAmount(km) } + " km" } ?: ""),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(weather.emoji, style = MaterialTheme.typography.headlineLarge)
        }
        Note("Updated " + fmtAgo(weather.fetchedAt))
    }
}

@Composable
private fun MenuCard(go: (String) -> Unit) {
    val items = listOf(
        Triple("Vehicle settings", "vehicle", Icons.Filled.DirectionsCar),
        Triple("Fuel prices", "prices", Icons.Filled.LocalGasStation),
        Triple("Locations", "places", Icons.Filled.Place),
        Triple("Widget", "widget", Icons.Filled.Widgets),
        Triple("Fill-up log", "fuellog", Icons.Filled.Speed),
        Triple("Appearance", "appearance", Icons.Filled.Palette),
        Triple("Data sources", "sources", Icons.Filled.Storage),
        Triple("About", "about", Icons.Filled.Info),
    )
    AppCard {
        items.forEach { (label, route, icon) ->
            ListItem(
                { Text(label) },
                Modifier.clip(RoundedCornerShape(12.dp)).clickable { go(route) },
                leadingContent = { Icon(icon, null) },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
        }
    }
}

@Composable
private fun RollingDigits(value: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        value.forEachIndexed { index, character ->
            key(index) {
                AnimatedContent(
                    targetState = character,
                    transitionSpec = {
                        val rising = (targetState.digitToIntOrNull() ?: 0) > (initialState.digitToIntOrNull() ?: 0)
                        (slideInVertically(tween(170)) { height -> if (rising) height else -height } + fadeIn(tween(110))) togetherWith
                            (slideOutVertically(tween(150)) { height -> if (rising) -height else height } + fadeOut(tween(90)))
                    },
                    label = "rolling-digit-" + index.toString(),
                ) { digit ->
                    Text(digit.toString(), style = style.copy(fontFeatureSettings = "tnum"), color = color, maxLines = 1)
                }
            }
        }
    }
}

private enum class IndicatorLevel(val label: String) { GOOD("Good"), MODERATE("Moderate"), LOW("Low"), POOR("Very low") }

private fun trafficLevel(traffic: Traffic) = when (traffic) {
    Traffic.CLEAR -> IndicatorLevel.GOOD
    Traffic.MODERATE -> IndicatorLevel.MODERATE
    Traffic.HEAVY -> IndicatorLevel.LOW
    Traffic.SEVERE -> IndicatorLevel.POOR
}

private fun efficiencyLevel(ratio: Double) = when {
    ratio >= .95 -> IndicatorLevel.GOOD
    ratio >= .80 -> IndicatorLevel.MODERATE
    ratio >= .65 -> IndicatorLevel.LOW
    else -> IndicatorLevel.POOR
}

@Composable
private fun levelColor(level: IndicatorLevel): Color {
    val dark = MaterialTheme.colorScheme.surface.luminance() < .35f
    return when (level) {
        IndicatorLevel.GOOD -> if (dark) Color(0xFF79D7A7) else Color(0xFF18794E)
        IndicatorLevel.MODERATE -> if (dark) Color(0xFFFFD166) else Color(0xFF8A5A00)
        IndicatorLevel.LOW -> if (dark) Color(0xFFFFAB70) else Color(0xFFB54708)
        IndicatorLevel.POOR -> if (dark) Color(0xFFFF8A80) else Color(0xFFB3261E)
    }
}

@Composable
private fun SignalPill(label: String, level: IndicatorLevel, icon: ImageVector) {
    val color = levelColor(level)
    Surface(color = color.copy(alpha = .14f), shape = CircleShape) {
        Row(
            Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(icon, null, modifier = Modifier.size(16.dp), tint = color)
            Text(label, style = MaterialTheme.typography.labelMedium, color = color, fontWeight = FontWeight.SemiBold)
        }
    }
}
