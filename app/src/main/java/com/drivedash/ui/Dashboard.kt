@file:OptIn(ExperimentalMaterial3Api::class)
package com.drivedash.ui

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
import androidx.compose.foundation.background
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.drivedash.data.LocationProvider
import com.drivedash.domain.*
import com.drivedash.util.*

@Composable
fun DashboardScreen(
    s: AppState,
    refreshing: Boolean,
    usualTrafficTrend: UsualTrafficTrend,
    onRefresh: () -> Unit,
    onLoadUsualTrafficTrend: () -> Unit,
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
private fun DrivingCard(s: AppState, trend: UsualTrafficTrend, onLoadTrend: () -> Unit) {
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
        var etaExpanded by remember(route.dest) { mutableStateOf(false) }
        var costExpanded by remember(route.dest) { mutableStateOf(false) }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Estimated drive", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                RollingDigits(fmtDur(route.durationMin), MaterialTheme.typography.displayMedium, tint)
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
            subtitle = "Historical weekday traffic · typical drive time",
            emptyMessage = "Set a route and refresh to load the usual traffic profile.",
            startColor = MaterialTheme.colorScheme.tertiary,
            endColor = MaterialTheme.colorScheme.error,
        )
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
                subtitle = "Estimated fuel cost · uses your current fuel price",
                emptyMessage = "Add or fetch a fuel price to see trip cost estimates.",
                startColor = Color(0xFF40B985),
                endColor = MaterialTheme.colorScheme.error,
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
            subtitle = "Estimated ${vehicle.fuel.unit} · higher is better",
            emptyMessage = "Refresh your route to load mileage by departure time.",
            startColor = MaterialTheme.colorScheme.error,
            endColor = Color(0xFF40B985),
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
    subtitle: String,
    emptyMessage: String,
    startColor: Color,
    endColor: Color,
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
                    TrendLineChart(points, formatter, startColor, endColor)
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
    startColor: Color,
    endColor: Color,
) {
    val surface = MaterialTheme.colorScheme.surfaceContainerLow
    val grid = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .3f)
    val low = points.minOf { it.value }
    val high = points.maxOf { it.value }
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("LOW  ${formatter(low)}", style = MaterialTheme.typography.labelSmall, color = startColor, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Text("HIGH  ${formatter(high)}", style = MaterialTheme.typography.labelSmall, color = endColor, fontWeight = FontWeight.Bold)
        }
        Canvas(Modifier.fillMaxWidth().height(112.dp)) {
            if (points.size < 2) return@Canvas
            val left = 8.dp.toPx()
            val right = size.width - left
            val top = 10.dp.toPx()
            val bottom = size.height - 10.dp.toPx()
            val spread = high - low
            val padding = if (spread > 0.001) spread * .16 else maxOf(high * .08, .5)
            val minValue = (low - padding).coerceAtLeast(0.0)
            val maxValue = high + padding
            val valueSpan = (maxValue - minValue).coerceAtLeast(.001)
            val coords = points.mapIndexed { index, point ->
                val fraction = index.toFloat() / (points.lastIndex).coerceAtLeast(1)
                val valueFraction = ((point.value - minValue) / valueSpan).toFloat().coerceIn(0f, 1f)
                Offset(left + (right - left) * fraction, bottom - (bottom - top) * valueFraction)
            }
            for (fraction in listOf(.28f, .56f, .84f)) {
                val y = top + (bottom - top) * fraction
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
                    colors = listOf(startColor.copy(alpha = .27f), endColor.copy(alpha = .02f)),
                    startY = top,
                    endY = bottom,
                ),
            )
            drawPath(
                line,
                Brush.horizontalGradient(listOf(startColor, endColor), startX = left, endX = right),
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            coords.forEachIndexed { index, point ->
                val fraction = index.toFloat() / points.lastIndex.coerceAtLeast(1)
                val color = lerp(startColor, endColor, fraction)
                drawCircle(color.copy(alpha = .16f), 10.dp.toPx(), point)
                drawCircle(surface, 7.dp.toPx(), point)
                drawCircle(color, 5.dp.toPx(), point)
                drawCircle(surface, 1.8.dp.toPx(), point)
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

private fun formatHour(hourOfDay: Int): String {
    val hour = hourOfDay % 24
    return when {
        hour == 0 -> "12 AM"
        hour < 12 -> "$hour AM"
        hour == 12 -> "12 PM"
        else -> "${hour - 12} PM"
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
