package com.reamix.remote.data.model

import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt

/**
 * Calibrated Parametric EQ math utilities:
 * - Logarithmic frequency axis mapping strictly matching ReaEQ (20 Hz .. 24,000 Hz)
 * - Configurable Gain axis mapping (±12 dB default matching desktop ReaEQ, toggleable to ±24 dB)
 * - Exact ReaEQ linear-amplitude gain conversion (dB <-> raw linear) and log/non-log frequency taper
 * - Exact RBJ Audio EQ Cookbook octave-bandwidth (BW) biquad transfer function evaluation at 48 kHz
 * - ReaEQ (v3 exact physical data + fallback) and generic third-party EQ band mapping
 */
object EqMath {
    const val MIN_FREQ_HZ = 20.0
    const val MAX_FREQ_HZ = 24_000.0
    const val DEFAULT_MAX_GAIN_DB = 12.0
    const val SCALE_18_DB = 18.0
    const val EXTENDED_MAX_GAIN_DB = 24.0
    const val SCALE_30_DB = 30.0
    const val MIN_BW_OCT = 0.01
    const val MAX_BW_OCT = 4.0
    const val MIN_Q_FACTOR = 0.1
    const val MAX_Q_FACTOR = 18.0
    const val SAMPLE_RATE_HZ = 48_000.0
    private const val NON_LOG_CURVE_K = 400.0

    val GRID_FREQUENCIES_HZ: List<Pair<Double, String>> = listOf(
        20.0 to "20",
        50.0 to "50",
        100.0 to "100",
        200.0 to "200",
        300.0 to "300",
        500.0 to "500",
        1000.0 to "1k",
        2000.0 to "2k",
        3000.0 to "3k",
        5000.0 to "5k",
        10000.0 to "10k",
        20000.0 to "20k"
    )

    fun gridGainsForScale(maxAbsDb: Double): List<Double> = when {
        maxAbsDb <= 13.0 -> listOf(12.0, 9.0, 6.0, 3.0, 0.0, -3.0, -6.0, -9.0, -12.0)
        maxAbsDb <= 20.0 -> listOf(18.0, 12.0, 6.0, 0.0, -6.0, -12.0, -18.0)
        maxAbsDb <= 26.0 -> listOf(24.0, 18.0, 12.0, 6.0, 0.0, -6.0, -12.0, -18.0, -24.0)
        else -> listOf(30.0, 20.0, 10.0, 0.0, -10.0, -20.0, -30.0)
    }

    /**
     * Cycles EQ graph vertical dB range cleanly: ±12 dB -> ±18 dB -> ±30 dB -> ±12 dB.
     */
    fun nextGainScale(current: Double): Double = when {
        current <= 13.0 -> SCALE_18_DB
        current <= 20.0 -> SCALE_30_DB
        else -> DEFAULT_MAX_GAIN_DB
    }

    val BAND_COLORS: List<Long> = listOf(
        0xFF00E5FFL, // Cyan
        0xFFFFB300L, // Amber
        0xFF00E676L, // Green
        0xFFFF4081L, // Pink
        0xFF7C4DFFL, // Deep Purple
        0xFFFF6E40L, // Coral Orange
        0xFF64FFDAL, // Mint
        0xFFFFEA00L  // Bright Yellow
    )

    // --- Axis Mapping (20 Hz .. 24,000 Hz, configurable ±12 / ±24 dB) ---

    fun freqToNormalizedX(freqHz: Double): Float {
        val clamped = freqHz.coerceIn(MIN_FREQ_HZ, MAX_FREQ_HZ)
        val ratio = ln(clamped / MIN_FREQ_HZ) / ln(MAX_FREQ_HZ / MIN_FREQ_HZ)
        return ratio.toFloat().coerceIn(0f, 1f)
    }

    fun normalizedXToFreq(x: Float): Double {
        val clamped = x.coerceIn(0f, 1f).toDouble()
        return MIN_FREQ_HZ * (MAX_FREQ_HZ / MIN_FREQ_HZ).pow(clamped)
    }

    fun gainDbToNormalizedY(gainDb: Double, maxAbsDb: Double = DEFAULT_MAX_GAIN_DB): Float {
        val span = maxAbsDb.coerceAtLeast(6.0)
        val clamped = gainDb.coerceIn(-span, span)
        return ((span - clamped) / (2.0 * span)).toFloat().coerceIn(0f, 1f)
    }

    fun normalizedYToGainDb(y: Float, maxAbsDb: Double = DEFAULT_MAX_GAIN_DB): Double {
        val span = maxAbsDb.coerceAtLeast(6.0)
        val clamped = y.coerceIn(0f, 1f).toDouble()
        return span - clamped * (2.0 * span)
    }

    // --- Exact ReaEQ Physical Unit Conversions ---

    /**
     * Converts dB gain to ReaEQ linear amplitude raw value (`0.0` = -inf, `1.0` = 0.0 dB, `4.0` = +12.04 dB).
     */
    fun gainDbToReaEqRawLinear(
        gainDb: Double,
        minRaw: Double = 0.0,
        maxRaw: Double = 4.0
    ): Double {
        if (gainDb.isNaN() || gainDb <= -60.0) return minRaw.coerceAtLeast(0.0)
        val raw = 10.0.pow(gainDb / 20.0)
        return raw.coerceIn(minRaw, maxRaw)
    }

