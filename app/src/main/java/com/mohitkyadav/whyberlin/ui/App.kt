package com.mohitkyadav.whyberlin.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mohitkyadav.whyberlin.core.L
import com.mohitkyadav.whyberlin.core.SettingsStore
import com.mohitkyadav.whyberlin.core.Theme
import com.mohitkyadav.whyberlin.core.palette

enum class Section { BOARD, NEARBY }

@Composable
fun App() {
    val context = LocalContext.current
    val settings = remember { SettingsStore(context) }
    val boardVM: BoardViewModel = viewModel(key = "board")
    val nearbyVM: BoardViewModel = viewModel(key = "nearby")

    val systemDark = isSystemInDarkTheme()
    val dark = when (settings.theme) {
        Theme.DARK -> true
        Theme.LIGHT -> false
        Theme.SYSTEM -> systemDark
    }
    val palette = settings.theme.palette(systemDark)
    val now by rememberNowTicker()
    // Derived value that only changes on minute boundaries.
    val minute = remember(now.epochSecond / 60) { now }

    var section by remember { mutableStateOf(Section.BOARD) }
    var showSettings by remember { mutableStateOf(false) }

    // System back: Settings → board; Nearby → board; board → exit (default).
    BackHandler(enabled = showSettings || section == Section.NEARBY) {
        if (showSettings) showSettings = false else section = Section.BOARD
    }

    CompositionLocalProvider(
        LocalPalette provides palette,
        LocalLang provides settings.language,
        LocalClock provides now,
        LocalMinute provides minute,
    ) {
        WhyberlinMaterialTheme(palette, dark) {
            Box(Modifier.fillMaxSize().background(palette.board)) {
                if (showSettings) {
                    SettingsHost(settings, onClose = { showSettings = false })
                } else {
                    MainHost(settings, section, boardVM, nearbyVM, { section = it }, { showSettings = true })
                }
            }
        }
    }
}

@Composable
private fun MainHost(
    settings: SettingsStore,
    section: Section,
    boardVM: BoardViewModel,
    nearbyVM: BoardViewModel,
    onSection: (Section) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val palette = LocalPalette.current
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TopBar(
                center = { Wordmark() },
                actions = {
                    IconButton(onClick = {
                        if (section == Section.BOARD) boardVM.refreshAll() else nearbyVM.refreshAll()
                    }) { Icon(Icons.Filled.Refresh, "Refresh", tint = palette.ink) }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, tr(L.Key.SETTINGS), tint = palette.ink)
                    }
                },
            )
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (section) {
                    Section.BOARD -> BoardScreen(settings, boardVM, onAddStop = onOpenSettings)
                    Section.NEARBY -> NearbyScreen(settings, nearbyVM)
                }
            }
        }

        // Floating section toggle — sits ABOVE the filter pill so it never
        // covers a chip, and clears the gesture nav bar.
        FloatingActionButton(
            onClick = { onSection(if (section == Section.NEARBY) Section.BOARD else Section.NEARBY) },
            containerColor = palette.bvg,
            contentColor = palette.bvgInk,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 16.dp, bottom = 86.dp),
        ) {
            Icon(if (section == Section.NEARBY) Icons.AutoMirrored.Filled.List else Icons.Filled.LocationOn, null)
        }
    }
}

@Composable
private fun SettingsHost(settings: SettingsStore, onClose: () -> Unit) {
    val palette = LocalPalette.current
    Column(Modifier.fillMaxSize()) {
        TopBar(
            navigation = {
                IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, tr(L.Key.DONE), tint = palette.ink)
                }
            },
            center = {
                Text(tr(L.Key.SETTINGS), color = palette.ink, fontFamily = FiraSans, fontWeight = FontWeight.Bold)
            },
        )
        Box(Modifier.weight(1f).fillMaxWidth().navigationBarsPadding()) {
            SettingsScreen(settings)
        }
    }
}

/** Slim top bar: just the status-bar inset + a 48dp row. No bulky app-bar. */
@Composable
private fun TopBar(
    center: @Composable () -> Unit,
    navigation: @Composable () -> Unit = {},
    actions: @Composable () -> Unit = {},
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(48.dp)
            .padding(horizontal = 4.dp),
    ) {
        Box(Modifier.align(Alignment.Center)) { center() }
        Row(Modifier.align(Alignment.CenterStart), verticalAlignment = Alignment.CenterVertically) { navigation() }
        Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically) { actions() }
    }
}
