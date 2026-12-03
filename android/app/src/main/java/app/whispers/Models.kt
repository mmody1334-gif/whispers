package app.whispers

import org.json.JSONArray
import org.json.JSONObject

/** One playable audio source for a book (ga = GoldenAudiobooks, lv = LibriVox). */
data class AudioSource(val src: String, val id: String, val cover: String?) {
    val key get() = "$src:$id"
    companion object {
        fun parse(o: JSONObject) = AudioSource(o.optString("src"), o.optString("id"), o.optString("cover").ifBlank { null })
        fun parseArray(a: JSONArray?): List<AudioSource> = (0 until (a?.length() ?: 0)).mapNotNull { i -> a?.optJSONObject(i)?.let(::parse) }
    }
}

data class BookSummary(
    val key: String,
    val title: String,
    val author: String?,
    val cover: String?,
    val language: String?,
    val year: Int?,
    val sources: List<AudioSource>,
) {
    val gradIndex get() = (key.hashCode().ushr(1)) % WColors.coverGradients.size
    companion object {
        fun parse(o: JSONObject) = BookSummary(
            key = o.optString("key"),
            title = o.optString("title"),
            author = o.optString("author").ifBlank { null },
            cover = o.optString("cover").ifBlank { null },
            language = o.optString("language").ifBlank { null },
            year = if (o.has("year") && !o.isNull("year")) o.optInt("year") else null,
            sources = AudioSource.parseArray(o.optJSONArray("sources")),
        )
    }
}

data class Chapter(val n: Int?, val title: String?, val url: String, val secs: Long?) {
    companion object {
        fun parse(o: JSONObject) = Chapter(
            n = if (o.isNull("n")) null else o.optInt("n"),
            title = o.optString("title").ifBlank { null },
            url = o.optString("url"),
            secs = if (o.isNull("secs")) null else o.optLong("secs"),
        )
    }
}

data class BookDetails(
    val source: AudioSource,
    val title: String,
    val author: String?,
    val description: String,
    val cover: String?,
    val language: String?,
    val totalSecs: Long?,
    val chapters: List<Chapter>,
) {
    companion object {
        fun parse(o: JSONObject): BookDetails {
            val ch = o.optJSONArray("chapters")
            return BookDetails(
                source = AudioSource(o.optString("source"), o.optString("id"), o.optString("cover").ifBlank { null }),
                title = o.optString("title"),
                author = o.optString("author").ifBlank { null },
                description = o.optString("description"),
                cover = o.optString("cover").ifBlank { null },
                language = o.optString("language").ifBlank { null },
                totalSecs = if (o.isNull("totalSecs")) null else o.optLong("totalSecs"),
                chapters = (0 until (ch?.length() ?: 0)).mapNotNull { i -> ch?.optJSONObject(i)?.let(Chapter::parse) },
            )
        }
    }
}

data class HomeRow(val key: String, val titleEn: String, val titleAr: String, val items: List<BookSummary>) {
    fun title(lang: String) = if (lang == "ar") titleAr else titleEn
    companion object {
        fun parse(o: JSONObject): HomeRow {
            val items = o.optJSONArray("items")
            return HomeRow(
                key = o.optString("key"),
                titleEn = o.optString("title"),
                titleAr = o.optString("titleAr").ifBlank { o.optString("title") },
                items = (0 until (items?.length() ?: 0)).mapNotNull { i -> items?.optJSONObject(i)?.let(BookSummary::parse) },
            )
        }
    }
}
