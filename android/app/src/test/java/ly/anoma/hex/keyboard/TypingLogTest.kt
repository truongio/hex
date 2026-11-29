package ly.anoma.hex.keyboard

import android.text.InputType
import android.view.inputmethod.EditorInfo
import java.io.File
import java.nio.file.Files
import java.util.concurrent.Executor
import java.util.zip.ZipFile
import ly.anoma.hex.typing.KeyGrid
import ly.anoma.hex.typing.KeyPoint
import ly.anoma.hex.typing.KeyRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TypingLogTest {
    private val message = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE or
        InputType.TYPE_TEXT_FLAG_MULTI_LINE
    private val grid = KeyGrid(mapOf('h' to KeyPoint(10.0, 20.0), 'i' to KeyPoint(30.0, 20.0)), 20.0, 30.0,
        KeyRect(5.0, 50.0, 35.0, 60.0))

    private class Editor(var text: String = "") : KeyboardTextTarget {
        override val connected = true
        override fun before(length: Int) = text.takeLast(length)
        override fun after(length: Int) = ""
        override fun selected() = ""
        override fun capsMode(mask: Int) = 0
        override fun commit(text: String): Boolean { this.text += text; return true }
        override fun deleteBefore(length: Int): Boolean { text = text.dropLast(length); return true }
        override fun deleteCodePointsBefore(count: Int): Boolean {
            text = text.substring(0, text.offsetByCodePoints(text.length, -count)); return true
        }
        override fun beginBatch() {}
        override fun endBatch() {}
        override fun setSelection(start: Int, end: Int) = true
        override fun performEditorAction(id: Int) = true
        override fun defaultEditorAction() = true
        override fun sendKey(code: Int) {}
    }

    private class Session(on: Boolean = true, text: String = "") {
        val lines = ArrayList<String>()
        var flushes = 0
        var now = 1000L
        var enabled = on
        val log = TypingLog({ enabled }, { lines.add(it) }, { flushes++ }, { now }, { 1_700_000_000_000L }, "0.2.3 (7)")
        val editor = Editor(text)
        val target = LoggedTarget(editor, log)
    }

    private fun Session.start(inputType: Int, options: Int = 0, app: String? = "com.example.chat", hint: String? = null) =
        log.field(app, inputType, options, hint, "sv", "en", true)

    private fun Session.tap(c: Char) {
        log.key(c.toString(), 11.26, 19.0, grid, explicit = false, aimed = true)
        target.before(96)
        target.commit(c.toString())
        now += 100
    }

    @Test fun aMessageFieldLogsTapsEditsAndItsEnd() {
        val s = Session()
        s.start(message)
        assertTrue(s.log.active)
        assertEquals(emptyList<String>(), s.lines)
        s.tap('h'); s.tap('i')
        s.log.space(KeyPoint(20.0, 55.0), grid)
        s.target.before(96)
        s.target.deleteBefore(2); s.target.commit("Hi ")
        s.log.leave()
        assertEquals(listOf(
            """{"e":"field","v":1,"at":1700000000000,"app":"com.example.chat","inputType":$message,"imeOptions":0,"lang":"sv","lang2":"en","autocorrect":true,"build":"0.2.3 (7)"}""",
            """{"e":"grid","pitchX":20.0,"pitchY":30.0,"space":[5.0,50.0,35.0,60.0],"keys":{"h":[10.0,20.0],"i":[30.0,20.0]}}""",
            """{"e":"key","t":0,"c":"h","x":11.3,"y":19.0}""",
            """{"e":"context","s":"","whole":true}""",
            """{"e":"+","s":"h"}""",
            """{"e":"key","t":100,"c":"i","x":11.3,"y":19.0}""",
            """{"e":"+","s":"i"}""",
            """{"e":"space","t":200,"x":20.0,"y":55.0}""",
            """{"e":"-","n":2}""",
            """{"e":"+","s":"Hi "}""",
            """{"e":"end","t":200}""",
        ), s.lines)
        assertEquals(1, s.flushes)
        assertEquals("Hi ", s.editor.text)
    }

    @Test fun sensitiveFieldsLogNothing() {
        val text = InputType.TYPE_CLASS_TEXT
        val refused = listOf(
            text or InputType.TYPE_TEXT_VARIATION_PASSWORD to 0,
            text or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD to 0,
            text or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD to 0,
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD to 0,
            InputType.TYPE_CLASS_NUMBER to 0,
            InputType.TYPE_CLASS_PHONE to 0,
            InputType.TYPE_CLASS_DATETIME to 0,
            InputType.TYPE_NULL to 0,
            text or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS to 0,
            text or InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS to 0,
            text or InputType.TYPE_TEXT_VARIATION_URI to 0,
            text or InputType.TYPE_TEXT_VARIATION_PERSON_NAME to 0,
            text or InputType.TYPE_TEXT_VARIATION_POSTAL_ADDRESS to 0,
            text or InputType.TYPE_TEXT_VARIATION_FILTER to 0,
            message to EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING,
        )
        for ((inputType, options) in refused) {
            assertFalse("$inputType/$options", TypingLogPolicy.allows(inputType, options, "com.example.chat", null))
            val s = Session()
            s.start(inputType, options)
            s.tap('h'); s.log.space(null, null); s.target.commit(" "); s.log.leave()
            assertFalse(s.log.active)
            assertEquals(emptyList<String>(), s.lines)
        }
        for (app in listOf("com.x8bit.bitwarden", "se.bankgirot.swish", "com.swedbank", "com.agilebits.onepassword.password",
            "proton.android.pass", "com.bankid.bus", "com.google.android.apps.authenticator2", "se.seb.privatkund",
            "com.nordea.mobile"))
            assertFalse(app, TypingLogPolicy.allows(message, 0, app, null))
        for (hint in listOf("Password", "Lösenord", "PIN", "Engångskod", "Card number", "Kortnummer", "Personnummer",
            "Username", "E-post", "Email", "Verification code"))
            assertFalse(hint, TypingLogPolicy.allows(message, 0, "com.example.chat", hint))
        for (hint in listOf(null, "Message", "Skriv ett meddelande", "Kort beskrivning", "Shopping list", "Search"))
            assertTrue("$hint", TypingLogPolicy.allows(message, 0, "com.example.chat", hint))
        assertTrue(TypingLogPolicy.allows(InputType.TYPE_CLASS_TEXT, EditorInfo.IME_ACTION_SEARCH, "com.compass.app", null))
    }

    @Test fun offLogsNothingAndTurningItOffStopsTheNextField() {
        val off = Session(on = false)
        off.start(message); off.tap('h'); off.log.leave()
        assertEquals(emptyList<String>(), off.lines)
        val s = Session()
        s.start(message)
        s.enabled = false
        s.tap('h')
        assertEquals(emptyList<String>(), s.lines)
        assertFalse(s.log.active)
    }

    @Test fun digitsAreStoredAsZero() {
        val s = Session(text = "kod 4711 ")
        s.start(message)
        s.log.typed("7"); s.target.before(96); s.target.commit("7")
        s.log.pick("2024"); s.target.commit("2024 ")
        assertEquals(listOf(
            """{"e":"type","t":0,"c":"0"}""",
            """{"e":"context","s":"kod 0000 ","whole":true}""",
            """{"e":"+","s":"0"}""",
            """{"e":"pick","t":0,"c":"0000"}""",
            """{"e":"+","s":"0000 "}""",
        ), s.lines.drop(1))
        assertEquals("a0b00", TypingLogPolicy.redact("a1b٢3"))
    }

    @Test fun aKeyThatTypesLiterallyAndAnEnterThatBreaksTheLineAreLoggedOnce() {
        val s = Session()
        s.start(message)
        s.log.key("h", 10.0, 20.0, grid, explicit = true, aimed = false)
        s.log.typed("h"); s.target.before(96); s.target.commit("h")
        s.log.enter(); s.log.typed("\n"); s.target.commit("\n")
        s.log.typed("h")
        assertEquals(listOf(
            """{"e":"key","t":0,"c":"h","x":10.0,"y":20.0,"held":true,"slid":true}""",
            """{"e":"context","s":"","whole":true}""",
            """{"e":"+","s":"h"}""",
            """{"e":"enter","t":0}""",
            """{"e":"+","s":"\n"}""",
            """{"e":"type","t":0,"c":"h"}""",
        ), s.lines.drop(2))
    }

    @Test fun textChangedElsewhereIsReadAgainAndPastedTextNever() {
        val s = Session(text = "hello there ")
        s.start(message)
        s.tap('h')
        s.editor.text = "sent. "
        s.tap('i')
        s.log.pasted(); s.editor.text += "hunter2 "
        s.tap('h')
        s.target.setSelection(0, 0); s.editor.text = "moved "
        s.log.delete("delete"); s.target.before(96); s.target.deleteCodePointsBefore(1)
        assertEquals(listOf(
            """{"e":"key","t":0,"c":"h","x":11.3,"y":19.0}""",
            """{"e":"context","s":"hello there ","whole":true}""",
            """{"e":"+","s":"h"}""",
            """{"e":"key","t":100,"c":"i","x":11.3,"y":19.0}""",
            """{"e":"context","s":"sent. ","whole":true}""",
            """{"e":"+","s":"i"}""",
            """{"e":"paste","t":200}""",
            """{"e":"key","t":200,"c":"h","x":11.3,"y":19.0}""",
            """{"e":"context"}""",
            """{"e":"+","s":"h"}""",
            """{"e":"delete","t":300}""",
            """{"e":"context","s":"moved ","whole":true}""",
            """{"e":"-","cp":1}""",
        ), s.lines.drop(2))
        assertFalse(s.lines.any { "hunter" in it })
    }

    @Test fun aLongTextKeepsOnlyItsLastCharactersAsContext() {
        val s = Session(text = "x".repeat(200) + " and the end of a long draft that was here before")
        s.start(message)
        s.tap('h')
        assertEquals("""{"e":"context","s":"nd the end of a long draft that was here before"}""".length + 1, s.lines[3].length)
        assertTrue(s.lines[3].endsWith("""that was here before"}"""))
    }

    @Test fun aSwipeKeepsItsPathAndReadings() {
        val s = Session()
        s.start(message)
        s.log.swipe(doubleArrayOf(10.0, 20.04, 30.0, 0.0), doubleArrayOf(20.0, 21.0, 20.0, 0.0),
            doubleArrayOf(5.0, 5.016, 5.05, 0.0), 3, grid, listOf("hi", "ho", "hej", "ha", "hm"))
        assertEquals("""{"e":"swipe","t":0,"path":[[10.0,20.0,0],[20.0,21.0,16],[30.0,20.0,50]],"readings":["hi","ho","hej","ha"]}""",
            s.lines[2])
    }

    @Test fun textIsEscaped() {
        assertEquals("\"a\\\"b\\\\c\\n\\u0001é😀\"", TypingLog.quote("a\"b\\c\n\u0001é😀"))
    }

    @Test fun theStoreKeepsADayPerFilePacksOlderDaysAndExportsThemAll() {
        val dir = Files.createTempDirectory("typing-log").toFile()
        try {
            var day = "2026-11-28"
            val store = TypingLogStore(File(dir, "log"), Executor { it.run() }, { day })
            assertEquals(0L, store.stats().bytes)
            assertFalse(store.export(File(dir, "out/none.zip")))
            store.append("""{"e":"key","c":"a"}"""); store.append("""{"e":"end"}""")
            day = "2026-11-29"
            store.append("""{"e":"key","c":"b"}""")
            store.flush()
            assertEquals(listOf("2026-11-28.jsonl.gz", "2026-11-29.jsonl"), File(dir, "log").list()!!.sorted())
            assertEquals(2, store.stats().days)
            val zip = File(dir, "out/log.zip")
            assertTrue(store.export(zip))
            ZipFile(zip).use { z ->
                assertEquals(listOf("2026-11-28.jsonl", "2026-11-29.jsonl"), z.entries().toList().map { it.name })
                assertEquals("{\"e\":\"key\",\"c\":\"a\"}\n{\"e\":\"end\"}\n",
                    z.getInputStream(z.getEntry("2026-11-28.jsonl")).readBytes().decodeToString())
                assertEquals("{\"e\":\"key\",\"c\":\"b\"}\n",
                    z.getInputStream(z.getEntry("2026-11-29.jsonl")).readBytes().decodeToString())
            }
            store.append("""{"e":"key","c":"c"}""")
            assertEquals("{\"e\":\"key\",\"c\":\"b\"}\n{\"e\":\"key\",\"c\":\"c\"}\n".length.toLong(),
                store.stats().bytes - File(dir, "log/2026-11-28.jsonl.gz").length())
            store.clear()
            assertEquals(0L, store.stats().bytes)
            assertEquals(0, store.stats().days)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun theStoreDropsItsOldestDaysOverItsLimit() {
        val dir = Files.createTempDirectory("typing-log").toFile()
        try {
            var day = "2026-11-01"
            val store = TypingLogStore(dir, Executor { it.run() }, { day }, limit = 120)
            val random = java.util.Random(1)
            for (d in 1..5) {
                day = "2026-11-0$d"
                store.append((1..80).map { ('a' + random.nextInt(26)) }.joinToString(""))
            }
            store.flush()
            val kept = dir.list()!!.sorted()
            assertEquals("2026-11-05.jsonl", kept.last())
            assertFalse("2026-11-01.jsonl.gz" in kept)
            assertTrue(kept.size in 1..2)
        } finally {
            dir.deleteRecursively()
        }
    }
}
