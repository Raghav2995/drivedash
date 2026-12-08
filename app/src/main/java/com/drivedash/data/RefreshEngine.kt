package com.drivedash.data

import android.content.Context
import androidx.glance.appwidget.updateAll
import com.drivedash.BuildConfig
import com.drivedash.domain.*
import com.drivedash.widget.DriveDashWidget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import retrofit2.HttpException
import java.io.IOException

/**
 * One refresh = location -> weather -> Home/Work decision -> traffic route -> prediction -> cost -> widget.
 * API-cost controls: the route call is skipped when the last route is < 8 min old, same destination and the
 * user moved < 300 m (unless forced); the weather call is skipped when < 9 min old. Failures keep cached data.
 */
private data class LiveFuelPrices(val requestedCity: String, val location: String, val values: Map<String, Price>, val usedDelhiFallback: Boolean = false)

class RefreshEngine(private val ctx: Context) {
    private val prefs = Prefs(ctx)
    private val api = Api.get(ctx)

    suspend fun refresh(force: Boolean = false) {
        val state = prefs.state.first()
        val old = state.snapshot
        val now = System.currentTimeMillis()
        val notices = mutableListOf<String>()
        val fix = LocationProvider.current(ctx)
        var snap = old
        var dest: Dest? = state.lastDest

        if (fix == null) {
            notices += when {
                !LocationProvider.hasPermission(ctx) -> "Location permission needed"
                !LocationProvider.gpsOn(ctx) -> "GPS is off"
                else -> "Location unavailable – showing last data"
            }
        } else {
            snap = snap.copy(lat = fix.lat, lng = fix.lng)
            val moved = if (old.lat != null && old.lng != null)
                Geo.distanceM(old.lat, old.lng, fix.lat, fix.lng) else Double.MAX_VALUE
            if (old.locName == null || moved > 500)
                snap = snap.copy(locName = LocationProvider.reverseName(ctx, fix.lat, fix.lng) ?: old.locName)

            val w = old.weather
            if (force || w == null || now - w.fetchedAt > 9 * 60_000L || moved > 3000) {
                val nw = fetchWeather(fix, now)
                if (nw != null) snap = snap.copy(weather = nw) else notices += "Weather unavailable"
            }

            dest = HomeWorkResolver.resolve(fix.lat, fix.lng, fix.accuracy, state.home, state.work, state.lastDest)
            val target = when (dest) { Dest.HOME -> state.home; Dest.WORK -> state.work; null -> null }
            if (dest == null || target == null) {
                snap = snap.copy(dest = null, route = null)
                notices += "Set both Home and Work to see your commute"
            } else {
                val r0 = old.route?.takeIf { it.dest == dest }
                val reuse = !force && r0 != null && now - r0.fetchedAt < 3 * 60_000L &&
                    Geo.distanceM(r0.fromLat, r0.fromLng, fix.lat, fix.lng) < 300 &&
                    r0.timingMode == state.settings.commuteTimingMode && r0.requestedTime ==
                    state.settings.commuteTime.takeIf { state.settings.commuteTimingMode != CommuteTimingMode.LEAVE_NOW }
                val route = if (reuse) r0 else fetchRoute(
                    fix, target, dest, now, notices,
                    state.settings.commuteTimingMode,
                    state.settings.commuteTime,
                ) ?: r0
                if (route != null && now - route.fetchedAt > 20 * 60_000L)
                    notices += "Traffic data is ${(now - route.fetchedAt) / 60_000} min old"
                snap = snap.copy(dest = dest, route = route)
            }
        }

        var livePrices = state.livePrices
        var livePriceCity = state.livePriceCity
        var livePriceRequestedCity = state.livePriceRequestedCity
        var livePriceFetchedAt = state.livePriceFetchedAt
        var livePriceStatus = state.livePriceStatus
        val currentCity = snap.locName
        val priceCityChanged = currentCity != null &&
            fuelCityKey(currentCity) != fuelCityKey(livePriceRequestedCity ?: livePriceCity)
        if (currentCity != null && (force || priceCityChanged || livePriceFetchedAt == 0L || now - livePriceFetchedAt >= 6 * 60 * 60_000L)) {
            fetchLiveFuelPrices(currentCity, now)?.let {
                livePrices = it.values
                livePriceCity = it.location
                livePriceRequestedCity = it.requestedCity
                livePriceFetchedAt = now
                livePriceStatus = livePriceStatusFor(it)
            }
        }
        val finalSnapshot = snap.copy(
            updatedAt = if (fix != null) now else old.updatedAt,
            notice = notices.takeIf { it.isNotEmpty() }?.joinToString(" · "),
        )
        prefs.update { latest ->
            val merged = latest.copy(
                snapshot = finalSnapshot,
                lastDest = dest ?: latest.lastDest,
                livePrices = livePrices,
                livePriceCity = livePriceCity,
                livePriceRequestedCity = livePriceRequestedCity,
                livePriceFetchedAt = livePriceFetchedAt,
                livePriceStatus = livePriceStatus,
            )
            merged.copy(snapshot = finalSnapshot.copy(trip = TripCalculator.compute(merged, finalSnapshot.route)))
        }
        DriveDashWidget().updateAll(ctx)
    }

