package com.drivedash.domain

import kotlinx.serialization.Serializable
import java.util.Locale

@Serializable
enum class FuelType(val label: String, val unit: String, val priceUnit: String, val consumptionUnit: String) {
    PETROL("Petrol", "km/l", "₹/L", "L"),
    DIESEL("Diesel", "km/l", "₹/L", "L"),
    CNG("CNG", "km/kg", "₹/kg", "kg"),
    LPG("LPG", "km/l", "₹/L", "L"),
    HYBRID_PETROL("Hybrid Petrol", "km/l", "₹/L", "L"),
    HYBRID_DIESEL("Hybrid Diesel", "km/l", "₹/L", "L"),
    ELECTRIC("Electric", "km/kWh", "₹/kWh", "kWh");

    val isHybrid get() = this == HYBRID_PETROL || this == HYBRID_DIESEL
    fun priceKey(): FuelType = when (this) {
        HYBRID_PETROL -> PETROL
        HYBRID_DIESEL -> DIESEL
        else -> this
    }
}

@Serializable enum class Dest(val label: String) { HOME("Home"), WORK("Work") }
@Serializable enum class Traffic(val label: String) { CLEAR("Light"), MODERATE("Moderate"), HEAVY("Heavy"), SEVERE("Severe") }
@Serializable enum class ThemeMode { SYSTEM, LIGHT, DARK }
@Serializable enum class ThemePalette { OCEAN, EMBER }
@Serializable enum class WidgetStyle { CLASSIC, MINIMAL }
@Serializable enum class CommuteTimingMode { LEAVE_NOW, DEPART_AT, ARRIVE_BY }

@Serializable
data class SavedPlace(val name: String, val address: String, val lat: Double, val lng: Double)

@Serializable
data class Vehicle(
    val brand: String,
    val model: String,
    val year: Int,
    val fuel: FuelType,
    val nickname: String? = null,
    val engine: String? = null,
    val transmission: String? = null,
    val claimedEfficiency: Double? = null,    // manufacturer / ARAI claim (never shown as real-world)
    val realWorldEfficiency: Double? = null,  // reference real-world figure, if a sourced one exists
    val userEfficiency: Double? = null,       // user's own average; highest priority baseline
    val source: String? = null,
    val imageUrl: String? = null,
    val imageSource: String? = null,
    val ethanolBlendPercent: Double = 20.0,
    val peakTrafficEfficiency: Double? = null,
    val bestEfficiency: Double? = null,
) {
    val title get() = nickname?.takeIf { it.isNotBlank() } ?: "$brand $model"
}

@Serializable
data class WeatherInfo(
    val tempC: Double, val label: String, val emoji: String,
    val humidity: Int, val windKmh: Double, val rainPct: Int?, val fetchedAt: Long,
    val visibilityMeters: Double? = null,
)

@Serializable
data class RouteInfo(
    val distanceKm: Double, val durationMin: Double, val staticMin: Double,
    val traffic: Traffic, val fetchedAt: Long,
    val fromLat: Double, val fromLng: Double, val dest: Dest,
    val incidentTypes: List<String> = emptyList(),
    val timingMode: CommuteTimingMode = CommuteTimingMode.LEAVE_NOW,
    val requestedTime: String? = null,
    val departureAt: Long? = null,
    val arrivalAt: Long? = null,
    val fuelStopsWithinFiveMinDetour: Int? = null,
)

@Serializable
data class TripEstimate(
    val predictedEff: Double, val baselineEff: Double, val baselineKind: String,
    val avgSpeedKmh: Double, val consumption: Double,
    val cost: Double?, val priceUsed: Double?, val priceUpdated: Long?, val priceSource: String? = null,
    val effLow: Double? = null, val effHigh: Double? = null,
)

@Serializable
data class Snapshot(
    val updatedAt: Long = 0,
    val lat: Double? = null, val lng: Double? = null, val locName: String? = null,
    val dest: Dest? = null,
    val route: RouteInfo? = null,
    val trip: TripEstimate? = null,
    val weather: WeatherInfo? = null,
    val notice: String? = null,
)

@Serializable data class Price(val value: Double, val updated: Long, val source: String = "Manual")
@Serializable
data class UiSettings(
    val showEta: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val palette: ThemePalette = ThemePalette.OCEAN,
    val widgetStyle: WidgetStyle = WidgetStyle.CLASSIC,
    val commuteTimingMode: CommuteTimingMode = CommuteTimingMode.LEAVE_NOW,
    val commuteTime: String = "08:00",
)

@Serializable
data class AppState(
    val home: SavedPlace? = null,
    val work: SavedPlace? = null,
    val vehicle: Vehicle? = null,
    val prices: Map<String, Price> = emptyMap(),
    val snapshot: Snapshot = Snapshot(),
    val lastDest: Dest? = null,
    val settings: UiSettings = UiSettings(),
    val livePrices: Map<String, Price> = emptyMap(),
    val livePriceCity: String? = null,
    val livePriceRequestedCity: String? = null,
    val livePriceFetchedAt: Long = 0,
    val livePriceRefreshing: Boolean = false,
    val livePriceStatus: String? = null,
    val widgetRefreshing: Boolean = false,
    val fillUps: List<FillUp> = emptyList(),
)

fun fuelCityKey(value: String?): String {
    val key = value?.lowercase(Locale.ROOT)?.filter(Char::isLetterOrDigit).orEmpty()
    return when {
        "gurugram" in key || "gurgaon" in key -> "gurugram"
        "delhi" in key -> "delhi"
        "bengaluru" in key || "bangalore" in key -> "bangalore"
        "bombay" in key || "mumbai" in key -> "mumbai"
        "madras" in key || "chennai" in key -> "chennai"
        "calcutta" in key || "kolkata" in key -> "kolkata"
        else -> key
    }
}
data class Fix(val lat: Double, val lng: Double, val accuracy: Float)
