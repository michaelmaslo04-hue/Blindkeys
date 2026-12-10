package com.michael.blindkeys

import kotlin.math.ln

/** A tap position in key-width units (x = 1.0 is one key width, y uses the same unit). */
data class Tap(val x: Float, val y: Float)

/**
 * Fleksy-style decoder: scores every dictionary word with the same length as the tap
 * sequence by (spatial likelihood of the taps) + (word frequency), and returns the best.
 *
 * @param words dictionary, most frequent first
 * @param rowAspect key height / key width, so row centres line up with real tap positions
 */
class Decoder(words: List<String>, val rowAspect: Float) {

    /** Spread of taps around a key centre, in key widths. Lower = stricter. */
    var sigma = 0.6f

    /** How much word frequency matters relative to tap accuracy. */
    var lmWeight = 1.0f

    private val keyX = FloatArray(26)
    private val keyY = FloatArray(26)
    private val byLength = HashMap<Int, MutableList<Pair<String, Float>>>()

    init {
        val rows = listOf("qwertyuiop" to 0f, "asdfghjkl" to 0.5f, "zxcvbnm" to 1.5f)
        rows.forEachIndexed { r, (letters, offset) ->
            letters.forEachIndexed { i, c ->
                keyX[c - 'a'] = offset + i + 0.5f
                keyY[c - 'a'] = (r + 0.5f) * rowAspect
            }
        }
        words.forEachIndexed { rank, w ->
            // Apostrophes aren't typed: "dont" taps produce "don't".
            val letters = w.filter { it != '\'' }
            if (letters.isNotEmpty() && letters.all { it in 'a'..'z' }) {
                // Zipf-style log probability from rank.
                byLength.getOrPut(letters.length) { mutableListOf() }.add(w to -ln(rank + 2f))
            }
        }
    }

    fun decode(taps: List<Tap>, max: Int = 6): List<String> {
        val candidates = byLength[taps.size] ?: return emptyList()
        val twoSigmaSq = 2f * sigma * sigma
        val scored = ArrayList<Pair<String, Float>>(candidates.size)
        for ((word, logP) in candidates) {
            var score = lmWeight * logP
            var i = 0
            for (ch in word) {
                if (ch == '\'') continue
                val k = ch - 'a'
                val dx = taps[i].x - keyX[k]
                val dy = taps[i].y - keyY[k]
                score -= (dx * dx + dy * dy) / twoSigmaSq
                i++
            }
            scored.add(word to score)
        }
        return scored.sortedByDescending { it.second }.map { it.first }.distinct().take(max)
    }
}
