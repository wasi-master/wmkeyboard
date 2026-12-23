package com.wasimaster.wmkeyboard.core.tools

import com.wasimaster.wmkeyboard.core.endpoints.ServiceEndpoint
import com.wasimaster.wmkeyboard.core.endpoints.ServiceEndpoints
import com.wasimaster.wmkeyboard.core.netlog.NetSource
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/**
 * Keenable Web Search API client (https://docs.keenable.ai/api-reference/search).
 * Opt-in web search backend requiring the user's own Keenable API key.
 */
object KeenableSearchClient {

    private const val PATH = "/v1/search"
    private const val MAX_RESULTS = 50
    private const val MAX_EXCLUDED = 150

    /** Blocking; call on an IO dispatcher. Throws on failure. */
    fun webSearch(
        query: String,
        apiKey: String,
        count: Int,
        source: NetSource = NetSource.WEB_SEARCH,
        excludeDomains: List<String> = emptyList(),
    ): WebSearchPage {
        val body = post(
            requestBody(query, count, excludeDomains = excludeDomains),
            apiKey,
            source,
        )
        return WebSearchPage(parseWeb(body))
    }

    private fun post(body: String, apiKey: String, source: NetSource): String =
        ToolHttp.postJson(
            url = ServiceEndpoints.base(ServiceEndpoint.KEENABLE) + PATH,
            body = body,
            timeoutMs = 20_000,
            headers = mapOf(
                "Authorization" to "Bearer ${apiKey.trim()}",
                "Accept" to "application/json",
            ),
            source = source,
            route = PATH,
        )

    internal fun requestBody(
        query: String,
        count: Int,
        excludeDomains: List<String> = emptyList(),
    ): String =
        buildJsonObject {
            put("query", query.trim())
            put("max_results", count.coerceIn(1, MAX_RESULTS))
            if (excludeDomains.isNotEmpty()) {
                put("exclude_domains", JsonArray(excludeDomains.distinct().take(MAX_EXCLUDED).map(::JsonPrimitive)))
            }
        }.toString()

    internal fun parseWeb(body: String): List<WebResult> {
        val results = Json.parseToJsonElement(body).jsonObject["results"]?.jsonArray.orEmpty()
        return results.mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null
            val url = item.text("url") ?: return@mapNotNull null
            WebResult(
                title = item.text("title") ?: SearxClient.hostOf(url),
                snippet = item.text("snippet").orEmpty(),
                url = url,
                displayUrl = SearxClient.hostOf(url),
            )
        }
    }

    private fun JsonObject.text(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf { it.isNotEmpty() }
}
