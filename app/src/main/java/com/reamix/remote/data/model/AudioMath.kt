package com.reamix.remote.data.model

import java.util.Locale
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Audio volume, dB, pan, VU meter, and REAPER-style logarithmic fader taper math utilities.
 *
 * Uses a quartic taper curve (linear = MAX_LINEAR * pos^4):
 * - pos = 1.000 -> linear = 4.000 (+12.04 dB)
 * - pos = 0.841 -> linear = 2.000 (+6.02 dB)
 * - pos = 0.707 -> linear = 1.000 (0.00 dB unity)
 * - pos = 0.595 -> linear = 0.500 (-6.02 dB)
 * - pos = 0.500 -> linear = 0.250 (-12.04 dB)
 * - pos = 0.354 -> linear = 0.0625 (-24.08 dB)
 * - pos = 0.177 -> linear = 0.0039 (-48.16 dB)
 * - pos = 0.000 -> linear = 0.000 (-inf dB)
 *
 * This dedicates ~34% of physical fader throw to the critical -12 dB to +6 dB mixing sweet spot.
 */
object AudioMath {
    const val MAX_LINEAR_VOLUME = 4.0f
    const val ZERO_DB_LINEAR = 1.0f
    const val MIN_DB = -150.0f
    const val METER_MIN_DB = -60.0f
    const val METER_MAX_DB = 0.0f

    private const val TAPER_EXPONENT = 4.0

    /**
     * Standard console dB scale markings displayed beside each fader.
     */
    val FADER_SCALE_MARKS_DB: List<Pair<Float, String>> = listOf(
        12f to "+12",
        6f to "+6",
        0f to "0",
        -6f to "-6",
        -12f to "-12",
        -24f to "-24",
        -48f to "-48",
        Float.NEGATIVE_INFINITY to "-\u221E"
    )

    /**
     * Converts linear amplitude (0.0 = -inf, 1.0 = 0.0 dB, 4.0 = +12.04 dB) to decibels.
     */
    fun linearToDb(linear: Float): Float {
        if (linear <= 0f || linear.isNaN()) return Float.NEGATIVE_INFINITY
        val db = (20.0 * log10(linear.toDouble())).toFloat()
        return if (db <= MIN_DB) Float.NEGATIVE_INFINITY else db
    }

    /**
     * Converts decibels to linear amplitude.
     */
    fun dbToLinear(db: Float): Float {
        if (db.isNaN() || db <= MIN_DB || db == Float.NEGATIVE_INFINITY) return 0f
        return 10.0.pow(db.toDouble() / 20.0).toFloat().coerceIn(0f, MAX_LINEAR_VOLUME)
    }

    /**
     * Converts linear amplitude [0.0, 4.0] to normalized fader position [0.0, 1.0].
     */
    fun linearToFaderPos(linear: Float): Float {
        if (linear <= 0f || linear.isNaN()) return 0f
        val clamped = linear.coerceIn(0f, MAX_LINEAR_VOLUME)
        return (clamped.toDouble() / MAX_LINEAR_VOLUME.toDouble())
            .pow(1.0 / TAPER_EXPONENT)
            .toFloat()
            .coerceIn(0f, 1f)
    }

    /**
     * Converts normalized fader position [0.0, 1.0] to linear amplitude [0.0, 4.0].
     */
    fun faderPosToLinear(position: Float): Float {
        if (position <= 0f || position.isNaN()) return 0f
        val clamped = position.coerceIn(0f, 1f)
        if (clamped < 0.002f) return 0f
        return (MAX_LINEAR_VOLUME.toDouble() * clamped.toDouble().pow(TAPER_EXPONENT))
            .toFloat()
            .coerceIn(0f, MAX_LINEAR_VOLUME)
    }

    /**
     * Converts a decibel value directly to normalized fader position [0.0, 1.0].
     */
    fun dbToFaderPos(db: Float): Float = linearToFaderPos(dbToLinear(db))

