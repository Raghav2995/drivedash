package com.drivedash.domain

/**
 * Decides which saved place is the *destination*.
 *  - within 1 km of Work  -> Home
 *  - within 1 km of Home  -> Work
 *  - elsewhere            -> the one that is farther away is NOT chosen: we head to the opposite of the
 *                            nearer place (nearer Home -> Work, nearer Work -> Home)
 * Hysteresis: a zone you are already in is left only after 1 km + 150 m, the "nearer" comparison only flips
 * when the margin exceeds 500 m, and poor GPS fixes (> 150 m accuracy) keep the previous destination.
 */
object HomeWorkResolver {
    const val ZONE_M = 1000.0
    const val ZONE_EXIT_BUFFER_M = 150.0
    const val FLIP_MARGIN_M = 500.0
    const val MAX_ACCURACY_M = 150f

    fun resolve(lat: Double, lng: Double, accuracy: Float, home: SavedPlace?, work: SavedPlace?, prev: Dest?): Dest? {
        if (home == null && work == null) return null
        if (accuracy > MAX_ACCURACY_M && prev != null) return prev

        if (home == null || work == null) {
            val only = home ?: work!!
            val inside = Geo.distanceM(lat, lng, only.lat, only.lng) <= ZONE_M
            return if (inside) null else if (home != null) Dest.HOME else Dest.WORK
        }

        val dH = Geo.distanceM(lat, lng, home.lat, home.lng)
        val dW = Geo.distanceM(lat, lng, work.lat, work.lng)
        // prev == WORK means we previously considered the user to be at Home (and vice versa)
        val atHome = dH <= if (prev == Dest.WORK) ZONE_M + ZONE_EXIT_BUFFER_M else ZONE_M
        val atWork = dW <= if (prev == Dest.HOME) ZONE_M + ZONE_EXIT_BUFFER_M else ZONE_M

        return when {
            atHome && !atWork -> Dest.WORK
            atWork && !atHome -> Dest.HOME
            atHome && atWork -> prev ?: if (dH <= dW) Dest.WORK else Dest.HOME
            else -> {
                val nearer = if (dH <= dW) Dest.WORK else Dest.HOME
                if (prev != null && nearer != prev && kotlin.math.abs(dH - dW) < FLIP_MARGIN_M) prev else nearer
            }
        }
    }
}
