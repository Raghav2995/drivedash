package com.drivedash.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.drivedash.data.*
import com.drivedash.domain.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class DriveViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = Prefs(app)
    private val api = Api.get(app)
    val catalog: Catalog = VehicleCatalog.load(app)

    val state: StateFlow<AppState?> = prefs.state.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    private val _refreshing = MutableStateFlow(false)
    val refreshing = _refreshing.asStateFlow()

    private fun engine() = RefreshEngine(getApplication())

    fun refresh(force: Boolean = false) {
        if (_refreshing.value) return
        viewModelScope.launch {
            _refreshing.value = true
            try { engine().refresh(force) } finally { _refreshing.value = false }
        }
    }

    fun saveVehicle(v: Vehicle, done: () -> Unit) = viewModelScope.launch {
        prefs.update { it.copy(vehicle = v) }
        engine().recompute()
        done()
        // Best-effort photo lookup (Wikipedia); placeholder is shown if nothing is found.
        if (v.imageUrl == null) fetchImage(v)?.let { url ->
            prefs.update { s -> s.vehicle?.let { cur -> s.copy(vehicle = cur.copy(imageUrl = url, imageSource = "Wikipedia")) } ?: s }
        }
        refresh(true)
    }

    private suspend fun fetchImage(v: Vehicle): String? {
        val candidates = listOf("${v.brand} ${v.model}", "${v.brand.removePrefix("Maruti ")} ${v.model}").distinct()
        for (c in candidates) {
            val r = runCatching { api.wiki.summary(c) }.getOrNull() ?: continue
            if (r.type == "standard" && r.thumbnail != null) return r.thumbnail.source
        }
        return null
    }

    fun savePrices(values: Map<FuelType, Double>) = viewModelScope.launch {
        val now = System.currentTimeMillis()
        prefs.update { s -> s.copy(prices = s.prices + values.map { (k, v) -> k.name to Price(v, now) }) }
        engine().recompute()
    }

    fun setShowEta(v: Boolean) = viewModelScope.launch {
        prefs.update { it.copy(settings = it.settings.copy(showEta = v)) }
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
