package eu.kanade.tachiyomi.data.download

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.lifecycle.asFlow
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.util.system.activeNetworkState
import eu.kanade.tachiyomi.util.system.notificationBuilder
import eu.kanade.tachiyomi.util.system.setForegroundSafely
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import mihon.app.di.AppGraph
import mihon.core.metro.metroGraph
import tachiyomi.domain.download.service.DownloadPreferences
import tachiyomi.i18n.R
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds

/**
 * This worker owns the lifecycle of the downloader: it starts the downloader and stops it when the
 * worker is stopped by the system or there's no suitable network available.
 */
class DownloadWorker(context: Context, workerParams: WorkerParameters) : CoroutineWorker(context, workerParams) {

    private val graph: AppGraph = context.metroGraph()

    @Inject private lateinit var downloader: Downloader

    @Inject private lateinit var downloadPreferences: DownloadPreferences

    init {
        graph.inject(this)
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val notification = applicationContext.notificationBuilder(Notifications.CHANNEL_DOWNLOADER_PROGRESS) {
            setContentTitle(applicationContext.getString(R.string.download_notifier_downloader_title))
            setSmallIcon(android.R.drawable.stat_sys_download)
        }.build()
        return ForegroundInfo(
            Notifications.ID_DOWNLOAD_CHAPTER_PROGRESS,
            notification,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            },
        )
    }

    override suspend fun doWork(): Result = workMutex.withLock {
        try {
            setForegroundSafely()
            var deadline = android.os.SystemClock.elapsedRealtime() + NETWORK_WAIT_TIMEOUT_MS
            var consecutiveFailures = 0

            while (true) {
                if (isStopped) {
                    withContext(NonCancellable) { downloader.suspendForNetwork() }
                    return@withLock Result.retry()
                }

                val issue = networkIssue()
                if (issue == null) {
                    consecutiveFailures = 0
                    deadline = android.os.SystemClock.elapsedRealtime() + NETWORK_WAIT_TIMEOUT_MS
                    break
                }

                consecutiveFailures++
                if (consecutiveFailures >= NETWORK_FAILURE_THRESHOLD) {
                    downloader.suspendForNetwork()
                    if (android.os.SystemClock.elapsedRealtime() >= deadline) return@withLock Result.retry()
                }
                delay(1.seconds)
            }

            if (!downloader.start()) return@withLock Result.success()

            while (downloader.isRunning) {
                if (isStopped) {
                    withContext(NonCancellable) { downloader.suspendForNetwork() }
                    return@withLock Result.retry()
                }

                delay(1.seconds)
                val issue = networkIssue()
                if (issue == null) {
                    consecutiveFailures = 0
                    deadline = android.os.SystemClock.elapsedRealtime() + NETWORK_WAIT_TIMEOUT_MS
                    continue
                }

                consecutiveFailures++
                if (consecutiveFailures >= NETWORK_FAILURE_THRESHOLD) {
                    downloader.suspendForNetwork()
                    while (android.os.SystemClock.elapsedRealtime() < deadline) {
                        if (isStopped) return@withLock Result.retry()
                        if (networkIssue() == null) break
                        delay(1.seconds)
                    }
                    if (networkIssue() != null) return@withLock Result.retry()
                    if (!downloader.start()) return@withLock Result.success()
                    consecutiveFailures = 0
                }
            }

            Result.success()
        } finally {
            if (isStopped) {
                withContext(NonCancellable) { downloader.suspendForNetwork() }
            }
        }
    }

    private fun networkIssue(): String? {
        val state = applicationContext.activeNetworkState()
        return when {
            !state.isOnline -> applicationContext.getString(R.string.download_notifier_no_network)
            downloadPreferences.downloadOnlyOverWifi.get() && !state.isWifi ->
                applicationContext.getString(R.string.download_notifier_text_only_wifi)
            else -> null
        }
    }

    companion object {
        private const val TAG = "Downloader"
        private const val NETWORK_FAILURE_THRESHOLD = 3
        private const val NETWORK_WAIT_TIMEOUT_MS = 5 * 60 * 1000L
        private val workMutex = Mutex()

        fun start(context: Context) {
            val request = OneTimeWorkRequestBuilder<DownloadWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build(),
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
                .addTag(TAG)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(TAG, ExistingWorkPolicy.REPLACE, request)
        }

        fun isRunningFlow(context: Context): Flow<Boolean> {
            return WorkManager.getInstance(context)
                .getWorkInfosForUniqueWorkLiveData(TAG)
                .asFlow()
                .map { list -> list.count { it.state == WorkInfo.State.RUNNING } == 1 }
        }
    }
}
