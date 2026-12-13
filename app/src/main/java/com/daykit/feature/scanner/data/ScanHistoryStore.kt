package com.daykit.feature.scanner.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

data class ScannedDocument(
    val id: String,
    val displayName: String,
    val storedFileName: String,
    val pageCount: Int,
    val sizeBytes: Long,
    val createdAtMillis: Long,
)

/** Pure, Android-free formatting & filename helpers so they can be JVM unit-tested. */
object ScanFormatting {
    private val TIMESTAMP_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm", Locale.US)

    fun defaultFileName(
        nowMillis: Long,
        extension: String = "pdf",
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val stamp = Instant.ofEpochMilli(nowMillis).atZone(zone).format(TIMESTAMP_FORMATTER)
        val ext = extension.trim().trimStart('.').lowercase(Locale.ROOT).ifBlank { "pdf" }
        return "Scan_$stamp.$ext"
    }

    fun sanitizeFileName(
        raw: String,
        fallbackBase: String = "Scan",
        requiredExtension: String = "pdf",
    ): String {
        val ext = requiredExtension.trim().trimStart('.').lowercase(Locale.ROOT).ifBlank { "pdf" }
        val cleaned = raw.trim()
            .replace(Regex("""[/\\:*?"<>|]"""), "_")
            .trimStart('.')
            .trim()
        val baseCandidate = when {
            cleaned.isBlank() || cleaned == "." || cleaned == ".." -> fallbackBase
            cleaned.lowercase(Locale.ROOT).endsWith(".$ext") -> cleaned.dropLast(ext.length + 1).trimEnd('.')
            else -> cleaned
        }.ifBlank { fallbackBase }
        return "$baseCandidate.$ext"
    }

    fun formatFileSize(bytes: Long): String = when {
        bytes >= 1_048_576L -> String.format(Locale.US, "%.2f MB", bytes / 1_048_576.0)
        bytes >= 1024L -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
        else -> "${bytes.coerceAtLeast(0L)} B"
    }

    fun formatPageCount(pages: Int): String = when {
        pages <= 1 -> "1 page"
        else -> "$pages pages"
    }

    fun serializeIndex(items: List<ScannedDocument>): String {
        val array = JSONArray()
        items.forEach { doc ->
            array.put(
                JSONObject()
                    .put("id", doc.id)
                    .put("displayName", doc.displayName)
                    .put("storedFileName", doc.storedFileName)
                    .put("pageCount", doc.pageCount)
                    .put("sizeBytes", doc.sizeBytes)
                    .put("createdAtMillis", doc.createdAtMillis),
            )
        }
        return array.toString()
    }

