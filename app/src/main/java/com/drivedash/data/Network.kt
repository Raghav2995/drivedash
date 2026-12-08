package com.drivedash.data

import android.content.Context
import com.drivedash.BuildConfig
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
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
    val historicTrafficTravelTimeInSeconds: Int? = null,
    val departureTime: String? = null,
    val arrivalTime: String? = null,
)
@Serializable data class TtTrafficSection(val simpleCategory: String? = null)
@Serializable data class TtGeometryPoint(val latitude: Double, val longitude: Double)
@Serializable data class TtRouteLeg(val points: List<TtGeometryPoint> = emptyList())
@Serializable data class TtRoute(val summary: TtSummary, val sections: List<TtTrafficSection> = emptyList(), val legs: List<TtRouteLeg> = emptyList())
@Serializable data class TtRoutes(val routes: List<TtRoute> = emptyList())
@Serializable data class TtAlongRoutePoint(val lat: Double, val lon: Double)
@Serializable data class TtAlongRouteShape(val points: List<TtAlongRoutePoint>)
@Serializable data class TtAlongRouteBody(val route: TtAlongRouteShape)
@Serializable data class TtAlongRouteSummary(val totalResults: Int = 0)
@Serializable data class TtAlongRouteResponse(val summary: TtAlongRouteSummary? = null)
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
        @Query("departAt") departAt: String? = "now",
        @Query("arriveAt") arriveAt: String? = null,
        @Query("computeTravelTimeFor") all: String = "all",
        @Query("sectionType") sectionType: String = "traffic",
    ): TtRoutes

    @POST("search/2/searchAlongRoute/{query}.json")
    suspend fun petrolStationsAlongRoute(
        @Path("query") query: String = "petrol",
        @Query("maxDetourTime") maxDetourTime: Int = 300,
        @Query("categorySet") categorySet: String = "7311",
        @Query("limit") limit: Int = 20,
        @Query("view") view: String = "IN",
        @Body body: TtAlongRouteBody,
    ): TtAlongRouteResponse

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
    @SerialName("visibility") val visibilityMeters: Double? = null,
)
@Serializable data class OmHourly(@SerialName("precipitation_probability") val pop: List<Int?> = emptyList())
@Serializable data class OmResponse(val current: OmCurrent? = null, val hourly: OmHourly? = null)

interface WeatherApi {
    @GET("v1/forecast")
    suspend fun get(
        @Query("latitude") lat: Double,
        @Query("longitude") lng: Double,
        @Query("current") current: String = "temperature_2m,relative_humidity_2m,weather_code,wind_speed_10m,is_day,visibility",
        @Query("hourly") hourly: String = "precipitation_probability",
        @Query("forecast_hours") hours: Int = 1,
        @Query("timezone") tz: String = "auto",
    ): OmResponse
}

// ---------- Wikipedia REST (vehicle photo) ----------
@Serializable data class WikiImg(val source: String)
@Serializable data class WikiSummary(val type: String? = null, val thumbnail: WikiImg? = null)
@Serializable data class WikiSearchPage(val thumbnail: WikiImg? = null)
@Serializable data class WikiSearchQuery(val pages: List<WikiSearchPage> = emptyList())
@Serializable data class WikiSearchResponse(val query: WikiSearchQuery? = null)

interface CommonsApi {
    @GET("w/api.php")
    suspend fun searchImages(
        @Query("action") action: String = "query",
        @Query("generator") generator: String = "search",
        @Query("gsrsearch") query: String,
        @Query("gsrnamespace") namespace: Int = 6,
        @Query("gsrlimit") limit: Int = 10,
        @Query("prop") properties: String = "imageinfo",
        @Query("iiprop") imageProperties: String = "url",
        @Query("iiurlwidth") thumbWidth: Int = 900,
        @Query("format") format: String = "json",
        @Query("formatversion") formatVersion: Int = 2,
    ): JsonElement
}

interface WikiApi {
    @GET("api/rest_v1/page/summary/{title}")
    suspend fun summary(@Path("title") title: String): WikiSummary

