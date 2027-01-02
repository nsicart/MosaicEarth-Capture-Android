package app.mosaicearth.capture.local_training

/**
 * Brush's stock densification defaults (refineEvery=200, growthStopIter=15000)
 * are sized for its 30k-iteration desktop run. On phone budgets (300–6000
 * iterations) those numbers leave densification active until the last step,
 * so the optimizer never gets a refinement phase after the splats stop
 * splitting. Scale both knobs with the requested total instead.
 */
internal object BrushSchedule {
    private const val GROWTH_SHARE_NUMERATOR = 3
    private const val GROWTH_SHARE_DENOMINATOR = 5
    private const val REFINE_DIVISOR = 10
    private const val REFINE_MIN = 50
    private const val REFINE_MAX = 200

    /** Stop splitting at 60% of the run so the remaining steps refine geometry. */
    fun growthStopIter(totalIterations: Int): Int =
        (totalIterations * GROWTH_SHARE_NUMERATOR / GROWTH_SHARE_DENOMINATOR).coerceAtLeast(1)

    /** One refinement round per ~10% of the run, clamped to 50–200 steps. */
    fun refineEvery(totalIterations: Int): Int =
        (totalIterations / REFINE_DIVISOR).coerceIn(REFINE_MIN, REFINE_MAX)
}
