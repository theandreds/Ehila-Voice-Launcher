package io.github.serifdrms.heyclaude.launch

/** What Google Maps is doing, as far as Android's own status reports give it away. */
enum class MapsTrip {
    NONE,

    /** Navigating on foot, by bicycle or in some other way that isn't a car. */
    NOT_BY_CAR,
    BY_CAR,

    /** Navigating, but Maps doesn't say how, for example because its screen is closed. */
    UNCLEAR;

    companion object {
        /** From `dumpsys activity services` for Maps: whether its navigation is running. */
        fun isNavigating(services: Sequence<String>): Boolean {
            var inNavigation = false
            return services.any { line ->
                if ("* ServiceRecord{" in line) inNavigation = ".NavigationService" in line
                inNavigation && "isForeground=true" in line
            }
        }

        /**
         * From `dumpsys activity` for Maps, while it navigates. Maps numbers the ways to travel: 0 is
         * the car, 1 the bicycle, 2 on foot (Maps 26.50). Without navigation the number means nothing.
         */
        fun travelMode(activity: Sequence<String>): MapsTrip {
            val modes = activity.flatMap { MODE.findAll(it) }.map { it.groupValues[1] }.toSet()
            return when {
                modes.isEmpty() -> UNCLEAR
                modes == setOf(CAR) -> BY_CAR
                else -> NOT_BY_CAR
            }
        }

        private const val CAR = "0"
        private val MODE = Regex("""currentTravelMode=(\d+)""")
    }
}

/**
 * Follows one trip after another. A change counts once it has been seen twice, because Maps takes
 * a moment to settle when a trip starts or is recalculated.
 */
class TripTracker {
    private var underway = false
    private var skipped = false
    private var misses = 0

    /** A change has been seen once; look again soon. */
    var unsure = false
        private set

    val driving: Boolean get() = underway && !skipped

    /** Takes in what Maps is doing, or null if nobody could tell. */
    fun read(trip: MapsTrip?) {
        if (trip == null && ++misses < MAX_MISSES) return
        if (trip != null) misses = 0
        val now = when (trip) {
            MapsTrip.BY_CAR -> true
            MapsTrip.UNCLEAR -> underway // Never begins a trip, but doesn't end one either.
            else -> false
        }
        if (now == underway) {
            unsure = false
        } else if (!unsure) {
            unsure = true
        } else {
            unsure = false
            underway = now
            skipped = false
        }
    }

    /** Not for this trip. The next one counts again. */
    fun skip() {
        skipped = underway
    }

    private companion object {
        const val MAX_MISSES = 3
    }
}
