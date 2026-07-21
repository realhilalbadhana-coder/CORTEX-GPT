package com.example.data.network

import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLDecoder
import java.net.URLEncoder

data class SearchResult(
    val title: String,
    val url: String,
    val snippet: String
)

object WebSearchEngine {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
        .build()

    fun search(query: String): List<SearchResult> {
        return try {
            val encodedQuery = URLEncoder.encode(query, "UTF-8")
            val url = "https://html.duckduckgo.com/html/?q=$encodedQuery"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/115.0.0.0 Safari/537.36")
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return emptyList()
                val html = response.body?.string() ?: return emptyList()
                parseDdgoHtml(html)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    private fun parseDdgoHtml(html: String): List<SearchResult> {
        val results = mutableListOf<SearchResult>()
        // DuckDuckGo HTML results are usually inside blocks containing class="result__body" or similar.
        val blocks = html.split("class=\"result__body\"")
        
        for (i in 1 until blocks.size) {
            if (results.size >= 3) break
            val block = blocks[i]

            // 1. Extract URL (look for result__url href)
            val hrefStart = block.indexOf("href=\"")
            if (hrefStart == -1) continue
            val hrefEnd = block.indexOf("\"", hrefStart + 6)
            if (hrefEnd == -1) continue
            var rawUrl = block.substring(hrefStart + 6, hrefEnd)

            // Clean up redirects (e.g. uddg redirection in DDG)
            if (rawUrl.contains("uddg=")) {
                val uddgIndex = rawUrl.indexOf("uddg=")
                val ampIndex = rawUrl.indexOf("&", uddgIndex)
                val encodedUrl = if (ampIndex != -1) {
                    rawUrl.substring(uddgIndex + 5, ampIndex)
                } else {
                    rawUrl.substring(uddgIndex + 5)
                }
                rawUrl = try {
                    URLDecoder.decode(encodedUrl, "UTF-8")
                } catch (e: Exception) {
                    encodedUrl
                }
            }
            if (rawUrl.startsWith("//")) {
                rawUrl = "https:$rawUrl"
            }

            // Skip internal DuckDuckGo links
            if (rawUrl.contains("duckduckgo.com")) continue

            // 2. Extract Title (usually in <a class="result__url" ...>Title</a>)
            val resultUrlIndex = block.indexOf("class=\"result__url\"")
            var title = ""
            if (resultUrlIndex != -1) {
                val titleStart = block.indexOf(">", resultUrlIndex)
                val titleEnd = block.indexOf("</a>", titleStart)
                if (titleStart != -1 && titleEnd != -1) {
                    title = stripHtmlTags(block.substring(titleStart + 1, titleEnd)).trim()
                }
            }

            // 3. Extract Snippet (usually in <a class="result__snippet" ...>Snippet</a>)
            val snippetIndex = block.indexOf("class=\"result__snippet\"")
            var snippet = ""
            if (snippetIndex != -1) {
                val snippetStart = block.indexOf(">", snippetIndex)
                val snippetEnd = block.indexOf("</a>", snippetStart)
                if (snippetStart != -1 && snippetEnd != -1) {
                    snippet = stripHtmlTags(block.substring(snippetStart + 1, snippetEnd)).trim()
                }
            }

            if (title.isNotEmpty() && rawUrl.isNotEmpty() && snippet.isNotEmpty()) {
                results.add(SearchResult(title = title, url = rawUrl, snippet = snippet))
            }
        }
        return results
    }

    private fun stripHtmlTags(html: String): String {
        return html.replace(Regex("<[^>]*>"), "")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
    }
}
