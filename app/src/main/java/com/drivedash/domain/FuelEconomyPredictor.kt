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

    private fun usesPetrolBlend(fuel: FuelType) = fuel == FuelType.PETROL || fuel == FuelType.HYBRID_PETROL

    /** Approximate relative energy adjustment; ethanol has about 33% less energy per volume than gasoline. */
    private fun blendAdjustment(percent: Double, referencePercent: Double): Double {
        val actual = 1.0 - 0.33 * percent.coerceIn(0.0, 100.0) / 100.0
        val reference = 1.0 - 0.33 * referencePercent.coerceIn(0.0, 100.0) / 100.0
        return actual / reference
    }

    /** Returns (value, human-readable provenance). Claimed figures are discounted and labelled as such. */
    fun baseline(v: Vehicle): Pair<Double, String>? {
        val peak = v.peakTrafficEfficiency?.takeIf { it > 0.0 }
        val best = v.bestEfficiency?.takeIf { it > 0.0 }
        if (peak != null && best != null) return ((peak + best) / 2.0) to "Your peak-traffic and best mileage"
        if (peak != null) return peak to "Your usual peak-traffic mileage"
        if (best != null) return best to "Your best mileage achieved"
        if ((v.userEfficiency ?: 0.0) > 0) return v.userEfficiency!! to "Your saved average"
        if ((v.realWorldEfficiency ?: 0.0) > 0) {
            val label = if (v.source?.contains("EPA combined rating") == true) "EPA-rated reference estimate"
                else "Reference real-world figure"
            val refBlend = if (v.source?.contains("FuelEconomy.gov") == true && usesPetrolBlend(v.fuel)) 10.0 else 0.0
            val blend = if (usesPetrolBlend(v.fuel)) blendAdjustment(v.ethanolBlendPercent, refBlend) else 1.0
            return (v.realWorldEfficiency!! * blend) to
                (label + (v.source?.let { " ($it)" } ?: "") + if (blend != 1.0) " · ethanol blend adjusted" else "")
        }
        if ((v.claimedEfficiency ?: 0.0) > 0) {
            val blend = if (usesPetrolBlend(v.fuel)) blendAdjustment(v.ethanolBlendPercent, 0.0) else 1.0
            return (v.claimedEfficiency!! * CLAIMED_TO_REAL * blend) to
                "ARAI × $CLAIMED_TO_REAL estimate${if (blend != 1.0) " · ethanol blend adjusted" else ""}"
        }
        return null
    }

    /** Uses the driver's observed peak and best values as route-specific bounds when both are known. */
    fun predict(v: Vehicle, base: Double, distanceKm: Double, durationMin: Double, staticMin: Double): Prediction {
        val hours = (durationMin / 60.0).coerceAtLeast(1.0 / 60.0)
        val speed = distanceKm / hours
        val peak = v.peakTrafficEfficiency?.takeIf { it > 0.0 }
        val best = v.bestEfficiency?.takeIf { it > 0.0 }
        val ratio = durationMin / staticMin.coerceAtLeast(1.0)
        if (peak != null && best != null) {
            val speedQuality = ((speed - 10.0) / 50.0).coerceIn(0.0, 1.0)
            val trafficQuality = (1.0 - (ratio - 1.0).coerceAtLeast(0.0) / 0.8).coerceIn(0.0, 1.0)
            val quality = 0.65 * speedQuality + 0.35 * trafficQuality
            val low = minOf(peak, best)
            val high = maxOf(peak, best)
            val estimate = low + (high - low) * quality
            return Prediction(estimate, speed, estimate / base)
        }
        if (peak != null) {
            val quality = 0.65 * ((speed - 10.0) / 50.0).coerceIn(0.0, 1.0) +
                0.35 * (1.0 - (ratio - 1.0).coerceAtLeast(0.0) / 0.8).coerceIn(0.0, 1.0)
            val estimate = peak * (0.85 + 0.30 * quality)
            return Prediction(estimate, speed, estimate / base)
        }
        if (best != null) {
            val quality = 0.65 * ((speed - 10.0) / 50.0).coerceIn(0.0, 1.0) +
                0.35 * (1.0 - (ratio - 1.0).coerceAtLeast(0.0) / 0.8).coerceIn(0.0, 1.0)
            val estimate = best * (0.85 + 0.15 * quality)
            return Prediction(estimate, speed, estimate / base)
        }
        return predict(v.fuel, base, distanceKm, durationMin, staticMin)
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
        val p = FuelEconomyPredictor.predict(v, base, route.distanceKm, route.durationMin, route.staticMin)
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
