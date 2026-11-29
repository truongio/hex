package ly.anoma.hex.keyboard

import android.content.Context
import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStreamWriter
import java.io.Writer
import java.time.LocalDate
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal class TypingLogStore(
    private val dir: File,
    private val executor: Executor,
    private val today: () -> String = { LocalDate.now().toString() },
    private val limit: Long = 200L * 1024 * 1024,
) {
    class Stats(val bytes: Long, val days: Int)

    private val lock = Any()
    private var writer: Writer? = null
    private var day: String? = null

    fun append(line: String) = executor.execute {
        synchronized(lock) {
            try { writerFor(today()).run { write(line); write("\n") } } catch (_: IOException) { closeWriter() }
        }
    }

    fun flush() = executor.execute { synchronized(lock) { flushWriter() } }

    fun stats(): Stats = synchronized(lock) {
        flushWriter()
        val all = files()
        Stats(all.sumOf { it.length() }, all.map { it.name.take(10) }.distinct().size)
    }

    fun export(out: File): Boolean = synchronized(lock) {
        flushWriter()
        val all = files()
        if (all.isEmpty()) return false
        out.parentFile?.mkdirs()
        val part = File(out.path + ".part")
        try {
            ZipOutputStream(FileOutputStream(part)).use { zip ->
                for (file in all) {
                    zip.putNextEntry(ZipEntry(file.name.removeSuffix(".gz")))
                    (if (file.name.endsWith(".gz")) GZIPInputStream(file.inputStream()) else file.inputStream()).use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
            part.renameTo(out)
        } catch (_: IOException) {
            part.delete(); false
        }
    }

    fun clear() = synchronized(lock) {
        closeWriter()
        files().forEach { it.delete() }
    }

    private fun files() = dir.listFiles { f -> f.name.endsWith(".jsonl") || f.name.endsWith(".jsonl.gz") }
        ?.sortedBy { it.name }.orEmpty()

    private fun writerFor(now: String): Writer {
        writer?.let { if (day == now) return it }
        closeWriter()
        dir.mkdirs()
        roll(now)
        return BufferedWriter(OutputStreamWriter(FileOutputStream(File(dir, "$now.jsonl"), true), Charsets.UTF_8))
            .also { writer = it; day = now }
    }

    private fun roll(now: String) {
        for (file in files()) {
            if (!file.name.endsWith(".jsonl") || file.name == "$now.jsonl") continue
            var packed = File(dir, file.name + ".gz")
            var n = 1
            while (packed.exists()) packed = File(dir, "${file.name.removeSuffix(".jsonl")}-${n++}.jsonl.gz")
            try {
                GZIPOutputStream(FileOutputStream(packed)).use { out -> file.inputStream().use { it.copyTo(out) } }
                file.delete()
            } catch (_: IOException) {
                packed.delete()
            }
        }
        val all = files().toMutableList()
        var total = all.sumOf { it.length() }
        while (total > limit && all.size > 1) {
            val oldest = all.removeAt(0)
            total -= oldest.length()
            oldest.delete()
        }
    }

    private fun flushWriter() {
        try { writer?.flush() } catch (_: IOException) { closeWriter() }
    }

    private fun closeWriter() {
        try { writer?.close() } catch (_: IOException) {}
        writer = null; day = null
    }

    companion object {
        @Volatile private var shared: TypingLogStore? = null

        fun get(context: Context): TypingLogStore = shared ?: synchronized(this) {
            shared ?: TypingLogStore(File(context.applicationContext.filesDir, "typing-log"),
                Executors.newSingleThreadExecutor { Thread(it, "Hex typing log") }).also { shared = it }
        }
    }
}
