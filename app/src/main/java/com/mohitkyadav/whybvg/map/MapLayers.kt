package com.mohitkyadav.whybvg.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import androidx.core.content.ContextCompat
import com.mohitkyadav.whybvg.core.Coordinate
import com.mohitkyadav.whybvg.core.Line
import com.mohitkyadav.whybvg.core.Movement
import com.mohitkyadav.whybvg.core.Place
import com.mohitkyadav.whybvg.core.Stop
import com.mohitkyadav.whybvg.core.TransitNetwork
import com.mohitkyadav.whybvg.core.Trip
import com.mohitkyadav.whybvg.core.TripRoute
import com.mohitkyadav.whybvg.core.displayName
import com.mohitkyadav.whybvg.core.progress
import com.mohitkyadav.whybvg.ui.LineIcon
import com.mohitkyadav.whybvg.ui.TripPlanner
import com.mohitkyadav.whybvg.ui.badgeHex
import com.mohitkyadav.whybvg.ui.logos
import java.time.Instant
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.Layer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import org.maplibre.android.style.expressions.Expression as E
import org.maplibre.android.style.layers.PropertyFactory as P

/**
 * The app's own layers on top of the OpenFreeMap base map: the U/S-Bahn
 * network from bundled data, every stop (dots, then logo pins when zoomed
 * in), live vehicles and the focused trip.
 */
object MapLayers {
    const val NETWORK = "wb-network"
    const val STATIONS = "wb-stations"
    private const val STOPS = "wb-stops"
    private const val STOPS_LOCAL = "wb-stops-local"
    private const val STOPS_RAIL = "wb-stops-rail"
    private const val NEARBY = "wb-nearby"
    private const val NEARBY_LOCAL = "wb-nearby-local"
    private const val NEARBY_RAIL = "wb-nearby-rail"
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

    private const val PLAN_WALKS = "wb-plan-walks"
    private const val PLAN_RIDES = "wb-plan-rides"
    private const val PLAN_STOPS = "wb-plan-stops"
    private const val PLAN_ENDS = "wb-plan-ends"
    private const val CASING = "-casing"
    private const val DESTINATION_PIN = "wb-destination-pin"

    /** What the map shows: everything, one followed trip, or a planned connection. */
    enum class Mode { NETWORK, TRIP, PLAN }

    /** Layers of the normal map, hidden while a trip is focused or planned. */
    private val NETWORK_MODE = listOf(
        NETWORK, STATIONS, STOPS_LOCAL, STOPS_RAIL, NEARBY_LOCAL, NEARBY_RAIL,
        STOPS_LOCAL + NAMES, STOPS_RAIL + NAMES, NEARBY_LOCAL + NAMES, NEARBY_RAIL + NAMES,
        SELECTED, RADAR, RADAR_LABELS, RADAR_SIGNS,
    )
    private val FOCUS_MODE = listOf(TRIP_ROUTE, TRIP_STOPS, TRIP_STOP_LABELS, VEHICLE, VEHICLE_LABEL, VEHICLE_SIGN)

    private val PLAN_MODE = listOf(PLAN_WALKS, PLAN_RIDES + CASING, PLAN_RIDES, PLAN_STOPS, PLAN_ENDS, PLAN_ENDS + NAMES)

    private val REGULAR = arrayOf("Noto Sans Regular")
    private val BOLD = arrayOf("Noto Sans Bold")

    /** Feature property naming the style image of the line's official sign. */
    private const val SIGN = "sign"
    /** Feature property naming the style image of a stop's pin. */
    private const val PIN = "pin"
    private const val RAIL = "rail"
    /** Feature property: from a pin's centre to its name, in dp. */
    private const val GAP = "gap"
    private const val NAMES = "-names"

    /** Layers whose features are stops (with an `id`). */
    val STOP_LAYERS = arrayOf(
        SELECTED, NEARBY_RAIL, NEARBY_LOCAL, STOPS_RAIL, STOPS_LOCAL, STATIONS,
        NEARBY_RAIL + NAMES, NEARBY_LOCAL + NAMES, STOPS_RAIL + NAMES, STOPS_LOCAL + NAMES,
    )

