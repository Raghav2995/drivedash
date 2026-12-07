package com.drivedash.domain

data class Prediction(val efficiency: Double, val avgSpeedKmh: Double, val factor: Double)

/**
 * Heuristic estimate, NOT a measurement. Traffic data alone cannot determine real consumption.
 * Baseline (mixed-driving) efficiency is scaled by an average-speed curve, a stop-and-go penalty derived
 * from the traffic delay ratio, a cold-start penalty for short ICE trips, and damped for hybrids/EVs
 * (regenerative braking). The curve is an editable assumption; tune it against real trip logs.
 */
object FuelEconomyPredictor {
    const val CLAIMED_TO_REAL = 0.85

    private val curve = listOf(
        0.0 to 0.45, 10.0 to 0.55, 20.0 to 0.70, 30.0 to 0.85, 45.0 to 0.97,
        60.0 to 1.05, 80.0 to 1.03, 100.0 to 0.95, 120.0 to 0.82,
    )

    fun speedFactor(kmh: Double): Double {
        if (kmh <= curve.first().first) return curve.first().second
        if (kmh >= curve.last().first) return curve.last().second
        for (i in 0 until curve.lastIndex) {
            val (x0, y0) = curve[i]; val (x1, y1) = curve[i + 1]
            if (kmh <= x1) return y0 + (y1 - y0) * (kmh - x0) / (x1 - x0)
        }
        return 1.0
    }

    /** Returns (value, human-readable provenance). Claimed figures are discounted and labelled as such. */
    fun baseline(v: Vehicle): Pair<Double, String>? = when {
        (v.userEfficiency ?: 0.0) > 0 -> v.userEfficiency!! to "Your own average"
        (v.realWorldEfficiency ?: 0.0) > 0 -> {
            val label = if (v.source?.contains("EPA combined rating") == true) "EPA-rated reference estimate"
                else "Reference real-world figure"
            v.realWorldEfficiency!! to (label + (v.source?.let { " ($it)" } ?: ""))
        }
        (v.claimedEfficiency ?: 0.0) > 0 -> v.claimedEfficiency!! * CLAIMED_TO_REAL to "Claimed figure × $CLAIMED_TO_REAL (approximation)"
        else -> null
    }

    fun predict(fuel: FuelType, base: Double, distanceKm: Double, durationMin: Double, staticMin: Double): Prediction {
        val hours = (durationMin / 60.0).coerceAtLeast(1.0 / 60.0)
        val speed = distanceKm / hours
        var f = speedFactor(speed)
        val ratio = durationMin / staticMin.coerceAtLeast(1.0)
        f *= 1.0 - ((ratio - 1.2).coerceAtLeast(0.0) * 0.10).coerceAtMost(0.15)
        if (fuel.isHybrid || fuel == FuelType.ELECTRIC) f = 1.0 + (f - 1.0) * 0.5
        else if (distanceKm < 5) f *= 0.92
        return Prediction(base * f, speed, f)
    }
}

object FuelCostCalculator {
    /** litres / kg / kWh required */
    fun consumption(distanceKm: Double, efficiency: Double) = distanceKm / efficiency
    fun cost(distanceKm: Double, efficiency: Double, pricePerUnit: Double) = consumption(distanceKm, efficiency) * pricePerUnit
}

object TripCalculator {
    fun compute(state: AppState, route: RouteInfo?): TripEstimate? {
        val v = state.vehicle ?: return null
        route ?: return null
        val (base, kind) = FuelEconomyPredictor.baseline(v) ?: return null
        val p = FuelEconomyPredictor.predict(v.fuel, base, route.distanceKm, route.durationMin, route.staticMin)
        val cons = FuelCostCalculator.consumption(route.distanceKm, p.efficiency)
        val key = v.fuel.priceKey().name
        val livePrice = state.livePrices[key]?.takeIf {
            state.snapshot.locName == null || fuelCityKey(state.snapshot.locName) == fuelCityKey(state.livePriceCity)
        }
        val price = state.prices[key] ?: livePrice
        return TripEstimate(
            p.efficiency, base, kind, p.avgSpeedKmh, cons,
            price?.let { cons * it.value }, price?.value, price?.updated, price?.source,
        )
    }
}
