@file:OptIn(ExperimentalMaterial3Api::class)
package com.drivedash.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.drivedash.data.LocationProvider
import com.drivedash.domain.*
import com.drivedash.util.*
import java.util.Locale
import kotlin.math.ceil

@Composable
fun DashboardScreen(
    s: AppState,
    refreshing: Boolean,
    usualTrafficTrend: UsualTrafficTrend,
    onRefresh: () -> Unit,
    onLoadUsualTrafficTrend: () -> Unit,
    onSetCommuteTiming: (CommuteTimingMode, String?) -> Unit,
    go: (String) -> Unit,
) {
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
                item { CommuteTimingSelector(s.settings, onSetCommuteTiming) }
                item { PlacesRow(s, go) }
                item { DrivingCard(s, usualTrafficTrend, onLoadUsualTrafficTrend) }
                item { EconomyCard(s, usualTrafficTrend, onLoadUsualTrafficTrend) { go("efficiency") } }
                item { WeatherCard(s.snapshot) { go("weather") } }
                item { MenuCard(go) }
            }
        }
    }
}

@Composable
private fun CommuteTimingSelector(
    settings: UiSettings,
    onSelect: (CommuteTimingMode, String?) -> Unit,
) {
    var pickerMode by remember { mutableStateOf<CommuteTimingMode?>(null) }
    val time = formatClockTime(settings.commuteTime)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TimingChip(
            title = "Leave now",
            subtitle = null,
            selected = settings.commuteTimingMode == CommuteTimingMode.LEAVE_NOW,
            modifier = Modifier.weight(1f),
        ) { onSelect(CommuteTimingMode.LEAVE_NOW, null) }
        TimingChip(
            title = "Depart by",
            subtitle = time.takeIf { settings.commuteTimingMode == CommuteTimingMode.DEPART_AT },
            selected = settings.commuteTimingMode == CommuteTimingMode.DEPART_AT,
            modifier = Modifier.weight(1f),
        ) { pickerMode = CommuteTimingMode.DEPART_AT }
        TimingChip(
            title = "Arrive by",
            subtitle = time.takeIf { settings.commuteTimingMode == CommuteTimingMode.ARRIVE_BY },
            selected = settings.commuteTimingMode == CommuteTimingMode.ARRIVE_BY,
            modifier = Modifier.weight(1f),
        ) { pickerMode = CommuteTimingMode.ARRIVE_BY }
    }
    pickerMode?.let { mode ->
        TimingPickerDialog(
            mode = mode,
            initialTime = settings.commuteTime,
            onDismiss = { pickerMode = null },
            onConfirm = { value ->
                pickerMode = null
                onSelect(mode, value)
            },
        )
    }
}

@Composable
private fun TimingChip(
    title: String,
    subtitle: String?,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        modifier = modifier.heightIn(min = 52.dp),
        label = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text(title, maxLines = 1, style = MaterialTheme.typography.labelMedium)
                if (subtitle != null) Text(subtitle, maxLines = 1, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }
        },
        leadingIcon = if (selected) ({ Icon(Icons.Filled.Check, null, Modifier.size(16.dp)) }) else null,
    )
}

