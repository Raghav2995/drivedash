package com.drivedash.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

object Launchers {
    private val WEATHER_PKGS = listOf(
        "com.google.android.apps.weather", "com.sec.android.daemonapp", "com.miui.weather2", "com.oneplus.weather",
        "com.coloros.weather2", "com.oplus.weather", "com.vivo.weather", "com.huawei.android.totemweather",
        "com.accuweather.android", "com.weather.Weather",
    )

    /** Android has no universal weather intent: try CATEGORY_APP_WEATHER, then known OEM/third-party apps. */
    fun weatherIntent(ctx: Context): Intent? {
        val pm = ctx.packageManager
        runCatching { Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_WEATHER) }
            .getOrNull()?.let { if (it.resolveActivity(pm) != null) return it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        for (p in WEATHER_PKGS) pm.getLaunchIntentForPackage(p)?.let { return it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        return null
    }

    /** Returns true if an external weather app was launched. */
    fun openWeather(ctx: Context): Boolean {
        val i = weatherIntent(ctx) ?: return false
        return try { ctx.startActivity(i); true } catch (e: ActivityNotFoundException) { false }
    }

    fun openMaps(ctx: Context, lat: Double, lng: Double) {
        val nav = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$lat,$lng&mode=d"))
            .setPackage("com.google.android.apps.maps").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { ctx.startActivity(nav) } catch (e: ActivityNotFoundException) {
            val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/dir/?api=1&destination=$lat,$lng&travelmode=driving"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { ctx.startActivity(web) }
        }
    }

    fun deepLink(ctx: Context, host: String): Intent =
        Intent(Intent.ACTION_VIEW, Uri.parse("drivedash://$host")).setPackage(ctx.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
}
