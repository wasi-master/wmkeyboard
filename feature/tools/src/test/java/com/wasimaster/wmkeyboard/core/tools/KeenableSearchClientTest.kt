package com.wasimaster.wmkeyboard.core.tools

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeenableSearchClientTest {

    @Test
    fun `parseWeb maps title, url, and snippet`() {
        val body = """
            {
              "query": "kotlin",
              "results": [
                {"title": "Kotlin Docs", "url": "https://kotlinlang.org/docs", "snippet": "Concise multiplatform language."},
                {"title": "Missing URL", "snippet": "ignored"}
              ]
            }
        """.trimIndent()
        val results = KeenableSearchClient.parseWeb(body)
        assertEquals(1, results.size)
        assertEquals("Kotlin Docs", results[0].title)
        assertEquals("https://kotlinlang.org/docs", results[0].url)
        assertEquals("Concise multiplatform language.", results[0].snippet)
        assertTrue(KeenableSearchClient.parseWeb("{}").isEmpty())
    }

    @Test
    fun `requestBody clamps max_results and deduplicates exclude_domains`() {
        val json = Json.parseToJsonElement(
            KeenableSearchClient.requestBody("  kotlin  ", count = 99, excludeDomains = listOf("a.com", "a.com", "b.com")),
        ).jsonObject
        assertEquals("kotlin", json["query"]?.jsonPrimitive?.content)
        assertEquals(50, json["max_results"]?.jsonPrimitive?.content?.toInt())
        assertEquals(listOf("a.com", "b.com"), json["exclude_domains"]?.jsonArray?.map { it.jsonPrimitive.content })
    }
}
