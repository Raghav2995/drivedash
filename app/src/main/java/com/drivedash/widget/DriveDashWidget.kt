package com.drivedash.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.*
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.CircularProgressIndicator
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.color.ColorProvider as dayNightColorProvider
import androidx.glance.unit.ColorProvider as GlanceColorProvider
import androidx.glance.layout.*
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.drivedash.R
import com.drivedash.data.Prefs
import com.drivedash.domain.*
import com.drivedash.util.*
import com.drivedash.work.Scheduler
import kotlinx.coroutines.flow.first

private fun cp(day: Long, night: Long): GlanceColorProvider = dayNightColorProvider(day = Color(day), night = Color(night))
private val Primary = cp(0xFFF7FAFF, 0xFFF7FAFF)
private val Secondary = cp(0xFFB6C2D4, 0xFFB6C2D4)
private val Accent = cp(0xFF7FD6FF, 0xFF7FD6FF)
private val WidgetHostKey = ActionParameters.Key<String>(com.drivedash.LaunchActivity.EXTRA_WIDGET_HOST)
private fun trafficColor(t: Traffic?) = when (t) {
    Traffic.CLEAR -> cp(0xFF5BD68A, 0xFF5BD68A)
    Traffic.MODERATE -> cp(0xFFFFC857, 0xFFFFC857)
    Traffic.HEAVY -> cp(0xFFFF8A4C, 0xFFFF8A4C)
    Traffic.SEVERE -> cp(0xFFFF6B6B, 0xFFFF6B6B)
    null -> Secondary
}

private data class WidgetRating(val label: String, val color: GlanceColorProvider, val progress: Float)

private fun economyRating(trip: TripEstimate, vehicle: Vehicle?): WidgetRating {
    val benchmark = vehicle?.claimedEfficiency?.takeIf { it > 0.0 } ?: trip.baselineEff
    val ratio = trip.predictedEff / benchmark
    val level = when {
        ratio < 0.60 -> "LOW" to cp(0xFFFF6B6B, 0xFFFF6B6B)
        ratio < 0.80 -> "AVERAGE" to cp(0xFFFFC857, 0xFFFFC857)
        ratio <= 1.05 -> "GOOD" to cp(0xFF75D5FF, 0xFF75D5FF)
        else -> "EXCELLENT" to cp(0xFF53D9A0, 0xFF53D9A0)
    }
    return WidgetRating(level.first, level.second, (ratio / 1.15).toFloat().coerceIn(0.05f, 1f))
}

private fun costRating(trip: TripEstimate): WidgetRating {
    val ratio = trip.baselineEff / trip.predictedEff
    val level = when {
        ratio <= 0.85 -> "EXCELLENT" to cp(0xFF53D9A0, 0xFF53D9A0)
        ratio <= 1.00 -> "GOOD" to cp(0xFF75D5FF, 0xFF75D5FF)
        ratio <= 1.15 -> "AVERAGE" to cp(0xFFFFC857, 0xFFFFC857)
        else -> "LOW" to cp(0xFFFF6B6B, 0xFFFF6B6B)
    }
    return WidgetRating(level.first, level.second, ((1.55 - ratio) / 0.75).toFloat().coerceIn(0.05f, 1f))
}

class DriveDashWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(
        DpSize(180.dp, 110.dp), DpSize(250.dp, 180.dp), DpSize(320.dp, 250.dp),
    ))
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = Prefs(context).state.first()
        provideContent {
            GlanceTheme {
                if (state.settings.widgetStyle == WidgetStyle.MINIMAL) MinimalWidgetContent(state) else WidgetContent(state)
            }
        }
    }
}

class DriveDashWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DriveDashWidget()
    override fun onEnabled(context: Context) { super.onEnabled(context); Scheduler.schedule(context); Scheduler.refreshNow(context) }
    override fun onUpdate(context: Context, appWidgetManager: android.appwidget.AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds); Scheduler.refreshNow(context)
    }
}

class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        Prefs(context).update { it.copy(widgetRefreshing = true) }
        DriveDashWidget().update(context, glanceId)
        Scheduler.refreshNow(context, force = true)
    }
}

@Composable
private fun T(text: String, size: Int, bold: Boolean = false, color: GlanceColorProvider = Primary) =
    Text(text, maxLines = 1, style = TextStyle(color = color, fontSize = size.sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, fontFamily = FontFamily.SansSerif))

@Composable
private fun RowScope.Tile(host: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = GlanceModifier.defaultWeight().fillMaxHeight().padding(5.dp)
            .background(ImageProvider(R.drawable.tile_bg))
            .clickable(actionStartActivity(com.drivedash.LaunchActivity::class.java, actionParametersOf(WidgetHostKey to host)))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.Vertical.CenterVertically,
        content = content,
    )
}