    /**
     * Converts ReaEQ raw linear amplitude to decibels.
     */
    fun reaEqRawLinearToGainDb(rawLinear: Double): Double {
        if (rawLinear.isNaN() || rawLinear <= 0.0001) return -90.0
        return 20.0 * log10(rawLinear)
    }

    /**
     * Auto-scaled ReaEQ `TrackFX_GetParam` Gain -> dB conversion (works identically whether `maxG = 1.0` or `maxG = 4.0`).
     * `unityRaw = maxG / 4.0` (`0.25` when `maxG = 1.0`; `1.0` when `maxG = 4.0`).
     */
    fun reaEqParamRawToGainDb(rawG: Double, maxG: Double = 1.0): Double {
        val safeMax = if (maxG.isNaN() || maxG <= 0.0) 1.0 else maxG
        val unityRaw = safeMax / 4.0
        val linearAmp = rawG / unityRaw
        return if (linearAmp.isNaN() || linearAmp <= 1e-6) -90.0 else 20.0 * log10(linearAmp)
    }

    /**
     * Auto-scaled ReaEQ dB -> `TrackFX_SetParam` raw value conversion (works identically whether `maxG = 1.0` or `maxG = 4.0`).
     */
    fun reaEqGainDbToParamRaw(targetGainDb: Double, minG: Double = 0.0, maxG: Double = 1.0): Double {
        val safeMax = if (maxG.isNaN() || maxG <= 0.0) 1.0 else maxG
        val unityRaw = safeMax / 4.0
        val linearAmp = if (targetGainDb.isNaN() || targetGainDb <= -60.0) 0.0 else 10.0.pow(targetGainDb / 20.0)
        return (linearAmp * unityRaw).coerceIn(minG, safeMax)
    }

    /**
     * Auto-scaled ReaEQ `TrackFX_GetParam` Bandwidth -> octaves conversion (works identically whether `maxB = 1.0` or `maxB = 4.0`).
     */
    fun reaEqParamRawToBwOct(rawB: Double, maxB: Double = 1.0): Double {
        val safeMax = if (maxB.isNaN() || maxB <= 0.0) 1.0 else maxB
        return (rawB * (4.0 / safeMax)).coerceIn(MIN_BW_OCT, MAX_BW_OCT)
    }

    /**
     * Auto-scaled ReaEQ octaves -> `TrackFX_SetParam` raw value conversion (works identically whether `maxB = 1.0` or `maxB = 4.0`).
     */
    fun reaEqBwOctToParamRaw(targetBwOct: Double, minB: Double = 0.0, maxB: Double = 1.0): Double {
        val safeMax = if (maxB.isNaN() || maxB <= 0.0) 1.0 else maxB
        return ((targetBwOct / 4.0) * safeMax).coerceIn(minB, safeMax)
    }

    /**
     * Converts ReaEQ frequency (20..24000 Hz) to normalized [0..1] for BOTH log-scale ON and OFF.
     */
    fun reaEqFreqHzToNorm(freqHz: Double, logScale: Boolean): Float {
        val clamped = freqHz.coerceIn(MIN_FREQ_HZ, MAX_FREQ_HZ)
        val norm = if (logScale) {
            ln(clamped / MIN_FREQ_HZ) / ln(MAX_FREQ_HZ / MIN_FREQ_HZ)
        } else {
            ln(1.0 + ((clamped - MIN_FREQ_HZ) / (MAX_FREQ_HZ - MIN_FREQ_HZ)) * NON_LOG_CURVE_K) /
                ln(NON_LOG_CURVE_K + 1.0)
        }
        return norm.toFloat().coerceIn(0f, 1f)
    }

    /**
     * Converts ReaEQ normalized [0..1] frequency to Hz (20..24000 Hz) for BOTH log-scale ON and OFF.
     */
    fun reaEqNormToFreqHz(norm: Float, logScale: Boolean = true): Double {
        val v = norm.coerceIn(0f, 1f).toDouble()
        return if (logScale) {
            MIN_FREQ_HZ * (MAX_FREQ_HZ / MIN_FREQ_HZ).pow(v)
        } else {
            MIN_FREQ_HZ + (MAX_FREQ_HZ - MIN_FREQ_HZ) *
                ((exp(v * ln(NON_LOG_CURVE_K + 1.0)) - 1.0) / NON_LOG_CURVE_K)
        }
    }

    fun reaEqNormToGainDb(norm: Float, maxRaw: Double = 4.0): Double =
        reaEqRawLinearToGainDb(norm.coerceIn(0f, 1f).toDouble() * maxRaw)

