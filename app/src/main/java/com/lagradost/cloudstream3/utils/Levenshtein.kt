package com.lagradost.cloudstream3.utils

import kotlin.math.min
import kotlin.math.round

object Levenshtein {
    fun ratio(s1: String, s2: String, processor: (String) -> String = { it }): Int {
        val p1 = processor(s1)
        val p2 = processor(s2)
        return round(100 * basicRatio(p1, p2)).toInt()
    }

    fun partialRatio(s1: String, s2: String, processor: (String) -> String = { it }): Int {
        val p1 = processor(s1)
        val p2 = processor(s2)
        val shorter: String
        val longer: String
        if (p1.length <= p2.length) {
            shorter = p1
            longer = p2
        } else {
            shorter = p2
            longer = p1
        }
        if (shorter.isEmpty()) return if (longer.isEmpty()) 100 else 0
        if (longer.contains(shorter)) return 100

        val window = shorter.length
        var best = 0.0
        for (start in 0..(longer.length - window)) {
            val sub = longer.substring(start, start + window)
            val r = basicRatio(shorter, sub)
            if (r > best) {
                best = r
                if (best > 0.995) return 100
            }
        }
        return round(100 * best).toInt()
    }

    private fun basicRatio(s1: String, s2: String): Double {
        val lensum = s1.length + s2.length
        if (lensum == 0) return 1.0
        val dist = editDistance(s1, s2)
        return (lensum - dist).coerceAtLeast(0) / lensum.toDouble()
    }

    private fun editDistance(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        val prev = IntArray(b.length + 1) { it }
        val curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            val ca = a[i - 1]
            for (j in 1..b.length) {
                val cost = if (ca == b[j - 1]) 0 else 1
                curr[j] = min(min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            System.arraycopy(curr, 0, prev, 0, curr.size)
        }
        return prev[b.length]
    }
}
