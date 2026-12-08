package com.drivedash.widget

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.*
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.CircularProgressIndicator
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.color.ColorProvider as dayNightColorProvider
import androidx.glance.layout.*
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider as GlanceColorProvider
import com.drivedash.LaunchActivity
import com.drivedash.R
import com.drivedash.domain.*
import com.drivedash.util.*
import kotlin.math.roundToInt

/*
 * "Minimal" widget style: one flat surface, one hero number, whitespace instead of boxes, and a single accent
 * colour taken from the app palette. Everything else is neutral. Same data and tap targets as Classic.
 * (Glance has no custom fonts, blur or gradients inside the widget, so polish comes from type scale and spacing.)
 */

private val MinHostKey = ActionParameters.Key<String>(LaunchActivity.EXTRA_WIDGET_HOST)
private fun go(host: String) = actionStartActivity(LaunchActivity::class.java, actionParametersOf(MinHostKey to host))

private class MinPalette(
    val primary: GlanceColorProvider,
    val secondary: GlanceColorProvider,
    val hair: GlanceColorProvider,
    val track: GlanceColorProvider,
    val accent: GlanceColorProvider,
    val bg: Int,
    val traffic: (Traffic?) -> GlanceColorProvider,
)

/** Follows the app's light/dark choice when it is forced; follows the system otherwise. */
private fun minPalette(ui: UiSettings): MinPalette {
    val dark: Boolean? = when (ui.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> null
    }
    fun c(day: Long, night: Long): GlanceColorProvider = when (dark) {
        true -> dayNightColorProvider(day = Color(night), night = Color(night))
        false -> dayNightColorProvider(day = Color(day), night = Color(day))
        null -> dayNightColorProvider(day = Color(day), night = Color(night))
    }
    val ember = ui.palette == ThemePalette.EMBER
    val secondary = c(0xFF5F6673, 0xFF9AA1AE)
    return MinPalette(
        primary = c(0xFF14171C, 0xFFF4F5F7),
        secondary = secondary,
        hair = c(0x1F000000, 0x26FFFFFF),
        track = c(0x1A000000, 0x26FFFFFF),
        accent = if (ember) c(0xFF965000, 0xFFFFBB73) else c(0xFF006A8C, 0xFF7DD9FA),
        bg = when (dark) {
            true -> R.drawable.widget_min_bg_dark
            false -> R.drawable.widget_min_bg_light
            null -> R.drawable.widget_min_bg
        },
        traffic = { t ->
            when (t) {
                Traffic.CLEAR -> c(0xFF1B8A4B, 0xFF5BD68A)
                Traffic.MODERATE -> c(0xFFB26A00, 0xFFFFC857)
                Traffic.HEAVY -> c(0xFFC2410C, 0xFFFF8A4C)
                Traffic.SEVERE -> c(0xFFB91C1C, 0xFFFF6B6B)
                null -> secondary
            }
        },
    )
}

@Composable
private fun MT(text: String, size: Int, color: GlanceColorProvider, weight: FontWeight = FontWeight.Normal) =
    Text(text, maxLines = 1, style = TextStyle(color = color, fontSize = size.sp, fontWeight = weight, fontFamily = FontFamily.SansSerif))

private fun durationParts(min: Double): List<Pair<String, String>> {
    val m = min.roundToInt()
    return if (m < 60) listOf(m.toString() to "min") else listOf((m / 60).toString() to "h", "%02d".format(m % 60) to "m")
}

@Composable
private fun RowScope.MinStat(host: String, value: String, caption: String, p: MinPalette, compact: Boolean) {
    Column(GlanceModifier.defaultWeight().clickable(go(host))) {
        MT(value, if (compact) 15 else 20, p.primary, FontWeight.Medium)
        MT(caption, if (compact) 9 else 10, p.secondary)
    }
}