    fun gainDbToReaEqNorm(gainDb: Double, maxRaw: Double = 4.0): Float {
        val raw = gainDbToReaEqRawLinear(gainDb, 0.0, maxRaw)
        return (raw / maxRaw.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
    }

    /**
     * Symmetric generic EQ Gain mapping (-24 dB .. +24 dB centered at 0.5).
     */
    fun genericNormToGainDb(norm: Float): Double =
        ((norm.coerceIn(0f, 1f) - 0.5f) * 48.0)

    fun gainDbToGenericNorm(gainDb: Double): Float =
        ((gainDb.coerceIn(-EXTENDED_MAX_GAIN_DB, EXTENDED_MAX_GAIN_DB) / 48.0) + 0.5)
            .toFloat()
            .coerceIn(0f, 1f)

    /**
     * ReaEQ Bandwidth (octaves): 0.01 .. 4.00 octaves.
     */
    fun reaEqNormToOctaves(norm: Float): Double =
        (MIN_BW_OCT + norm.coerceIn(0f, 1f) * (MAX_BW_OCT - MIN_BW_OCT)).coerceIn(MIN_BW_OCT, MAX_BW_OCT)

    fun octavesToReaEqNorm(octaves: Double): Float =
        ((octaves.coerceIn(MIN_BW_OCT, MAX_BW_OCT) - MIN_BW_OCT) / (MAX_BW_OCT - MIN_BW_OCT))
            .toFloat()
            .coerceIn(0f, 1f)

    /**
     * Converts octave bandwidth (BW) to quality factor Q: Q = 1 / (2 * sinh(ln(2)/2 * BW)).
     */
    fun octavesToQ(octaves: Double): Double {
        val safeOct = octaves.coerceIn(0.05, 6.0)
        val denom = 2.0 * sinh((ln(2.0) / 2.0) * safeOct)
        return (1.0 / denom).coerceIn(0.15, 24.0)
    }

    // --- Formatted Value Parsers ---

    fun parseFreqHzFromFormatted(formatted: String): Double? {
        val lower = formatted.trim().lowercase(Locale.US)
        if (lower.isEmpty()) return null
        val match = Regex("([-+]?\\d+(?:\\.\\d+)?)").find(lower) ?: return null
        val number = match.groupValues[1].toDoubleOrNull() ?: return null
        return when {
            lower.contains("khz") -> (number * 1000.0).coerceIn(MIN_FREQ_HZ, MAX_FREQ_HZ)
            lower.contains("hz") -> number.coerceIn(MIN_FREQ_HZ, MAX_FREQ_HZ)
            number in MIN_FREQ_HZ..MAX_FREQ_HZ -> number
            else -> null
        }
    }

    fun parseGainDbFromFormatted(formatted: String): Double? {
        val lower = formatted.trim().lowercase(Locale.US)
        if (lower.isEmpty()) return null
        if (lower.contains("-inf") || lower.contains("-\u221e")) return -90.0
        val match = Regex("([-+]?\\d+(?:\\.\\d+)?)").find(lower) ?: return null
        val number = match.groupValues[1].toDoubleOrNull() ?: return null
        return number.coerceIn(-90.0, 36.0)
    }

    fun parseBandwidthFromFormatted(formatted: String): Double? {
        val lower = formatted.trim().lowercase(Locale.US)
        if (lower.isEmpty()) return null
        val match = Regex("([-+]?\\d+(?:\\.\\d+)?)").find(lower) ?: return null
        val number = match.groupValues[1].toDoubleOrNull() ?: return null
        return number.coerceIn(MIN_BW_OCT, 40.0)
    }

    fun formatFreqHz(freqHz: Double): String {
        val clamped = freqHz.coerceIn(MIN_FREQ_HZ, MAX_FREQ_HZ)
        return if (clamped >= 1000.0) {
            String.format(Locale.US, "%.2f kHz", clamped / 1000.0)
        } else {
            String.format(Locale.US, "%.1f Hz", clamped)
        }
    }

    fun formatGainDb(gainDb: Double): String {
        if (gainDb <= -60.0) return "-\u221E dB"
        val rounded = if (abs(gainDb) < 0.05) 0.0 else gainDb
        return if (rounded > 0.0) {
            String.format(Locale.US, "+%.1f dB", rounded)
        } else {
            String.format(Locale.US, "%.1f dB", rounded)
        }
    }

    fun formatBandwidthOct(bwOct: Double): String =
        String.format(Locale.US, "%.2f oct", bwOct.coerceIn(MIN_BW_OCT, MAX_BW_OCT))

    fun formatQFactor(q: Double): String =
        String.format(Locale.US, "%.2f Q", q.coerceIn(0.025, 40.0))

    fun qToSliderPos(q: Double): Float {
        val clamped = q.coerceIn(MIN_Q_FACTOR, MAX_Q_FACTOR)
        return (ln(clamped / MIN_Q_FACTOR) / ln(MAX_Q_FACTOR / MIN_Q_FACTOR)).toFloat().coerceIn(0f, 1f)
    }

    fun sliderPosToQ(pos: Float): Double {
        val clamped = pos.coerceIn(0f, 1f).toDouble()
        return MIN_Q_FACTOR * (MAX_Q_FACTOR / MIN_Q_FACTOR).pow(clamped)
    }

    /**
     * Picks an uncluttered frequency for adding a new EQ band based on existing bands.
     */
    fun suggestNextBandFrequency(existingBands: List<MappedEqBand>): Double {
        val candidates = listOf(1000.0, 250.0, 3000.0, 80.0, 8000.0, 500.0, 1500.0, 5000.0)
        return candidates.firstOrNull { cand ->
            existingBands.none { abs(ln(it.freqHz / cand)) < 0.35 }
        } ?: 1000.0
    }

    // --- Exact RBJ Audio EQ Cookbook Biquad Transfer Functions (48 kHz) ---

    private data class BiquadCoeffs(
        val b0: Double,
        val b1: Double,
        val b2: Double,
        val a0: Double,
        val a1: Double,
        val a2: Double
    )

    private fun computeBandCoeffs(band: MappedEqBand, sampleRate: Double = SAMPLE_RATE_HZ): BiquadCoeffs {
        val f0 = band.freqHz.coerceIn(MIN_FREQ_HZ, sampleRate * 0.48)
        val w0 = 2.0 * PI * f0 / sampleRate
        val cosW0 = cos(w0)
        val sinW0 = sin(w0).coerceAtLeast(1e-7)
        val isQMode = band.qMode == EqQMode.Q

        val bwOct = band.bandwidthOctaves.coerceIn(0.05, 4.0)
        val qFactor = band.bandwidthOctaves.coerceIn(0.05, 30.0)

        // Exact RBJ alpha:
        // - ReaEQ (OCT): alpha = sin(w0) * sinh(ln(2)/2 * BW * w0/sin(w0))
        // - Third-party Q-factor EQs (Pro-Q 4, Kirchhoff, Nova): alpha = sin(w0) / (2 * Q)
        val alphaMain = if (isQMode) {
            sinW0 / (2.0 * qFactor)
        } else {
            sinW0 * sinh((ln(2.0) / 2.0) * bwOct * (w0 / sinW0))
        }

        val clampedGainDb = band.gainDb.coerceIn(-48.0, 36.0)
        val aGain = 10.0.pow(clampedGainDb / 40.0)

        val shelfSlope = if (isQMode) {
            (qFactor / 0.70710678).coerceIn(0.15, 1.0)
        } else {
            (0.70 / bwOct.coerceAtLeast(0.25)).coerceIn(0.15, 1.0)
        }

        return when (band.filterType) {
            EqFilterType.BAND -> {
                BiquadCoeffs(
                    b0 = 1.0 + alphaMain * aGain,
                    b1 = -2.0 * cosW0,
                    b2 = 1.0 - alphaMain * aGain,
                    a0 = 1.0 + alphaMain / aGain,
                    a1 = -2.0 * cosW0,
                    a2 = 1.0 - alphaMain / aGain
                )
            }
            EqFilterType.LOW_SHELF -> {
                // Monotonic RBJ Audio EQ Cookbook shelf with slope S strictly in [0.15, 1.0]
                // Guarantees zero resonant dip/undershoot or overshoot next to the corner frequency
                val shelfAlpha = (sinW0 / 2.0) * sqrt(
                    ((aGain + 1.0 / aGain) * (1.0 / shelfSlope - 1.0) + 2.0).coerceAtLeast(0.0)
                )
                val twoSqrtAAlpha = 2.0 * sqrt(aGain) * shelfAlpha
                BiquadCoeffs(
                    b0 = aGain * ((aGain + 1.0) - (aGain - 1.0) * cosW0 + twoSqrtAAlpha),
                    b1 = 2.0 * aGain * ((aGain - 1.0) - (aGain + 1.0) * cosW0),
                    b2 = aGain * ((aGain + 1.0) - (aGain - 1.0) * cosW0 - twoSqrtAAlpha),
                    a0 = (aGain + 1.0) + (aGain - 1.0) * cosW0 + twoSqrtAAlpha,
                    a1 = -2.0 * ((aGain - 1.0) + (aGain + 1.0) * cosW0),
                    a2 = (aGain + 1.0) + (aGain - 1.0) * cosW0 - twoSqrtAAlpha
                )
            }
            EqFilterType.HIGH_SHELF, EqFilterType.TILT_SHELF -> {
                val shelfAlpha = (sinW0 / 2.0) * sqrt(
                    ((aGain + 1.0 / aGain) * (1.0 / shelfSlope - 1.0) + 2.0).coerceAtLeast(0.0)
                )
                val twoSqrtAAlpha = 2.0 * sqrt(aGain) * shelfAlpha
                BiquadCoeffs(
                    b0 = aGain * ((aGain + 1.0) + (aGain - 1.0) * cosW0 + twoSqrtAAlpha),
                    b1 = -2.0 * aGain * ((aGain - 1.0) + (aGain + 1.0) * cosW0),
                    b2 = aGain * ((aGain + 1.0) + (aGain - 1.0) * cosW0 - twoSqrtAAlpha),
                    a0 = (aGain + 1.0) - (aGain - 1.0) * cosW0 + twoSqrtAAlpha,
                    a1 = 2.0 * ((aGain - 1.0) - (aGain + 1.0) * cosW0),
                    a2 = (aGain + 1.0) - (aGain - 1.0) * cosW0 - twoSqrtAAlpha
                )
            }
            EqFilterType.LOW_PASS -> {
                val lpQ = if (isQMode) qFactor.coerceIn(0.35, 12.0) else octavesToQ(bwOct).coerceIn(0.35, 12.0)
                val alphaLp = sinW0 / (2.0 * lpQ)
                BiquadCoeffs(
                    b0 = (1.0 - cosW0) / 2.0,
                    b1 = 1.0 - cosW0,
                    b2 = (1.0 - cosW0) / 2.0,
                    a0 = 1.0 + alphaLp,
                    a1 = -2.0 * cosW0,
                    a2 = 1.0 - alphaLp
                )
            }
            EqFilterType.HIGH_PASS -> {
                val hpQ = if (isQMode) qFactor.coerceIn(0.35, 12.0) else octavesToQ(bwOct).coerceIn(0.35, 12.0)
                val alphaHp = sinW0 / (2.0 * hpQ)
                BiquadCoeffs(
                    b0 = (1.0 + cosW0) / 2.0,
                    b1 = -(1.0 + cosW0),
                    b2 = (1.0 + cosW0) / 2.0,
                    a0 = 1.0 + alphaHp,
                    a1 = -2.0 * cosW0,
                    a2 = 1.0 - alphaHp
                )
            }
            EqFilterType.NOTCH -> {
                BiquadCoeffs(
                    b0 = 1.0,
                    b1 = -2.0 * cosW0,
                    b2 = 1.0,
                    a0 = 1.0 + alphaMain,
                    a1 = -2.0 * cosW0,
                    a2 = 1.0 - alphaMain
                )
            }
            EqFilterType.BAND_PASS, EqFilterType.PARALLEL_BAND_PASS -> {
                BiquadCoeffs(
                    b0 = alphaMain,
                    b1 = 0.0,
                    b2 = -alphaMain,
                    a0 = 1.0 + alphaMain,
                    a1 = -2.0 * cosW0,
                    a2 = 1.0 - alphaMain
                )
            }
            EqFilterType.ALL_PASS -> {
                BiquadCoeffs(
                    b0 = 1.0 - alphaMain,
                    b1 = -2.0 * cosW0,
                    b2 = 1.0 + alphaMain,
                    a0 = 1.0 + alphaMain,
                    a1 = -2.0 * cosW0,
                    a2 = 1.0 - alphaMain
                )
            }
        }
    }

    private fun evaluateCoeffsDb(c: BiquadCoeffs, evalFreqHz: Double, sampleRate: Double): Double {
        val b0 = c.b0 / c.a0
        val b1 = c.b1 / c.a0
        val b2 = c.b2 / c.a0
        val a1 = c.a1 / c.a0
        val a2 = c.a2 / c.a0

        val w = 2.0 * PI * evalFreqHz.coerceIn(1.0, sampleRate * 0.495) / sampleRate
        val cosW = cos(w)
        val sinW = sin(w)
        val cos2W = cos(2.0 * w)
        val sin2W = sin(2.0 * w)

        val numRe = b0 + b1 * cosW + b2 * cos2W
        val numIm = -(b1 * sinW + b2 * sin2W)
        val denRe = 1.0 + a1 * cosW + a2 * cos2W
        val denIm = -(a1 * sinW + a2 * sin2W)

        val numMagSq = numRe * numRe + numIm * numIm
        val denMagSq = (denRe * denRe + denIm * denIm).coerceAtLeast(1e-20)
        val mag = sqrt(numMagSq / denMagSq).coerceAtLeast(1e-6)
        return (20.0 * log10(mag)).coerceIn(-48.0, 48.0)
    }

    /**
     * Evaluates a single biquad band's magnitude response in dB at [evalFreqHz].
     * Disabled bands are skipped completely and return 0.0 dB.
     */
    fun evaluateBandResponseDb(
        band: MappedEqBand,
        evalFreqHz: Double,
        sampleRate: Double = SAMPLE_RATE_HZ
    ): Double {
        if (!band.isEnabled) return 0.0
        if (band.filterType == EqFilterType.TILT_SHELF) {
            if (abs(band.gainDb) < 0.01) return 0.0
            val halfGain = band.gainDb / 2.0
            val lowHalf = computeBandCoeffs(
                band.copy(filterType = EqFilterType.LOW_SHELF, gainDb = -halfGain),
                sampleRate
            )
            val highHalf = computeBandCoeffs(
                band.copy(filterType = EqFilterType.HIGH_SHELF, gainDb = halfGain),
                sampleRate
            )
            return (evaluateCoeffsDb(lowHalf, evalFreqHz, sampleRate) +
                evaluateCoeffsDb(highHalf, evalFreqHz, sampleRate)).coerceIn(-48.0, 48.0)
        }
        val c = computeBandCoeffs(band, sampleRate)
        return evaluateCoeffsDb(c, evalFreqHz, sampleRate)
    }

    /**
     * Computes combined magnitude response in dB across all enabled bands at [evalFreqHz].
     */
    fun computeCombinedResponseDb(
        bands: List<MappedEqBand>,
        evalFreqHz: Double,
        sampleRate: Double = SAMPLE_RATE_HZ
    ): Double {
        var totalDb = 0.0
        for (band in bands) {
            if (band.isEnabled) {
                totalDb += evaluateBandResponseDb(band, evalFreqHz, sampleRate)
            }
        }
        return totalDb.coerceIn(-48.0, 48.0)
    }

    /**
     * Generates [pointCount] log-spaced (normalizedX, responseDb) points across 20 Hz .. 24 kHz.
     */
    fun sampleCombinedCurve(
        bands: List<MappedEqBand>,
        pointCount: Int = 160
    ): List<Pair<Float, Double>> {
        if (pointCount < 2) return emptyList()
        return List(pointCount) { i ->
            val x = i.toFloat() / (pointCount - 1).toFloat()
            val freq = normalizedXToFreq(x)
            x to computeCombinedResponseDb(bands, freq)
        }
    }
}

/**
 * Pure, testable anti-jump lock & monotonic sequence tracker for EQ band drag operations.
 * Guarantees that incoming poll overwrites and stale responses never teleport a band node
 * while dragging or within the 500ms post-release cooldown.
 */
class EqBandLockTracker(
    private val cooldownMs: Long = 500L
) {
    private val activeDrags = HashSet<Int>()
    private val cooldownUntilMs = HashMap<Int, Long>()
    private val lastEditSeqByBand = HashMap<Int, Long>()

    @Synchronized
    fun onDragStart(bandIndex: Int) {
        activeDrags.add(bandIndex)
    }

    @Synchronized
    fun onEditDispatched(bandIndex: Int, seqId: Long, nowMs: Long) {
        val prev = lastEditSeqByBand[bandIndex] ?: 0L
        if (seqId > prev) {
            lastEditSeqByBand[bandIndex] = seqId
        }
        if (!activeDrags.contains(bandIndex)) {
            cooldownUntilMs[bandIndex] = nowMs + cooldownMs
        }
    }

    @Synchronized
    fun onDragEnd(bandIndex: Int, seqId: Long, nowMs: Long) {
        activeDrags.remove(bandIndex)
        val prev = lastEditSeqByBand[bandIndex] ?: 0L
        if (seqId > prev) {
            lastEditSeqByBand[bandIndex] = seqId
        }
        cooldownUntilMs[bandIndex] = nowMs + cooldownMs
    }

    @Synchronized
    fun isBandLocked(bandIndex: Int, nowMs: Long): Boolean {
        if (activeDrags.contains(bandIndex)) return true
        val until = cooldownUntilMs[bandIndex] ?: return false
        if (nowMs < until) return true
        cooldownUntilMs.remove(bandIndex)
        return false
    }

    /**
     * Returns true if an incoming server update with [incomingSeq] should be accepted for [bandIndex].
     * Rejects updates if the band is actively dragged, in cooldown, or if [incomingSeq] is older than
     * the latest local edit sequence ID for that band.
     */
    @Synchronized
    fun shouldAcceptServerUpdate(bandIndex: Int, incomingSeq: Long, nowMs: Long): Boolean {
        if (isBandLocked(bandIndex, nowMs)) return false
        val latestLocalSeq = lastEditSeqByBand[bandIndex] ?: 0L
        if (incomingSeq > 0L && incomingSeq < latestLocalSeq) return false
        return true
    }

    @Synchronized
    fun clear() {
        activeDrags.clear()
        cooldownUntilMs.clear()
        lastEditSeqByBand.clear()
    }
}

/**
 * Extracts interactive EQ band definitions from an [FxPluginInfo].
 * Prefers exact calibrated physical-unit `reaEqInfo` when present (ReaMix_Bridge.lua v3.0),
 * with clean fallbacks for older bridges and generic third-party EQs.
 */
object EqBandMapper {

