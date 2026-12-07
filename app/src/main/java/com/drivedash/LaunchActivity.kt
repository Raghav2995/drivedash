package com.drivedash

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.drivedash.data.Prefs
import com.drivedash.domain.Dest
import com.drivedash.util.Launchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Invisible trampoline for widget taps: decides at TAP time (using the freshest snapshot) where to go. */
class LaunchActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val host = intent?.data?.host
        lifecycleScope.launch {
            val s = Prefs(this@LaunchActivity).state.first()
            when (host) {
                "go-maps" -> {
                    val target = when (s.snapshot.dest) { Dest.HOME -> s.home; Dest.WORK -> s.work; null -> null }
                    if (target != null) Launchers.openMaps(this@LaunchActivity, target.lat, target.lng)
                    else startActivity(Intent(this@LaunchActivity, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                "go-weather" -> if (!Launchers.openWeather(this@LaunchActivity)) startActivity(Launchers.deepLink(this@LaunchActivity, "weather")
                    .setClass(this@LaunchActivity, MainActivity::class.java))
            }
            finish()
        }
    }
}
