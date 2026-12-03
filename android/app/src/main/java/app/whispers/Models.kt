package app.whispers

import org.json.JSONArray
import org.json.JSONObject

/** optString that treats JSON null (and a literal "null") as absent. */
internal fun JSONObject.strOrNull(name: String): String? {
    if (isNull(name)) return null
    val v = optString(name)
    return if (v.isBlank() || v == "null") null else v
}

/** One playable audio source for a book (rw, ih, ga, lv, ia, pod, lnk). */
data class AudioSource(val src: String, val id: String, val cover: String?) {
    val key get() = "$src:$id"
    companion object {
        fun parse(o: JSONObject) = AudioSource(o.optString("src"), o.optString("id"), o.strOrNull("cover"))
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
        fun parse(o: JSONObject): BookSummary {
            val sources = AudioSource.parseArray(o.optJSONArray("sources"))
            val title = o.optString("title")
            val key = o.strOrNull("key") ?: sources.firstOrNull()?.key ?: title
            return BookSummary(
                key = key,
                title = title,
                author = o.strOrNull("author"),
                cover = o.strOrNull("cover"),
                language = o.strOrNull("language"),
                year = if (o.has("year") && !o.isNull("year")) o.optInt("year") else null,
                sources = sources,
            )
        }
    }
}

data class Chapter(val n: Int?, val title: String?, val url: String, val secs: Long?) {
    companion object {
        fun parse(o: JSONObject) = Chapter(
            n = if (o.isNull("n")) null else o.optInt("n"),
            title = o.strOrNull("title"),
            url = o.optString("url"),
            secs = if (o.isNull("secs")) null else o.optLong("secs"),
        )
    }
}

data class BookDetails(
    val source: AudioSource,
    val title: String,
    val author: String?,
    val narrator: String? = null,
    val description: String,
    val cover: String?,
    val language: String?,
    val totalSecs: Long?,
    val chapters: List<Chapter>,
    val orderVerified: Boolean = false,
) {
    companion object {
        fun parse(o: JSONObject): BookDetails {
            val ch = o.optJSONArray("chapters")
            val rawChapters = (0 until (ch?.length() ?: 0)).mapNotNull { i -> ch?.optJSONObject(i)?.let(Chapter::parse) }
            val verified = o.optBoolean("orderVerified", false)
            return BookDetails(
                source = AudioSource(o.optString("source"), o.optString("id"), o.strOrNull("cover")),
                title = o.optString("title"),
                author = o.strOrNull("author"),
                narrator = o.strOrNull("narrator"),
                description = o.strOrNull("description") ?: "",
                cover = o.strOrNull("cover"),
                language = o.strOrNull("language"),
                totalSecs = if (o.isNull("totalSecs")) null else o.optLong("totalSecs"),
                chapters = ChapterOrdering.ensureOrdered(rawChapters, verified),
                orderVerified = verified,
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
                titleAr = o.strOrNull("titleAr") ?: o.optString("title"),
                items = (0 until (items?.length() ?: 0)).mapNotNull { i -> items?.optJSONObject(i)?.let(BookSummary::parse) },
            )
        }
    }
}

data class AuthorProfile(val name: String, val role: String, val books: List<BookSummary>) {
    companion object {
        fun parse(o: JSONObject): AuthorProfile {
            val a = o.optJSONArray("books")
            return AuthorProfile(
                name = o.optString("name"),
                role = o.optString("role", "author"),
                books = (0 until (a?.length() ?: 0)).mapNotNull { i -> a?.optJSONObject(i)?.let(BookSummary::parse) },
            )
        }
    }
}