    fun extractBands(fxInfo: FxPluginInfo): List<MappedEqBand> {
        // 1. Prefer calibrated ReaEQ physical data directly from REAPER
        val reaEq = fxInfo.reaEqInfo
        if (reaEq != null && reaEq.bands.isNotEmpty()) {
            return reaEq.bands.map { detail ->
                MappedEqBand(
                    bandIndex = detail.bandIndex,
                    slot = detail.bandIndex + 1,
                    freqParamIndex = detail.freqParamIndex,
                    gainParamIndex = detail.gainParamIndex,
                    bwParamIndex = detail.bwParamIndex,
                    filterType = detail.filterType,
                    isEnabled = detail.isEnabled,
                    freqHz = detail.freqHz.coerceIn(EqMath.MIN_FREQ_HZ, EqMath.MAX_FREQ_HZ),
                    gainDb = detail.gainDb,
                    bandwidthOctaves = detail.bwOct.coerceIn(EqMath.MIN_BW_OCT, EqMath.MAX_BW_OCT),
                    qMode = EqQMode.OCT,
                    freqNormalized = detail.freqNorm,
                    gainNormalized = detail.gainNorm,
                    bwNormalized = detail.bwNorm,
                    freqFormatted = EqMath.formatFreqHz(detail.freqHz),
                    gainFormatted = EqMath.formatGainDb(detail.gainDb),
                    bwFormatted = EqMath.formatBandwidthOct(detail.bwOct),
                    isReaEq = true,
                    logScale = reaEq.logScale,
                    gainRaw = detail.gainRaw,
                    gainMinDb = detail.gainMinDb,
                    gainMaxDb = detail.gainMaxDb,
                    gainMinRaw = detail.gainMinRaw,
                    gainMaxRaw = detail.gainMaxRaw,
                    rawTypeLabel = detail.filterType.displayName,
                    colorArgb = EqMath.BAND_COLORS[detail.bandIndex % EqMath.BAND_COLORS.size]
                )
            }
        }

        // 2. Unified v2.7 Universal EQ engine (FabFilter Pro-Q 4/3, Kirchhoff-EQ, TDR Nova, Waves F6, etc.)
        val eq = fxInfo.eqInfo
        if (eq != null) {
            return eq.bands.map { detail ->
                val isQ = eq.qMode == EqQMode.Q
                val clampedQOrBw = if (isQ) {
                    detail.qOrBw.coerceIn(0.025, 40.0)
                } else {
                    detail.qOrBw.coerceIn(EqMath.MIN_BW_OCT, EqMath.MAX_BW_OCT)
                }
                val colorSlot = (detail.slot - 1).coerceAtLeast(0)
                MappedEqBand(
                    bandIndex = detail.idx,
                    slot = detail.slot,
                    freqParamIndex = detail.freqParamIndex,
                    gainParamIndex = detail.gainParamIndex,
                    bwParamIndex = detail.qParamIndex,
                    filterType = detail.filterType,
                    isEnabled = detail.isEnabled,
                    freqHz = detail.freqHz.coerceIn(EqMath.MIN_FREQ_HZ, EqMath.MAX_FREQ_HZ),
                    gainDb = detail.gainDb,
                    bandwidthOctaves = clampedQOrBw,
                    qMode = eq.qMode,
                    freqNormalized = detail.freqNorm,
                    gainNormalized = detail.gainNorm,
                    bwNormalized = detail.qNorm,
                    freqFormatted = detail.freqFormatted.ifBlank { EqMath.formatFreqHz(detail.freqHz) },
                    gainFormatted = detail.gainFormatted.ifBlank { EqMath.formatGainDb(detail.gainDb) },
                    bwFormatted = detail.qFormatted.ifBlank {
                        if (isQ) EqMath.formatQFactor(clampedQOrBw) else EqMath.formatBandwidthOct(clampedQOrBw)
                    },
                    isReaEq = eq.isReaEq,
                    logScale = false,
                    gainMinDb = eq.minGainDb,
                    gainMaxDb = eq.maxGainDb,
                    rawTypeLabel = detail.rawTypeLabel.ifBlank { detail.filterType.displayName },
                    shapeOptions = detail.shapeOptions,
                    enableParamIndex = detail.enableParamIndex,
                    usedParamIndex = detail.usedParamIndex,
                    shapeParamIndex = detail.shapeParamIndex,
                    colorArgb = EqMath.BAND_COLORS[colorSlot % EqMath.BAND_COLORS.size]
                )
            }
        }

        if (fxInfo.parameters.isEmpty()) return emptyList()
        return if (fxInfo.isReaEq) {
            extractLegacyReaEqBands(fxInfo)
        } else {
            extractGenericEqBands(fxInfo)
        }
    }

