package com.mohitkyadav.whybvg.core

import android.content.Context
import android.content.SharedPreferences
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.SetSerializer
import kotlinx.serialization.builtins.serializer

/** Everything the app keeps on the device (SharedPreferences, JSON values). */
class Store(context: Context) {
    private val p: SharedPreferences =
        context.applicationContext.getSharedPreferences("whybvg.prefs", Context.MODE_PRIVATE)
    private val json = BvgClient.json

    /** Saved stops, in the order shown. Seeded once on first launch. */
    var favourites: List<Stop>
        get() = p.getString(K_FAVOURITES, null)
            ?.let { runCatching { json.decodeFromString(ListSerializer(Stop.serializer()), it) }.getOrNull() }
            ?: emptyList()
        set(value) = p.edit().putString(K_FAVOURITES, json.encodeToString(ListSerializer(Stop.serializer()), value)).apply()

    val hasFavouritesSaved: Boolean get() = p.contains(K_FAVOURITES)

    /** Favourite boards the user left collapsed. */
    var collapsed: Set<String>
        get() = p.getString(K_COLLAPSED, null)
            ?.let { runCatching { json.decodeFromString(SetSerializer(String.serializer()), it) }.getOrNull() }
            ?: emptySet()
        set(value) = p.edit().putString(K_COLLAPSED, json.encodeToString(SetSerializer(String.serializer()), value)).apply()

    /** The last nearby-stops lookup and where it was made. */
    var lookup: StopLookup?
        get() = p.getString(K_LOOKUP, null)?.let { runCatching { json.decodeFromString(StopLookup.serializer(), it) }.getOrNull() }
        set(value) {
            if (value == null) p.edit().remove(K_LOOKUP).apply()
            else p.edit().putString(K_LOOKUP, json.encodeToString(StopLookup.serializer(), value)).apply()
        }

    /** Places starred in the trip planner's search. */
    var savedPlaces: List<Place>
        get() = p.getString(K_PLACES, null)
            ?.let { runCatching { json.decodeFromString(ListSerializer(Place.serializer()), it) }.getOrNull() }
            ?: emptyList()
        set(value) = p.edit().putString(K_PLACES, json.encodeToString(ListSerializer(Place.serializer()), value)).apply()

    fun widgetStop(appWidgetId: Int): Stop? =
        p.getString("widget.$appWidgetId", null)?.let { runCatching { json.decodeFromString(Stop.serializer(), it) }.getOrNull() }

    fun setWidgetStop(appWidgetId: Int, stop: Stop) =
        p.edit().putString("widget.$appWidgetId", json.encodeToString(Stop.serializer(), stop)).apply()

    fun removeWidget(appWidgetId: Int) = p.edit().remove("widget.$appWidgetId").apply()

    companion object {
        private const val K_FAVOURITES = "favourites.v2"
        private const val K_COLLAPSED = "favourites.collapsed.v2"
        private const val K_LOOKUP = "nearby.lookup.v2"
        private const val K_PLACES = "planner.places.v1"
    }
}

@Serializable
data class StopLookup(val origin: Coordinate, val stops: List<Stop>)