    fun parseIndex(raw: String): List<ScannedDocument> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val stored = obj.optString("storedFileName").takeIf { it.isNotBlank() } ?: continue
                    val name = obj.optString("displayName").takeIf { it.isNotBlank() } ?: stored
                    add(
                        ScannedDocument(
                            id = id,
                            displayName = name,
                            storedFileName = stored,
                            pageCount = obj.optInt("pageCount", 1).coerceAtLeast(1),
                            sizeBytes = obj.optLong("sizeBytes", 0L).coerceAtLeast(0L),
                            createdAtMillis = obj.optLong("createdAtMillis", 0L),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}

/**
 * Manages app-private scanned PDFs (`filesDir/scans/`), JSON index metadata,
 * `PdfRenderer` page thumbnails/previews, `FileProvider` share URIs, and MediaStore JPEG exports.
 */
object ScanHistoryStore {
    private const val SCANS_DIR = "scans"
    private const val INDEX_FILE = "index.json"
    private const val SHARE_DIR = "scanner-share"

    private fun scansDir(context: Context): File =
        File(context.filesDir, SCANS_DIR).apply { mkdirs() }

    private fun indexFile(context: Context): File =
        File(scansDir(context), INDEX_FILE)

    fun fileFor(context: Context, doc: ScannedDocument): File {
        val dir = scansDir(context)
        val file = File(dir, doc.storedFileName)
        require(file.canonicalPath.startsWith(dir.canonicalPath + File.separator)) {
            "Invalid scan file path"
        }
        return file
    }

    @Synchronized
    fun list(context: Context): List<ScannedDocument> {
        val idx = indexFile(context)
        if (!idx.exists()) return emptyList()
        val parsed = ScanFormatting.parseIndex(runCatching { idx.readText() }.getOrDefault(""))
        val existing = parsed
            .filter { runCatching { fileFor(context, it).exists() }.getOrDefault(false) }
            .sortedByDescending { it.createdAtMillis }
        if (existing.size != parsed.size) {
            writeIndex(context, existing)
        }
        return existing
    }

    @Synchronized
    fun importPdf(
        context: Context,
        sourceUri: Uri,
        reportedPageCount: Int? = null,
        nowMillis: Long = System.currentTimeMillis(),
    ): ScannedDocument {
        val id = UUID.randomUUID().toString()
        val storedName = "$id.pdf"
        val dest = File(scansDir(context), storedName)
        try {
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            } ?: error("Cannot read scanned PDF")
            val sizeBytes = dest.length()
            val actualPages = reportedPageCount?.takeIf { it > 0 } ?: readPageCount(dest).coerceAtLeast(1)
            val doc = ScannedDocument(
                id = id,
                displayName = ScanFormatting.defaultFileName(nowMillis, "pdf"),
                storedFileName = storedName,
                pageCount = actualPages,
                sizeBytes = sizeBytes,
                createdAtMillis = nowMillis,
            )
            val updated = listOf(doc) + list(context)
            writeIndex(context, updated)
            return doc
        } catch (t: Throwable) {
            dest.delete()
            throw t
        }
    }

    @Synchronized
    fun rename(context: Context, id: String, rawNewName: String): ScannedDocument? {
        val current = list(context)
        val target = current.firstOrNull { it.id == id } ?: return null
        val sanitized = ScanFormatting.sanitizeFileName(rawNewName, fallbackBase = "Scan", requiredExtension = "pdf")
        val updatedDoc = target.copy(displayName = sanitized)
        val next = current.map { if (it.id == id) updatedDoc else it }
        writeIndex(context, next)
        return updatedDoc
    }

    @Synchronized
    fun delete(context: Context, id: String): Boolean {
        val current = list(context)
        val target = current.firstOrNull { it.id == id } ?: return false
        runCatching { fileFor(context, target).delete() }
        writeIndex(context, current.filterNot { it.id == id })
        return true
    }

    @Synchronized
    fun clearAll(context: Context) {
        val dir = scansDir(context)
        dir.listFiles()?.forEach { it.delete() }
    }

    fun copyToDestination(context: Context, doc: ScannedDocument, destinationUri: Uri) {
        val source = fileFor(context, doc)
        source.inputStream().use { input ->
            context.contentResolver.openOutputStream(destinationUri, "w")?.use { output ->
                input.copyTo(output)
            } ?: error("Cannot open destination")
        }
    }

    fun shareUri(context: Context, doc: ScannedDocument): Uri {
        val source = fileFor(context, doc)
        val dir = File(context.cacheDir, SHARE_DIR).apply {
            mkdirs()
            listFiles()?.forEach { it.delete() }
        }
        val cleanName = ScanFormatting.sanitizeFileName(doc.displayName, fallbackBase = "Scan", requiredExtension = "pdf")
        val sharedFile = File(dir, cleanName)
        require(sharedFile.canonicalPath.startsWith(dir.canonicalPath + File.separator)) {
            "Invalid share filename"
        }
        source.copyTo(sharedFile, overwrite = true)
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", sharedFile)
    }

    fun readPageCount(file: File): Int = runCatching {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer -> renderer.pageCount }
        }
    }.getOrDefault(1)

    /** Renders a single PDF page onto a white bitmap scaled to fit [maxEdgePx]. */
    fun renderPage(file: File, pageIndex: Int, maxEdgePx: Int): Pair<Bitmap, Int>? = runCatching {
        if (!file.exists()) return null
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                val count = renderer.pageCount
                if (count <= 0) return null
                val safeIndex = pageIndex.coerceIn(0, count - 1)
                renderer.openPage(safeIndex).use { page ->
                    val longest = maxOf(page.width, page.height).coerceAtLeast(1)
                    val scale = maxEdgePx.toFloat() / longest
                    val width = (page.width * scale).roundToInt().coerceAtLeast(1)
                    val height = (page.height * scale).roundToInt().coerceAtLeast(1)
                    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    Canvas(bitmap).drawColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmap to count
                }
            }
        }
    }.getOrNull()

    /** Saves scanned JPEG pages to `Pictures/DayKit` via MediaStore (zero storage permissions on API 31+). */
    fun saveJpegPagesToGallery(
        context: Context,
        pageUris: List<Uri>,
        nowMillis: Long = System.currentTimeMillis(),
    ): Int {
        val base = ScanFormatting.defaultFileName(nowMillis, "jpg").removeSuffix(".jpg")
        val resolver = context.contentResolver
        var savedCount = 0
        pageUris.forEachIndexed { index, uri ->
            val fileName = if (pageUris.size == 1) "$base.jpg" else "${base}_p${index + 1}.jpg"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/DayKit")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val dest = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            if (dest != null) {
                val ok = runCatching {
                    resolver.openInputStream(uri)?.use { input ->
                        resolver.openOutputStream(dest)?.use { output -> input.copyTo(output) }
                            ?: error("Cannot write image")
                    } ?: error("Cannot read scan page")
                }.isSuccess
                if (ok) {
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(dest, values, null, null)
                    savedCount++
                } else {
                    resolver.delete(dest, null, null)
                }
            }
        }
        return savedCount
    }

    private fun writeIndex(context: Context, items: List<ScannedDocument>) {
        val target = indexFile(context)
        val tmp = File(target.parentFile, "$INDEX_FILE.tmp")
        tmp.writeText(ScanFormatting.serializeIndex(items))
        if (!tmp.renameTo(target)) {
            target.writeText(ScanFormatting.serializeIndex(items))
            tmp.delete()
        }
    }
}
