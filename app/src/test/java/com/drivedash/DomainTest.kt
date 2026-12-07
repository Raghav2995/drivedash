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
}