    /** Refresh fuel prices independently from route/weather refreshes. */
    suspend fun refreshLivePrices(city: String): Boolean {
        val now = System.currentTimeMillis()
        val prices = fetchLiveFuelPrices(city, now) ?: return false
        prefs.update { current ->
            val merged = current.copy(
                livePrices = prices.values,
                livePriceCity = prices.location,
                livePriceRequestedCity = prices.requestedCity,
                livePriceFetchedAt = now,
                livePriceRefreshing = false,
                livePriceStatus = livePriceStatusFor(prices),
            )
            merged.copy(snapshot = merged.snapshot.copy(trip = TripCalculator.compute(merged, merged.snapshot.route)))
        }
        DriveDashWidget().updateAll(ctx)
        return true
    }

    private suspend fun fetchLiveFuelPrices(city: String, now: Long): LiveFuelPrices? {
        val cityPrices = fetchCityFuelPrices(city, now)
        if (cityPrices != null) return cityPrices.copy(requestedCity = city)
        if (fuelCityKey(city) == "delhi") return null
        return fetchCityFuelPrices("Delhi", now)?.copy(requestedCity = city, usedDelhiFallback = true)
    }

    private suspend fun fetchCityFuelPrices(city: String, now: Long): LiveFuelPrices? {
        for (apiCity in apiCityCandidates(city)) {
            val mitra = runCatching { api.apimitraFuel.city(apiCity) }.getOrNull()
            if (mitra?.status == "ok") {
                val location = mitra.price?.location ?: mitra.location ?: apiCity
                val updateAt = parseInstant(mitra.updatedAt ?: mitra.fetchedAt, now)
                val values = buildMap {
                    (mitra.price?.petrol ?: mitra.petrol)?.priceValue()?.let { put(FuelType.PETROL.name, Price(it, updateAt, "API Mitra")) }
                    (mitra.price?.diesel ?: mitra.diesel)?.priceValue()?.let { put(FuelType.DIESEL.name, Price(it, updateAt, "API Mitra")) }
                }
                if (values.isNotEmpty() && fuelCityKey(location) == fuelCityKey(city))
                    return LiveFuelPrices(city, location, values)
            }
        }

        val slug = ppacCitySlug(city) ?: return null
        val response = runCatching { api.ppacFuel.latest() }.getOrNull() ?: return null
        val data = response.data?.takeIf { response.success } ?: return null
        val sourceDate = data.date.ifBlank { response.meta?.sourcePostedDate.orEmpty() }
        val updated = parseDate(sourceDate, now)
        val values = buildMap {
            data.petrol[slug]?.let { put(FuelType.PETROL.name, Price(it, updated, "PPAC · $sourceDate")) }
            data.diesel[slug]?.let { put(FuelType.DIESEL.name, Price(it, updated, "PPAC · $sourceDate")) }
        }
        return values.takeIf { it.isNotEmpty() }?.let { LiveFuelPrices(city, apiCityName(city), it) }
    }