    /** Zoomed in this far, station dots turn into pins with names… */
    private const val STATION_PINS_ZOOM = 13.5f
    /** …then trams, buses and ferries get theirs… */
    const val LOCAL_PINS_ZOOM = 14.5f
    /** …and their names. */
    private const val LOCAL_NAMES_ZOOM = 15f

    fun install(context: Context, style: Style, network: TransitNetwork, dark: Boolean) {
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

        // U/S stations as dots, until they get a pin.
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
            ).withMinZoom(11f).apply { maxZoom = STATION_PINS_ZOOM },
        )

        // Every other stop as a pin with its logos and name; the nearby ones
        // always have theirs. Names lie under all pins and stations come
        // first, so MapLibre moves or drops a bus stop's name, never a pin.
        style.addSource(GeoJsonSource(STOPS, FeatureCollection.fromFeatures(emptyList())))
        style.addSource(GeoJsonSource(NEARBY, FeatureCollection.fromFeatures(emptyList())))
        style.addLayer(pinNames(STOPS_LOCAL, STOPS, rail = false, ink, halo).withMinZoom(LOCAL_NAMES_ZOOM))
        style.addLayer(pinNames(NEARBY_LOCAL, NEARBY, rail = false, ink, halo).withMinZoom(STATION_PINS_ZOOM))
        style.addLayer(pinNames(STOPS_RAIL, STOPS, rail = true, ink, halo).withMinZoom(STATION_PINS_ZOOM))
        style.addLayer(pinNames(NEARBY_RAIL, NEARBY, rail = true, ink, halo).withMinZoom(STATION_PINS_ZOOM))
        style.addLayer(pins(STOPS_LOCAL, STOPS, rail = false).withMinZoom(LOCAL_PINS_ZOOM))
        style.addLayer(pins(STOPS_RAIL, STOPS, rail = true).withMinZoom(STATION_PINS_ZOOM))
        style.addLayer(pins(NEARBY_LOCAL, NEARBY, rail = false))
        style.addLayer(pins(NEARBY_RAIL, NEARBY, rail = true))

        // The stop whose sheet is open: its pin again, bigger.
        style.addSource(GeoJsonSource(SELECTED, FeatureCollection.fromFeatures(emptyList())))
        style.addLayer(
            SymbolLayer(SELECTED, SELECTED).withProperties(
                P.iconImage(E.get(PIN)),
                P.iconSize(1.2f),
                P.iconAllowOverlap(true),
                P.iconIgnorePlacement(true),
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
        installPlan(context, style, dark, ink, halo)
        setMode(style, Mode.NETWORK)
    }

    /** Planned connection: rides in their line's colour, walks dotted, the stops where you get on or off, both ends. */
    private fun installPlan(context: Context, style: Style, dark: Boolean, ink: String, halo: String) {
        listOf(PLAN_WALKS, PLAN_RIDES, PLAN_STOPS, PLAN_ENDS).forEach {
            style.addSource(GeoJsonSource(it, FeatureCollection.fromFeatures(emptyList())))
        }
        val round = arrayOf(P.lineCap(Property.LINE_CAP_ROUND), P.lineJoin(Property.LINE_JOIN_ROUND))
        style.addLayer(
            LineLayer(PLAN_WALKS, PLAN_WALKS).withProperties(
                P.lineColor(if (dark) "#B4B4BC" else "#71717A"),
                P.lineWidth(5f),
                P.lineDasharray(arrayOf(0.01f, 1.8f)),
                *round,
            ),
        )
        style.addLayer(LineLayer(PLAN_RIDES + CASING, PLAN_RIDES).withProperties(P.lineColor("#FFFFFF"), P.lineWidth(9f), *round))
        style.addLayer(
            LineLayer(PLAN_RIDES, PLAN_RIDES).withProperties(P.lineColor(E.toColor(E.get("color"))), P.lineWidth(5.5f), *round),
        )
        style.addLayer(
            CircleLayer(PLAN_STOPS, PLAN_STOPS).withProperties(
                P.circleRadius(E.toNumber(E.get("radius"))),
                P.circleColor("#FFFFFF"),
                P.circleStrokeColor(E.toColor(E.get("color"))),
                P.circleStrokeWidth(3f),
            ),
        )
        style.addImage(DESTINATION_PIN, destinationPin(context))
        style.addLayer(
            SymbolLayer(PLAN_ENDS, PLAN_ENDS).withProperties(
                P.iconImage(DESTINATION_PIN),
                P.iconAnchor(Property.ICON_ANCHOR_BOTTOM),
                P.iconAllowOverlap(true),
                P.iconIgnorePlacement(true),
            ),
        )
        style.addLayer(labels(PLAN_ENDS + NAMES, PLAN_ENDS, ink, halo, size = 13f, offset = 0.3f, bold = true))
    }

    /** A red map pin with a white dot; its tip is at the bottom centre. */
    private fun destinationPin(context: Context): Bitmap {
        val metrics = context.resources.displayMetrics
        val r = 13f * metrics.density
        val edge = 2f * metrics.density
        val bitmap = Bitmap.createBitmap((2 * (r + edge)).toInt(), (2.6f * r + 2 * edge).toInt(), Bitmap.Config.ARGB_8888)
        bitmap.density = metrics.densityDpi
        val centre = r + edge
        val tip = bitmap.height - edge
        val shape = Path().apply {
            addCircle(centre, centre, r, Path.Direction.CW)
            val point = Path().apply {
                moveTo(centre - 0.8f * r, centre + 0.6f * r)
                lineTo(centre, tip)
                lineTo(centre + 0.8f * r, centre + 0.6f * r)
                close()
            }
            op(point, Path.Op.UNION)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        Canvas(bitmap).apply {
            paint.color = Color.WHITE
            paint.style = Paint.Style.FILL_AND_STROKE
            paint.strokeWidth = 2 * edge
            paint.strokeJoin = Paint.Join.ROUND
            drawPath(shape, paint)
            paint.style = Paint.Style.FILL
            paint.color = Color.parseColor("#E5392F")
            drawPath(shape, paint)
            paint.color = Color.WHITE
            drawCircle(centre, centre, 0.36f * r, paint)
        }
        return bitmap
    }

    private fun ofKind(rail: Boolean) = if (rail) E.toBool(E.get(RAIL)) else E.not(E.toBool(E.get(RAIL)))

    /** Stop pins: always drawn, and names keep clear of them. */
    private fun pins(id: String, source: String, rail: Boolean) =
        SymbolLayer(id, source).withProperties(
            P.iconImage(E.get(PIN)),
            P.iconAllowOverlap(true),
            P.iconPadding(0f),
        ).withFilter(ofKind(rail))

    /** The pins' names: below the pin, else on a side where there's room, else left out. */
    private fun pinNames(id: String, source: String, rail: Boolean, ink: String, halo: String): SymbolLayer {
        val size = if (rail) 12f else 11f
        return SymbolLayer(id + NAMES, source).withProperties(
            P.textField(E.get("name")),
            P.textFont(if (rail) BOLD else REGULAR),
            P.textSize(size),
            P.textVariableAnchor(arrayOf(Property.TEXT_ANCHOR_TOP, Property.TEXT_ANCHOR_BOTTOM, Property.TEXT_ANCHOR_LEFT, Property.TEXT_ANCHOR_RIGHT)),
            // in ems; MapLibre draws the text 7/24 em closer than asked, which
            // would make a name collide with its own pin
            P.textRadialOffset(E.sum(E.division(E.toNumber(E.get(GAP)), E.literal(size)), E.literal(0.3f))),
            P.textJustify(Property.TEXT_JUSTIFY_AUTO),
            P.textPadding(0f),
            P.textColor(ink),
            P.textHaloColor(halo),
            P.textHaloWidth(1.4f),
        ).withFilter(ofKind(rail))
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

    fun setMode(style: Style, mode: Mode) {
        mapOf(Mode.NETWORK to NETWORK_MODE, Mode.TRIP to FOCUS_MODE, Mode.PLAN to PLAN_MODE).forEach { (m, layers) ->
            val visibility = P.visibility(if (m == mode) Property.VISIBLE else Property.NONE)
            layers.forEach { style.getLayer(it)?.setProperties(visibility) }
        }
    }

    /** Draws a planned connection (or walk), its [start] (null when that's you: the blue dot is there) and the destination. */
    fun setPlan(style: Style, shown: TripPlanner.Shown?, start: Coordinate?, destination: Place?, destinationName: String) {
        fun line(path: List<Coordinate>, color: String? = null) = path.takeIf { it.size >= 2 }?.let { points ->
            Feature.fromGeometry(LineString.fromLngLats(points.map { Point.fromLngLat(it.longitude, it.latitude) }))
                .apply { if (color != null) addStringProperty("color", color) }
        }
        fun stop(at: Coordinate, color: String, radius: Number) = point(at.longitude, at.latitude).apply {
            addStringProperty("color", color)
            addNumberProperty("radius", radius)
        }
        val legs = (shown as? TripPlanner.Shown.Connection)?.journey?.legs.orEmpty()
        val (walks, rides) = legs.partition { it.isWalk }
        val onFoot = (shown as? TripPlanner.Shown.OnFoot)?.walk?.path
        val stops = rides.flatMap { ride ->
            val color = ride.line?.badgeHex?.second ?: "#71717A"
            listOf(ride.origin, ride.destination).mapNotNull { p -> p.coordinate?.let { (p.id ?: p.label) to stop(it, color, 5) } }
        }.distinctBy { it.first }.map { it.second }

        fun set(source: String, features: List<Feature>) = style.source(source)?.setGeoJson(FeatureCollection.fromFeatures(features))
        set(PLAN_WALKS, (walks.map { it.path } + listOfNotNull(onFoot)).mapNotNull { line(it) })
        set(PLAN_RIDES, rides.mapNotNull { line(it.path, it.line?.badgeHex?.second ?: "#71717A") })
        set(PLAN_STOPS, stops + listOfNotNull(start?.let { stop(it, "#2E7DF6", 6) }))
        set(
            PLAN_ENDS,
            listOfNotNull(
                destination?.let { point(it.coordinate.longitude, it.coordinate.latitude).apply { addStringProperty("name", destinationName) } },
            ),
        )
    }

    /** All stops as map features; slow enough (about 3,000) to do off the main thread. */
    fun stopFeatures(stops: Collection<Stop>): FeatureCollection =
        FeatureCollection.fromFeatures(
            stops.mapNotNull { s ->
                val loc = s.location ?: return@mapNotNull null
                val logos = s.logos
                point(loc.longitude, loc.latitude).apply {
                    addStringProperty("id", s.id)
                    addStringProperty("name", displayName(s.name))
                    addStringProperty(PIN, StopPins.image(logos))
                    addBooleanProperty(RAIL, logos.any { it.isRail })
                    addNumberProperty(GAP, StopPins.height(logos) / 2 + StopPins.MARGIN + 0.5f)
                }
            },
        )

    /** Draws the pins for every combination of modes among [stops] that the style lacks. */
    fun addPinImages(context: Context, style: Style, stops: Collection<Stop>, dark: Boolean) {
        stops.mapTo(HashSet()) { it.logos }.forEach { logos ->
            val name = StopPins.image(logos)
            if (style.getImage(name) == null) style.addImage(name, StopPins.bitmap(context, logos, dark))
        }
    }

    fun setStops(style: Style, nearby: FeatureCollection, others: FeatureCollection) {
        style.source(NEARBY)?.setGeoJson(nearby)
        style.source(STOPS)?.setGeoJson(others)
    }

    fun setSelected(style: Style, stop: Stop?) {
        style.source(SELECTED)?.setGeoJson(stopFeatures(listOfNotNull(stop)))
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
