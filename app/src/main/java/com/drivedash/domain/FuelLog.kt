package com.drivedash.domain

import kotlinx.serialization.Serializable

/** One refuelling. [full] = tank filled completely (needed for tank-to-tank maths). */
@Serializable
data class FillUp(
    val id: Long,
    val timestamp: Long,
    val odometerKm: Double,
    val amount: Double,
    val full: Boolean = true,
)

data class MeasuredEfficiency(val value: Double, val intervals: Int, val totalKm: Double)

/**
 * Tank-to-tank ("full-to-full") mileage: the only figure that reflects your car, your fuel and your driving.
 * Distance between two full fill-ups divided by everything poured in after the first of them.
 * The first full fill-up only marks the start; its own amount is ignored.
 */
object FuelLog {
    const val MAX_INTERVALS = 6
    const val MIN_TOTAL_KM = 150.0

    private data class Interval(val endId: Long, val km: Double, val amount: Double)

    private fun intervals(fills: List<FillUp>): List<Interval> {
        val sorted = fills.sortedBy { it.odometerKm }
        val start = sorted.indexOfFirst { it.full }
        if (start < 0) return emptyList()
        var lastFullOdo = sorted[start].odometerKm
        var amount = 0.0
        val out = mutableListOf<Interval>()
        for (i in start + 1 until sorted.size) {
            val f = sorted[i]
            amount += f.amount
            if (!f.full) continue
            val km = f.odometerKm - lastFullOdo
            // Reject typos: zero distance, no fuel, or an impossible mileage.
            if (km > 0 && amount > 0 && km / amount in 0.5..100.0) out += Interval(f.id, km, amount)
            lastFullOdo = f.odometerKm
            amount = 0.0
        }
        return out
    }

    /** Volume-weighted average over the most recent intervals, or null until there is enough data. */
    fun measured(fills: List<FillUp>): MeasuredEfficiency? {
        val used = intervals(fills).takeLast(MAX_INTERVALS)
        val km = used.sumOf { it.km }
        val amount = used.sumOf { it.amount }
        if (used.isEmpty() || km < MIN_TOTAL_KM || amount <= 0.0) return null
        return MeasuredEfficiency(km / amount, used.size, km)
    }

    /** Mileage of the tank that ended at each fill-up, keyed by fill-up id (for the history list). */
    fun perFill(fills: List<FillUp>): Map<Long, Double> = intervals(fills).associate { it.endId to it.km / it.amount }
}