    private fun extractLegacyReaEqBands(fxInfo: FxPluginInfo): List<MappedEqBand> {
        val paramsByIndex = fxInfo.parameters.associateBy { it.index }
        val configsByIndex = fxInfo.reaEqBands.associateBy { it.bandIndex }

        val inferredBandCount = if (fxInfo.reaEqBands.isNotEmpty()) {
            fxInfo.reaEqBands.size
        } else {
            fxInfo.parameters.count { it.name.contains("Freq", ignoreCase = true) }
        }

        val bands = mutableListOf<MappedEqBand>()
        for (b in 0 until inferredBandCount) {
            val baseIdx = b * 3
            val freqParam = paramsByIndex[baseIdx] ?: continue
            val gainParam = paramsByIndex[baseIdx + 1]
            val bwParam = paramsByIndex[baseIdx + 2]
            val config = configsByIndex[b]

            val filterType = EqFilterType.fromParamName(freqParam.name)
                ?: config?.filterType
                ?: EqFilterType.BAND
            val isEnabled = config?.isEnabled ?: true

            val freqHz = EqMath.parseFreqHzFromFormatted(freqParam.formattedValue)
                ?: EqMath.reaEqNormToFreqHz(freqParam.normalizedValue, logScale = false)
            val gainDb = gainParam?.let {
                EqMath.parseGainDbFromFormatted(it.formattedValue)
                    ?: EqMath.reaEqNormToGainDb(it.normalizedValue)
            } ?: 0.0
            val bwOct = bwParam?.let {
                EqMath.parseBandwidthFromFormatted(it.formattedValue)
                    ?: EqMath.reaEqNormToOctaves(it.normalizedValue)
            } ?: 1.0

            bands.add(
                MappedEqBand(
                    bandIndex = b,
                    freqParamIndex = freqParam.index,
                    gainParamIndex = gainParam?.index,
                    bwParamIndex = bwParam?.index,
                    filterType = filterType,
                    isEnabled = isEnabled,
                    freqHz = freqHz,
                    gainDb = gainDb,
                    bandwidthOctaves = bwOct,
                    freqNormalized = freqParam.normalizedValue,
                    gainNormalized = gainParam?.normalizedValue ?: 0.25f,
                    bwNormalized = bwParam?.normalizedValue ?: 0.25f,
                    freqFormatted = freqParam.formattedValue.ifBlank { EqMath.formatFreqHz(freqHz) },
                    gainFormatted = gainParam?.formattedValue?.ifBlank { EqMath.formatGainDb(gainDb) } ?: "0.0 dB",
                    bwFormatted = bwParam?.formattedValue?.ifBlank { EqMath.formatBandwidthOct(bwOct) } ?: "1.00 oct",
                    isReaEq = true,
                    logScale = false,
                    colorArgb = EqMath.BAND_COLORS[b % EqMath.BAND_COLORS.size]
                )
            )
        }
        return bands
    }