    @GET("w/api.php")
    suspend fun search(
        @Query("action") action: String = "query",
        @Query("generator") generator: String = "search",
        @Query("gsrsearch") query: String,
        @Query("gsrlimit") limit: Int = 3,
        @Query("prop") properties: String = "pageimages",
        @Query("piprop") image: String = "thumbnail",
        @Query("pithumbsize") size: Int = 800,
        @Query("format") format: String = "json",
        @Query("formatversion") formatVersion: Int = 2,
    ): WikiSearchResponse
}

@Serializable
data class ApiMitraFuelRow(
    val location: String? = null,
    val petrol: JsonElement? = null,
    val diesel: JsonElement? = null,
)

@Serializable
data class ApiMitraFuelResponse(
    val status: String = "",
    val location: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("fetched_at") val fetchedAt: String? = null,
    val price: ApiMitraFuelRow? = null,
    val petrol: JsonElement? = null,
    val diesel: JsonElement? = null,
)

@Serializable
data class PpacLatestData(
    val date: String = "",
    val petrol: Map<String, Double> = emptyMap(),
    val diesel: Map<String, Double> = emptyMap(),
)
@Serializable
data class PpacLatestMeta(
    val attribution: String? = null,
    @SerialName("source_posted_date") val sourcePostedDate: String? = null,
    @SerialName("latest_fetched_at") val latestFetchedAt: String? = null,
)
@Serializable
data class PpacLatestResponse(
    val success: Boolean = false,
    val data: PpacLatestData? = null,
    val meta: PpacLatestMeta? = null,
)

interface ApiMitraFuelApi {
    @GET("fuel")
    suspend fun city(@Query("city") city: String): ApiMitraFuelResponse
}
interface PpacFuelApi {
    @GET("v1/prices/latest")
    suspend fun latest(): PpacLatestResponse
}

// FuelEconomy.gov shared My MPG owner reports.
interface EpaMpgApi {
    @GET("ws/rest/vehicle/menu/options")
    suspend fun options(
        @Query("year") year: Int,
        @Query("make") make: String,
        @Query("model") model: String,
        @Query("format") format: String = "json",
    ): JsonElement

    @GET("ws/rest/vehicle/{id}")
    suspend fun vehicle(@Path("id") id: String, @Query("format") format: String = "json"): JsonElement

    @GET("ws/rest/ympg/shared/ympgVehicle/{id}")
    suspend fun sharedSummary(@Path("id") id: String, @Query("format") format: String = "json"): JsonElement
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

    private val apimitraClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val req = chain.request()
            val out = if (BuildConfig.APIMITRA_API_KEY.isNotBlank())
                req.newBuilder().header("x-api-key", BuildConfig.APIMITRA_API_KEY).build()
            else req
            chain.proceed(out)
        }.build()
    private val plain = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("User-Agent", "DriveDash/1.1 (Android; https://www.mediawiki.org/wiki/API:Etiquette)").build())
        }.build()

    private fun retrofit(base: String, c: OkHttpClient) = Retrofit.Builder()
        .baseUrl(if (base.endsWith("/")) base else "$base/")
        .client(c)
        .addConverterFactory(AppJson.asConverterFactory("application/json".toMediaType()))
        .build()

    val tomtom: TomTomApi = retrofit(BuildConfig.TOMTOM_BASE_URL, tomtomClient).create(TomTomApi::class.java)
    val weather: WeatherApi = retrofit("https://api.open-meteo.com/", plain).create(WeatherApi::class.java)
    val wiki: WikiApi = retrofit("https://en.wikipedia.org/", plain).create(WikiApi::class.java)
    val commons: CommonsApi = retrofit("https://commons.wikimedia.org/", plain).create(CommonsApi::class.java)
    val apimitraFuel: ApiMitraFuelApi = retrofit("https://api.apimitra.in/", apimitraClient).create(ApiMitraFuelApi::class.java)
    val ppacFuel: PpacFuelApi = retrofit("https://india-petroleum-api.vercel.app/", plain).create(PpacFuelApi::class.java)
    val epaMpg: EpaMpgApi = retrofit("https://www.fueleconomy.gov/", plain).create(EpaMpgApi::class.java)

    companion object {
        @Volatile private var inst: Api? = null
        fun get(ctx: Context): Api = inst ?: synchronized(this) { inst ?: Api(ctx.applicationContext).also { inst = it } }
    }
}
