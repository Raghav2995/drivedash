package com.drivedash.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.*
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.color.ColorProvider as dayNightColorProvider
import androidx.glance.unit.ColorProvider as GlanceColorProvider
import androidx.glance.layout.*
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
private val Primary = cp(0xFF111827, 0xFFF3F5F9)
private val Secondary = cp(0xFF5B6475, 0xFF9AA3B5)
private val Accent = cp(0xFF006688, 0xFF7FD6FF)
private val WidgetHostKey = ActionParameters.Key<String>(com.drivedash.LaunchActivity.EXTRA_WIDGET_HOST)
private fun trafficColor(t: Traffic?) = when (t) {
    Traffic.CLEAR -> cp(0xFF1B8A4B, 0xFF5BD68A)
    Traffic.MODERATE -> cp(0xFFB26A00, 0xFFFFC857)
    Traffic.HEAVY -> cp(0xFFC2410C, 0xFFFF8A4C)
    Traffic.SEVERE -> cp(0xFFB91C1C, 0xFFFF6B6B)
    null -> Secondary
}

class DriveDashWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = Prefs(context).state.first()
        provideContent { GlanceTheme { WidgetContent(state) } }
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
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) = Scheduler.refreshNow(context)
}

@Composable
private fun T(text: String, size: Int, bold: Boolean = false, color: GlanceColorProvider = Primary) =
    Text(text, maxLines = 1, style = TextStyle(color = color, fontSize = size.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal))

@Composable
private fun RowScope.Tile(host: String, content: @Composable ColumnScope.() -> Unit) {
    Box(GlanceModifier.defaultWeight().fillMaxHeight().padding(3.dp)) {
        Column(
            modifier = GlanceModifier.fillMaxSize().padding(8.dp)
                .background(ImageProvider(R.drawable.tile_bg))
                .clickable(actionStartActivity(com.drivedash.LaunchActivity::class.java, actionParametersOf(WidgetHostKey to host))),
            verticalAlignment = Alignment.Vertical.CenterVertically,
            content = content,
        )
    }
}

@Composable
private fun WidgetContent(s: AppState) {
    val snap = s.snapshot
    val route = snap.route
    val trip = snap.trip
    val v = s.vehicle
    val unit = v?.fuel?.unit ?: "km/l"

    Column(GlanceModifier.fillMaxSize().background(ImageProvider(R.drawable.widget_bg)).padding(8.dp)) {
        Row(GlanceModifier.fillMaxWidth().defaultWeight()) {
            // 1 — Navigation / commute (opens Google Maps to the CURRENT Home/Work destination, resolved at tap time)
            Tile("go-maps") {
                Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                    Image(ImageProvider(R.drawable.ic_nav), "Navigate", GlanceModifier.size(12.dp), colorFilter = ColorFilter.tint(Accent))
                    Spacer(GlanceModifier.width(3.dp))
                    T(snap.dest?.let { "To ${it.label}" } ?: "Commute", 11, color = Secondary)
                }
                if (route != null) {
                    T(fmtDur(route.durationMin), 20, true)
                    T(fmtKm(route.distanceKm), 11, color = Secondary)
                    T(if (s.settings.showEta) "ETA ${fmtTime(snap.updatedAt + (route.durationMin * 60_000).toLong())}"
                      else "Usual ${fmtDur(route.staticMin)}", 11, color = Secondary)
                    T("● ${route.traffic.label}", 11, true, trafficColor(route.traffic))
                } else {
                    T("—", 20, true)
                    T(if (s.home == null || s.work == null) "Set Home & Work" else "No data yet", 11, color = Secondary)
                }
            }
            // 2 — Predicted fuel economy
            Tile("efficiency") {
                T("PREDICTED", 10, color = Secondary)
                if (trip != null) {
                    T(fmtEff(trip.predictedEff), 20, true)
                    T(unit, 11, color = Secondary)
                    LinearProgressIndicator(
                        progress = (trip.predictedEff / trip.baselineEff / 1.2).toFloat().coerceIn(0.05f, 1f),
                        modifier = GlanceModifier.fillMaxWidth().height(4.dp),
                        color = Accent, backgroundColor = cp(0x22000000, 0x33FFFFFF),
                    )
                    T(v?.claimedEfficiency?.let { "Claimed ${fmtEff(it)}" } ?: "Base ${fmtEff(trip.baselineEff)}", 11, color = Secondary)
                } else { T("—", 20, true); T(if (v == null) "Set up vehicle" else "Add mileage", 11, color = Secondary) }
            }
            // 3 — Trip cost
            Tile("cost") {
                T("TRIP COST", 10, color = Secondary)
                when {
                    trip?.cost != null -> {
                        T(fmtRupees(trip.cost), 20, true)
                        T("${fmtAmount(trip.consumption)} ${v?.fuel?.consumptionUnit ?: "L"}", 11, color = Secondary)
                        T("@ ${fmtAmount(trip.priceUsed ?: 0.0)}${v?.fuel?.priceUnit ?: ""}", 11, color = Secondary)
                    }
                    trip != null -> { T("Set price", 16, true); T("${fmtAmount(trip.consumption)} ${v?.fuel?.consumptionUnit ?: "L"}", 11, color = Secondary) }
                    else -> { T("—", 20, true); T("No trip yet", 11, color = Secondary) }
                }
            }
            // 4 — Weather (native weather app, else in-app page; resolved at tap time)
            Tile("go-weather") {
                val w = snap.weather
                T("WEATHER", 10, color = Secondary)
                if (w != null) {
                    T("${w.emoji} ${w.tempC.toInt()}°C", 18, true)
                    T(w.label, 11, color = Secondary)
                    T("💧${w.humidity}%" + (w.rainPct?.let { " ☔$it%" } ?: ""), 11, color = Secondary)
                } else { T("—", 20, true); T("No data yet", 11, color = Secondary) }
            }
        }
        Box(GlanceModifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 1.dp).clickable(actionRunCallback<RefreshAction>())) {
            val footer = when {
                snap.updatedAt == 0L -> "Open DriveDash to set up · tap to refresh"
                snap.notice != null -> "⚠ ${snap.notice}"
                else -> "Updated ${fmtTime(snap.updatedAt)} · estimates"
            }
            T(footer, 9, color = Secondary)
        }
    }
}
