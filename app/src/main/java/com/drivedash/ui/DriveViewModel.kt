package com.drivedash.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.drivedash.data.*
import com.drivedash.domain.*
import kotlinx.serialization.json.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class UsualTrafficPoint(val hourOfDay: Int, val etaMinutes: Double)
data class UsualTrafficTrend(
    val points: List<UsualTrafficPoint> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val profileDay: String? = null,
)

class DriveViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = Prefs(app)
    private val api = Api.get(app)
    val catalog: Catalog = VehicleCatalog.load(app)

    val state: StateFlow<AppState?> = prefs.state.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    private val _refreshing = MutableStateFlow(false)
    val refreshing = _refreshing.asStateFlow()
    private val _usualTrafficTrend = MutableStateFlow(UsualTrafficTrend())
    val usualTrafficTrend = _usualTrafficTrend.asStateFlow()
    private val trendRequestSemaphore = Semaphore(3)
    private var trendCacheKey: String? = null
    private var trendCacheAt = 0L
    private var attemptedVehicleLookup: String? = null
    private var priceRefreshActive = false

    private fun engine() = RefreshEngine(getApplication())

    fun refresh(force: Boolean = false) {
        if (_refreshing.value) return
        viewModelScope.launch {
            _refreshing.value = true
            try { engine().refresh(force) } finally { _refreshing.value = false }
        }
    }

    /** Load a cached weekday profile from TomTom's time-dependent historical traffic estimates. */
    fun loadUsualTrafficTrend(force: Boolean = false) {
        val current = state.value ?: return
        val route = current.snapshot.route ?: run {
            _usualTrafficTrend.value = UsualTrafficTrend(error = "Refresh traffic after setting a route.")
            return
        }
        val target = when (route.dest) {
            Dest.HOME -> current.home
            Dest.WORK -> current.work
        } ?: run {
            _usualTrafficTrend.value = UsualTrafficTrend(error = "Set this destination to load the traffic profile.")
            return
        }

        val now = LocalDateTime.now(ZoneId.systemDefault())
        var profileDate = now.toLocalDate()
        if (profileDate.dayOfWeek.value > 5) {
            while (profileDate.dayOfWeek.value > 5) profileDate = profileDate.plusDays(1)
        } else if (!profileDate.atTime(6, 0).isAfter(now)) {
            profileDate = profileDate.plusDays(1)
            while (profileDate.dayOfWeek.value > 5) profileDate = profileDate.plusDays(1)
        }
        val key = listOf(
            "${route.fromLat},${route.fromLng}", "${target.lat},${target.lng}",
            route.dest.name, profileDate.toString(),
        ).joinToString("|")
        if (_usualTrafficTrend.value.loading) return
        if (!force && trendCacheKey == key && System.currentTimeMillis() - trendCacheAt < 6 * 60 * 60_000L &&
            _usualTrafficTrend.value.points.size >= 3
        ) return

        _usualTrafficTrend.value = UsualTrafficTrend(loading = true, profileDay = profileDate.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() })
        val locations = "${route.fromLat},${route.fromLng}:${target.lat},${target.lng}"
        val hours = listOf(6, 8, 10, 12, 14, 16, 18, 20, 22, 24, 26)
        viewModelScope.launch {
            val points = coroutineScope {
                hours.map { hour ->
                    async {
                        try {
                            trendRequestSemaphore.withPermit {
                                val departAt = profileDate.atStartOfDay().plusHours(hour.toLong())
                                    .format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss", Locale.US))
                                val summary = api.tomtom.route(locations, traffic = false, departAt = departAt)
                                    .routes.firstOrNull()?.summary ?: return@withPermit null
                                val seconds = summary.historicTrafficTravelTimeInSeconds ?: summary.travelTimeInSeconds
                                if (seconds <= 0) null else UsualTrafficPoint(hour, seconds / 60.0)
                            }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            null
                        }
                    }
                }.awaitAll().filterNotNull().sortedBy { it.hourOfDay }
            }
            trendCacheKey = key
            trendCacheAt = System.currentTimeMillis()
            _usualTrafficTrend.value = UsualTrafficTrend(
                points = points,
                error = when {
                    points.size < 3 -> "Usual traffic couldn't be loaded. Check your TomTom key and connection."
                    points.size < hours.size -> "Some departure times were unavailable; the graph shows the returned estimates."
                    else -> null
                },
                profileDay = profileDate.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() },
            )
        }
    }

    fun saveVehicle(v: Vehicle, done: () -> Unit) = viewModelScope.launch {
        prefs.update { s ->
            // Fill-ups belong to a specific car; keep them when only editing the same vehicle.
            val changed = s.vehicle != null && !sameVehicle(s.vehicle, v)
            s.copy(vehicle = v, fillUps = if (changed) emptyList() else s.fillUps)
        }
        engine().recompute()
        launchVehicleLookup(v, force = true)
        done()
        refresh(true)
    }

    fun refreshLiveFuelPrices() {
        if (priceRefreshActive) return
        priceRefreshActive = true
        viewModelScope.launch {
            prefs.update { it.copy(livePriceRefreshing = true, livePriceStatus = "Finding your city…") }
            try {
                val savedCity = state.value?.snapshot?.locName?.takeIf { it.isNotBlank() }
                val city = savedCity ?: LocationProvider.current(getApplication())?.let { fix ->
                    LocationProvider.reverseName(getApplication(), fix.lat, fix.lng)
                }
                if (city.isNullOrBlank()) {
                    prefs.update {
                        it.copy(
                            livePriceRefreshing = false,
                            livePriceStatus = "Couldn't determine your city. Check location access and try again.",
                        )
                    }
                    return@launch
                }
                val loaded = runCatching { engine().refreshLivePrices(city) }.getOrDefault(false)
                if (!loaded) {
                    prefs.update {
                        it.copy(
                            livePriceRefreshing = false,
                            livePriceStatus = "No live prices returned for $city. Check your connection and retry.",
                        )
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                prefs.update {
                    it.copy(
                        livePriceRefreshing = false,
                        livePriceStatus = "Couldn't refresh fuel prices. Check location and connection, then retry.",
                    )
                }
            } finally {
                priceRefreshActive = false
            }
        }
    }
    fun ensureVehicleReferences() {
        state.value?.vehicle?.let { launchVehicleLookup(it) }
    }

    private fun launchVehicleLookup(v: Vehicle, force: Boolean = false) {
        val key = "${v.brand}|${v.model}|${v.year}|${v.fuel}"
        if (!force && attemptedVehicleLookup == key) return
        attemptedVehicleLookup = key
        val needsPhoto = v.imageUrl == null || v.imageSource == "Wikipedia"
        val needsBrandLogo = v.brandLogoUrl == null
        if (!needsPhoto && !needsBrandLogo && v.realWorldEfficiency != null) return
        viewModelScope.launch {
            // Older saved Wikipedia URLs may be broken; replace them with a Commons thumbnail when possible.
            val image = if (needsPhoto) fetchImage(v, preferCommons = v.imageUrl != null) else null
            val brandLogo = if (needsBrandLogo) fetchBrandLogo(v.brand) else null
            val reference = if (v.realWorldEfficiency == null) fetchReferenceMileage(v) else null
            if (image != null || brandLogo != null || reference != null) {
                prefs.update { s ->
                    val current = s.vehicle ?: return@update s
                    if (!sameVehicle(current, v)) return@update s
                    val replaceOldPhoto = current.imageUrl == null || current.imageSource == "Wikipedia"
                    s.copy(vehicle = current.copy(
                        imageUrl = if (replaceOldPhoto) image?.url ?: current.imageUrl else current.imageUrl,
                        imageSource = if (replaceOldPhoto) image?.source ?: current.imageSource else current.imageSource,
                        brandLogoUrl = current.brandLogoUrl ?: brandLogo,
                        realWorldEfficiency = current.realWorldEfficiency ?: reference?.first,
                        source = current.source ?: reference?.second,
                    ))
                }
                engine().recompute()
            }
        }
    }

    fun retryVehiclePhoto() = viewModelScope.launch {
        val v = state.value?.vehicle ?: return@launch
        val image = fetchImage(v, preferCommons = true, excludedUrl = v.imageUrl) ?: return@launch
        prefs.update { s ->
            val current = s.vehicle ?: return@update s
            if (!sameVehicle(current, v)) return@update s
            s.copy(vehicle = current.copy(imageUrl = image.url, imageSource = image.source))
        }
        engine().recompute()
    }

    private data class VehicleImage(val url: String, val source: String)

    private suspend fun fetchImage(v: Vehicle, preferCommons: Boolean = false, excludedUrl: String? = null): VehicleImage? {
        val candidates = listOf("${v.brand} ${v.model}", "${v.brand.removePrefix("Maruti ")} ${v.model}").distinct()
        if (!preferCommons) {
            for (c in candidates) {
                val r = runCatching { api.wiki.summary(c) }.getOrNull() ?: continue
                r.thumbnail?.source?.takeIf { r.type == "standard" && it != excludedUrl }
                    ?.let { return VehicleImage(it, "Wikipedia") }
            }
        }
        for (q in candidates.flatMap { listOf("$it car", "$it vehicle photo") }) {
            val result = runCatching { api.commons.searchImages(query = q) }.getOrNull() ?: continue
            val pages = (result as? JsonObject)?.get("query")?.jsonObject?.get("pages") as? JsonArray ?: continue
            for (page in pages) {
                val images = (page as? JsonObject)?.get("imageinfo") as? JsonArray ?: continue
                for (image in images) {
                    val obj = image as? JsonObject ?: continue
                    val mime = obj["mime"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    if (mime.isNotBlank() && !mime.startsWith("image/")) continue
                    val url = (obj["thumburl"] ?: obj["url"])?.jsonPrimitive?.contentOrNull
                    if (url != null && url != excludedUrl) return VehicleImage(url, "Wikimedia Commons")
                }
            }
        }
        for (q in candidates.map { "$it car" }) {
            val result = runCatching { api.wiki.search(query = q) }.getOrNull() ?: continue
            result.query?.pages?.firstNotNullOfOrNull { it.thumbnail?.source?.takeIf { url -> url != excludedUrl } }
                ?.let { return VehicleImage(it, "Wikipedia") }
        }
        return null
    }

    private suspend fun fetchBrandLogo(brand: String): String? {
        val result = runCatching { api.commons.searchImages(query = "$brand car manufacturer logo", limit = 6) }.getOrNull() ?: return null
        val pages = (result as? JsonObject)?.get("query")?.jsonObject?.get("pages") as? JsonArray ?: return null
        for (page in pages) {
            val images = (page as? JsonObject)?.get("imageinfo") as? JsonArray ?: continue
            for (image in images) {
                val obj = image as? JsonObject ?: continue
                val mime = obj["mime"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (mime.isNotBlank() && !mime.startsWith("image/")) continue
                val url = (obj["thumburl"] ?: obj["url"])?.jsonPrimitive?.contentOrNull
                if (url != null) return url
            }
        }
        return null
    }
    /** FuelEconomy.gov My MPG data consists of voluntary US owner reports, so only a close exact match is used. */
    private suspend fun fetchReferenceMileage(v: Vehicle): Pair<Double, String>? {
        if (v.fuel !in setOf(FuelType.PETROL, FuelType.DIESEL, FuelType.HYBRID_PETROL, FuelType.HYBRID_DIESEL, FuelType.ELECTRIC)) return null
        val makeNames = listOf(v.brand, v.brand.removePrefix("Maruti "), v.brand.replace("Maruti Suzuki", "Suzuki"))
            .map { it.trim() }.distinct()
        for (make in makeNames) {
            val options = runCatching { api.epaMpg.options(v.year, make, v.model) }.getOrNull() ?: continue
            for (option in options.optionEntries()) {
                val id = option.string("value") ?: continue
                val vehicle = runCatching { api.epaMpg.vehicle(id) }.getOrNull() ?: continue
                if (!vehicle.matchesFuel(v.fuel)) continue
                val summary = runCatching { api.epaMpg.sharedSummary(id) }.getOrNull()
                val avgMpg = summary?.findNumber("avgMpg")
                val reports = summary?.findNumber("recordCount")?.toInt() ?: 0
                if (avgMpg != null && avgMpg > 0 && reports >= 2) {
                    val kmPerUnit = when (v.fuel) {
                        FuelType.ELECTRIC -> avgMpg * (1.609344 / 33.7) // MPG-equivalent to km/kWh
                        else -> avgMpg * (1.609344 / 3.785411784)
                    }
                    return kmPerUnit to "FuelEconomy.gov My MPG · $reports US owner reports"
                }

                // If no shared owner reports exist, fall back to the online EPA combined rating.
                // Discount the lab value to avoid presenting it as a measured real-world figure.
                val rated = when (v.fuel) {
                    FuelType.ELECTRIC -> vehicle.findNumber("combE")?.let { if (it > 0) 160.9344 / it else null }
                    else -> vehicle.findNumber("comb08")?.let { if (it > 0) it * (1.609344 / 3.785411784) else null }
                } ?: continue
                return rated * FuelEconomyPredictor.CLAIMED_TO_REAL to
                    "FuelEconomy.gov EPA combined rating × ${FuelEconomyPredictor.CLAIMED_TO_REAL} estimate"
            }
        }
        return null
    }

    private fun sameVehicle(a: Vehicle, b: Vehicle) = a.brand == b.brand && a.model == b.model && a.year == b.year && a.fuel == b.fuel

    private fun JsonElement.optionEntries(): List<JsonElement> = when (this) {
        is JsonArray -> toList()
        is JsonObject -> when (val menu = get("menuItem")) {
            is JsonArray -> menu.toList()
            is JsonObject -> listOf(menu)
            else -> listOf(this)
        }
        else -> emptyList()
    }

    private fun JsonElement.string(key: String): String? =
        (this as? JsonObject)?.get(key)?.jsonPrimitive?.contentOrNull

    private fun JsonElement.findNumber(key: String): Double? = when (this) {
        is JsonObject -> get(key)?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
            ?: values.firstNotNullOfOrNull { it.findNumber(key) }
        is JsonArray -> firstNotNullOfOrNull { it.findNumber(key) }
        else -> null
    }

    private fun JsonElement.matchesFuel(fuel: FuelType): Boolean {
        val obj = this as? JsonObject ?: return false
        val fuels = listOfNotNull(obj["fuelType1"], obj["fuelType2"])
            .mapNotNull { it.jsonPrimitive.contentOrNull?.lowercase(Locale.ROOT) }
        val hasElectric = fuels.any { it.contains("electric") }
        val hasGasoline = fuels.any { it.contains("gasoline") || it.contains("regular") || it.contains("premium") }
        val hasDiesel = fuels.any { it.contains("diesel") }
        return when (fuel) {
            FuelType.PETROL -> hasGasoline && !hasElectric
            FuelType.DIESEL -> hasDiesel && !hasElectric
            FuelType.HYBRID_PETROL -> hasGasoline && hasElectric
            FuelType.HYBRID_DIESEL -> hasDiesel && hasElectric
            FuelType.ELECTRIC -> hasElectric && !hasGasoline && !hasDiesel
            FuelType.CNG -> fuels.any { it.contains("cng") || it.contains("natural gas") }
            FuelType.LPG -> fuels.any { it.contains("lpg") || it.contains("propane") }
        }
    }

    fun savePrices(values: Map<FuelType, Double>) = viewModelScope.launch {
        val now = System.currentTimeMillis()
        prefs.update { s -> s.copy(prices = values.map { (k, v) -> k.name to Price(v, now) }.toMap()) }
        engine().recompute()
    }

    fun setShowEta(v: Boolean) = viewModelScope.launch {
        prefs.update { it.copy(settings = it.settings.copy(showEta = v)) }
        engine().recompute()
    }

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch {
        prefs.update { it.copy(settings = it.settings.copy(themeMode = mode)) }
        engine().recompute() // the Minimal widget can follow the chosen light/dark mode
    }

    fun setPalette(palette: ThemePalette) = viewModelScope.launch {
        prefs.update { it.copy(settings = it.settings.copy(palette = palette)) }
        engine().recompute() // the Minimal widget follows the palette
    }

    fun setWidgetStyle(style: WidgetStyle) = viewModelScope.launch {
        prefs.update { it.copy(settings = it.settings.copy(widgetStyle = style)) }
        engine().recompute() // re-renders the widget
    }

    fun addFillUp(odometerKm: Double, amount: Double, full: Boolean) = viewModelScope.launch {
        val now = System.currentTimeMillis()
        prefs.update { s -> s.copy(fillUps = s.fillUps + FillUp(maxOf(now, (s.fillUps.maxOfOrNull { it.id } ?: 0L) + 1), now, odometerKm, amount, full)) }
        engine().recompute()
    }

    fun deleteFillUp(id: Long) = viewModelScope.launch {
        prefs.update { s -> s.copy(fillUps = s.fillUps.filterNot { it.id == id }) }
        engine().recompute()
    }

    fun setPlace(isHome: Boolean, p: SavedPlace?) = viewModelScope.launch {
        prefs.update { if (isHome) it.copy(home = p, lastDest = null) else it.copy(work = p, lastDest = null) }
        refresh(true)
    }

    fun rename(isHome: Boolean, name: String) = viewModelScope.launch {
        prefs.update { s ->
            if (isHome) s.copy(home = s.home?.copy(name = name)) else s.copy(work = s.work?.copy(name = name))
        }
        engine().recompute()
    }

    suspend fun search(q: String): List<SavedPlace> = runCatching {
        api.tomtom.search(q).results.map { r ->
            val addr = r.address?.freeformAddress ?: ""
            SavedPlace(r.poi?.name ?: addr.substringBefore(",").ifBlank { "Saved place" }, addr, r.position.lat, r.position.lon)
        }
    }.getOrDefault(emptyList())

    fun useCurrent(isHome: Boolean, onResult: (Boolean) -> Unit) = viewModelScope.launch {
        val fix = LocationProvider.current(getApplication())
        if (fix == null) { onResult(false); return@launch }
        val name = LocationProvider.reverseName(getApplication(), fix.lat, fix.lng) ?: "Current location"
        setPlace(isHome, SavedPlace(name, "%.5f, %.5f".format(fix.lat, fix.lng), fix.lat, fix.lng))
        onResult(true)
    }
}
