package ly.anoma.hex.typing

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class BrandsTest {
    private val brands by lazy { Brands(File("src/main/assets/typing/brands.txt").readLines()) }
    private fun decoder(language: String, brands: Brands?) =
        SpatialDecoder(TypingModel.file(File("src/main/assets/typing/$language.hextm"), language)).also { it.brands = brands }
    private val sv by lazy { decoder("sv", brands) }
    private val en by lazy { decoder("en", brands) }

    private val grid = KeyGrid(buildMap {
        for ((row, letters) in listOf("qwertyuiopå", "asdfghjklöä", "zxcvbnm").withIndex()) for ((i, c) in letters.withIndex())
            put(c, KeyPoint(201 + (i - (letters.length - 1) / 2.0) * 36.0, 66.5 + 56 * row))
    }, 36.0, 56.0, KeyRect(64.76, 212.0, 303.1, 257.0))

    private fun TypingWord.typed(text: String): String {
        val out = StringBuilder()
        reset("")
        for (c in text) {
            if (c == ' ') {
                val fix = finish(' ', KeyPoint(183.93, 234.5), grid)
                if (fix != null) { out.setLength(out.length - fix.original.length); out.append(fix.replacement) }
                out.append(c); reset(out.toString())
            } else {
                val p = grid.centres.getValue(c.lowercaseChar())
                letter(c.toString(), p.x, p.y, grid); out.append(c)
            }
        }
        return out.toString()
    }

    @Test fun brandsAreSpelledTheirWay() {
        val cases = mapOf(
            "jag köpte en philips hue " to "jag köpte en Philips Hue ",
            "tänd philips hue lampan " to "tänd Philips Hue lampan ",
            "vercel och aesop " to "Vercel och Aesop ",
            "min iphone och min macbook pro " to "min iPhone och min MacBook Pro ",
            "Iphone " to "iPhone ",
            "kolla på youtube " to "kolla på YouTube ",
            "deploy it on vercel " to "deploy it on Vercel ",
            "I ate an apple " to "I ate an apple ",
            "handla på ica och coop " to "handla på ICA och Coop ",
            "jag var på willys och systembolaget " to "jag var på Willys och Systembolaget ",
            "jag betalade med swish igår " to "jag betalade med Swish igår ",
            "det ska klarna upp " to "det ska klarna upp ",
            "ett nytt stadium för oss " to "ett nytt stadium för oss ",
            "åk till ica maxi " to "åk till ICA Maxi ",
            "en påse från sey och koppi " to "en påse från Sey och Koppi ",
            "Sey coffee och Drop coffee " to "Sey Coffee och Drop Coffee ",
            "köpte en hario och en comandante " to "köpte en Hario och en Comandante ",
            "tröja från muji och uniqlo " to "tröja från Muji och Uniqlo ",
            "skriv på arket " to "skriv på arket ",
            "jacka från Acne studios " to "jacka från Acne Studios ",
        )
        val wrong = ArrayList<String>()
        for ((typed, meant) in cases) for (w in listOf(TypingWord(sv, true, en), TypingWord(en, true, sv)))
            w.typed(typed).let { if (it != meant) wrong += "$typed -> $it" }
        assertEquals(emptyList<String>(), wrong)
    }

    private fun TypingWord.strip(before: String, word: String): List<String> {
        reset(before)
        for (c in word) { val p = grid.centres.getValue(c.lowercaseChar()); letter(c.toString(), p.x, p.y, grid) }
        return strip().map { it.text }
    }

    @Test fun brandsAreSuggestedWhileTyping() {
        val missing = ArrayList<String>()
        for (w in listOf(TypingWord(sv, true, en), TypingWord(en, true, sv))) {
            for ((before, word, brand) in listOf(
                Triple("jag köpte en Philips ", "h", "Hue"),
                Triple("min Philips ", "so", "Sonicare"),
                Triple("deploy on ", "verc", "Vercel"),
                Triple("en kopp från ", "koppi", "Koppi"),
                Triple("tröja från ", "uniq", "Uniqlo"),
                Triple("handla på ", "hemk", "Hemköp"),
                Triple("köp en ", "comand", "Comandante"),
                Triple("tröja från ", "uniqko", "Uniqlo"),
                Triple("deploy on ", "vercek", "Vercel"),
                Triple("kaffe från ", "koopi", "Koppi"),
            )) w.strip(before, word).let { if (brand !in it) missing += "$before$word -> $it" }
        }
        assertEquals(emptyList<String>(), missing)
    }

    @Test fun aBrandsProductsComeNext() {
        val w = TypingWord(sv, true, en)
        assertEquals("Hue", w.predictions("jag har en Philips ").first())
        assertEquals("Watch", w.predictions("min Apple ").first())
        assertFalse("Watch" in w.predictions("jag åt ett apple "))
    }

    @Test fun aSlippedBrandIsFixed() {
        val wrong = ArrayList<String>()
        for ((typed, meant) in mapOf("tröja från uniqko " to "tröja från Uniqlo ", "deploy on vercek " to "deploy on Vercel "))
            for (w in listOf(TypingWord(sv, true, en), TypingWord(en, true, sv))) w.typed(typed).let { if (it != meant) wrong += "$typed -> $it" }
        assertEquals(emptyList<String>(), wrong)
    }

    @Test fun aProductWordAloneIsStillCorrected() {
        assertEquals("hur mår du ", TypingWord(sv, true).typed("hue mår du "))
    }

    @Test fun withoutBrandsHueBecomesHur() {
        assertEquals("Philips hur ", TypingWord(decoder("sv", null), true).typed("philips hue "))
    }
}
