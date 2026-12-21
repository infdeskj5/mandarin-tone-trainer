package app.tonetrainer.srs

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * FSRS-5 scheduler (Free Spaced Repetition Scheduler, Ye et al.) with the default
 * published parameters. Models memory with Difficulty (1..10), Stability (days until
 * recall probability drops to 90%) and Retrievability.
 */
object Fsrs {
    const val AGAIN = 1
    const val HARD = 2
    const val GOOD = 3
    const val EASY = 4

    private val w = doubleArrayOf(
        0.40255, 1.18385, 3.173, 15.69105, 7.1949, 0.5345, 1.4604, 0.0046, 1.54575, 0.1192,
        1.01925, 1.9395, 0.11, 0.29605, 2.2698, 0.2315, 2.9898, 0.51655, 0.6621,
    )
    private const val DECAY = -0.5
    private val FACTOR = 0.9.pow(1 / DECAY) - 1 // = 19/81
    const val DESIRED_RETENTION = 0.9
    private const val DAY_MS = 86_400_000L
    private const val MAX_INTERVAL_DAYS = 3650.0

    data class State(
        val stability: Double = 0.0,
        val difficulty: Double = 0.0,
        val reps: Int = 0,
        val lapses: Int = 0,
        val lastReview: Long = 0,
        val due: Long = 0,
    ) {
        val isNew get() = reps == 0
    }

    fun retrievability(elapsedDays: Double, s: Double) = (1 + FACTOR * elapsedDays / s).pow(DECAY)

    private fun clampD(d: Double) = min(10.0, max(1.0, d))
    private fun initD(g: Int) = clampD(w[4] - exp(w[5] * (g - 1)) + 1)
    private fun initS(g: Int) = max(0.1, w[g - 1])

    private fun nextD(d: Double, g: Int): Double {
        val delta = -w[6] * (g - 3)
        val damped = d + delta * (10 - d) / 9
        return clampD(w[7] * initD(EASY) + (1 - w[7]) * damped)
    }

    private fun recallS(d: Double, s: Double, r: Double, g: Int): Double {
        val hard = if (g == HARD) w[15] else 1.0
        val easy = if (g == EASY) w[16] else 1.0
        return s * (exp(w[8]) * (11 - d) * s.pow(-w[9]) * (exp(w[10] * (1 - r)) - 1) * hard * easy + 1)
    }

    private fun forgetS(d: Double, s: Double, r: Double): Double =
        min(s, w[11] * d.pow(-w[12]) * ((s + 1).pow(w[13]) - 1) * exp(w[14] * (1 - r)))

    private fun shortTermS(s: Double, g: Int) = s * exp(w[17] * (g - 3 + w[18]))

    fun intervalDays(s: Double): Double {
        val i = s / FACTOR * (DESIRED_RETENTION.pow(1 / DECAY) - 1)
        return min(MAX_INTERVAL_DAYS, max(1.0, i))
    }

    /** Returns the new state after a review with grade [g] at time [now] (ms). */
    fun review(st: State, g: Int, now: Long = System.currentTimeMillis()): State {
        val (s, d) = if (st.isNew) {
            initS(g) to initD(g)
        } else {
            val elapsed = (now - st.lastReview).toDouble() / DAY_MS
            if (elapsed < 1.0) {
                shortTermS(st.stability, g) to nextD(st.difficulty, g)
            } else {
                val r = retrievability(elapsed, st.stability)
                val ns = if (g == AGAIN) forgetS(st.difficulty, st.stability, r) else recallS(st.difficulty, st.stability, r, g)
                ns to nextD(st.difficulty, g)
            }
        }
        val due = if (g == AGAIN) now + 5 * 60_000L // relearning step: 5 minutes
        else now + (intervalDays(s) * DAY_MS).roundToLong()
        return State(
            stability = s, difficulty = d, reps = st.reps + 1,
            lapses = st.lapses + if (g == AGAIN && !st.isNew) 1 else 0,
            lastReview = now, due = due,
        )
    }
}
