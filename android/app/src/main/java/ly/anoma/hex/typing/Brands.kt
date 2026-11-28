package ly.anoma.hex.typing

import android.content.res.AssetManager

internal class Brands(lines: List<String>) {
    private val spellings = HashMap<String, String>()
    private val pairs = HashMap<String, String>()
    private val followers = HashMap<String, MutableList<String>>()
    private val sorted: List<String>

    init {
        for (line in lines) {
            if (line.trim().startsWith("#")) continue
            val parts = line.split(Regex("[^\\p{L}\\p{N}'’]+")).filter { it.isNotEmpty() }.map(::normal)
            fun word(i: Int) = parts[i].takeIf { p -> p.none { it.isDigit() } }
            if (parts.size == 1) word(0)?.let { spellings.putIfAbsent(it.lowercase(), it) }
            for (i in 1 until parts.size) {
                val before = word(i - 1) ?: continue
                val after = word(i) ?: continue
                if (pairs.putIfAbsent(before.lowercase() + " " + after.lowercase(), after) == null)
                    followers.getOrPut(before.lowercase()) { ArrayList() }.add(after)
            }
        }
        sorted = spellings.keys.sorted()
    }

    val words: Collection<String> get() = spellings.values

    fun spelling(word: String, previous: String?): String? {
        val lower = normal(word).lowercase()
        if (lower.length < 2) return null
        return previous?.let { pairs["${normal(it).lowercase()} $lower"] } ?: spellings[lower]
    }

    fun follows(word: String, previous: String?) =
        previous != null && pairs.containsKey("${normal(previous).lowercase()} ${normal(word).lowercase()}")

    fun following(previous: String?, prefix: String = ""): List<String> {
        val lower = normal(prefix).lowercase()
        return previous?.let { followers[normal(it).lowercase()] }.orEmpty()
            .filter { it.length > lower.length && it.lowercase().startsWith(lower) }
    }

    fun completions(prefix: String): List<String> {
        val lower = normal(prefix).lowercase()
        if (lower.isEmpty()) return emptyList()
        var i = sorted.binarySearch(lower).let { if (it < 0) -it - 1 else it }
        val out = ArrayList<String>()
        while (i < sorted.size && sorted[i].startsWith(lower)) {
            if (sorted[i].length > lower.length) out.add(spellings.getValue(sorted[i]))
            i++
        }
        return out.sortedBy { it.length }
    }

    companion object {
        private fun normal(text: String) = text.replace('’', '\'')

        fun asset(assets: AssetManager): Brands = try {
            assets.open("typing/brands.txt").bufferedReader().use { Brands(it.readLines()) }
        } catch (_: java.io.IOException) { Brands(emptyList()) }
    }
}
