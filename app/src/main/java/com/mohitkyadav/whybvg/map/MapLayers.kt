package com.mohitkyadav.whybvg.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.core.content.ContextCompat
import com.mohitkyadav.whybvg.core.Coordinate
import com.mohitkyadav.whybvg.core.Line
import com.mohitkyadav.whybvg.core.Movement
import com.mohitkyadav.whybvg.core.Stop
import com.mohitkyadav.whybvg.core.StopCatalog
import com.mohitkyadav.whybvg.core.TransitNetwork
import com.mohitkyadav.whybvg.core.Trip
import com.mohitkyadav.whybvg.core.TripRoute
import com.mohitkyadav.whybvg.core.displayName
import com.mohitkyadav.whybvg.core.progress
import com.mohitkyadav.whybvg.ui.LineIcon
import com.mohitkyadav.whybvg.ui.badgeHex
import com.mohitkyadav.whybvg.ui.productHex
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.Layer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.maps.Style
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import java.time.Instant
import org.maplibre.android.style.expressions.Expression as E
import org.maplibre.android.style.layers.PropertyFactory as P

/**
 * The app's own layers on top of the OpenFreeMap base map: the U/S-Bahn
 * network from bundled data, stations, tram/bus stops (zoomed in), nearby
 * stops, live vehicles and the focused trip.
 */
object MapLayers {
    const val NETWORK = "wb-network"
    const val STATIONS = "wb-stations"
    const val STATION_LABELS = "wb-station-labels"
    const val LOCAL = "wb-local"
    const val LOCAL_LABELS = "wb-local-labels"
    const val PINS = "wb-pins"
    const val PIN_LABELS = "wb-pin-labels"
    const val SELECTED = "wb-selected"
    const val RADAR = "wb-radar"
    const val RADAR_LABELS = "wb-radar-labels"
    const val RADAR_SIGNS = "wb-radar-signs"
    const val TRIP_ROUTE = "wb-trip-route"
    const val TRIP_STOPS = "wb-trip-stops"
    const val TRIP_STOP_LABELS = "wb-trip-stop-labels"
    const val VEHICLE = "wb-vehicle"
    const val VEHICLE_LABEL = "wb-vehicle-label"
    const val VEHICLE_SIGN = "wb-vehicle-sign"

    /** Layers of the normal map, hidden while a trip is focused. */
    private val NETWORK_MODE = listOf(NETWORK, STATIONS, STATION_LABELS, LOCAL, LOCAL_LABELS, PINS, PIN_LABELS, SELECTED, RADAR, RADAR_LABELS, RADAR_SIGNS)
    private val FOCUS_MODE = listOf(TRIP_ROUTE, TRIP_STOPS, TRIP_STOP_LABELS, VEHICLE, VEHICLE_LABEL, VEHICLE_SIGN)

    private val REGULAR = arrayOf("Noto Sans Regular")
    private val BOLD = arrayOf("Noto Sans Bold")

    /** Feature property naming the style image of the line's official sign. */
    private const val SIGN = "sign"

