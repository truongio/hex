package ly.anoma.hex.typing

internal enum class AutocorrectStrength(val unknown: Double, val known: Double, val context: Double, val missedSpaces: Boolean) {
    Gentle(5.0, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, false),
    Careful(3.5, 10.0, 5.0, true),
    Balanced(2.0, 7.0, 3.0, true),
    Eager(1.0, 4.5, 2.0, true),
    Aggressive(.25, 2.5, 1.0, true);

    companion object {
        fun of(level: Int) = entries[level.coerceIn(entries.indices)]
    }
}
