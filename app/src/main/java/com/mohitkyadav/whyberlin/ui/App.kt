package com.mohitkyadav.whyberlin.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mohitkyadav.whyberlin.core.SettingsStore
import com.mohitkyadav.whyberlin.core.palette

enum class Section { BOARD, NEARBY }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App() {
    val context = LocalContext.current
    val settings = remember { SettingsStore(context) }
    val boardVM: BoardViewModel = viewModel(key = "board")
    val nearbyVM: BoardViewModel = viewModel(key = "nearby")

    val systemDark = isSystemInDarkTheme()
    val palette = settings.theme.palette(systemDark)
    val now by rememberNowTicker()

    var section by remember { mutableStateOf(Section.BOARD) }
    var showSettings by remember { mutableStateOf(false) }

    CompositionLocalProvider(
        LocalPalette provides palette,
        LocalLang provides settings.language,
        LocalClock provides now,
    ) {
        if (showSettings) {
            SettingsScaffold(settings, onClose = { showSettings = false })
        } else {
            MainScaffold(
                settings = settings,
                section = section,
                boardVM = boardVM,
                nearbyVM = nearbyVM,
                onSection = { section = it },
                onOpenSettings = { showSettings = true },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainScaffold(
    settings: SettingsStore,
    section: Section,
    boardVM: BoardViewModel,
    nearbyVM: BoardViewModel,
    onSection: (Section) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val palette = LocalPalette.current
    Scaffold(
        containerColor = palette.board,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Wordmark() },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = Color.Transparent,
                ),
                actions = {
                    IconButton(onClick = {
                        if (section == Section.BOARD) boardVM.refreshAll() else nearbyVM.refreshAll()
                    }) {
                        Icon(Icons.Filled.Refresh, "Refresh", tint = palette.ink)
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, tr(com.mohitkyadav.whyberlin.core.L.Key.SETTINGS), tint = palette.ink)
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { onSection(if (section == Section.NEARBY) Section.BOARD else Section.NEARBY) },
                containerColor = palette.panel,
                contentColor = palette.ink,
            ) {
                Icon(
                    if (section == Section.NEARBY) Icons.AutoMirrored.Filled.List else Icons.Filled.LocationOn,
                    null,
                )
            }
        },
    ) { inner ->
        Box(Modifier.fillMaxSize().padding(inner)) {
            when (section) {
                Section.BOARD -> BoardScreen(settings, boardVM, onAddStop = onOpenSettings)
                Section.NEARBY -> NearbyScreen(settings, nearbyVM)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScaffold(settings: SettingsStore, onClose: () -> Unit) {
    val palette = LocalPalette.current
    Scaffold(
        containerColor = palette.board,
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        tr(com.mohitkyadav.whyberlin.core.L.Key.SETTINGS),
                        color = palette.ink, fontFamily = FiraSans, fontWeight = FontWeight.Bold,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, tr(com.mohitkyadav.whyberlin.core.L.Key.DONE), tint = palette.ink)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color.Transparent),
            )
        },
    ) { inner ->
        Box(Modifier.fillMaxSize().padding(inner).background(palette.board)) {
            SettingsScreen(settings)
        }
    }
}