    fun install(context: Context, style: Style, network: TransitNetwork, catalog: StopCatalog, dark: Boolean) {
        val ink = if (dark) "#E4E4E7" else "#27272A"
        val halo = if (dark) "#18181B" else "#FFFFFF"
        val stationFill = if (dark) "#27272A" else "#FFFFFF"
        val firstLabel = style.layers.firstOrNull { it is SymbolLayer }?.id

        // U-/S-Bahn lines along their real tracks, under the base map's labels.
        val lines = network.lines.mapNotNull { l ->
            if (l.path.size < 2) return@mapNotNull null
            Feature.fromGeometry(LineString.fromLngLats(l.path.map { Point.fromLngLat(it[0], it[1]) })).apply {
                addStringProperty("color", l.color)
            }
        }
        style.addSource(GeoJsonSource(NETWORK, FeatureCollection.fromFeatures(lines)))
        val lineLayer = LineLayer(NETWORK, NETWORK).withProperties(
            P.lineColor(E.toColor(E.get("color"))),
            P.lineWidth(E.interpolate(E.exponential(1.4f), E.zoom(), E.stop(9, 1.2f), E.stop(12, 2.5f), E.stop(15, 5f), E.stop(18, 9f))),
            P.lineCap(Property.LINE_CAP_ROUND),
            P.lineJoin(Property.LINE_JOIN_ROUND),
            P.lineOpacity(0.9f),
        )
        if (firstLabel != null) style.addLayerBelow(lineLayer, firstLabel) else style.addLayer(lineLayer)

        // Tram/bus stops, only when zoomed in close.
        val stationIds = network.stations.map { it.id }.toHashSet()
        val local = catalog.entries.filter { it.id !in stationIds }.map { e ->
            point(e.longitude, e.latitude).apply {
                addStringProperty("id", e.id)
                addStringProperty("name", displayName(e.name))
                addStringProperty("color", productHex(e.stop.mainProduct))
            }
        }
        style.addSource(GeoJsonSource(LOCAL, FeatureCollection.fromFeatures(local)))
        style.addLayer(
            CircleLayer(LOCAL, LOCAL).withProperties(
                P.circleRadius(E.interpolate(E.linear(), E.zoom(), E.stop(14.5, 3f), E.stop(17, 6.5f))),
                P.circleColor(E.toColor(E.get("color"))),
                P.circleStrokeColor("#FFFFFF"),
                P.circleStrokeWidth(1.2f),
            ).withMinZoom(14.5f),
        )
        style.addLayer(
            labels(LOCAL_LABELS, LOCAL, ink, halo, size = 11f, offset = 1.0f).withMinZoom(16f),
        )

        // U/S stations.
        val stations = network.stations.map { s ->
            point(s.lng, s.lat).apply {
                addStringProperty("id", s.id)
                addStringProperty("name", displayName(s.name))
            }
        }
        style.addSource(GeoJsonSource(STATIONS, FeatureCollection.fromFeatures(stations)))
        style.addLayer(
            CircleLayer(STATIONS, STATIONS).withProperties(
                P.circleRadius(E.interpolate(E.linear(), E.zoom(), E.stop(11, 2.5f), E.stop(14, 5f), E.stop(17, 8f))),
                P.circleColor(stationFill),
                P.circleStrokeColor(ink),
                P.circleStrokeWidth(1.5f),
            ).withMinZoom(11f),
        )
        style.addLayer(labels(STATION_LABELS, STATIONS, ink, halo, size = 12f, offset = 1.1f, bold = true).withMinZoom(13.5f))

        // Nearby stops as pins in their main mode's colour.
        style.addSource(GeoJsonSource(PINS, FeatureCollection.fromFeatures(emptyList())))
        style.addLayer(
            CircleLayer(PINS, PINS).withProperties(
                P.circleRadius(E.interpolate(E.linear(), E.zoom(), E.stop(12, 6f), E.stop(16, 10f))),
                P.circleColor(E.toColor(E.get("color"))),
                P.circleStrokeColor("#FFFFFF"),
                P.circleStrokeWidth(2.5f),
            ),
        )
        style.addLayer(labels(PIN_LABELS, PINS, ink, halo, size = 12f, offset = 1.3f, bold = true).withMinZoom(14f))

        // Ring around the stop whose sheet is open.
        style.addSource(GeoJsonSource(SELECTED, FeatureCollection.fromFeatures(emptyList())))
        style.addLayer(
            CircleLayer(SELECTED, SELECTED).withProperties(
                P.circleRadius(15f),
                P.circleColor("rgba(0,0,0,0)"),
                P.circleStrokeColor(if (dark) "#F0D722" else "#18181B"),
                P.circleStrokeWidth(3f),
            ),
        )

        // The S-/U-Bahn line signs, for radar vehicles and the followed one.
        LineIcon.all.forEach { icon ->
            style.addImage(signImage(icon, large = false), signBitmap(context, icon, widthDp = 36f))
            style.addImage(signImage(icon, large = true), signBitmap(context, icon, widthDp = 45f))
        }

        // Live vehicles: the line's sign, else its name on a dot in its colour.
        style.addSource(GeoJsonSource(RADAR, FeatureCollection.fromFeatures(emptyList())))
        style.addLayer(
            CircleLayer(RADAR, RADAR).withProperties(
                P.circleRadius(12f),
                P.circleColor(E.toColor(E.get("bg"))),
                P.circleStrokeColor("#FFFFFF"),
                P.circleStrokeWidth(2f),
            ).withFilter(E.not(E.has(SIGN))),
        )
        style.addLayer(
            SymbolLayer(RADAR_LABELS, RADAR).withProperties(
                P.textField(E.get("name")),
                P.textFont(BOLD),
                P.textSize(9.5f),
                P.textColor(E.toColor(E.get("fg"))),
                P.textAllowOverlap(true),
                P.textIgnorePlacement(true),
            ).withFilter(E.not(E.has(SIGN))),
        )
        style.addLayer(signs(RADAR_SIGNS, RADAR))

        // Focused trip: route, stops and the vehicle.
        style.addSource(GeoJsonSource(TRIP_ROUTE, FeatureCollection.fromFeatures(emptyList())))
        style.addLayer(
            LineLayer(TRIP_ROUTE, TRIP_ROUTE).withProperties(
                P.lineColor(E.toColor(E.get("color"))),
                P.lineWidth(E.interpolate(E.linear(), E.zoom(), E.stop(10, 3f), E.stop(15, 6f))),
                P.lineOpacity(E.toNumber(E.get("opacity"))),
                P.lineCap(Property.LINE_CAP_ROUND),
                P.lineJoin(Property.LINE_JOIN_ROUND),
            ),
        )
        style.addSource(GeoJsonSource(TRIP_STOPS, FeatureCollection.fromFeatures(emptyList())))
        style.addLayer(
            CircleLayer(TRIP_STOPS, TRIP_STOPS).withProperties(
                P.circleRadius(E.switchCase(E.toBool(E.get("yours")), E.literal(7f), E.literal(4.5f))),
                P.circleColor(E.switchCase(E.toBool(E.get("yours")), E.literal("#F0D722"), E.literal(stationFill))),
                P.circleStrokeColor(E.toColor(E.get("color"))),
                P.circleStrokeWidth(2.5f),
                P.circleOpacity(E.toNumber(E.get("opacity"))),
                P.circleStrokeOpacity(E.toNumber(E.get("opacity"))),
            ),
        )
        style.addLayer(labels(TRIP_STOP_LABELS, TRIP_STOPS, ink, halo, size = 12f, offset = 1.1f).withMinZoom(12.5f))
        style.addSource(GeoJsonSource(VEHICLE, FeatureCollection.fromFeatures(emptyList())))
        style.addLayer(
            CircleLayer(VEHICLE, VEHICLE).withProperties(
                P.circleRadius(14f),
                P.circleColor(E.toColor(E.get("bg"))),
                P.circleStrokeColor("#FFFFFF"),
                P.circleStrokeWidth(3f),
            ).withFilter(E.not(E.has(SIGN))),
        )
        style.addLayer(
            SymbolLayer(VEHICLE_LABEL, VEHICLE).withProperties(
                P.textField(E.get("name")),
                P.textFont(BOLD),
                P.textSize(10f),
                P.textColor(E.toColor(E.get("fg"))),
                P.textAllowOverlap(true),
                P.textIgnorePlacement(true),
            ).withFilter(E.not(E.has(SIGN))),
        )
        style.addLayer(signs(VEHICLE_SIGN, VEHICLE))
        setFocusMode(style, false)
    }

