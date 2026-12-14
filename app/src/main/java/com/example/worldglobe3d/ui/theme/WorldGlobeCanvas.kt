package com.example.worldglobe3d.ui.theme

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import com.example.worldglobe3d.data.local.Citta
import org.json.JSONArray
import kotlin.math.*

data class CountryShape(
    val iso: String,
    val polygons: List<List<Pair<Float, Float>>> // Pair(lon, lat)
)

fun loadCountriesFromAssets(context: Context): List<CountryShape> {
    return try {
        val jsonStr = context.assets.open("countries.json").bufferedReader().use { it.readText() }
        val array = JSONArray(jsonStr)
        val result = ArrayList<CountryShape>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val iso = obj.getString("iso")
            val polysJson = obj.getJSONArray("polys")
            val polys = ArrayList<List<Pair<Float, Float>>>(polysJson.length())
            for (p in 0 until polysJson.length()) {
                val ringJson = polysJson.getJSONArray(p)
                val ring = ArrayList<Pair<Float, Float>>(ringJson.length())
                for (k in 0 until ringJson.length()) {
                    val pt = ringJson.getJSONArray(k)
                    ring.add(Pair(pt.getDouble(0).toFloat(), pt.getDouble(1).toFloat()))
                }
                polys.add(ring)
            }
            result.add(CountryShape(iso, polys))
        }
        result
    } catch (_: Exception) {
        emptyList()
    }
}

// Algoritmo Ray-Casting per verificare se (lon, lat) cade dentro un poligono
private fun isPointInPolygon(lon: Float, lat: Float, ring: List<Pair<Float, Float>>): Boolean {
    var inside = false
    var j = ring.size - 1
    for (i in ring.indices) {
        val xi = ring[i].first
        val yi = ring[i].second
        val xj = ring[j].first
        val yj = ring[j].second

        val intersect = ((yi > lat) != (yj > lat)) &&
                (lon < (xj - xi) * (lat - yi) / ((yj - yi).takeIf { it != 0f } ?: 1e-7f) + xi)
        if (intersect) inside = !inside
        j = i
    }
    return inside
}

private fun findCountryAt(lat: Float, lon: Float, countries: List<CountryShape>): String? {
    for (country in countries) {
        for (ring in country.polygons) {
            if (isPointInPolygon(lon, lat, ring)) {
                return country.iso
            }
        }
    }
    return null
}

