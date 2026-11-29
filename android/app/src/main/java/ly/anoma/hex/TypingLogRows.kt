package ly.anoma.hex

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.text.format.Formatter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.FileProvider
import java.io.File
import java.time.LocalDate
import ly.anoma.hex.keyboard.TypingLogStore
import ly.anoma.hex.typing.TypingPreferences

@Composable
internal fun TypingLogRows(typing: TypingPreferences, revision: Int) {
    val context = LocalContext.current
    val store = remember { TypingLogStore.get(context) }
    var changes by remember { mutableIntStateOf(0) }
    var confirm by remember { mutableStateOf(false) }
    val on = remember(revision) { typing.typingLog }
    val stats = remember(revision, changes) { store.stats() }
    Toggle(stringResource(R.string.typing_log), stringResource(R.string.typing_log_detail), on, noteLines = 7) {
        typing.typingLog = it
    }
    if (stats.bytes == 0L) return
    Rule(); Entry(stringResource(R.string.typing_log_stored),
        pluralStringResource(R.plurals.typing_log_stored_detail, stats.days, Formatter.formatShortFileSize(context, stats.bytes), stats.days),
        stringResource(R.string.typing_log_export), { export(context, store) })
    Rule(); Entry(stringResource(R.string.typing_log_delete), null, "", { confirm = true })
    if (confirm) androidx.compose.material3.AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Label(stringResource(R.string.typing_log_delete_title), size = 18, weight = FontWeight.SemiBold) },
        text = { Label(stringResource(R.string.typing_log_delete_detail), muted = true, size = 14, lines = Int.MAX_VALUE) },
        confirmButton = { androidx.compose.material3.TextButton({ confirm = false; store.clear(); changes++ }) {
            Label(stringResource(R.string.typing_log_delete_confirm), weight = FontWeight.SemiBold) } },
        dismissButton = { androidx.compose.material3.TextButton({ confirm = false }) {
            Label(stringResource(R.string.settings_clear_cancel)) } })
}

private fun export(context: Context, store: TypingLogStore) {
    val main = Handler(Looper.getMainLooper())
    Thread {
        val folder = File(context.cacheDir, "typing-log-out")
        folder.listFiles()?.forEach { it.delete() }
        val file = File(folder, "hex-typing-log-${LocalDate.now()}.zip")
        if (!store.export(file)) return@Thread
        main.post {
            val uri = FileProvider.getUriForFile(context, context.packageName + ".words", file)
            val send = Intent(Intent.ACTION_SEND).setType("application/zip").putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            send.clipData = ClipData.newRawUri(null, uri)
            context.startActivity(Intent.createChooser(send, null))
        }
    }.start()
}