    /** Vehicles drawn as their line's official sign. */
    private fun signs(id: String, source: String) =
        SymbolLayer(id, source).withProperties(
            P.iconImage(E.get(SIGN)),
            P.iconAllowOverlap(true),
            P.iconIgnorePlacement(true),
        ).withFilter(E.has(SIGN))

    private fun signImage(icon: LineIcon, large: Boolean) = "wb-sign-${icon.name}" + if (large) "-large" else ""

    /** The sign with a white outline, so it stands out from the map and its own line. */
    private fun signBitmap(context: Context, icon: LineIcon, widthDp: Float): Bitmap {
        val metrics = context.resources.displayMetrics
        val edge = 1.5f * metrics.density
        val w = widthDp * metrics.density
        val h = w / icon.aspect
        val bitmap = Bitmap.createBitmap((w + 2 * edge).toInt(), (h + 2 * edge).toInt(), Bitmap.Config.ARGB_8888)
        bitmap.density = metrics.densityDpi // MapLibre draws it at this density
        val canvas = Canvas(bitmap)
        val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val radius = if (icon.isPill) bitmap.height / 2f else 0f
        canvas.drawRoundRect(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat(), radius, radius, outline)
        ContextCompat.getDrawable(context, icon.drawable)?.apply {
            setBounds(edge.toInt(), edge.toInt(), bitmap.width - edge.toInt(), bitmap.height - edge.toInt())
            draw(canvas)
        }
        return bitmap
    }

    private fun Feature.addSign(line: Line, large: Boolean) {
        LineIcon.of(line)?.let { addStringProperty(SIGN, signImage(it, large)) }
    }

    private fun labels(id: String, source: String, ink: String, halo: String, size: Float, offset: Float, bold: Boolean = false) =
        SymbolLayer(id, source).withProperties(
            P.textField(E.get("name")),
            P.textFont(if (bold) BOLD else REGULAR),
            P.textSize(size),
            P.textOffset(arrayOf(0f, offset)),
            P.textAnchor(Property.TEXT_ANCHOR_TOP),
            P.textColor(ink),
            P.textHaloColor(halo),
            P.textHaloWidth(1.4f),
            P.textOptional(true),
        )

