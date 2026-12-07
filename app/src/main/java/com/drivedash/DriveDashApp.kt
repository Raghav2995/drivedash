package com.drivedash

import android.app.Application
import com.drivedash.work.Scheduler

class DriveDashApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Scheduler.schedule(this)
    }
}