    /**
     * Converts normalized fader position [0.0, 1.0] directly to decibels.
     */
    fun faderPosToDb(position: Float): Float = linearToDb(faderPosToLinear(position))

    /**
     * Normalized fader position corresponding to 0.0 dB unity gain (~0.7071).
     */
    val ZERO_DB_FADER_POS: Float = linearToFaderPos(ZERO_DB_LINEAR)

    /**
     * Formats linear amplitude as a compact dB string in Locale.US (e.g. "+3.2 dB", "0.0 dB", "-12.5 dB", "-∞").
     */
    fun formatDb(linear: Float, includeUnit: Boolean = true): String {
        val db = linearToDb(linear)
        if (db == Float.NEGATIVE_INFINITY || db <= -120f) {
            return if (includeUnit) "-\u221E dB" else "-\u221E"
        }
        val rounded = if (abs(db) < 0.05f) 0.0f else db
        val formatted = when {
            rounded > 0f -> String.format(Locale.US, "+%.1f", rounded)
            else -> String.format(Locale.US, "%.1f", rounded)
        }
        return if (includeUnit) "$formatted dB" else formatted
    }

    /**
     * Formats linear amplitude for REAPER HTTP commands using Locale.US dot decimal separator.
     */
    fun formatLinearForReaper(linear: Float): String =
        String.format(Locale.US, "%.6f", linear.coerceIn(0f, MAX_LINEAR_VOLUME))

    /**
     * Formats pan [-1.0, 1.0] for REAPER HTTP commands using Locale.US dot decimal separator.
     */
    fun formatPanForReaper(pan: Float): String =
        String.format(Locale.US, "%.4f", pan.coerceIn(-1f, 1f))

    /**
     * Formats pan value as a console label: "L100" .. "L1", "C", "R1" .. "R100".
     */
    fun formatPanLabel(pan: Float): String {
        val clamped = pan.coerceIn(-1f, 1f)
        val percent = (abs(clamped) * 100f).roundToInt()
        return when {
            percent == 0 -> "C"
            clamped < 0f -> "L$percent"
            else -> "R$percent"
        }
    }

    /**
     * Maps meter reading in dB (-60 dB .. 0 dB) to normalized meter fill height [0.0, 1.0].
     * At -12 dB -> 0.80, at -3 dB -> 0.95, at 0 dB -> 1.00.
     */
    fun meterDbToNormalized(db: Float): Float {
        if (db.isNaN() || db <= METER_MIN_DB) return 0f
        if (db >= METER_MAX_DB) return 1f
        return ((db - METER_MIN_DB) / (METER_MAX_DB - METER_MIN_DB)).coerceIn(0f, 1f)
    }

    /**
     * Formats playback position in seconds strictly as wall-clock time:
     * - Under 1 hour: MM:SS.mmm (e.g., 02:14.385)
     * - 1 hour or longer: HH:MM:SS.mmm (e.g., 01:01:01.125)
     *
     * Always uses Locale.US dot decimal separator and handles negative/NaN values safely.
     */
    fun formatTransportTime(positionSeconds: Double): String {
        val safeSeconds = if (positionSeconds.isFinite() && positionSeconds > 0.0) positionSeconds else 0.0
        val totalMillis = Math.round(safeSeconds * 1000.0).coerceAtLeast(0L)
        val millis = (totalMillis % 1000L).toInt()
        val totalSeconds = totalMillis / 1000L
        val seconds = (totalSeconds % 60L).toInt()
        val totalMinutes = totalSeconds / 60L
        val minutes = (totalMinutes % 60L).toInt()
        val hours = totalMinutes / 60L

        return if (hours > 0L) {
            String.format(Locale.US, "%02d:%02d:%02d.%03d", hours, minutes, seconds, millis)
        } else {
            String.format(Locale.US, "%02d:%02d.%03d", minutes, seconds, millis)
        }
    }
}
