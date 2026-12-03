package app.whispers

import androidx.compose.runtime.Composable

/**
 * Full EN / full AR. No mixing: every UI string comes from here.
 * Book titles/authors from providers stay as they are (never translated).
 */
object L {
    private val en = mapOf(
        "app_name" to "whispers",
        "greeting_morning" to "Quiet morning,",
        "greeting_evening" to "Calm evening,",
        "greeting_sub" to "What should we listen to today?",
        "search_hint" to "Find any book… any language",
        "continue_listening" to "Continue listening",
        "left_fmt" to "%s left",
        "resume" to "Pick up where you left off",
        "whisper_of_day" to "Whisper of the day",
        "see_all" to "All",
        "home" to "Home",
        "search" to "Search",
        "library" to "Library",
        "settings" to "Settings",
        "search_title" to "Search",
        "search_sub" to "Any book or novel… literally any language",
        "cancel" to "Cancel",
        "recent_searches" to "Recent searches",
        "clear" to "Clear",
        "trending_searches" to "Trending searches",
        "no_results" to "No whispers found for that. Try another title or author.",
        "searching" to "Listening for whispers…",
        "chapters" to "Chapters",
        "chapters_count" to "%d chapters",
        "about_book" to "About this book",
        "listen" to "Listen",
        "download" to "Download",
        "save" to "Save",
        "saved" to "Saved",
        "stopped_at" to "Stopped at %s",
        "chapter_fmt" to "Chapter %d",
        "part_fmt" to "Part %d",
        "speed" to "Speed",
        "sleep_timer" to "Sleep",
        "sleep_off" to "Off",
        "sleep_min_fmt" to "%d min",
        "language" to "Language",
        "language_sub" to "The whole app follows this choice",
        "appearance" to "Appearance",
        "appearance_sub" to "Light or dark — the whole app follows",
        "theme_system" to "Auto",
        "theme_light" to "Light",
        "theme_dark" to "Dark",
        "english" to "English",
        "arabic" to "العربية",
        "version" to "Version",
        "sources_note" to "Audio comes from open providers on the web.",
        "empty_library" to "Nothing saved yet. Tap the heart on any book.",
        "empty_continue" to "Nothing in progress yet — start a book and it shows up here.",
        "loading" to "Loading…",
        "error_network" to "Could not reach the library. Check your connection and retry.",
        "retry" to "Retry",
        "by_fmt" to "by %s",
        "min_short" to "m",
        "hour_short" to "h",
        "of_chapters_fmt" to "Chapter %1\$d of %2\$d",
        "now_playing" to "Now playing",
        "unknown_artist" to "Unknown author",
        "end_of_book" to "End of book",
        "tab_saved" to "Saved",
        "tab_downloads" to "Downloads",
        "tab_history" to "History",
        "downloaded" to "Downloaded",
        "downloading" to "Downloading…",
        "empty_downloads" to "No downloads yet. Tap the download icon on any book.",
        "empty_history" to "Nothing listened to yet. Your history shows up here.",
        "parts_mb_fmt" to "%1\$d parts · %2\$s",
        "mb_fmt" to "%.1f MB",
        "remove" to "Remove",
        "queue" to "Up next",
        "clear_history" to "Clear",
        "ago_min_fmt" to "%d min ago",
        "ago_hour_fmt" to "%d h ago",
        "ago_day_fmt" to "%d d ago",
        "just_now" to "just now",
        "offline_badge" to "Offline",
        "menu" to "Menu",
        "paste_link" to "Paste a link",
        "paste_link_sub" to "An MP3 file, a podcast feed (RSS), or a page with audio. We extract it into a book.",
        "paste_link_hint" to "https://…",
        "paste_btn" to "Paste",
        "fetch_btn" to "Bring the book",
        "link_loading" to "Extracting audio…",
        "link_err_no_audio" to "No audio found at this link.",
        "link_err_youtube" to "YouTube links aren't supported.",
        "link_err_bad" to "That doesn't look like a valid link.",
        "link_err_fetch" to "Couldn't open this link. Check it and retry.",
    )

