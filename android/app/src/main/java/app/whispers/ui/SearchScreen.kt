package app.whispers.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.whispers.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

@Composable
fun SearchScreen(initialQuery: String = "", onOpenBook: (BookSummary, AudioSource) -> Unit) {
    val scope = rememberCoroutineScope()
    val lang = LocalLang.current
    var qv by remember { mutableStateOf(TextFieldValue(initialQuery)) }
    var results by remember { mutableStateOf<List<BookSummary>?>(null) }
    var searching by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var searchJob by remember { mutableStateOf<Job?>(null) }
    val focus = remember { FocusRequester() }
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { Prefs(context.applicationContext) }
    var recent by remember { mutableStateOf(prefs.recentSearches) }

    fun doSearch(query: String, immediate: Boolean = false) {
        if (query.trim().length < 2) return
        searching = true
        failed = false
        searchJob?.cancel()
        searchJob = scope.launch {
            if (!immediate) delay(350)
            try {
                val r = Api.search(query.trim())
                ensureActive()
                results = r
                searching = false
                failed = false
                prefs.addRecentSearch(query)
                recent = prefs.recentSearches
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                ensureActive()
                failed = true
                searching = false
            }
        }
    }

    fun clearSearch() {
        searchJob?.cancel()
        searching = false
        failed = false
        results = null
        qv = TextFieldValue("")
    }

    LaunchedEffect(initialQuery) {
        if (initialQuery.trim().length >= 2) {
            doSearch(initialQuery, immediate = true)
        } else {
            focus.requestFocus()
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(14.dp))
        Text(t("search_title"), size = 21, weight = FontWeight.Bold, display = true)
        Text(t("search_sub"), size = 13, color = WColors.Muted, weight = FontWeight.Medium)
        Spacer(Modifier.height(12.dp))

        // search field
        Row(
            Modifier
                .fillMaxWidth()
                .wCard(18.dp)
                .border(1.5.dp, if (qv.text.isNotEmpty()) WColors.Terra else WColors.Line, RoundedCornerShape(18.dp))
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WIcon(WIcons.Search, null, tint = WColors.Muted, size = 19.dp)
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (qv.text.isEmpty()) Text(t("search_hint"), size = 14, color = WColors.Muted)
                BasicTextField(
                    value = qv,
                    onValueChange = { qv = it; doSearch(it.text) },
                    singleLine = true,
                    textStyle = TextStyle(color = WColors.Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = BodyFont),
                    cursorBrush = SolidColor(WColors.Terra),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { doSearch(qv.text, immediate = true) }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
            if (qv.text.isNotEmpty()) {
                Text(
                    t("cancel"), size = 12, weight = FontWeight.ExtraBold, color = WColors.Terra,
                    modifier = Modifier.clickable { clearSearch() },
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        when {
            searching -> {
                Box(Modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.Center) {
                    Text(t("searching"), size = 14, color = WColors.Muted, weight = FontWeight.Medium)
                }
            }
            failed -> ErrorBox(t("error_network")) { doSearch(qv.text, immediate = true) }
            results == null -> {
                if (recent.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(t("recent_searches"), size = 16, weight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                        Text(
                            t("clear"), size = 12, weight = FontWeight.Bold, color = WColors.Muted,
                            modifier = Modifier.clickable { prefs.recentSearches = emptyList(); recent = emptyList() },
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        recent.forEach { s ->
                            WChip(s) { qv = TextFieldValue(s); doSearch(s, immediate = true) }
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                }
                Text(t("trending_searches"), size = 16, weight = FontWeight.ExtraBold)
                Spacer(Modifier.height(12.dp))
                val trending = if (lang == "ar") {
                    listOf("أرض زيكولا", "نجيب محفوظ", "أحمد خالد توفيق", "طه حسين", "كليلة ودمنة")
                } else {
                    listOf("Harry Potter", "Atomic Habits", "Dune", "Pride and Prejudice")
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    trending.forEach { s ->
                        WChip(s) { qv = TextFieldValue(s); doSearch(s, immediate = true) }
                    }
                }
            }
            results!!.isEmpty() -> {
                Box(Modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.Center) {
                    Text(t("no_results"), size = 14, color = WColors.Muted, align = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
            else -> {
                val list = remember(results) { results.orEmpty().filter { it.sources.isNotEmpty() } }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
                    items(list) { b ->
                        val src = b.sources.first()
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .wCard(18.dp)
                                .clickable { onOpenBook(b, src) }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CoverImage(b.cover ?: src.cover, b.title, b.author, b.gradIndex, Modifier.size(width = 50.dp, height = 70.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(b.title, size = 14, weight = FontWeight.ExtraBold, maxLines = 2)
                                Text(b.author ?: t("unknown_artist"), size = 11, color = WColors.Muted, weight = FontWeight.Medium, maxLines = 1)
                                Spacer(Modifier.height(6.dp))
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    b.sources.take(2).forEach { SourceTag(it.src) }
                                    if (b.year != null) Text("${b.year}", size = 9, color = WColors.Muted2, weight = FontWeight.Bold)
                                }
                            }
                            Box(
                                Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(WColors.TerraSoft),
                                contentAlignment = Alignment.Center,
                            ) { WIcon(WIcons.Play, null, tint = WColors.TerraDeep, size = 14.dp) }
                        }
                    }
                }
            }
        }
    }
}
