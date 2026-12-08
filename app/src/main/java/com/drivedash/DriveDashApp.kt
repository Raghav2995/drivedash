package com.drivedash

import android.app.Application
import android.content.Context
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import okhttp3.OkHttpClient
import com.drivedash.work.Scheduler

class DriveDashApp : Application(), SingletonImageLoader.Factory {
    override fun onCreate() {
        super.onCreate()
        Scheduler.schedule(this)
    }

    override fun newImageLoader(context: Context): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                add(
                    OkHttpNetworkFetcherFactory(
                        callFactory = {
                            OkHttpClient.Builder()
                                .addInterceptor { chain ->
                                    chain.proceed(
                                        chain.request().newBuilder()
                                            .header("User-Agent", "DriveDash/1.1 (Android app; package com.drivedash)")
                                            .build(),
                                    )
                                }
                                .build()
                        },
                    ),
                )
            }
            .build()
}
