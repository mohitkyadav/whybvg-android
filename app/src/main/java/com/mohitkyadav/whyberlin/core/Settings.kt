package com.mohitkyadav.whyberlin.core

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

// MARK: value types

enum class Theme(val raw: String) {
    SYSTEM("system"), LIGHT("light"), DARK("dark");
    companion object { fun from(s: String?) = entries.firstOrNull { it.raw == s } ?: SYSTEM }
}

enum class AppLanguage(val raw: String) {
    EN("en"), DE("de"), PT("pt");
    companion object { fun from(s: String?) = entries.firstOrNull { it.raw == s } }
}

enum class TransitProduct(val raw: String) {
    SUBURBAN("suburban"), SUBWAY("subway"), TRAM("tram"), BUS("bus"),
    FERRY("ferry"), EXPRESS("express"), REGIONAL("regional");
    companion object { fun from(s: String?) = entries.firstOrNull { it.raw == s } }
}

// MARK: pure persistence (mirrors Settings.swift §4)

object Settings {
    private val json = Json { ignoreUnknownKeys = true }

    private const val PREFS = "whybvg.prefs"
    private const val K_STOPS = "whybvg.stops.v1"
    private const val K_MAXROWS = "whybvg.maxRows.v2"
    private const val K_REFRESH = "whybvg.refresh.v1"
    private const val K_THEME = "whybvg.theme"
    private const val K_LANG = "whybvg.lang"
    private const val K_MODES = "whybvg.modes.v1"

    val defaultStops = listOf(
        Stop("900130511", "E.-Brändström-Str./Neumannstr."),
        Stop("900130011", "U Vinetastr."),
        Stop("900100011", "U Stadtmitte"),
    )
    const val DEFAULT_MAX_ROWS = 8
    val MAX_ROWS_RANGE = 1..16
    const val DEFAULT_REFRESH_MS = 30_000
    const val MIN_REFRESH_MS = 30_000
    val REFRESH_PRESETS = listOf(30_000, 45_000, 60_000, 120_000, 300_000)

    fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun stops(p: SharedPreferences): List<Stop> {
        val raw = p.getString(K_STOPS, null) ?: return defaultStops
        return try {
            json.decodeFromString(ListSerializer(Stop.serializer()), raw)
        } catch (e: Exception) {
            defaultStops
        }
    }

    fun setStops(p: SharedPreferences, stops: List<Stop>) {
        p.edit().putString(K_STOPS, json.encodeToString(ListSerializer(Stop.serializer()), stops)).apply()
    }

    fun maxRows(p: SharedPreferences): Int =
        if (p.contains(K_MAXROWS)) clampMaxRows(p.getInt(K_MAXROWS, DEFAULT_MAX_ROWS)) else DEFAULT_MAX_ROWS

    fun setMaxRows(p: SharedPreferences, v: Int) = p.edit().putInt(K_MAXROWS, clampMaxRows(v)).apply()

    fun refreshMs(p: SharedPreferences): Int =
        if (p.contains(K_REFRESH)) clampRefreshMs(p.getInt(K_REFRESH, DEFAULT_REFRESH_MS)) else DEFAULT_REFRESH_MS

    fun setRefreshMs(p: SharedPreferences, v: Int) = p.edit().putInt(K_REFRESH, clampRefreshMs(v)).apply()

    fun theme(p: SharedPreferences): Theme = Theme.from(p.getString(K_THEME, null))
    fun setTheme(p: SharedPreferences, v: Theme) = p.edit().putString(K_THEME, v.raw).apply()

    fun language(p: SharedPreferences): AppLanguage =
        AppLanguage.from(p.getString(K_LANG, null)) ?: deviceLanguage()

    fun setLanguage(p: SharedPreferences, v: AppLanguage) = p.edit().putString(K_LANG, v.raw).apply()

    fun modeFilter(p: SharedPreferences): List<TransitProduct> {
        val raw = p.getString(K_MODES, null) ?: return emptyList()
        return try {
            json.decodeFromString(ListSerializer(String.serializer()), raw).mapNotNull { TransitProduct.from(it) }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun setModeFilter(p: SharedPreferences, v: List<TransitProduct>) {
        p.edit().putString(K_MODES, json.encodeToString(ListSerializer(String.serializer()), v.map { it.raw })).apply()
    }

    fun seedIfNeeded(p: SharedPreferences) {
        if (!p.contains(K_STOPS)) setStops(p, defaultStops)
    }

    // Per-widget chosen stop (keyed by appWidgetId).
    fun widgetStop(p: SharedPreferences, appWidgetId: Int): Stop? {
        val id = p.getString("widget.$appWidgetId.id", null) ?: return null
        val name = p.getString("widget.$appWidgetId.name", null) ?: id
        return Stop(id, name)
    }

    fun setWidgetStop(p: SharedPreferences, appWidgetId: Int, stop: Stop) {
        p.edit()
            .putString("widget.$appWidgetId.id", stop.id)
            .putString("widget.$appWidgetId.name", stop.name)
            .apply()
    }

    fun clampMaxRows(v: Int) = v.coerceIn(MAX_ROWS_RANGE)
    fun clampRefreshMs(v: Int) = maxOf(MIN_REFRESH_MS, v)

    private fun deviceLanguage(): AppLanguage =
        AppLanguage.from(java.util.Locale.getDefault().language) ?: AppLanguage.EN
}

// MARK: reactive store (Compose-observable, mirrors SettingsStore.swift)

class SettingsStore(context: Context) {
    private val p = Settings.prefs(context.applicationContext)

    var favourites by mutableStateOf(Settings.stops(p))
        private set
    var maxRows by mutableStateOf(Settings.maxRows(p))
        private set
    var refreshMs by mutableStateOf(Settings.refreshMs(p))
        private set
    var theme by mutableStateOf(Settings.theme(p))
        private set
    var language by mutableStateOf(Settings.language(p))
        private set
    var modeFilter by mutableStateOf(Settings.modeFilter(p))
        private set

    init { Settings.seedIfNeeded(p) }

    fun updateTheme(v: Theme) { theme = v; Settings.setTheme(p, v) }
    fun updateLanguage(v: AppLanguage) { language = v; Settings.setLanguage(p, v) }
    fun updateMaxRows(v: Int) { val c = Settings.clampMaxRows(v); maxRows = c; Settings.setMaxRows(p, c) }
    fun updateRefreshMs(v: Int) { val c = Settings.clampRefreshMs(v); refreshMs = c; Settings.setRefreshMs(p, c) }

    fun addFavourite(stop: Stop) {
        if (favourites.any { it.id == stop.id }) return
        favourites = favourites + stop
        Settings.setStops(p, favourites)
    }

    fun removeFavourite(id: String) {
        favourites = favourites.filterNot { it.id == id }
        Settings.setStops(p, favourites)
    }

    fun isFavourite(id: String) = favourites.any { it.id == id }

    fun moveFavourite(from: Int, to: Int) {
        val list = favourites.toMutableList()
        if (from !in list.indices || to !in list.indices) return
        list.add(to, list.removeAt(from))
        favourites = list
        Settings.setStops(p, list)
    }

    fun resetFavourites() {
        favourites = Settings.defaultStops
        Settings.setStops(p, favourites)
    }

    fun toggleMode(product: TransitProduct) {
        modeFilter = if (modeFilter.contains(product)) modeFilter - product else modeFilter + product
        Settings.setModeFilter(p, modeFilter)
    }

    fun clearModes() {
        modeFilter = emptyList()
        Settings.setModeFilter(p, modeFilter)
    }
}