@Composable
internal fun MinimalWidgetContent(s: AppState) {
    val p = minPalette(s.settings)
    val snap = s.snapshot
    val route = snap.route
    val trip = snap.trip
    val compact = LocalSize.current.height < 180.dp
    val tColor = p.traffic(route?.traffic)

    Column(
        GlanceModifier.fillMaxSize().background(ImageProvider(p.bg))
            .padding(horizontal = 18.dp, vertical = if (compact) 10.dp else 14.dp),
    ) {
        // Header: destination + traffic word on the left, refresh on the right.
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
            MT(if (route != null) "TO ${snap.dest?.label?.uppercase() ?: "DESTINATION"}" else "DRIVEDASH", 10, p.secondary, FontWeight.Medium)
            if (route != null) {
                Spacer(GlanceModifier.width(8.dp))
                MT("● ${route.traffic.label.uppercase()}", 10, tColor, FontWeight.Medium)
            }
            Spacer(GlanceModifier.defaultWeight())
            if (snap.notice != null && !s.widgetRefreshing) {
                MT("⚠", 11, p.accent)
                Spacer(GlanceModifier.width(8.dp))
            }
            if (s.widgetRefreshing) CircularProgressIndicator(GlanceModifier.size(16.dp), color = p.accent)
            else Image(
                ImageProvider(R.drawable.ic_refresh), "Refresh now",
                GlanceModifier.size(20.dp).clickable(actionRunCallback<RefreshAction>()),
                colorFilter = ColorFilter.tint(p.secondary),
            )
        }

        // Hero: the commute time. Tapping it opens navigation to the current Home/Work destination.
        Column(
            GlanceModifier.fillMaxWidth().defaultWeight().clickable(go("go-maps")),
            verticalAlignment = Alignment.Vertical.CenterVertically,
        ) {
            if (route != null) {
                Row(verticalAlignment = Alignment.Vertical.Bottom) {
                    durationParts(route.durationMin).forEach { (num, unit) ->
                        MT(num, if (compact) 34 else 46, p.primary, FontWeight.Medium)
                        Spacer(GlanceModifier.width(3.dp))
                        MT(unit, if (compact) 14 else 18, p.secondary)
                        Spacer(GlanceModifier.width(8.dp))
                    }
                }
                val delayMin = (route.durationMin - route.staticMin).coerceAtLeast(0.0)
                if (!compact) {
                    Spacer(GlanceModifier.height(6.dp))
                    // Bar = share of the trip lost to traffic.
                    LinearProgressIndicator(
                        progress = (delayMin / route.durationMin).toFloat().coerceIn(0.03f, 1f),
                        modifier = GlanceModifier.fillMaxWidth().height(3.dp),
                        color = tColor, backgroundColor = p.track,
                    )
                    Spacer(GlanceModifier.height(6.dp))
                }
                val parts = listOf(
                    fmtKm(route.distanceKm),
                    if (delayMin >= 1.0) "+${delayMin.roundToInt()} min traffic" else "no delay",
                    if (s.settings.showEta) "ETA ${fmtTime(snap.updatedAt + (route.durationMin * 60_000).toLong())}"
                    else "usual ${fmtDur(route.staticMin)}",
                )
                MT(parts.joinToString(" · "), 12, p.secondary)
            } else {
                MT("—", if (compact) 34 else 46, p.primary, FontWeight.Medium)
                MT(
                    when {
                        s.home == null || s.work == null -> "Set Home & Work in DriveDash"
                        snap.updatedAt == 0L -> "Waiting for the first update…"
                        else -> "No route available"
                    }, 12, p.secondary,
                )
            }
        }

        if (!compact) {
            Spacer(GlanceModifier.height(4.dp))
            Box(GlanceModifier.fillMaxWidth().height(1.dp).background(p.hair)) {}
            Spacer(GlanceModifier.height(10.dp))
        }
        val w = snap.weather
        Row(GlanceModifier.fillMaxWidth()) {
            MinStat("efficiency", trip?.let { fmtEff(it.predictedEff) } ?: "—", s.vehicle?.fuel?.unit ?: "km/l", p, compact)
            MinStat(
                "cost",
                trip?.cost?.let(::fmtRupees) ?: if (trip != null) "Set price" else "—",
                "trip cost", p, compact,
            )
            MinStat("go-weather", w?.let { "${it.tempC.toInt()}°" } ?: "—", w?.let { "${it.emoji} ${it.label}" } ?: "weather", p, compact)
        }
    }
}
