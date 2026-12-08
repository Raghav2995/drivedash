package com.drivedash

import com.drivedash.domain.*
import org.junit.Assert.*
import org.junit.Test

class DomainTest {
    private val home = SavedPlace("Home", "", 28.6139, 77.2090)
    private val work = SavedPlace("Work", "", 28.4595, 77.0266) // ~ 20 km away

    @Test fun costExample() {
        assertEquals(2.0, FuelCostCalculator.consumption(25.0, 12.5), 1e-9)
        assertEquals(205.0, FuelCostCalculator.cost(25.0, 12.5, 102.5), 1e-9)
    }
    @Test fun atWorkGoesHome() =
        assertEquals(Dest.HOME, HomeWorkResolver.resolve(work.lat + 0.001, work.lng, 20f, home, work, null))
    @Test fun atHomeGoesWork() =
        assertEquals(Dest.WORK, HomeWorkResolver.resolve(home.lat, home.lng + 0.002, 20f, home, work, null))
    @Test fun outsideNearerHomeGoesWork() =
        assertEquals(Dest.WORK, HomeWorkResolver.resolve(home.lat - 0.05, home.lng, 20f, home, work, null))
    @Test fun poorAccuracyKeepsPrevious() =
        assertEquals(Dest.HOME, HomeWorkResolver.resolve(home.lat, home.lng, 400f, home, work, Dest.HOME))
    @Test fun hysteresisKeepsZoneNearEdge() {
        // ~1.08 km from home: outside 1 km but inside the 150 m exit buffer -> still "at home" -> Work
        assertEquals(Dest.WORK, HomeWorkResolver.resolve(home.lat + 0.0097, home.lng, 20f, home, work, Dest.WORK))
    }
    @Test fun speedFactorShape() {
        assertTrue(FuelEconomyPredictor.speedFactor(10.0) < FuelEconomyPredictor.speedFactor(60.0))
        assertTrue(FuelEconomyPredictor.speedFactor(120.0) < FuelEconomyPredictor.speedFactor(60.0))
    }
    @Test fun congestionLowersMileage() {
        val free = FuelEconomyPredictor.predict(FuelType.PETROL, 15.0, 20.0, 25.0, 25.0).efficiency
        val jam = FuelEconomyPredictor.predict(FuelType.PETROL, 15.0, 20.0, 60.0, 25.0).efficiency
        assertTrue(jam < free)
    }
    @Test fun claimedIsDiscounted() {
        val v = Vehicle("A", "B", 2020, FuelType.PETROL, claimedEfficiency = 20.0)
        assertEquals(17.0, FuelEconomyPredictor.baseline(v)!!.first, 1e-9)
    }

    // ---- fuel model & fill-up log ----
    private val petrol = Vehicle("A", "B", 2020, FuelType.PETROL, engine = "1.2 L")

    @Test fun mixedBaselineIsReproducedAtReferenceConditions() {
        val eff = FuelEconomyPredictor.predict(petrol, 16.0, 12.0, 24.0, 24.0 / 1.3).efficiency
        assertEquals(16.0, eff, 0.1)
    }
    @Test fun crawlingTrafficIsMuchWorseThanFreeFlow() {
        val free = FuelEconomyPredictor.predict(petrol, 16.0, 20.0, 30.0, 30.0).efficiency
        val jam = FuelEconomyPredictor.predict(petrol, 16.0, 20.0, 75.0, 30.0).efficiency
        assertTrue("free=$free jam=$jam", jam < free * 0.7)
    }
    @Test fun peakAndBestReadingsAreReproduced() {
        val v = petrol.copy(peakTrafficEfficiency = 10.0, bestEfficiency = 20.0)
        val (base, _) = FuelEconomyPredictor.baseline(v)!!
        val peakMin = 12.0 / FuelModel.PEAK_SPEED * 60
        val bestMin = 12.0 / FuelModel.BEST_SPEED * 60
        assertEquals(10.0, FuelEconomyPredictor.predict(v, base, 12.0, peakMin, peakMin / FuelModel.PEAK_RATIO).efficiency, 0.2)
        assertEquals(20.0, FuelEconomyPredictor.predict(v, base, 12.0, bestMin, bestMin).efficiency, 0.4)
    }
    @Test fun evAndHybridCostLessInTrafficThanPetrol() {
        fun dropPct(v: Vehicle, base: Double): Double {
            val free = FuelEconomyPredictor.predict(v, base, 20.0, 30.0, 30.0).efficiency
            val jam = FuelEconomyPredictor.predict(v, base, 20.0, 75.0, 30.0).efficiency
            return 1.0 - jam / free
        }
        val hybrid = Vehicle("A", "B", 2020, FuelType.HYBRID_PETROL, engine = "1.5 L")
        assertTrue(dropPct(hybrid, 20.0) < dropPct(petrol, 16.0))
    }
    @Test fun measuredMileageLevelsThePrediction() {
        val m = MeasuredEfficiency(12.0, 3, 900.0)
        val eff = FuelEconomyPredictor.predict(petrol, 12.0, 12.0, 24.0, 24.0 / 1.3, m).efficiency
        assertEquals(12.0, eff, 0.1)
        assertEquals(12.0, FuelEconomyPredictor.baseline(petrol.copy(claimedEfficiency = 22.0), m)!!.first, 1e-9)
    }
    @Test fun rangeIsTighterWhenCalibrated() {
        val plain = FuelEconomyPredictor.predict(petrol, 16.0, 20.0, 30.0, 30.0).spread
        val calibrated = FuelEconomyPredictor.predict(petrol, 16.0, 20.0, 30.0, 30.0, MeasuredEfficiency(16.0, 4, 1200.0)).spread
        assertTrue(calibrated < plain)
    }
    @Test fun displacementParsing() {
        assertEquals(1.2, displacementLitres("1.2 L")!!, 1e-9)
        assertEquals(1.197, displacementLitres("1197cc")!!, 1e-9)
        assertEquals(1.5, displacementLitres("1.5 TSI")!!, 1e-9)
        assertNull(displacementLitres(null))
        assertNull(displacementLitres("turbo"))
    }
    @Test fun tankToTankMileage() {
        val fills = listOf(
            FillUp(1, 1, 1000.0, 0.0), FillUp(2, 2, 1300.0, 20.0), FillUp(3, 3, 1600.0, 20.0),
        )
        val m = FuelLog.measured(fills)!!
        assertEquals(15.0, m.value, 1e-9); assertEquals(2, m.intervals); assertEquals(600.0, m.totalKm, 1e-9)
        assertEquals(15.0, FuelLog.perFill(fills)[3L]!!, 1e-9)
    }
    @Test fun partialFillsCountTowardsTheNextFullOne() {
        val fills = listOf(
            FillUp(1, 1, 1000.0, 0.0), FillUp(2, 2, 1150.0, 10.0, full = false), FillUp(3, 3, 1300.0, 10.0),
        )
        assertEquals(15.0, FuelLog.measured(fills)!!.value, 1e-9)
    }
    @Test fun tooLittleLoggedDataGivesNothing() {
        assertNull(FuelLog.measured(listOf(FillUp(1, 1, 1000.0, 0.0), FillUp(2, 2, 1100.0, 8.0))))
        assertNull(FuelLog.measured(emptyList()))
    }
}
