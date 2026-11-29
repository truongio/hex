package ly.anoma.hex.typing

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class AutocorrectStrengthTest {
    private fun decoder(language: String) = SpatialDecoder(TypingModel.file(File("src/main/assets/typing/$language.hextm"), language))
    private val en by lazy { decoder("en") }
    private val sv by lazy { decoder("sv") }

    private val grid = KeyGrid(buildMap {
        for ((row, letters) in listOf("qwertyuiopå", "asdfghjklöä", "zxcvbnm").withIndex()) for ((i, c) in letters.withIndex())
            put(c, KeyPoint(201 + (i - (letters.length - 1) / 2.0) * 36.0, 66.5 + 56 * row))
    }, 36.0, 56.0, KeyRect(64.76, 212.0, 303.1, 257.0))

    private fun SpatialDecoder.fix(typed: String, previous: String, strength: AutocorrectStrength): String? {
        val taps = typed.map { c -> grid.centres.getValue(c).let { score(grid, it.x, it.y) } }
        return decide(typed, taps, model.context(previous), false, strength).replace
    }

    private val english = listOf(
        "the" to "teh", "and" to "adn", "hello" to "helko", "because" to "becuase", "would" to "woukd", "about" to "abput",
        "i" to "fone", "my" to "phobe", "a" to "cst", "to" to "fo", "i" to "wsnt", "it" to "wss", "you" to "arw",
        "see" to "yoi", "the" to "nrxt", "on" to "tje", "a" to "goid", "is" to "nit", "we" to "csn", "be" to "thete",
        "it" to "wad", "the" to "car", "a" to "bet", "i" to "lime", "of" to "cat", "she" to "sat", "go" to "hone",
    )
    private val swedish = listOf(
        "jag" to "hsr", "det" to "ör", "vi" to "sez", "hur" to "mpr", "jag" to "vwt", "han" to "nor", "kan" to "di",
        "vad" to "gör", "det" to "vat", "vi" to "far", "jag" to "hör", "på" to "bil",
    )

    @Test fun eachStepFixesAtLeastWhatTheOneBelowDoes() {
        val levels = AutocorrectStrength.entries
        val fixed = IntArray(levels.size)
        for ((d, cases) in listOf(en to english, sv to swedish)) for ((previous, typed) in cases) {
            val fixes = levels.map { d.fix(typed, previous, it) }
            for (k in 1 until levels.size) if (fixes[k - 1] != null)
                assertNotNull("$typed fixed at ${levels[k - 1]} but kept at ${levels[k]}", fixes[k])
            for (k in levels.indices) if (fixes[k] != null) fixed[k]++
        }
        assertTrue(fixed.joinToString(), fixed[0] < fixed[AutocorrectStrength.Balanced.ordinal])
        assertTrue(fixed.joinToString(), fixed[AutocorrectStrength.Balanced.ordinal] < fixed.last())
    }

    @Test fun gentleNeverChangesARealWord() {
        for ((d, cases) in listOf(en to english, sv to swedish)) for ((previous, typed) in cases)
            if (d.model.index(typed) >= 0) assertNull(typed, d.fix(typed, previous, AutocorrectStrength.Gentle))
    }

    @Test fun balancedIsTheDefault() {
        for ((previous, typed) in english) {
            val taps = typed.map { c -> grid.centres.getValue(c).let { en.score(grid, it.x, it.y) } }
            assertEquals(typed, en.decide(typed, taps, en.model.context(previous), false).replace,
                en.fix(typed, previous, AutocorrectStrength.Balanced))
        }
    }

    private fun TypingWord.typed(before: String, word: String): String? {
        reset(before)
        for (c in word) grid.centres.getValue(c).let { letter(c.toString(), it.x, it.y, grid) }
        return finish(' ', KeyPoint(183.93, 234.5), grid)?.replacement
    }

    @Test fun anEnglishWordIsNotGivenSwedishAccentsOutsideASwedishSentence() {
        val learning = Learning(null)
        repeat(400) { learning.history.note(null, "för"); learning.history.note("jag", "är") }
        en.learning = learning; sv.learning = learning
        try {
            for (strength in AutocorrectStrength.entries) for (before in listOf("", "thanks "))
                assertNull("$strength '$before'", TypingWord(en, true, sv).also { it.strength = strength }.typed(before, "for"))
            assertEquals("för", TypingWord(en, true, sv).typed("jag är ", "for"))
            assertNull(TypingWord(en, true, sv).also { it.strength = AutocorrectStrength.Gentle }.typed("jag är ", "for"))
        } finally { en.learning = null; sv.learning = null }
    }

    @Test fun clearTyposAreFixedEvenGently() {
        for ((previous, typed, meant) in listOf(Triple("say", "helko", "hello"), Triple("just", "becuase", "because")))
            assertEquals(meant, en.fix(typed, previous, AutocorrectStrength.Gentle))
    }
}