@Composable
private fun TimingPickerDialog(
    mode: CommuteTimingMode,
    initialTime: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val pieces = remember(initialTime) { initialTime.split(":") }
    val initialHour = pieces.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 8
    val initialMinute = pieces.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
    val state = rememberTimePickerState(initialHour, initialMinute, is24Hour = false)
    val haptics = LocalHapticFeedback.current
    var lastSelection by remember(state) { mutableIntStateOf(state.hour * 60 + state.minute) }
    LaunchedEffect(state.hour, state.minute) {
        val selection = state.hour * 60 + state.minute
        if (selection != lastSelection) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            lastSelection = selection
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (mode == CommuteTimingMode.DEPART_AT) "Depart by" else "Arrive by") },
        text = { TimePicker(state = state) },
        confirmButton = {
            TextButton(onClick = { onConfirm("%02d:%02d".format(Locale.US, state.hour, state.minute)) }) { Text("Set time") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private fun formatClockTime(value: String): String {
    val parts = value.split(":")
    val hour = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 8
    val minute = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
    val suffix = if (hour < 12) "AM" else "PM"
    val displayHour = when (val h = hour % 12) { 0 -> 12; else -> h }
    return "%d:%02d %s".format(Locale.US, displayHour, minute, suffix)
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
    val brand = v.brand.lowercase(Locale.ROOT)
    val logo = when {
        "hyundai" in brand -> com.drivedash.R.drawable.logo_hyundai
        "honda" in brand -> com.drivedash.R.drawable.logo_honda
        "toyota" in brand -> com.drivedash.R.drawable.logo_toyota
        "tata" in brand -> com.drivedash.R.drawable.logo_tata
        "mahindra" in brand -> com.drivedash.R.drawable.logo_mahindra
        "volkswagen" in brand || brand.trim() == "vw" -> com.drivedash.R.drawable.logo_volkswagen
        "skoda" in brand || "škoda" in brand -> com.drivedash.R.drawable.logo_skoda
        "kia" in brand -> com.drivedash.R.drawable.logo_kia
        "maruti" in brand || "suzuki" in brand -> com.drivedash.R.drawable.logo_suzuki
        else -> null
    }
    val ink = Color(0xFF253348)
    Box(
        Modifier.size(52.dp).clip(CircleShape).background(Color.White),
        contentAlignment = Alignment.Center,
    ) {
        if (logo != null) {
            Image(
                painter = painterResource(logo),
                contentDescription = v.brand + " logo",
                modifier = Modifier.fillMaxSize().padding(2.dp),
                contentScale = ContentScale.Fit,
            )
        } else {
            Text(
                brand.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                color = ink,
                fontSize = 18.sp,
                fontWeight = FontWeight.Black,
            )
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
private fun DrivingCard(s: AppState, trend: UsualTrafficTrend, onLoadTrend: () -> Unit) {
    val snap = s.snapshot
    val route = snap.route
    val trip = snap.trip
    val fuel = s.vehicle?.fuel
    val context = LocalContext.current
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
        }
        if (route == null) {
            Spacer(Modifier.height(6.dp))
            Text("Route not ready", style = MaterialTheme.typography.titleMedium)
            Note(if (s.home == null || s.work == null) "Set both Home and Work to see your commute." else "Waiting for traffic data…")
            return@AppCard
        }

        val level = trafficLevel(route.traffic)
        val tint = levelColor(level)
        var etaExpanded by remember(route.dest) { mutableStateOf(false) }
        var costExpanded by remember(route.dest) { mutableStateOf(false) }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Estimated drive", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                RollingDigits(fmtDur(route.durationMin), MaterialTheme.typography.displayMedium, tint)
            }
            IconButton(onClick = { openRouteInMaps(context, s, route) }) {
                Icon(Icons.Filled.Route, "Open route in Google Maps", tint = MaterialTheme.colorScheme.primary)
            }
            SignalPill(route.traffic.label + " traffic", level, Icons.Filled.Traffic)
        }
        TrendDisclosure(
            title = "Usual ETA by departure time",
            expanded = etaExpanded,
            onToggle = {
                etaExpanded = !etaExpanded
                if (etaExpanded) onLoadTrend()
            },
            trend = trend,
            points = trend.points.map { ChartValue(it.hourOfDay, it.etaMinutes) },
            formatter = ::fmtDur,
            axisTop = chartAxisTop(maxOf(route.staticMin * 3.0, trend.points.maxOfOrNull { it.etaMinutes } ?: route.durationMin), 15.0),
            subtitle = "Historical weekday traffic · typical drive time",
            emptyMessage = "Set a route and refresh to load the usual traffic profile.",
            lowValueColor = Color(0xFF32A875),
            highValueColor = Color(0xFFE64B4B),
        )
        val arrival = route.arrivalAt ?: (snap.updatedAt + (route.durationMin * 60_000).toLong())
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            if (route.timingMode == CommuteTimingMode.ARRIVE_BY) {
                val leaveAround = route.departureAt ?: (arrival - (route.durationMin * 60_000).toLong())
                CompactMetric(Icons.Filled.Schedule, "Leave around", fmtTime(leaveAround), tint)
            } else {
                CompactMetric(Icons.Filled.Schedule, "Arrive", fmtTime(arrival), tint)
            }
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
            val costPoints = trend.points.mapNotNull { point ->
                TripCalculator.compute(s, route.copy(durationMin = point.etaMinutes))?.cost
                    ?.let { ChartValue(point.hourOfDay, it) }
            }
            TrendDisclosure(
                title = "Trip cost by departure time",
                expanded = costExpanded,
                onToggle = {
                    costExpanded = !costExpanded
                    if (costExpanded) onLoadTrend()
                },
                trend = trend,
                points = costPoints,
                formatter = ::fmtRupees,
                axisTop = chartAxisTop(costPoints.maxOfOrNull { it.value } ?: (trip.cost ?: 100.0), 100.0),
                subtitle = "Estimated fuel cost · uses your current fuel price",
                emptyMessage = "Add or fetch a fuel price to see trip cost estimates.",
                lowValueColor = Color(0xFF32A875),
                highValueColor = Color(0xFFE64B4B),
            )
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
private fun EconomyCard(s: AppState, trend: UsualTrafficTrend, onLoadTrend: () -> Unit, onClick: () -> Unit) {
    val trip = s.snapshot.trip
    val vehicle = s.vehicle
    var expanded by remember { mutableStateOf(false) }
    AppCard(
        modifier = Modifier.animateContentSize(spring(stiffness = Spring.StiffnessMediumLow)),
        onClick = onClick,
    ) {
        Label("Estimated mileage")
        Spacer(Modifier.height(5.dp))
        if (trip == null || vehicle == null) {
            Text("Mileage estimate appears when your vehicle and route are ready.")
            return@AppCard
        }
        val (peakMileage, claimedMileage) = mileageReferenceBounds(vehicle, trip)
        val mileageProgress = ((trip.predictedEff - peakMileage) / (claimedMileage - peakMileage)).coerceIn(0.0, 1.0)
        val level = efficiencyLevel(mileageProgress)
        val tint = mileageColor(mileageProgress)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RollingDigits(fmtEff(trip.predictedEff), MaterialTheme.typography.displayMedium, tint)
            Text(vehicle.fuel.unit, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            SignalPill(level.label, level, Icons.Filled.Speed, tint)
        }
        LinearProgressIndicator(
            progress = { mileageProgress.toFloat().coerceIn(.05f, 1f) },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 3.dp),
            color = tint,
            trackColor = Color(0xFF40B985).copy(alpha = .14f),
        )
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Peak traffic",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFE64B4B),
            )
            VerticalDivider(
                modifier = Modifier.height(15.dp),
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            Text(
                "Company claim",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF32A875),
                textAlign = androidx.compose.ui.text.style.TextAlign.End,
            )
        }
        Spacer(Modifier.height(7.dp))
        val range = if (trip.effLow != null && trip.effHigh != null)
            fmtEff(trip.effLow) + "–" + fmtEff(trip.effHigh) + " " + vehicle.fuel.unit
        else "Range unavailable"
        Spacer(Modifier.height(3.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Likely range  " + range,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = .72f),
            ) {
                Row(
                    Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        Icons.Filled.LocalGasStation,
                        contentDescription = "Petrol pumps along the route",
                        modifier = Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        s.snapshot.route?.fuelStopsWithinFiveMinDetour?.toString() ?: "—",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        "pumps",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }
        Text(
            "Fuel pumps within 5 min detour",
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
        )
        Spacer(Modifier.height(8.dp))
        val route = s.snapshot.route
        val efficiencyPoints = if (route == null) emptyList() else trend.points.mapNotNull { point ->
            TripCalculator.compute(s, route.copy(durationMin = point.etaMinutes))?.predictedEff
                ?.let { ChartValue(point.hourOfDay, it) }
        }
        TrendDisclosure(
            title = "Mileage by departure time",
            expanded = expanded,
            onToggle = {
                expanded = !expanded
                if (expanded) onLoadTrend()
            },
            trend = trend,
            points = efficiencyPoints,
            formatter = ::fmtEff,
            axisTop = chartAxisTop(maxOf(claimedMileage * 1.1, efficiencyPoints.maxOfOrNull { it.value } ?: trip.predictedEff), if (vehicle.fuel == FuelType.ELECTRIC) 2.0 else 5.0),
            subtitle = "Estimated ${vehicle.fuel.unit} · higher is better",
            emptyMessage = "Refresh your route to load mileage by departure time.",
            lowValueColor = Color(0xFFE64B4B),
            highValueColor = Color(0xFF32A875),
        )
    }
}

private data class ChartValue(val hourOfDay: Int, val value: Double)

@Composable
private fun TrendDisclosure(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    trend: UsualTrafficTrend,
    points: List<ChartValue>,
    formatter: (Double) -> String,
    axisTop: Double,
    subtitle: String,
    emptyMessage: String,
    lowValueColor: Color,
    highValueColor: Color,
) {
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(170),
        label = "trend-disclosure-arrow",
    )
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onToggle)
                .padding(horizontal = 4.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Icon(
                Icons.Filled.ExpandMore,
                contentDescription = if (expanded) "Collapse graph" else "Expand graph",
                modifier = Modifier.size(24.dp).rotate(arrowRotation),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(160)) + expandVertically(tween(220)),
            exit = fadeOut(tween(120)) + shrinkVertically(tween(180)),
        ) {
            Column(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(
                    (trend.profileDay?.let { "Typical $it · " } ?: "Typical weekday · ") + subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (trend.loading && points.size < 2) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("Loading the usual traffic profile…", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (points.size >= 2) {
                    TrendLineChart(points, formatter, axisTop, lowValueColor, highValueColor)
                } else if (!trend.loading) {
                    Text(trend.error ?: emptyMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (trend.error != null && points.size >= 2) {
                    Text(trend.error, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun TrendLineChart(
    points: List<ChartValue>,
    formatter: (Double) -> String,
    axisTop: Double,
    lowValueColor: Color,
    highValueColor: Color,
) {
    val surface = MaterialTheme.colorScheme.surfaceContainerLow
    val grid = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .3f)
    val axisMax = axisTop.coerceAtLeast(1.0)
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(Modifier.fillMaxWidth().height(112.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(
                Modifier.width(43.dp).fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(formatter(axisMax), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                Text(formatter(axisMax / 2.0), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                Text(formatter(0.0), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            Canvas(Modifier.weight(1f).fillMaxHeight()) {
                if (points.size < 2) return@Canvas
                val left = 8.dp.toPx()
                val right = size.width - left
                val top = 10.dp.toPx()
                val bottom = size.height - 10.dp.toPx()
                val coords = points.mapIndexed { index, point ->
                    val fraction = index.toFloat() / points.lastIndex.coerceAtLeast(1)
                    val valueFraction = (point.value / axisMax).toFloat().coerceIn(0f, 1f)
                    Offset(left + (right - left) * fraction, bottom - (bottom - top) * valueFraction)
                }
                for (fraction in listOf(0f, .5f, 1f)) {
                    val y = bottom - (bottom - top) * fraction
                    drawLine(grid, Offset(left, y), Offset(right, y), strokeWidth = 1.dp.toPx())
                }
                val line = Path().apply {
                    moveTo(coords.first().x, coords.first().y)
                    coords.drop(1).forEach { lineTo(it.x, it.y) }
                }
                val fill = Path().apply {
                    addPath(line)
                    lineTo(coords.last().x, bottom)
                    lineTo(coords.first().x, bottom)
                    close()
                }
                drawPath(
                    fill,
                    Brush.verticalGradient(
                        colors = listOf(highValueColor.copy(alpha = .24f), lowValueColor.copy(alpha = .015f)),
                        startY = top,
                        endY = bottom,
                    ),
                )
                val pointColors = points.map { point ->
                    lerp(lowValueColor, highValueColor, (point.value / axisMax).toFloat().coerceIn(0f, 1f))
                }
                for (index in 0 until coords.lastIndex) {
                    drawLine(
                        Brush.linearGradient(listOf(pointColors[index], pointColors[index + 1]), coords[index], coords[index + 1]),
                        coords[index],
                        coords[index + 1],
                        strokeWidth = 3.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
                coords.forEachIndexed { index, point ->
                    val color = pointColors[index]
                    drawCircle(color.copy(alpha = .16f), 10.dp.toPx(), point)
                    drawCircle(surface, 7.dp.toPx(), point)
                    drawCircle(color, 5.dp.toPx(), point)
                    drawCircle(surface, 1.8.dp.toPx(), point)
                }
            }
        }
        val labelIndexes = listOf(0, 3, 6, 9, points.lastIndex).distinct().filter { it in points.indices }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            labelIndexes.forEach { index ->
                Text(
                    formatHour(points[index].hourOfDay),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        Text("Departure time", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun chartAxisTop(maxValue: Double, step: Double): Double {
    val safeStep = step.coerceAtLeast(.1)
    return maxOf(safeStep, ceil(maxValue.coerceAtLeast(safeStep) / safeStep) * safeStep)
}

private fun formatHour(hourOfDay: Int): String {
    val hour = hourOfDay % 24
    return when {
        hour == 0 -> "12 AM"
        hour < 12 -> "$hour AM"
        hour == 12 -> "12 PM"
        else -> "${hour - 12} PM"
    }
}

private fun openRouteInMaps(context: android.content.Context, state: AppState, route: RouteInfo) {
    val destination = when (route.dest) {
        Dest.HOME -> state.home
        Dest.WORK -> state.work
    } ?: return
    val origin = Uri.encode("${route.fromLat},${route.fromLng}")
    val target = Uri.encode("${destination.lat},${destination.lng}")
    val uri = Uri.parse("https://www.google.com/maps/dir/?api=1&origin=$origin&destination=$target&travelmode=driving")
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
        .onFailure { Toast.makeText(context, "Couldn't open Google Maps", Toast.LENGTH_SHORT).show() }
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

private fun mileageReferenceBounds(vehicle: Vehicle, trip: TripEstimate): Pair<Double, Double> {
    val low = vehicle.peakTrafficEfficiency?.takeIf { it > 0.0 } ?: trip.baselineEff * .65
    val high = vehicle.claimedEfficiency?.takeIf { it > low }
        ?: vehicle.bestEfficiency?.takeIf { it > low }
        ?: maxOf(trip.baselineEff, low * 1.15)
    return low to maxOf(high, low + .1)
}

private fun mileageColor(progress: Double): Color {
    val red = Color(0xFFE64B4B)
    val yellow = Color(0xFFF1C453)
    val green = Color(0xFF32A875)
    val p = progress.coerceIn(0.0, 1.0)
    return if (p <= .5) lerp(red, yellow, (p * 2).toFloat())
    else lerp(yellow, green, ((p - .5) * 2).toFloat())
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
private fun SignalPill(label: String, level: IndicatorLevel, icon: ImageVector, colorOverride: Color? = null) {
    val color = colorOverride ?: levelColor(level)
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