    private fun <T : Layer> T.withMinZoom(z: Float): T = apply { minZoom = z }

    private fun point(lon: Double, lat: Double) = Feature.fromGeometry(Point.fromLngLat(lon, lat))

    private fun Style.source(id: String) = getSourceAs<GeoJsonSource>(id)

    fun setFocusMode(style: Style, focused: Boolean) {
        NETWORK_MODE.forEach { style.getLayer(it)?.setProperties(P.visibility(if (focused) Property.NONE else Property.VISIBLE)) }
        FOCUS_MODE.forEach { style.getLayer(it)?.setProperties(P.visibility(if (focused) Property.VISIBLE else Property.NONE)) }
    }

    fun setPins(style: Style, stops: List<Stop>) {
        val features = stops.mapNotNull { s ->
            val loc = s.location ?: return@mapNotNull null
            point(loc.longitude, loc.latitude).apply {
                addStringProperty("id", s.id)
                addStringProperty("name", displayName(s.name))
                addStringProperty("color", productHex(s.mainProduct))
            }
        }
        style.source(PINS)?.setGeoJson(FeatureCollection.fromFeatures(features))
    }

    fun setSelected(style: Style, at: Coordinate?) {
        val features = if (at == null) emptyList() else listOf(point(at.longitude, at.latitude))
        style.source(SELECTED)?.setGeoJson(FeatureCollection.fromFeatures(features))
    }

    fun setVehicles(style: Style, vehicles: List<Movement>) {
        val features = vehicles.mapNotNull { v ->
            val loc = v.location ?: return@mapNotNull null
            val (fg, bg) = v.line.badgeHex
            point(loc.longitude, loc.latitude).apply {
                addStringProperty("trip", v.tripId)
                addStringProperty("name", v.line.name ?: "?")
                addStringProperty("product", v.line.product ?: "")
                addStringProperty("fg", fg)
                addStringProperty("bg", bg)
                addStringProperty("direction", v.direction ?: "")
                addSign(v.line, large = false)
            }
        }
        style.source(RADAR)?.setGeoJson(FeatureCollection.fromFeatures(features))
    }

    /** The route (faded behind the vehicle) and the trip's stops. */
    fun setTrip(style: Style, trip: Trip, route: TripRoute, yourStop: String?, now: Instant) {
        val (_, bg) = trip.line.badgeHex
        val firstUnpassed = trip.stopovers.progress(now)?.firstUnpassed(trip.stopovers.size) ?: 0
        if (route.points.size >= 2) {
            val all = route.points.map { Point.fromLngLat(it.longitude, it.latitude) }
            val routeFeature = Feature.fromGeometry(LineString.fromLngLats(all)).apply {
                addStringProperty("color", bg)
                addNumberProperty("opacity", 0.95)
            }
            style.source(TRIP_ROUTE)?.setGeoJson(FeatureCollection.fromFeatures(listOf(routeFeature)))
        }
        val stops = trip.stopovers.mapIndexedNotNull { i, s ->
            val loc = s.stop.location ?: return@mapIndexedNotNull null
            point(loc.longitude, loc.latitude).apply {
                addStringProperty("id", s.stop.id)
                addStringProperty("name", displayName(s.stop.name))
                addStringProperty("color", bg)
                addBooleanProperty("yours", s.stop.id == yourStop)
                addNumberProperty("opacity", if (i < firstUnpassed) 0.45 else 1.0)
            }
        }
        style.source(TRIP_STOPS)?.setGeoJson(FeatureCollection.fromFeatures(stops))
    }

    fun setVehicle(style: Style, at: Coordinate?, trip: Trip?) {
        val features = if (at == null || trip == null) emptyList() else {
            val (fg, bg) = trip.line.badgeHex
            listOf(point(at.longitude, at.latitude).apply {
                addStringProperty("name", trip.line.name ?: "")
                addStringProperty("fg", fg)
                addStringProperty("bg", bg)
                addSign(trip.line, large = true)
            })
        }
        style.source(VEHICLE)?.setGeoJson(FeatureCollection.fromFeatures(features))
    }

    fun clearTrip(style: Style) {
        listOf(TRIP_ROUTE, TRIP_STOPS, VEHICLE).forEach { style.source(it)?.setGeoJson(FeatureCollection.fromFeatures(emptyList())) }
    }
}
