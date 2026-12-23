package eu.kanade.tachiyomi.data.export

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.util.system.cancelNotification
import eu.kanade.tachiyomi.util.system.notificationBuilder
import eu.kanade.tachiyomi.util.system.notify
import eu.kanade.tachiyomi.util.system.setForegroundSafely
import kotlinx.coroutines.CancellationException
import logcat.LogPriority
import mihon.app.di.AppGraph
import mihon.core.metro.metroGraph
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.chapter.interactor.GetChapter
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.i18n.MR

class ChapterExportWorker(
    private val context: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(context, workerParams) {

    private val graph: AppGraph = context.metroGraph()

    @Inject private lateinit var getManga: GetManga

    @Inject private lateinit var getChapter: GetChapter

    @Inject private lateinit var exportManager: ChapterExportManager

    init {
        graph.inject(this)
    }

    private val notificationId: Int get() = id.hashCode()

    override suspend fun doWork(): Result {
        val mangaId = inputData.getLong(MANGA_ID_KEY, -1L)
        val chapterIds = inputData.getLongArray(CHAPTER_IDS_KEY)?.toList().orEmpty()
        val destination = inputData.getString(DESTINATION_KEY)?.let { android.net.Uri.parse(it) }
        val format = inputData.getString(FORMAT_KEY)?.let { value ->
            ChapterExportFormat.entries.firstOrNull { it.name == value }
        }
        if (mangaId <= 0L || chapterIds.isEmpty() || destination == null || format == null) {
            return Result.failure()
        }

        return try {
            setForegroundSafely()
            val manga = getManga.await(mangaId) ?: return Result.failure()
            val chapters = chapterIds.map { id ->
                getChapter.await(id)?.takeIf { it.mangaId == mangaId }
                    ?: throw IllegalStateException("A selected chapter is no longer available")
            }
            exportManager.export(manga, chapters, destination, format) { completed, total ->
                setProgress(workDataOf(PROGRESS_KEY to completed, TOTAL_KEY to total))
                setForeground(createForegroundInfo(completed, total))
            }
            notifyResult(success = true)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e) { "Chapter export failed" }
            notifyResult(success = false)
            Result.failure()
        } finally {
            context.cancelNotification(notificationId)
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = createForegroundInfo(0, 0)

    private fun createForegroundInfo(completed: Int, total: Int): ForegroundInfo {
        val notification = context.notificationBuilder(Notifications.CHANNEL_COMMON) {
            setContentTitle(context.stringResource(MR.strings.chapter_export_in_progress))
            setSmallIcon(android.R.drawable.stat_sys_download)
            setOngoing(true)
            if (total > 0) setProgress(total, completed, false) else setProgress(0, 0, true)
        }.build()
        return ForegroundInfo(
            notificationId,
            notification,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            },
        )
    }

    private fun notifyResult(success: Boolean) {
        context.notify(notificationId + 1, Notifications.CHANNEL_COMMON) {
            setContentTitle(
                context.stringResource(
                    if (success) MR.strings.chapter_export_complete else MR.strings.chapter_export_failed,
                ),
            )
            setSmallIcon(
                if (success) android.R.drawable.stat_sys_download_done else android.R.drawable.stat_notify_error,
            )
            setAutoCancel(true)
        }
    }

    companion object {
        private const val MANGA_ID_KEY = "chapter_export_manga_id"
        private const val CHAPTER_IDS_KEY = "chapter_export_chapter_ids"
        private const val DESTINATION_KEY = "chapter_export_destination"
        private const val FORMAT_KEY = "chapter_export_format"
        private const val PROGRESS_KEY = "chapter_export_progress"
        private const val TOTAL_KEY = "chapter_export_total"
        private const val MAX_CHAPTERS_PER_EXPORT = 900

        fun startNow(
            context: Context,
            mangaId: Long,
            chapterIds: LongArray,
            destination: android.net.Uri,
            format: ChapterExportFormat,
        ): Boolean {
            if (chapterIds.isEmpty() || chapterIds.size > MAX_CHAPTERS_PER_EXPORT) return false
            val request = OneTimeWorkRequestBuilder<ChapterExportWorker>()
                .setInputData(
                    workDataOf(
                        MANGA_ID_KEY to mangaId,
                        CHAPTER_IDS_KEY to chapterIds,
                        DESTINATION_KEY to destination.toString(),
                        FORMAT_KEY to format.name,
                    ),
                )
                .build()
            WorkManager.getInstance(context).enqueue(request)
            return true
        }
    }
}
