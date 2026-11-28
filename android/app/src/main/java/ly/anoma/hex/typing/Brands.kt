package ly.anoma.hex.typing

import android.content.res.AssetManager

internal class Brands(lines: List<String>) {
    private val words = HashMap<String, String>()
    private val pairs = HashMap<String, String>()

    init {
        for (line in lines) {
            if (line.trim().startsWith("#")) continue
            val parts = line.split(Regex("[^\\p{L}\\p{N}'’]+")).filter { it.isNotEmpty() }.map(::normal)
            fun word(i: Int) = parts[i].takeIf { p -> p.none { it.isDigit() } }
            if (parts.size == 1) word(0)?.let { words.putIfAbsent(it.lowercase(), it) }
            for (i in 1 until parts.size) {
                val before = word(i - 1) ?: continue
                val after = word(i) ?: continue
                pairs.putIfAbsent(before.lowercase() + " " + after.lowercase(), after)
            }
        }
    }

    fun spelling(word: String, previous: String?): String? {
        val lower = normal(word).lowercase()
        if (lower.length < 2) return null
        return previous?.let { pairs["${normal(it).lowercase()} $lower"] } ?: words[lower]
    }

    fun follows(word: String, previous: String?) =
        previous != null && pairs.containsKey("${normal(previous).lowercase()} ${normal(word).lowercase()}")

    companion object {
        private fun normal(text: String) = text.replace('’', '\'')

        fun asset(assets: AssetManager): Brands = try {
            assets.open("typing/brands.txt").bufferedReader().use { Brands(it.readLines()) }
        } catch (_: java.io.IOException) { Brands(emptyList()) }
    }
}
