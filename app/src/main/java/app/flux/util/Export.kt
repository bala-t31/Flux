package app.flux.util

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import app.flux.data.AppCatalog
import app.flux.data.db.FluxDatabase
import app.flux.data.db.Net
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Exports the full archive as a spreadsheet-friendly CSV (one row per app per day per network). */
object Export {
    suspend fun csv(context: Context, db: FluxDatabase, catalog: AppCatalog): Intent = withContext(Dispatchers.IO) {
        val rows = db.usage().rows(0, Long.MAX_VALUE)
        val daily = rows.groupBy { Triple(Time.toDate(it.start), it.uid, it.net) }
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "flux-usage-${Time.today()}.csv")
        file.bufferedWriter().use { w ->
            w.write("date,app,package,network,downloaded_bytes,uploaded_bytes,total_bytes,background_bytes\n")
            for ((key, list) in daily.entries.sortedBy { it.key.first }) {
                val info = catalog.info(key.second)
                val rx = list.sumOf { it.rx }
                val tx = list.sumOf { it.tx }
                val fg = list.sumOf { it.fg }
                val name = info.label.replace("\"", "'")
                w.write("${key.first},\"$name\",${info.packageName ?: ""},${if (key.third == Net.MOBILE) "mobile" else "wifi"},$rx,$tx,${rx + tx},${(rx + tx - fg).coerceAtLeast(0)}\n")
            }
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        Intent.createChooser(
            Intent(Intent.ACTION_SEND)
                .setType("text/csv")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
            "Export Flux history",
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
