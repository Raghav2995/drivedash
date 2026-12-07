package com.drivedash

import android.app.Application
import android.content.Context
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.drivedash.work.Scheduler

class DriveDashApp : Application(), SingletonImageLoader.Factory {
    override fun onCreate() {
        super.onCreate()
        Scheduler.schedule(this)
    }

    override fun newImageLoader(context: Context): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory()) }
            .build()
}
