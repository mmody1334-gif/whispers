package app.whispers

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object Api {
    private val base = BuildConfig.API_BASE.trimEnd('/')

    private suspend fun getJson(path: String): JSONObject = withContext(Dispatchers.IO) {
        val conn = (URL(base + path).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12000
            readTimeout = 15000
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = conn.responseCode
            val body = BufferedReader(InputStreamReader(if (code in 200..299) conn.inputStream else conn.errorStream)).use { it.readText() }
            if (code !in 200..299) throw ApiException("HTTP $code", body)
            JSONObject(body)
        } finally {
            conn.disconnect()
        }
    }

    suspend fun search(q: String): List<BookSummary> {
        val o = getJson("/api/search?q=" + URLEncoder.encode(q, "UTF-8"))
        val a = o.optJSONArray("results")
        return (0 until (a?.length() ?: 0)).mapNotNull { i -> a?.optJSONObject(i)?.let(BookSummary::parse) }
    }

    suspend fun home(): List<HomeRow> {
        val o = getJson("/api/home")
        val a = o.optJSONArray("rows")
        return (0 until (a?.length() ?: 0)).mapNotNull { i -> a?.optJSONObject(i)?.let(HomeRow::parse) }
    }

    suspend fun book(src: String, id: String): BookDetails =
        BookDetails.parse(getJson("/api/book?src=" + URLEncoder.encode(src, "UTF-8") + "&id=" + URLEncoder.encode(id, "UTF-8")))

    /** Stream through our proxy so hosts stay whitelisted server-side. */
    fun streamUrl(u: String): String = "$base/api/stream?u=" + URLEncoder.encode(u, "UTF-8")

    /** Cover images through the proxy too (some hosts block hotlinks). */
    fun imgUrl(u: String?): String? = u?.let { "$base/api/stream?u=" + URLEncoder.encode(it, "UTF-8") }
}

class ApiException(val code: String, body: String) : Exception("$code: ${body.take(200)}")