    private val ar = mapOf(
        "app_name" to "whispers",
        "greeting_morning" to "صباح الهدوء،",
        "greeting_evening" to "مساء الهدوء،",
        "greeting_sub" to "إيه الهمسة اللي نسمعها النهاردة؟",
        "search_hint" to "دوّر على أي كتاب… بأي لغة",
        "continue_listening" to "كمّل من حيث وقفت",
        "left_fmt" to "باقي %s",
        "resume" to "كمّل من حيث وقفت",
        "whisper_of_day" to "همسة اليوم",
        "see_all" to "الكل",
        "home" to "الرئيسية",
        "search" to "بحث",
        "library" to "مكتبتي",
        "settings" to "الإعدادات",
        "search_title" to "البحث",
        "search_sub" to "أي كتاب أو رواية… بأي لغة حرفيًا",
        "cancel" to "إلغاء",
        "recent_searches" to "عمليات البحث الأخيرة",
        "clear" to "مسح",
        "trending_searches" to "عمليات بحث رائجة",
        "no_results" to "مفيش همسات بالاسم ده. جرّب عنوان أو مؤلف تاني.",
        "searching" to "بندوّر على الهمسات…",
        "chapters" to "الفصول",
        "chapters_count" to "%d فصل",
        "about_book" to "عن الكتاب",
        "listen" to "استمع",
        "download" to "تحميل",
        "save" to "حفظ",
        "saved" to "محفوظ",
        "stopped_at" to "متوقف عند %s",
        "chapter_fmt" to "الفصل %d",
        "part_fmt" to "الجزء %d",
        "speed" to "السرعة",
        "sleep_timer" to "النوم",
        "sleep_off" to "مقفول",
        "sleep_min_fmt" to "%d د",
        "language" to "اللغة",
        "language_sub" to "التطبيق كله بيتبع الاختيار ده",
        "appearance" to "المظهر",
        "appearance_sub" to "فاتح أو غامق — التطبيق كله يتبع اختيارك",
        "theme_system" to "تلقائي",
        "theme_light" to "فاتح",
        "theme_dark" to "غامق",
        "english" to "English",
        "arabic" to "العربية",
        "version" to "الإصدار",
        "sources_note" to "الصوت بييجي من مصادر مفتوحة على الويب.",
        "empty_library" to "لسه مفيش محفوظات. دوس على القلب في أي كتاب.",
        "empty_continue" to "مفيش حاجة شغالة — ابدأ كتاب وهيظهر هنا.",
        "loading" to "بيحمّل…",
        "error_network" to "مش قادرين نوصل للمكتبة. اتأكد من النت وجرب تاني.",
        "retry" to "حاول تاني",
        "by_fmt" to "بقلم %s",
        "min_short" to "د",
        "hour_short" to "س",
        "of_chapters_fmt" to "الفصل %1\$d من %2\$d",
        "now_playing" to "بيشتغل دلوقتي",
        "unknown_artist" to "مؤلف غير معروف",
        "end_of_book" to "نهاية الكتاب",
        "tab_saved" to "المحفوظات",
        "tab_downloads" to "التنزيلات",
        "tab_history" to "السجل",
        "downloaded" to "تم التحميل",
        "downloading" to "بيتحمّل…",
        "empty_downloads" to "مفيش تنزيلات لسه. دوس على أيقونة التحميل في أي كتاب.",
        "empty_history" to "لسه مسمعتش حاجة. سجل استماعك هيظهر هنا.",
        "parts_mb_fmt" to "%1\$d جزء · %2\$s",
        "mb_fmt" to "%.1f MB",
        "remove" to "إزالة",
        "queue" to "التالي",
        "clear_history" to "مسح",
        "ago_min_fmt" to "من %d د",
        "ago_hour_fmt" to "من %d س",
        "ago_day_fmt" to "من %d يوم",
        "just_now" to "دلوقتي",
        "offline_badge" to "أوفلاين",
        "menu" to "القائمة",
        "paste_link" to "الصق لينك",
        "paste_link_sub" to "ملف MP3، فيد بودكاست (RSS)، أو صفحة فيها صوت. بنحوّله لكتاب جوّه التطبيق.",
        "paste_link_hint" to "https://…",
        "paste_btn" to "الصق",
        "fetch_btn" to "هات الكتاب",
        "link_loading" to "بنستخرج الصوت…",
        "link_err_no_audio" to "ملقيناش أي صوت في اللينك ده.",
        "link_err_youtube" to "لينكات يوتيوب مش مدعومة.",
        "link_err_bad" to "اللينك ده مش صحيح.",
        "link_err_fetch" to "مش قادرين نوصل للينك ده. اتأكد منه وجرب تاني.",
    )

    fun get(key: String, lang: String): String =
        (if (lang == "ar") ar[key] else en[key]) ?: en[key] ?: key
}

@Composable
fun t(key: String): String = L.get(key, LocalLang.current)

@Composable
fun tf(key: String, vararg args: Any): String = String.format(L.get(key, LocalLang.current), *args)

/** Format seconds as "Xh Ym" / "X س Y د" per app language. */
@Composable
fun fmtDuration(secs: Long): String {
    val h = secs / 3600
    val m = (secs % 3600) / 60
    return when {
        h > 0 && m > 0 -> "$h ${t("hour_short")} $m ${t("min_short")}"
        h > 0 -> "$h ${t("hour_short")}"
        else -> "$m ${t("min_short")}"
    }
}

/** mm:ss or h:mm:ss for the player clock (always Latin digits, like every player). */
fun fmtClock(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}