@Composable
private fun RowScope.CompactTile(host: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = GlanceModifier.defaultWeight().fillMaxHeight().padding(3.dp)
            .background(ImageProvider(R.drawable.tile_bg))
            .clickable(actionStartActivity(com.drivedash.LaunchActivity::class.java, actionParametersOf(WidgetHostKey to host)))
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.Vertical.CenterVertically,
        content = content,
    )
}
@Composable
private fun WidgetContent(s: AppState) {
    val snap = s.snapshot
    val route = snap.route
    val trip = snap.trip
    val v = s.vehicle
    val unit = v?.fuel?.unit ?: "km/l"
    val economyRating = trip?.let { economyRating(it, v) }
    val costRating = trip?.let(::costRating)
    val economyComparison = if (v?.claimedEfficiency != null) "VS CLAIMED" else "VS BASELINE"
    val compact = LocalSize.current.height < 180.dp

    Column(GlanceModifier.fillMaxSize().background(ImageProvider(R.drawable.widget_bg)).padding(7.dp)) {
        Row(GlanceModifier.fillMaxWidth().height(25.dp).padding(horizontal = 5.dp), verticalAlignment = Alignment.Vertical.CenterVertically) {
            T("DriveDash", 11, true, Accent)
            Spacer(GlanceModifier.width(7.dp))
            T(if (snap.updatedAt > 0L) "${fmtTime(snap.updatedAt)}" else "COMMUTE AT A GLANCE", 10, bold = true, color = Primary)
            Spacer(GlanceModifier.defaultWeight())
            if (s.widgetRefreshing) CircularProgressIndicator(GlanceModifier.size(18.dp), color = Accent)
            else Image(ImageProvider(R.drawable.ic_refresh), "Refresh now",
                GlanceModifier.size(22.dp).clickable(actionRunCallback<RefreshAction>()))
        }
        if (compact) {
            Row(GlanceModifier.fillMaxWidth().defaultWeight()) {
                CompactTile("go-maps") {
                    T(snap.dest?.let { "TO ${it.label.uppercase()}" } ?: "COMMUTE", 9, true, Secondary)
                    T(route?.let { fmtDur(it.durationMin).replace(" h ", "h").replace(" min", "m").replace(" ", "") } ?: "—", 23, true)
                }
                CompactTile("efficiency") {
                    T("EXPECTED", 9, true, Secondary)
                    if (trip != null) {
                        Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                            T(fmtEff(trip.predictedEff), 21, true)
                            Spacer(GlanceModifier.width(4.dp))
                            T(unit, 9, color = Secondary)
                        }
                    } else {
                        T("—", 20, true)
                        T(if (v == null) "Set up vehicle" else "No estimate yet", 9, color = Secondary)
                    }
                }
            }
        } else {
            Row(GlanceModifier.fillMaxWidth().defaultWeight()) {
                Tile("go-maps") {
                    T(route?.let { "TO ${snap.dest?.label?.uppercase() ?: "DESTINATION"}" } ?: "COMMUTE", 9, true, Secondary)
                    if (route != null) {
                        T(fmtDur(route.durationMin), 26, true)
                        T("${fmtKm(route.distanceKm)} · ${route.traffic.label}", 10, color = trafficColor(route.traffic))
                        T(if (s.settings.showEta) "ETA ${fmtTime(snap.updatedAt + (route.durationMin * 60_000).toLong())}" else "Usual ${fmtDur(route.staticMin)}", 9, color = Secondary)
                    } else {
                        T("—", 20, true)
                        T(if (s.home == null || s.work == null) "Set Home & Work" else "No route yet", 10, color = Secondary)
                    }
                }
                Tile("efficiency") {
                    T("FUEL ECONOMY", 9, true, Secondary)
                    if (trip != null) {
                        T(fmtEff(trip.predictedEff), 20, true)
                        T(unit, 10, color = Secondary)
                        LinearProgressIndicator(
                            progress = economyRating?.progress ?: 0.05f,
                            modifier = GlanceModifier.fillMaxWidth().height(4.dp), color = economyRating?.color ?: Accent,
                            backgroundColor = cp(0xFF333B49, 0xFF333B49),
                        )
                        T("${economyRating?.label ?: "PREDICTED"} · $economyComparison", 9, true, economyRating?.color ?: Secondary)
                    } else {
                        T("—", 20, true)
                        T(if (v == null) "Set up vehicle" else "No mileage data", 10, color = Secondary)
                    }
                }
            }
            Row(GlanceModifier.fillMaxWidth().defaultWeight()) {
                Tile("cost") {
                    T("TRIP COST", 9, true, Secondary)
                    when {
                        trip?.cost != null -> {
                            T(fmtRupees(trip.cost), 20, true)
                            T("${fmtAmount(trip.consumption)} ${v?.fuel?.consumptionUnit ?: "L"}", 10, color = Secondary)
                            T(trip.priceSource ?: "Fuel price estimate", 9, color = Secondary)
                        }
                        trip != null -> { T("Price not set", 13, true); T("Using mileage estimate", 9, color = Secondary) }
                        else -> { T("—", 20, true); T("No trip yet", 10, color = Secondary) }
                    }
                    if (trip != null) {
                        LinearProgressIndicator(
                            progress = costRating?.progress ?: 0.05f,
                            modifier = GlanceModifier.fillMaxWidth().height(4.dp), color = costRating?.color ?: Accent,
                            backgroundColor = cp(0xFF333B49, 0xFF333B49),
                        )
                        T("${costRating?.label ?: "—"} · COST VS BASELINE", 8, true, costRating?.color ?: Secondary)
                    }
                }
                Tile("go-weather") {
                    val w = snap.weather
                    T("WEATHER", 9, true, Secondary)
                    if (w != null) {
                        T("${w.emoji} ${w.tempC.toInt()}°C", 18, true)
                        T(w.label, 10, color = Secondary)
                        T("Humidity ${w.humidity}%", 9, color = Secondary)
                    } else { T("—", 20, true); T("No data yet", 10, color = Secondary) }
                }
            }
        }
    }
}