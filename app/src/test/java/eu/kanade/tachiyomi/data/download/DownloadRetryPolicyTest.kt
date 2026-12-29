package eu.kanade.tachiyomi.data.download

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class DownloadRetryPolicyTest {

    @Test
    fun `not found and gone responses fail immediately`() {
        DownloadRetryPolicy.retryDelayMillis(404, 0) shouldBe null
        DownloadRetryPolicy.retryDelayMillis(410, 0) shouldBe null
    }

    @Test
    fun `authorization errors refresh the page list only once`() {
        DownloadRetryPolicy.shouldRefreshPageList(401, alreadyRefreshed = false) shouldBe true
        DownloadRetryPolicy.shouldRefreshPageList(403, alreadyRefreshed = false) shouldBe true
        DownloadRetryPolicy.shouldRefreshPageList(401, alreadyRefreshed = true) shouldBe false
    }

    @Test
    fun `transient errors use exponential delays with jitter`() {
        val expected = listOf(2_000L, 4_000L, 8_000L, 16_000L)
        expected.forEachIndexed { attempt, base ->
            val delay = DownloadRetryPolicy.retryDelayMillis(503, attempt)!!
            (delay in base..(base + base / 2)) shouldBe true
        }
        DownloadRetryPolicy.retryDelayMillis(null, 4) shouldBe null
    }

    @Test
    fun `rate limiting uses thirty sixty and one hundred twenty seconds`() {
        DownloadRetryPolicy.retryDelayMillis(429, 0) shouldBe 30_000L
        DownloadRetryPolicy.retryDelayMillis(429, 1) shouldBe 60_000L
        DownloadRetryPolicy.retryDelayMillis(429, 2) shouldBe 120_000L
        DownloadRetryPolicy.retryDelayMillis(429, 3) shouldBe null
    }

    @Test
    fun `range not satisfiable retries once immediately`() {
        DownloadRetryPolicy.retryDelayMillis(416, 0) shouldBe 0L
        DownloadRetryPolicy.retryDelayMillis(416, 1) shouldBe null
    }
}
