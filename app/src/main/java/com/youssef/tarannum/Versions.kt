package com.youssef.tarannum

/** Release tags compared number by number, so 1.0.10 is newer than 1.0.9. */
object Versions {
    fun isNewer(candidate: String, current: String): Boolean {
        val a = numbers(candidate)
        val b = numbers(current)
        for (index in 0 until maxOf(a.size, b.size)) {
            val left = a.getOrElse(index) { 0 }
            val right = b.getOrElse(index) { 0 }
            if (left != right) return left > right
        }
        return false
    }

    private fun numbers(version: String): List<Int> =
        version.removePrefix("v")
            .split('.', '-')
            .mapNotNull { part -> part.takeWhile { it.isDigit() }.toIntOrNull() }
}