    private fun livePriceStatusFor(prices: LiveFuelPrices): String {
        val source = prices.values.values.firstOrNull()?.source?.let { " · $it" }.orEmpty()
        return if (prices.usedDelhiFallback)
            "No live prices for ${prices.requestedCity}; showing Delhi prices$source"
        else
            "Updated for ${prices.location}$source"
    }
    private fun apiCityCandidates(raw: String): List<String> =
        when (fuelCityKey(raw)) {
            "gurugram" -> listOf("Gurgaon", "Gurugram")
            else -> listOf(apiCityName(raw))
        }
    private fun apiCityName(raw: String): String = when (fuelCityKey(raw)) {
        "delhi" -> "Delhi"
        "bangalore" -> "Bangalore"
        "mumbai" -> "Mumbai"
        "chennai" -> "Chennai"
        "kolkata" -> "Kolkata"
        else -> raw.substringBefore(",").trim()
    }

    private fun ppacCitySlug(raw: String): String? = when (fuelCityKey(raw)) {
        "delhi" -> "delhi"
        "mumbai" -> "mumbai"
        "chennai" -> "chennai"
        "kolkata" -> "kolkata"
        else -> null
    }

    private fun kotlinx.serialization.json.JsonElement.priceValue(): Double? = runCatching {
        (this as? JsonObject)?.get("price")?.jsonPrimitive?.content?.toDoubleOrNull()
            ?: toString().trim('"').toDoubleOrNull()
    }.getOrNull()

