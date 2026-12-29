package eu.kanade.tachiyomi.data.download

import kotlin.random.Random

internal object DownloadRetryPolicy {

    private val transientDelays = longArrayOf(2_000, 4_000, 8_000, 16_000)
    private val rateLimitDelays = longArrayOf(30_000, 60_000, 120_000)

    fun retryDelayMillis(statusCode: Int?, attempt: Int): Long? {
        if (attempt < 0) return null

        val baseDelay = when {
            statusCode == 416 -> if (attempt == 0) 0L else null
            statusCode == 429 -> rateLimitDelays.getOrNull(attempt)
            statusCode == null || statusCode == 408 || (statusCode != null && statusCode in 500..599) ->
                transientDelays.getOrNull(attempt)
            else -> null
        } ?: return null

        if (statusCode == 429 || statusCode == 416) return baseDelay
        return baseDelay + Random.nextLong(baseDelay / 2 + 1)
    }

    fun shouldRefreshPageList(statusCode: Int?, alreadyRefreshed: Boolean): Boolean =
        !alreadyRefreshed && (statusCode == 401 || statusCode == 403)
}

internal class PageListChangedException(val clearTemporaryDirectory: Boolean) : Exception()
