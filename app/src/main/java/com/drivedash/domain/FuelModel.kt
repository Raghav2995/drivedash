package com.drivedash.domain

/**
 * Per-km consumption of a trip, in fuel units (L, kg or kWh):
 *
 *   c = alpha / v  +  beta  +  gamma * v^2  +  kappa * stopsPerKm  +  coldStart / distance
 *
 *  alpha  - fuel burnt per hour just to keep the vehicle running (idle burn). Dividing by speed is what makes
 *           crawling traffic so expensive: at 10 km/h you pay for a whole hour of idling every 10 km.
 *  beta   - rolling / drivetrain cost per km. Solved from the driver's own data so the model reproduces it.
 *  gamma  - aerodynamic term (grows with speed squared), fixed per fuel class.
 *  kappa  - extra fuel per stop-start cycle; stops per km are estimated from TomTom's traffic delay ratio.
 *
 * The constants are engineering assumptions, not measurements. They are anchored to the best data available:
 * measured tank-to-tank mileage > peak-traffic + best readings > saved average > reference / ARAI-derived baseline.
 */
class FuelModel private constructor(
    private val alpha: Double,
    private val beta: Double,
    private val gamma: Double,
    private val kappa: Double,
    private val coldStart: Double,
    private val level: Double,
) {
    /** Fuel units per km for a trip with this average speed, traffic ratio (duration / no-traffic duration) and length. */
    fun perKm(avgSpeedKmh: Double, trafficRatio: Double, distanceKm: Double): Double =
        level * raw(alpha, beta, gamma, kappa, coldStart, avgSpeedKmh, trafficRatio, distanceKm)

    companion object {
        /** Conditions a tank-to-tank / "mixed" figure is assumed to represent: ~30 km/h average, moderate congestion. */
        const val REF_SPEED = 30.0
        const val REF_RATIO = 1.3
        const val REF_DISTANCE = 12.0
        /** Conditions assumed behind the driver's "usual peak-traffic" and "best" readings. */
        const val PEAK_SPEED = 14.0
        const val PEAK_RATIO = 1.8
        const val BEST_SPEED = 65.0
        const val BEST_RATIO = 1.0

        private fun stopsPerKm(freeFlowKmh: Double, ratio: Double): Double {
            val congestion = (ratio - 1.0).coerceIn(0.0, 1.2)
            val city = 1.0 - ((freeFlowKmh - 50.0) / 50.0).coerceIn(0.0, 0.9)
            return (0.3 + 2.5 * congestion) * city
        }

        private fun raw(
            alpha: Double, beta: Double, gamma: Double, kappa: Double, cold: Double,
            avgSpeed: Double, ratio: Double, distance: Double,
        ): Double {
            val s = avgSpeed.coerceIn(3.0, 130.0)
            val r = ratio.coerceAtLeast(1.0)
            val d = distance.coerceAtLeast(1.0)
            return alpha / s + beta + gamma * s * s + kappa * stopsPerKm(s * r, r) + cold / d
        }

        fun build(v: Vehicle, base: Double, measured: Double?): FuelModel {
            val ev = v.fuel == FuelType.ELECTRIC
            val hybrid = v.fuel.isHybrid
            val disp = displacementLitres(v.engine)
                ?: if (v.fuel == FuelType.DIESEL || v.fuel == FuelType.HYBRID_DIESEL) 1.5 else 1.2
            // Road-load energy expressed in this fuel's own unit, relative to one litre of petrol.
            val scale = when (v.fuel) {
                FuelType.PETROL, FuelType.HYBRID_PETROL -> 1.0
                FuelType.LPG -> 1.15
                FuelType.DIESEL, FuelType.HYBRID_DIESEL -> 0.88
                FuelType.CNG -> 0.72
                FuelType.ELECTRIC -> 3.0
            }
            val alpha0 = when {
                ev -> 0.45                                  // kWh/h of HVAC + electronics
                hybrid -> 0.35 * 0.45 * disp * scale        // engine is often off at a standstill
                else -> 0.45 * disp * scale
            }
            val kappa = when {
                ev -> 0.010 * 1.2 * scale * 0.35            // regenerative braking recovers most of it
                hybrid -> 0.010 * disp * scale * 0.45
                else -> 0.010 * disp * scale
            }
            val gamma = 2.4e-6 * scale
            val cold = when {
                ev -> 0.0
                hybrid -> 0.0075 * disp * scale
                else -> 0.015 * disp * scale
            }
            val fixed = { speed: Double, ratio: Double -> raw(0.0, 0.0, gamma, kappa, cold, speed, ratio, REF_DISTANCE) }

            val peak = v.peakTrafficEfficiency?.takeIf { it > 0.0 }
            val best = v.bestEfficiency?.takeIf { it > 0.0 }
            var alpha = alpha0
            var beta: Double
            when {
                peak != null && best != null -> {
                    // Two readings fix both the idle-burn and the per-km terms.
                    val cPeak = 1.0 / peak - fixed(PEAK_SPEED, PEAK_RATIO)
                    val cBest = 1.0 / best - fixed(BEST_SPEED, BEST_RATIO)
                    val fitted = (cPeak - cBest) / (1.0 / PEAK_SPEED - 1.0 / BEST_SPEED)
                    alpha = fitted.coerceIn(0.5 * alpha0, 3.0 * alpha0)
                    beta = cBest - alpha / BEST_SPEED
                }
                peak != null -> beta = 1.0 / peak - fixed(PEAK_SPEED, PEAK_RATIO) - alpha / PEAK_SPEED
                best != null -> beta = 1.0 / best - fixed(BEST_SPEED, BEST_RATIO) - alpha / BEST_SPEED
                else -> beta = 1.0 / (measured ?: base) - fixed(REF_SPEED, REF_RATIO) - alpha / REF_SPEED
            }
            beta = beta.coerceAtLeast(0.15 / (measured ?: base))

            // Measured tank-to-tank mileage has the final say on the overall level.
            val level = if (measured != null) {
                val atRef = raw(alpha, beta, gamma, kappa, cold, REF_SPEED, REF_RATIO, REF_DISTANCE)
                ((1.0 / measured) / atRef).coerceIn(0.6, 1.6)
            } else 1.0
            return FuelModel(alpha, beta, gamma, kappa, cold, level)
        }
    }
}

/** Engine size in litres from strings such as "1.2 L", "1197cc" or "1.5 TSI"; null if it can't be read. */
fun displacementLitres(engine: String?): Double? {
    val s = engine?.lowercase()?.trim().orEmpty()
    if (s.isEmpty()) return null
    Regex("(\\d{3,4})\\s*cc").find(s)?.let { return it.groupValues[1].toDouble() / 1000.0 }
    Regex("(\\d(?:\\.\\d{1,2})?)").find(s)?.let { m ->
        val d = m.groupValues[1].toDoubleOrNull()
        if (d != null && d in 0.6..6.5) return d
    }
    return null
}
