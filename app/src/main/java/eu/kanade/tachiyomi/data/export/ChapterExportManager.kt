package eu.kanade.tachiyomi.data.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.hippo.unifile.UniFile
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.data.download.DownloadManager
import eu.kanade.tachiyomi.data.download.DownloadProvider
import eu.kanade.tachiyomi.data.download.model.Download
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.util.ImageDecoder
import eu.kanade.tachiyomi.util.lang.compareToCaseInsensitiveNaturalOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import mihon.core.archive.archiveReader
import tachiyomi.core.common.util.system.ImageUtil
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager
import java.io.IOException
import java.io.InputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

@Inject
@SingleIn(AppScope::class)
class ChapterExportManager(
    private val context: Context,
    private val downloadManager: DownloadManager,
    private val downloadProvider: DownloadProvider,
    private val sourceManager: SourceManager,
) {
    private data class ChapterPages(
        val chapter: Chapter,
        val file: UniFile,
        val names: List<String>,
        val folderName: String,
    )

    suspend fun export(
        manga: Manga,
        chapters: List<Chapter>,
        destination: Uri,
        format: ChapterExportFormat,
        onProgress: suspend (completed: Int, total: Int) -> Unit,
    ) = withContext(Dispatchers.IO) {
        require(chapters.isNotEmpty()) { "No chapters were selected" }
        val source = sourceManager.get(manga.source)
            ?: throw IOException("The source for this manga is no longer available")
        if (source !is HttpSource) {
            throw IOException("Export currently requires an online source")
        }

        val uniqueChapters = chapters.distinctBy { it.id }
        val missing = uniqueChapters.filterNot { chapter ->
            downloadManager.isChapterDownloadedOnDisk(
                chapter.name,
                chapter.scanlator,
                chapter.url,
                manga.title,
                source,
            )
        }
        if (missing.isNotEmpty()) {
            downloadManager.downloadChapters(manga, missing)
        }

        awaitDownloads(manga, source, missing)

        val chapterPages = uniqueChapters.map { chapter ->
            val file = downloadProvider.findChapterDir(
                chapter.name,
                chapter.scanlator,
                chapter.url,
                manga.title,
                source,
            ) ?: throw IOException("Downloaded chapter is missing: ${chapter.name}")
            val names = getImageNames(file)
            if (names.isEmpty()) throw IOException("Chapter contains no readable pages: ${chapter.name}")
            ChapterPages(chapter, file, names, safeSegment(chapter.name, chapter.id))
        }
        val totalPages = chapterPages.sumOf { it.names.size }
        require(totalPages > 0) { "The selected chapters contain no pages" }

        when (format) {
            ChapterExportFormat.ZIP -> writeZip(destination, chapterPages, totalPages, onProgress)
            ChapterExportFormat.PDF -> writePdf(destination, chapterPages, totalPages, onProgress)
        }
    }

    private suspend fun awaitDownloads(manga: Manga, source: Source, chapters: List<Chapter>) {
        if (chapters.isEmpty()) return
        withTimeout(MAX_DOWNLOAD_WAIT) {
            for (chapter in chapters) {
                while (!downloadManager.isChapterDownloadedOnDisk(
                        chapter.name,
                        chapter.scanlator,
                        chapter.url,
                        manga.title,
                        source,
                    )
                ) {
                    currentCoroutineContext().ensureActive()
                    val queued = downloadManager.queueState.value.firstOrNull { it.chapter.id == chapter.id }
                    if (queued?.status == Download.State.ERROR) {
                        throw IOException("Failed to download chapter: ${chapter.name}")
                    }
                    delay(DOWNLOAD_POLL_INTERVAL)
                }
            }
        }
    }

    private fun getImageNames(chapterFile: UniFile): List<String> {
        val names = if (chapterFile.isDirectory) {
            chapterFile.listFiles().orEmpty()
                .filter { it.isFile && ImageUtil.isImage(it.name) { it.openInputStream() } }
                .mapNotNull { it.name }
        } else if (chapterFile.name?.endsWith(".cbz", ignoreCase = true) == true) {
            chapterFile.archiveReader(context).use { reader ->
                reader.useEntries { entries ->
                    entries
                        .filter { it.isFile && ImageUtil.isImage(it.name) { reader.getInputStream(it.name)!! } }
                        .map { it.name }
                        .toList()
                }
            }
        } else {
            throw IOException("Unsupported downloaded chapter format: ${chapterFile.name}")
        }
        return names.sortedWith { first, second -> first.compareToCaseInsensitiveNaturalOrder(second) }
    }

    private fun withPageInputStream(chapterFile: UniFile, pageName: String, block: (InputStream) -> Unit) {
        if (chapterFile.isDirectory) {
            val page = chapterFile.findFile(pageName)
                ?: throw IOException("Downloaded page is missing: $pageName")
            page.openInputStream().use(block)
        } else {
            chapterFile.archiveReader(context).use { reader ->
                val stream = reader.getInputStream(pageName)
                    ?: throw IOException("Page is missing from chapter archive: $pageName")
                stream.use(block)
            }
        }
    }

    private suspend fun writeZip(
        destination: Uri,
        chapters: List<ChapterPages>,
        totalPages: Int,
        onProgress: suspend (Int, Int) -> Unit,
    ) {
        val output = context.contentResolver.openOutputStream(destination, "wt")
            ?: throw IOException("Unable to open the selected ZIP destination")
        var completed = 0
        ZipOutputStream(output).use { zip ->
            zip.setLevel(Deflater.BEST_SPEED)
            chapters.forEach { chapter ->
                chapter.names.forEach { pageName ->
                    currentCoroutineContext().ensureActive()
                    val entryName = "${chapter.folderName}/${safeFileName(pageName)}"
                    zip.putNextEntry(ZipEntry(entryName))
                    withPageInputStream(chapter.file, pageName) { input -> input.copyTo(zip) }
                    zip.closeEntry()
                    completed++
                    onProgress(completed, totalPages)
                }
            }
        }
    }

    private suspend fun writePdf(
        destination: Uri,
        chapters: List<ChapterPages>,
        totalPages: Int,
        onProgress: suspend (Int, Int) -> Unit,
    ) {
        val pdf = PdfDocument()
        var completed = 0
        try {
            chapters.forEach { chapter ->
                chapter.names.forEach { pageName ->
                    currentCoroutineContext().ensureActive()
                    var bitmap: Bitmap? = null
                    withPageInputStream(chapter.file, pageName) { input ->
                        // Decode one page at a time and cap the bitmap size to keep memory use bounded.
                        bitmap = decodePdfBitmap(input)
                    }
                    val pageBitmap = bitmap ?: throw IOException("Unable to decode page: $pageName")
                    try {
                        val pageInfo = PdfDocument.PageInfo.Builder(
                            pageBitmap.width,
                            pageBitmap.height,
                            completed + 1,
                        ).create()
                        val page = pdf.startPage(pageInfo)
                        page.canvas.drawBitmap(
                            pageBitmap,
                            null,
                            Rect(0, 0, pageBitmap.width, pageBitmap.height),
                            null,
                        )
                        pdf.finishPage(page)
                    } finally {
                        pageBitmap.recycle()
                    }
                    completed++
                    onProgress(completed, totalPages)
                }
            }
            val output = context.contentResolver.openOutputStream(destination, "wt")
                ?: throw IOException("Unable to open the selected PDF destination")
            output.use(pdf::writeTo)
        } finally {
            pdf.close()
        }
    }

    private fun decodePdfBitmap(input: InputStream): Bitmap {
        // BitmapFactory supports common formats and can subsample them during decode.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        // The stream is consumed by bounds decoding, so the caller supplies a fresh stream for each page.
        // This method receives a single-use stream; decode from a temporary byte array to support both passes.
        val encoded = input.readBytes()
        BitmapFactory.decodeByteArray(encoded, 0, encoded.size, bounds)
        val options = BitmapFactory.Options().apply {
            inSampleSize = calculateSampleSize(bounds.outWidth, bounds.outHeight)
        }
        val bitmap = BitmapFactory.decodeByteArray(encoded, 0, encoded.size, options)
            ?: ImageDecoder.decode(encoded.inputStream())
        return scaleBitmapIfNeeded(bitmap)
    }

    private fun calculateSampleSize(width: Int, height: Int): Int {
        if (width <= 0 || height <= 0) return 1
        var sample = 1
        while ((width / sample).toLong() * (height / sample) > MAX_PDF_PIXELS) {
            sample *= 2
        }
        return sample
    }

    private fun scaleBitmapIfNeeded(bitmap: Bitmap): Bitmap {
        val pixels = bitmap.width.toLong() * bitmap.height
        if (pixels <= MAX_PDF_PIXELS) return bitmap
        val scale = kotlin.math.sqrt(MAX_PDF_PIXELS.toDouble() / pixels)
        val scaled = Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * scale).toInt().coerceAtLeast(1),
            (bitmap.height * scale).toInt().coerceAtLeast(1),
            true,
        )
        if (scaled !== bitmap) bitmap.recycle()
        return scaled
    }

    private fun safeSegment(value: String, chapterId: Long): String {
        val cleaned = value.replace(UNSAFE_PATH_CHARS, "_").trim().trim('.').ifBlank { "Chapter" }
        return "$cleaned [$chapterId]"
    }

    private fun safeFileName(value: String): String {
        return value.substringAfterLast('/').substringAfterLast('\\')
            .replace(UNSAFE_PATH_CHARS, "_")
            .trim()
            .ifBlank { "page" }
    }

    private companion object {
        val MAX_DOWNLOAD_WAIT = 45.minutes
        val DOWNLOAD_POLL_INTERVAL = 500.milliseconds
        const val MAX_PDF_PIXELS = 8_000_000L
        val UNSAFE_PATH_CHARS = Regex("[\\\\/:*?\"<>|\\p{Cc}]")
    }
}
