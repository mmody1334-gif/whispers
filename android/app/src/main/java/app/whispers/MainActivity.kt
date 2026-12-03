package app.whispers

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material.DrawerValue
import androidx.compose.material.ModalDrawer
import androidx.compose.material.rememberDrawerState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.app.ActivityCompat
import androidx.core.view.WindowCompat
import app.whispers.ui.*
import kotlinx.coroutines.launch

sealed class Screen {
    object Home : Screen()
    data class Search(val initialQuery: String = "") : Screen()
    object Library : Screen()
    object Settings : Screen()
    data class Details(val summary: BookSummary, val source: AudioSource) : Screen()
    data class Author(val name: String, val role: String = "author") : Screen()
}

class MainActivity : ComponentActivity() {
    private lateinit var prefs: Prefs

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra("open_player", false)) {
            PlayerManager.expanded.value = true
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        PlayerManager.init(this)
        Downloads.init(this, prefs)

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 7)
        }

        val openPlayer = intent?.getBooleanExtra("open_player", false) == true

        setContent {
            var lang by remember { mutableStateOf(prefs.effectiveLang()) }
            var themeMode by remember { mutableStateOf(prefs.themeMode) }
            val systemDark = isSystemInDarkTheme()
            val dark = when (themeMode) { "light" -> false; "dark" -> true; else -> systemDark }

            SideEffect {
                WColors.setDark(dark)
                val bar = WColors.Paper.toArgb()
                window.statusBarColor = bar
                window.navigationBarColor = bar
                val ctl = WindowCompat.getInsetsController(window, window.decorView)
                ctl.isAppearanceLightStatusBars = !dark
                ctl.isAppearanceLightNavigationBars = !dark
            }
            val backStack = remember { mutableStateListOf<Screen>(Screen.Home) }
            val playerUi by PlayerManager.ui.collectAsState()
            val expanded by PlayerManager.expanded
            val scope = rememberCoroutineScope()
            val drawerState = rememberDrawerState(DrawerValue.Closed)
            var showPaste by remember { mutableStateOf(false) }
            fun goTab(tab: Screen) { backStack.clear(); backStack.add(tab) }

            LaunchedEffect(openPlayer) { if (openPlayer) PlayerManager.expanded.value = true }

            BackHandler(enabled = showPaste || expanded || drawerState.isOpen || backStack.size > 1) {
                when {
                    showPaste -> showPaste = false
                    expanded -> PlayerManager.expanded.value = false
                    drawerState.isOpen -> scope.launch { drawerState.close() }
                    backStack.size > 1 -> backStack.removeAt(backStack.lastIndex)
                }
            }

            CompositionLocalProvider(
                LocalLang provides lang,
                LocalLayoutDirection provides if (lang == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr,
            ) {
                ModalDrawer(
                    drawerState = drawerState,
                    drawerBackgroundColor = WColors.Paper,
                    drawerContent = {
                        MenuDrawer(
                            onPasteLink = { scope.launch { drawerState.close() }; showPaste = true },
                            onGoLibrary = { scope.launch { drawerState.close() }; goTab(Screen.Library) },
                            onGoSettings = { scope.launch { drawerState.close() }; goTab(Screen.Settings) },
                        )
                    },
                ) {
                    Box(Modifier.fillMaxSize().background(WColors.Paper)) {
                        Column(Modifier.fillMaxSize()) {
                            Box(Modifier.weight(1f)) {
                                when (val s = backStack.last()) {
                                    is Screen.Home -> HomeScreen(
                                        prefs = prefs,
                                        onOpenMenu = { scope.launch { drawerState.open() } },
                                        onOpenSearch = { q -> backStack.add(Screen.Search(q)) },
                                        onOpenBook = { b, src -> backStack.add(Screen.Details(b, src)) },
                                        onResume = { p ->
                                            backStack.add(
                                                Screen.Details(
                                                    BookSummary(p.bookKey, p.title, p.author, p.cover, null, null, listOf(AudioSource(p.src, p.srcId, p.cover))),
                                                    AudioSource(p.src, p.srcId, p.cover),
                                                )
                                            )
                                        },
                                    )
                                    is Screen.Search -> SearchScreen(
                                        initialQuery = s.initialQuery,
                                        onOpenBook = { b, src -> backStack.add(Screen.Details(b, src)) },
                                    )
                                    is Screen.Library -> LibraryScreen(prefs = prefs, onOpenBook = { b, src -> backStack.add(Screen.Details(b, src)) })
                                    is Screen.Settings -> SettingsScreen(prefs = prefs, lang = lang, onLang = { lang = it }, themeMode = themeMode, onTheme = { themeMode = it })
                                    is Screen.Details -> DetailsScreen(
                                        summary = s.summary,
                                        source = s.source,
                                        prefs = prefs,
                                        onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
                                        onOpenAuthor = { name, role -> backStack.add(Screen.Author(name, role)) },
                                        onOpenBook = { b, src -> backStack.add(Screen.Details(b, src)) },
                                        onPlayAll = { d, i, ms, gi -> PlayerManager.playBook(d, i, ms, gi) },
                                    )
                                    is Screen.Author -> AuthorScreen(
                                        name = s.name,
                                        role = s.role,
                                        onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
                                        onOpenBook = { b, src -> backStack.add(Screen.Details(b, src)) },
                                    )
                                }
                            }
                            MiniPlayer(playerUi) { PlayerManager.expanded.value = true }
                            BottomNavBar(current = when (backStack.last()) {
                                is Screen.Home -> "home"
                                is Screen.Search -> "search"
                                is Screen.Library -> "library"
                                is Screen.Settings -> "settings"
                                is Screen.Details, is Screen.Author -> "search"
                            }) { tab ->
                                backStack.clear()
                                backStack.add(
                                    when (tab) {
                                        "search" -> Screen.Search()
                                        "library" -> Screen.Library
                                        "settings" -> Screen.Settings
                                        else -> Screen.Home
                                    }
                                )
                            }
                        }

                        // full-screen player overlay
                        AnimatedVisibility(
                            visible = expanded && playerUi.bookTitle != null,
                            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                        ) {
                            Box(Modifier.fillMaxSize().background(WColors.Paper)) {
                                PlayerScreen(playerUi, prefs) { PlayerManager.expanded.value = false }
                            }
                        }
                    }
                }

                if (showPaste) {
                    PasteLinkDialog(
                        onDismiss = { showPaste = false },
                        onOpen = { b, src -> showPaste = false; backStack.add(Screen.Details(b, src)) },
                    )
                }
            }
        }
    }
}