    private fun extractGenericEqBands(fxInfo: FxPluginInfo): List<MappedEqBand> {
        val isLikelyEq = fxInfo.name.contains("eq", ignoreCase = true) ||
            fxInfo.name.contains("filter", ignoreCase = true) ||
            fxInfo.name.contains("nova", ignoreCase = true)

        val freqRegex = Regex("(?:band\\s*(\\d+)|(\\d+))?.*?(?:freq|frequency)", RegexOption.IGNORE_CASE)
        val gainRegex = Regex("(?:band\\s*(\\d+)|(\\d+))?.*?(?:gain|level)", RegexOption.IGNORE_CASE)
        val qRegex = Regex("(?:band\\s*(\\d+)|(\\d+))?.*?(?:\\bq\\b|bw|bandwidth|width)", RegexOption.IGNORE_CASE)

        val freqByBandNum = linkedMapOf<Int, FxParameter>()
        val gainByBandNum = linkedMapOf<Int, FxParameter>()
        val qByBandNum = linkedMapOf<Int, FxParameter>()

        fxInfo.parameters.forEach { param ->
            val name = param.name
            val fMatch = freqRegex.find(name)
            if (fMatch != null && !name.contains("cutoff", ignoreCase = true)) {
                val bandNum = (fMatch.groupValues[1].ifEmpty { fMatch.groupValues[2] }).toIntOrNull()
                if (bandNum != null) freqByBandNum.putIfAbsent(bandNum, param)
            }
            val gMatch = gainRegex.find(name)
            if (gMatch != null && !name.contains("output", ignoreCase = true) && !name.contains("master", ignoreCase = true)) {
                val bandNum = (gMatch.groupValues[1].ifEmpty { gMatch.groupValues[2] }).toIntOrNull()
                if (bandNum != null) gainByBandNum.putIfAbsent(bandNum, param)
            }
            val qMatch = qRegex.find(name)
            if (qMatch != null) {
                val bandNum = (qMatch.groupValues[1].ifEmpty { qMatch.groupValues[2] }).toIntOrNull()
                if (bandNum != null) qByBandNum.putIfAbsent(bandNum, param)
            }
        }

        val matchedBandNumbers = freqByBandNum.keys.filter { gainByBandNum.containsKey(it) }.sorted()
        if (!isLikelyEq && matchedBandNumbers.size < 2) return emptyList()
        if (matchedBandNumbers.isEmpty()) return emptyList()

        return matchedBandNumbers.mapIndexed { idx, bandNum ->
            val fParam = freqByBandNum[bandNum]!!
            val gParam = gainByBandNum[bandNum]!!
            val qParam = qByBandNum[bandNum]

            val freqHz = EqMath.parseFreqHzFromFormatted(fParam.formattedValue)
                ?: EqMath.normalizedXToFreq(fParam.normalizedValue)
            val gainDb = EqMath.parseGainDbFromFormatted(gParam.formattedValue)
                ?: EqMath.genericNormToGainDb(gParam.normalizedValue)
            val bwOct = qParam?.let {
                EqMath.parseBandwidthFromFormatted(it.formattedValue) ?: (0.2 + it.normalizedValue * 2.5)
            } ?: 1.2

            MappedEqBand(
                bandIndex = idx,
                freqParamIndex = fParam.index,
                gainParamIndex = gParam.index,
                bwParamIndex = qParam?.index,
                filterType = inferFilterTypeFromName(fParam.name),
                isEnabled = true,
                freqHz = freqHz,
                gainDb = gainDb,
                bandwidthOctaves = bwOct,
                freqNormalized = fParam.normalizedValue,
                gainNormalized = gParam.normalizedValue,
                bwNormalized = qParam?.normalizedValue ?: 0.4f,
                freqFormatted = fParam.formattedValue.ifBlank { EqMath.formatFreqHz(freqHz) },
                gainFormatted = gParam.formattedValue.ifBlank { EqMath.formatGainDb(gainDb) },
                bwFormatted = qParam?.formattedValue?.ifBlank {
                    String.format(Locale.US, "%.2f", bwOct)
                } ?: "1.20",
                isReaEq = false,
                colorArgb = EqMath.BAND_COLORS[idx % EqMath.BAND_COLORS.size]
            )
        }
    }

    private fun inferFilterTypeFromName(paramName: String): EqFilterType {
        val lower = paramName.lowercase(Locale.US)
        return when {
            lower.contains("tilt") -> EqFilterType.TILT_SHELF
            lower.contains("low shelf") -> EqFilterType.LOW_SHELF
            lower.contains("high shelf") -> EqFilterType.HIGH_SHELF
            lower.contains("low pass") || lower.contains("high cut") || lower.contains("lpf") -> EqFilterType.LOW_PASS
            lower.contains("high pass") || lower.contains("low cut") || lower.contains("hpf") -> EqFilterType.HIGH_PASS
            lower.contains("notch") -> EqFilterType.NOTCH
            lower.contains("parallel") -> EqFilterType.PARALLEL_BAND_PASS
            lower.contains("band pass") -> EqFilterType.BAND_PASS
            lower.contains("all pass") -> EqFilterType.ALL_PASS
            else -> EqFilterType.BAND
        }
    }
}