    private fun parseInstant(value: String?, fallback: Long): Long =
        value?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() } ?: fallback

    private fun parseDate(value: String, fallback: Long): Long =
        value.takeIf { it.isNotBlank() }?.let {
            runCatching { LocalDate.parse(it).atStartOfDay(ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli() }.getOrNull()
        } ?: fallback
    /** Re-derive mileage & cost from cached route after vehicle / price edits (no network). */
    suspend fun recompute() {
        prefs.update { s -> s.copy(snapshot = s.snapshot.copy(trip = TripCalculator.compute(s, s.snapshot.route))) }
        DriveDashWidget().updateAll(ctx)
    }

    private suspend fun fetchWeather(fix: Fix, now: Long): WeatherInfo? = try {
        val r = api.weather.get(fix.lat, fix.lng)
        r.current?.let { c ->
            val (label, emoji) = WeatherCodes.describe(c.code, c.isDay == 1)
            WeatherInfo(c.temp, label, emoji, c.humidity, c.wind, r.hourly?.pop?.firstOrNull(), now, c.visibilityMeters)
        }
    } catch (e: IOException) { null } catch (e: HttpException) { null } catch (e: SerializationException) { null }

    private suspend fun fetchRoute(
        fix: Fix,
        target: SavedPlace,
        dest: Dest,
        now: Long,
        notices: MutableList<String>,
        timingMode: CommuteTimingMode = CommuteTimingMode.LEAVE_NOW,
        requestedTime: String? = null,
    ): RouteInfo? {
        if (BuildConfig.TOMTOM_API_KEY.isBlank() && BuildConfig.TOMTOM_BASE_URL.contains("api.tomtom.com")) {
            notices += "TomTom API key not configured"; return null
        }
        return try {
            val locs = "${fix.lat},${fix.lng}:${target.lat},${target.lng}"
            val plannedAt = if (timingMode == CommuteTimingMode.LEAVE_NOW) null else nextPlannedTime(requestedTime, now)
            val dateTime = plannedAt?.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
            val response = when {
                timingMode == CommuteTimingMode.ARRIVE_BY && dateTime != null ->
                    api.tomtom.route(locs, departAt = null, arriveAt = dateTime)
                timingMode == CommuteTimingMode.DEPART_AT && dateTime != null ->
                    api.tomtom.route(locs, departAt = dateTime)
                else -> api.tomtom.route(locs)
            }
            val routeResult = response.routes.firstOrNull()
            val sm = routeResult?.summary
            if (sm == null || sm.lengthInMeters <= 0) { notices += "No route found"; return null }
            // TomTom travelTimeInSeconds is the traffic-aware route duration; keep that value for the ETA.
            val dur = sm.travelTimeInSeconds.toDouble().coerceAtLeast(60.0)
            val stat = (sm.noTrafficTravelTimeInSeconds ?: (sm.travelTimeInSeconds - (sm.trafficDelayInSeconds ?: 0)))
                .toDouble().coerceAtLeast(60.0)
            val incidents = routeResult?.sections.orEmpty().mapNotNull { it.simpleCategory?.uppercase() }.distinct()
            val fuelStops = routeResult?.let { fetchFuelStopsAlongRoute(it) }
            val apiDeparture = parseTomTomTime(sm.departureTime)
            val apiArrival = parseTomTomTime(sm.arrivalTime)
            val plannedEpoch = plannedAt?.toInstant()?.toEpochMilli()
            val departureAt = when (timingMode) {
                CommuteTimingMode.LEAVE_NOW -> apiDeparture
                CommuteTimingMode.DEPART_AT -> plannedEpoch ?: apiDeparture
                CommuteTimingMode.ARRIVE_BY -> apiDeparture ?: plannedEpoch?.minus((dur * 60_000).toLong())
            }
            val arrivalAt = when (timingMode) {
                CommuteTimingMode.ARRIVE_BY -> plannedEpoch ?: apiArrival
                CommuteTimingMode.LEAVE_NOW, CommuteTimingMode.DEPART_AT -> apiArrival ?: departureAt?.plus((dur * 60_000).toLong())
            }
            RouteInfo(
                sm.lengthInMeters / 1000.0, dur / 60.0, stat / 60.0,
                trafficOf(dur / stat), now, fix.lat, fix.lng, dest, incidents,
                timingMode, requestedTime.takeIf { timingMode != CommuteTimingMode.LEAVE_NOW },
                departureAt, arrivalAt, fuelStops,
            )
        } catch (e: HttpException) {
            notices += when (e.code()) {
                429 -> "Daily TomTom limit reached – showing cached"
                401, 403 -> "TomTom key rejected – check key & enabled APIs"
                else -> "Routing error ${e.code()} – showing cached"
            }; null
        } catch (e: IOException) { notices += "Offline – showing cached"; null
        } catch (e: SerializationException) { notices += "Unexpected routing response"; null }
    }

    private suspend fun fetchFuelStopsAlongRoute(route: TtRoute): Int? {
        val points = route.legs.flatMap { it.points }
        if (points.size < 2) return null
        val maxPoints = 100
        val sampled = if (points.size <= maxPoints) points else
            (0 until maxPoints).map { index -> points[index * (points.size - 1) / (maxPoints - 1)] }
        val body = TtAlongRouteBody(
            TtAlongRouteShape(sampled.map { TtAlongRoutePoint(it.latitude, it.longitude) })
        )
        return try {
            api.tomtom.petrolStationsAlongRoute(body = body).summary?.totalResults?.coerceAtLeast(0)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Fuel-stop search is supplementary; never discard a valid route if it is unavailable.
            null
        }
    }

    private fun nextPlannedTime(time: String?, nowMillis: Long): ZonedDateTime? {
        val localTime = time?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: return null
        val now = Instant.ofEpochMilli(nowMillis).atZone(ZoneId.systemDefault())
        var date = now.toLocalDate()
        if (!date.atTime(localTime).isAfter(now.toLocalDateTime())) date = date.plusDays(1)
        return date.atTime(localTime).atZone(ZoneId.systemDefault())
    }

    private fun parseTomTomTime(value: String?): Long? {
        if (value.isNullOrBlank()) return null
        return runCatching { OffsetDateTime.parse(value).toInstant().toEpochMilli() }.getOrNull()
            ?: runCatching { LocalDateTime.parse(value).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() }.getOrNull()
    }

    private fun secs(s: String?) = s?.removeSuffix("s")?.toDoubleOrNull() ?: 0.0
    private fun trafficOf(ratio: Double) = when {
        ratio < 1.15 -> Traffic.CLEAR; ratio < 1.4 -> Traffic.MODERATE; ratio < 1.8 -> Traffic.HEAVY; else -> Traffic.SEVERE
    }
}

object WeatherCodes {
    fun describe(code: Int, day: Boolean): Pair<String, String> = when (code) {
        0 -> if (day) "Clear" to "☀️" else "Clear" to "🌙"
        1, 2 -> "Partly cloudy" to (if (day) "🌤️" else "☁️")
        3 -> "Overcast" to "☁️"
        45, 48 -> "Fog" to "🌫️"
        51, 53, 55, 56, 57 -> "Drizzle" to "🌦️"
        61, 63, 65, 66, 67 -> "Rain" to "🌧️"
        71, 73, 75, 77, 85, 86 -> "Snow" to "❄️"
        80, 81, 82 -> "Showers" to "🌧️"
        95, 96, 99 -> "Thunderstorm" to "⛈️"
        else -> "Unknown" to "🌡️"
    }
}
