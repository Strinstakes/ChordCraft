package com.chordcraft.app.core.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * In-place radix-2 Cooley-Tukey FFT processor with precomputed Hann window and twiddle tables.
 */
class FftProcessor(val fftSize: Int) {
    init {
        require(fftSize > 0 && (fftSize and (fftSize - 1)) == 0) {
            "fftSize must be a power of 2, got $fftSize"
        }
    }

    private val levels: Int = Integer.numberOfTrailingZeros(fftSize)
    private val bitReversedIndices = IntArray(fftSize) { i ->
        var rev = 0
        var x = i
        for (b in 0 until levels) {
            rev = (rev shl 1) or (x and 1)
            x = x ushr 1
        }
        rev
    }

    private val hannWindow = DoubleArray(fftSize) { n ->
        0.5 * (1.0 - cos(2.0 * PI * n / fftSize))
    }

    private val cosTable = DoubleArray(fftSize / 2) { k -> cos(-2.0 * PI * k / fftSize) }
    private val sinTable = DoubleArray(fftSize / 2) { k -> sin(-2.0 * PI * k / fftSize) }

    /**
     * Computes single-sided magnitude spectrum (size = fftSize / 2 + 1) from [frame] starting at [offset].
     */
    fun computeMagnitudeSpectrum(
        samples: FloatArray,
        offset: Int,
        realBuf: DoubleArray,
        imagBuf: DoubleArray,
        magOut: DoubleArray
    ) {
        for (i in 0 until fftSize) {
            val idx = offset + i
            val sample = if (idx in samples.indices) samples[idx].toDouble() else 0.0
            realBuf[i] = sample * hannWindow[i]
            imagBuf[i] = 0.0
        }

        fftInPlace(realBuf, imagBuf)

        val half = fftSize / 2
        for (k in 0..half) {
            val r = realBuf[k]
            val im = imagBuf[k]
            magOut[k] = sqrt(r * r + im * im)
        }
    }

    fun fftInPlace(real: DoubleArray, imag: DoubleArray) {
        for (i in 0 until fftSize) {
            val j = bitReversedIndices[i]
            if (j > i) {
                val tr = real[i]
                real[i] = real[j]
                real[j] = tr
                val ti = imag[i]
                imag[i] = imag[j]
                imag[j] = ti
            }
        }

        var size = 2
        while (size <= fftSize) {
            val halfSize = size / 2
            val tableStep = fftSize / size
            var i = 0
            while (i < fftSize) {
                var k = 0
                for (j in i until i + halfSize) {
                    val tpre = real[j + halfSize] * cosTable[k] - imag[j + halfSize] * sinTable[k]
                    val tpim = real[j + halfSize] * sinTable[k] + imag[j + halfSize] * cosTable[k]
                    real[j + halfSize] = real[j] - tpre
                    imag[j + halfSize] = imag[j] - tpim
                    real[j] += tpre
                    imag[j] += tpim
                    k += tableStep
                }
                i += size
            }
            size = size shl 1
        }
    }
}
