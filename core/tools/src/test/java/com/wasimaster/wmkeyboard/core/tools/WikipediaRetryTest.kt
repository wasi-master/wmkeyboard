package com.wasimaster.wmkeyboard.core.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** When a refused Wikipedia request is asked once more (Telegram 17723). */
class WikipediaRetryTest {

    private fun refused(status: Int, retryAfter: String? = null) =
        ToolHttp.httpFailure(status, null, retryAfter?.let { mapOf("Retry-After" to it) }.orEmpty())

    @Test
    fun `a 429 with a short wait is retried after it`() {
        assertEquals(3_000L, WikipediaClient.retryWaitMs(refused(429, "3")))
        assertEquals(1_000L, WikipediaClient.retryWaitMs(refused(429, "0")))
    }

    @Test
    fun `a 429 with no wait or a date waits a second`() {
        assertEquals(1_000L, WikipediaClient.retryWaitMs(refused(429)))
        assertEquals(1_000L, WikipediaClient.retryWaitMs(refused(429, "Wed, 21 Oct 2026 07:28:00 GMT")))
    }

    @Test
    fun `a long wait or another failure is not retried`() {
        assertNull(WikipediaClient.retryWaitMs(refused(429, "60")))
        assertNull(WikipediaClient.retryWaitMs(refused(503, "1")))
        assertNull(WikipediaClient.retryWaitMs(refused(404)))
    }
}