@Composable
fun WorldGlobeCanvas(
    countries: List<CountryShape>,
    paesiVisitati: Set<String>,
    cittaVisitate: List<Citta>,
    targetLocation: Pair<Double, Double>?,
    mappaCaloreAttiva: Boolean = false,
    votiPaesi: Map<String, Int?> = emptyMap(),
    onCountryClick: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var yaw by remember { mutableFloatStateOf(-0.22f) }
    var pitch by remember { mutableFloatStateOf(0.65f) }
    var zoom by remember { mutableFloatStateOf(1.0f) }

    val currentCountries by rememberUpdatedState(countries)
    val currentOnCountryClick by rememberUpdatedState(onCountryClick)

    LaunchedEffect(targetLocation) {
        targetLocation?.let { (lat, lon) ->
            yaw = -Math.toRadians(lon).toFloat()
            pitch = Math.toRadians(lat).toFloat().coerceIn(-1.35f, 1.35f)
            zoom = zoom.coerceAtLeast(1.4f)
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, gestureZoom, _ ->
                    zoom = (zoom * gestureZoom).coerceIn(0.75f, 4.5f)
                    val sensitivity = 0.0045f / zoom
                    yaw += pan.x * sensitivity
                    pitch = (pitch + pan.y * sensitivity).coerceIn(-1.45f, 1.45f)
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val radius = min(size.width, size.height) * 0.42f * zoom

                    // Coordinate normalizzate sulla sfera [-1, 1]
                    val x1 = (offset.x - cx) / radius
                    val y2 = -(offset.y - cy) / radius
                    val r2 = x1 * x1 + y2 * y2

                    // Se il tocco è dentro il cerchio del globo
                    if (r2 <= 1f) {
                        val z2 = sqrt(1f - r2)
                        val cosPitch = cos(pitch)
                        val sinPitch = sin(pitch)
                        val cosYaw = cos(yaw)
                        val sinYaw = sin(yaw)

                        // Rotazione inversa X (-pitch)
                        val y0 = y2 * cosPitch + z2 * sinPitch
                        val z1 = -y2 * sinPitch + z2 * cosPitch

                        // Rotazione inversa Y (-yaw)
                        val x0 = x1 * cosYaw - z1 * sinYaw
                        val z0 = x1 * sinYaw + z1 * cosYaw

                        val latDeg = Math.toDegrees(asin(y0.coerceIn(-1f, 1f)).toDouble()).toFloat()
                        val lonDeg = Math.toDegrees(atan2(x0, z0).toDouble()).toFloat()

                        findCountryAt(latDeg, lonDeg, currentCountries)?.let { iso ->
                            currentOnCountryClick(iso)
                        }
                    }
                }
            }
    ) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val radius = min(size.width, size.height) * 0.42f * zoom

        val cosYaw = cos(yaw)
        val sinYaw = sin(yaw)
        val cosPitch = cos(pitch)
        val sinPitch = sin(pitch)

        fun project(latDeg: Float, lonDeg: Float): Triple<Float, Float, Float> {
            val lat = Math.toRadians(latDeg.toDouble()).toFloat()
            val lon = Math.toRadians(lonDeg.toDouble()).toFloat()
            val cosLat = cos(lat)

            val x0 = cosLat * sin(lon)
            val y0 = sin(lat)
            val z0 = cosLat * cos(lon)

            val x1 = x0 * cosYaw + z0 * sinYaw
            val z1 = -x0 * sinYaw + z0 * cosYaw

            val y2 = y0 * cosPitch - z1 * sinPitch
            val z2 = y0 * sinPitch + z1 * cosPitch

            return Triple(cx + x1 * radius, cy - y2 * radius, z2)
        }

        // 1. Sfera Oceano
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF1E3A5F), Color(0xFF0A1628)),
                center = Offset(cx - radius * 0.25f, cy - radius * 0.25f),
                radius = radius * 1.25f
            ),
            radius = radius,
            center = Offset(cx, cy)
        )

        // 2. Reticolo meridiani e paralleli
        val gridColor = Color.White.copy(alpha = 0.07f)
        for (lat in -60..60 step 30) {
            var prev: Triple<Float, Float, Float>? = null
            for (lon in -180..180 step 5) {
                val curr = project(lat.toFloat(), lon.toFloat())
                if (prev != null && prev.third > 0f && curr.third > 0f) {
                    drawLine(gridColor, Offset(prev.first, prev.second), Offset(curr.first, curr.second), 1f)
                }
                prev = curr
            }
        }
        for (lon in -180 until 180 step 30) {
            var prev: Triple<Float, Float, Float>? = null
            for (lat in -90..90 step 5) {
                val curr = project(lat.toFloat(), lon.toFloat())
                if (prev != null && prev.third > 0f && curr.third > 0f) {
                    drawLine(gridColor, Offset(prev.first, prev.second), Offset(curr.first, curr.second), 1f)
                }
                prev = curr
            }
        }

        // 3. Poligoni dei paesi (Passata 1: riempimenti, Passata 2: confini)
        val unvisitedPaths = ArrayList<Path>()
        val visitedItems = ArrayList<Pair<Path, Color>>()

        for (country in countries) {
            val isVisited = country.iso in paesiVisitati
            val fillColor = if (isVisited) {
                if (mappaCaloreAttiva) {
                    colorePerVoto(votiPaesi[country.iso])
                } else {
                    Color(0xFF10B981)
                }
            } else {
                Color(0xFF1E293B)
            }

            for (ring in country.polygons) {
                val polyPath = Path()
                var started = false
                var visibleCount = 0
                for ((lon, lat) in ring) {
                    val (px, py, z) = project(lat, lon)
                    if (z > -0.05f) visibleCount++
                    if (!started) {
                        polyPath.moveTo(px, py)
                        started = true
                    } else {
                        polyPath.lineTo(px, py)
                    }
                }
                if (visibleCount > 1) {
                    polyPath.close()
                    if (isVisited) {
                        visitedItems.add(Pair(polyPath, fillColor))
                    } else {
                        unvisitedPaths.add(polyPath)
                    }
                }
            }
        }

        // Passata 1: disegna tutti i riempimenti
        for (polyPath in unvisitedPaths) {
            drawPath(polyPath, color = Color(0xFF1E293B))
        }
        for ((polyPath, fillColor) in visitedItems) {
            drawPath(polyPath, color = fillColor)
        }

        // Passata 2: disegna tutti i confini sopra i riempimenti
        val unvisitedStroke = Stroke(width = 1.1f, join = StrokeJoin.Round)
        val visitedStroke = Stroke(width = 1.5f, join = StrokeJoin.Round)

        for (polyPath in unvisitedPaths) {
            drawPath(polyPath, color = Color(0xFF475569), style = unvisitedStroke)
        }
        for ((polyPath, _) in visitedItems) {
            drawPath(
                polyPath,
                color = Color(0xFF0A1628).copy(alpha = 0.85f),
                style = visitedStroke
            )
        }

        // 4. Bordo esterno del globo
        drawCircle(
            color = Color(0xFF38BDF8).copy(alpha = 0.35f),
            radius = radius,
            center = Offset(cx, cy),
            style = Stroke(width = 2.5f)
        )

        // 5. Pin luminosi sulle città visitate
        for (citta in cittaVisitate) {
            val (px, py, z) = project(citta.latitudine.toFloat(), citta.longitudine.toFloat())
            if (z > 0.05f) {
                drawCircle(
                    color = Color(0xFFF59E0B).copy(alpha = 0.35f),
                    radius = 12f,
                    center = Offset(px, py)
                )
                drawCircle(
                    color = Color(0xFFFBBF24),
                    radius = 5f,
                    center = Offset(px, py)
                )
            }
        }
    }
}

private fun colorePerVoto(voto: Int?): Color {
    return when (voto) {
        1 -> Color(0xFFEF4444) // Rosso (1 stella)
        2 -> Color(0xFFF97316) // Arancione (2 stelle)
        3 -> Color(0xFFEAB308) // Giallo (3 stelle)
        4 -> Color(0xFF22C55E) // Verde chiaro (4 stelle)
        5 -> Color(0xFF10B981) // Smeraldo intenso (5 stelle)
        else -> Color(0xFF38BDF8) // Azzurro (visitato senza voto)
    }
}
