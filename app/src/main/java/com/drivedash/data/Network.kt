package com.drivedash.data

import android.content.Context
import com.drivedash.BuildConfig
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.http.*
import java.util.concurrent.TimeUnit

// ---------- TomTom (routing with live traffic + search) ----------
@Serializable
data class TtSummary(
    val lengthInMeters: Int = 0, val travelTimeInSeconds: Int = 0,
    val noTrafficTravelTimeInSeconds: Int? = null, val trafficDelayInSeconds: Int? = null,
)
@Serializable data class TtRoute(val summary: TtSummary)
@Serializable data class TtRoutes(val routes: List<TtRoute> = emptyList())
@Serializable data class TtPos(val lat: Double, val lon: Double)
@Serializable data class TtAddress(val freeformAddress: String? = null)
@Serializable data class TtPoi(val name: String? = null)
@Serializable data class TtResult(val address: TtAddress? = null, val poi: TtPoi? = null, val position: TtPos)
@Serializable data class TtSearch(val results: List<TtResult> = emptyList())

interface TomTomApi {
    /** locs = "lat,lon:lat,lon". computeTravelTimeFor=all also returns the no-traffic time. */
    @GET("routing/1/calculateRoute/{locs}/json")
    suspend fun route(
        @Path("locs", encoded = true) locs: String,
        @Query("traffic") traffic: Boolean = true,
        @Query("travelMode") mode: String = "car",
        @Query("routeType") type: String = "fastest",
        @Query("departAt") departAt: String = "now",
        @Query("computeTravelTimeFor") all: String = "all",
    ): TtRoutes

    @GET("search/2/search/{query}.json")
    suspend fun search(
        @Path("query") query: String,
        @Query("typeahead") typeahead: Boolean = true,
        @Query("countrySet") countries: String = "IN",
        @Query("limit") limit: Int = 6,
    ): TtSearch
}

// ---------- Open-Meteo (no key) ----------
@Serializable
data class OmCurrent(
    @SerialName("temperature_2m") val temp: Double,
    @SerialName("relative_humidity_2m") val humidity: Int = 0,
    @SerialName("weather_code") val code: Int = 0,
    @SerialName("wind_speed_10m") val wind: Double = 0.0,
    @SerialName("is_day") val isDay: Int = 1,
)
@Serializable data class OmHourly(@SerialName("precipitation_probability") val pop: List<Int?> = emptyList())
@Serializable data class OmResponse(val current: OmCurrent? = null, val hourly: OmHourly? = null)

interface WeatherApi {
    @GET("v1/forecast")
    suspend fun get(
        @Query("latitude") lat: Double,
        @Query("longitude") lng: Double,
        @Query("current") current: String = "temperature_2m,relative_humidity_2m,weather_code,wind_speed_10m,is_day",
        @Query("hourly") hourly: String = "precipitation_probability",
        @Query("forecast_hours") hours: Int = 1,
        @Query("timezone") tz: String = "auto",
    ): OmResponse
}

// ---------- Wikipedia REST (vehicle photo) ----------
@Serializable data class WikiImg(val source: String)
@Serializable data class WikiSummary(val type: String? = null, val thumbnail: WikiImg? = null)

interface WikiApi {
    @GET("api/rest_v1/page/summary/{title}")
    suspend fun summary(@Path("title") title: String): WikiSummary
}

class Api private constructor(ctx: Context) {
    // TomTom key is sent as a query parameter. If you use your own proxy, leave TOMTOM_API_KEY empty.
    private val tomtomClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val req = chain.request()
            val out = if (BuildConfig.TOMTOM_API_KEY.isNotBlank())
                req.newBuilder().url(req.url.newBuilder().addQueryParameter("key", BuildConfig.TOMTOM_API_KEY).build()).build()
            else req
            chain.proceed(out)
        }.build()

    private val plain = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("User-Agent", "DriveDash/1.0 (Android)").build())
        }.build()

    private fun retrofit(base: String, c: OkHttpClient) = Retrofit.Builder()
        .baseUrl(if (base.endsWith("/")) base else "$base/")
        .client(c)
        .addConverterFactory(AppJson.asConverterFactory("application/json".toMediaType()))
        .build()

    val tomtom: TomTomApi = retrofit(BuildConfig.TOMTOM_BASE_URL, tomtomClient).create(TomTomApi::class.java)
    val weather: WeatherApi = retrofit("https://api.open-meteo.com/", plain).create(WeatherApi::class.java)
    val wiki: WikiApi = retrofit("https://en.wikipedia.org/", plain).create(WikiApi::class.java)

    companion object {
        @Volatile private var inst: Api? = null
        fun get(ctx: Context): Api = inst ?: synchronized(this) { inst ?: Api(ctx.applicationContext).also { inst = it } }
    }
}
