package com.example.worldglobe3d

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.widget.RemoteViews
import com.example.worldglobe3d.data.local.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.util.Locale
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

class TravelWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            aggiornaSingoloWidget(context, appWidgetManager, appWidgetId)
        }
    }

    companion object {
        private data class CountryPolygons(
            val iso: String,
            val polygons: List<FloatArray>
        )

        @Volatile
        private var cachedCountries: List<CountryPolygons>? = null

        fun aggiornaTuttiIWidget(context: Context) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val componentName = ComponentName(context, TravelWidgetProvider::class.java)
            val ids = appWidgetManager.getAppWidgetIds(componentName)
            for (id in ids) {
                aggiornaSingoloWidget(context, appWidgetManager, id)
            }
        }

        private fun aggiornaSingoloWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val dao = AppDatabase.getDatabase(context).travelDao()
                    val statsContinenti = dao.getStatistichePerContinente()
                    val totalePaesi = statsContinenti.sumOf { it.totale }
                    val paesiVisitati = statsContinenti.sumOf { it.visitati }
                    val numCitta = dao.osservaCittaVisitate().first().size
                    val codiciVisitati = dao.osservaCodiciPaesiVisitati()
                        .first()
                        .map { it.trim().uppercase(Locale.ROOT) }
                        .toSet()

                    val percentuale = if (totalePaesi > 0) {
                        (paesiVisitati.toFloat() / totalePaesi) * 100f
                    } else 0f

                    val views = RemoteViews(context.packageName, R.layout.widget_travel_stats)
                    views.setImageViewBitmap(
                        R.id.iv_widget_globe,
                        creaBitmapGlobo3D(
                            context = context,
                            size = 360,
                            visitedIsoCodes = codiciVisitati
                        )
                    )
                    views.setTextViewText(R.id.tv_widget_paesi, paesiVisitati.toString())
                    views.setTextViewText(R.id.tv_widget_citta, numCitta.toString())
                    views.setTextViewText(
                        R.id.tv_widget_mondo,
                        String.format(Locale.getDefault(), "%.1f%%", percentuale)
                    )

                    val intent = Intent(context, MainActivity::class.java)
                    val pendingIntent = PendingIntent.getActivity(
                        context,
                        0,
                        intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)

                    appWidgetManager.updateAppWidget(appWidgetId, views)
                } catch (_: Exception) {
                }
            }
        }

        private fun loadCountries(context: Context): List<CountryPolygons> {
            cachedCountries?.let { return it }
            return synchronized(this) {
                cachedCountries?.let { return it }
                val jsonString = context.assets.open("countries.json")
                    .bufferedReader()
                    .use { it.readText() }

                val rootArray = JSONArray(jsonString)
                val result = ArrayList<CountryPolygons>(rootArray.length())

                for (i in 0 until rootArray.length()) {
                    val countryObj = rootArray.getJSONObject(i)
                    val iso = countryObj.optString("iso", "").trim().uppercase(Locale.ROOT)
                    val polysArray = countryObj.optJSONArray("polys") ?: continue
                    val polyList = ArrayList<FloatArray>(polysArray.length())

                    for (p in 0 until polysArray.length()) {
                        val ring = polysArray.getJSONArray(p)
                        val coords = FloatArray(ring.length() * 2)
                        for (pt in 0 until ring.length()) {
                            val pair = ring.getJSONArray(pt)
                            coords[pt * 2] = pair.getDouble(0).toFloat()
                            coords[pt * 2 + 1] = pair.getDouble(1).toFloat()
                        }
                        if (coords.size >= 6) {
                            polyList.add(coords)
                        }
                    }
                    result.add(CountryPolygons(iso = iso, polygons = polyList))
                }

                cachedCountries = result
                result
            }
        }

        private fun creaBitmapGlobo3D(
            context: Context,
            size: Int,
            visitedIsoCodes: Set<String>
        ): Bitmap {
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val cx = size / 2f
            val cy = size / 2f
            val radius = size * 0.42f

            // 1. Alone atmosferico esterno
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx, cy, radius * 1.18f,
                    intArrayOf(Color.argb(90, 56, 189, 248), Color.TRANSPARENT),
                    floatArrayOf(0.75f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawCircle(cx, cy, radius * 1.18f, glowPaint)

            // 2. Sfera oceano con ombreggiatura 3D
            val spherePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx - radius * 0.3f, cy - radius * 0.3f, radius * 1.35f,
                    intArrayOf(
                        Color.parseColor("#1D4ED8"),
                        Color.parseColor("#0F294A"),
                        Color.parseColor("#060D1A")
                    ),
                    floatArrayOf(0f, 0.6f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawCircle(cx, cy, radius, spherePaint)

            canvas.save()
            val sphereClip = Path().apply {
                addCircle(cx, cy, radius, Path.Direction.CW)
            }
            canvas.clipPath(sphereClip)

            val tilt = Math.toRadians(22.0)
            val cosTilt = cos(tilt)
            val sinTilt = sin(tilt)
            val centerLon = 10.0

            fun project(latDeg: Double, lonDeg: Double): FloatArray? {
                val lat = Math.toRadians(latDeg)
                val lon = Math.toRadians(lonDeg - centerLon)
                val cosLat = cos(lat)
                val x = cosLat * sin(lon)
                val y0 = sin(lat)
                val z0 = cosLat * cos(lon)
                val y = y0 * cosTilt - z0 * sinTilt
                val z = y0 * sinTilt + z0 * cosTilt
                if (z < 0.0) return null
                return floatArrayOf(
                    (cx + x * radius).toFloat(),
                    (cy - y * radius).toFloat()
                )
            }

            // 3. Reticolo 3D di meridiani e paralleli
            val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(48, 56, 189, 248)
                style = Paint.Style.STROKE
                strokeWidth = 1.4f
            }

            for (lat in -60..60 step 30) {
                val path = Path()
                var started = false
                for (lon in -180..180 step 5) {
                    val pt = project(lat.toDouble(), lon.toDouble())
                    if (pt != null) {
                        if (!started) {
                            path.moveTo(pt[0], pt[1])
                            started = true
                        } else {
                            path.lineTo(pt[0], pt[1])
                        }
                    } else {
                        started = false
                    }
                }
                canvas.drawPath(path, gridPaint)
            }

            for (lon in -150..180 step 30) {
                val path = Path()
                var started = false
                for (lat in -90..90 step 5) {
                    val pt = project(lat.toDouble(), lon.toDouble())
                    if (pt != null) {
                        if (!started) {
                            path.moveTo(pt[0], pt[1])
                            started = true
                        } else {
                            path.lineTo(pt[0], pt[1])
                        }
                    } else {
                        started = false
                    }
                }
                canvas.drawPath(path, gridPaint)
            }

            // 4. Continenti e Paesi
            val landFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1E3A5F")
                style = Paint.Style.FILL
            }
            val visitedFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#10B981")
                style = Paint.Style.FILL
            }
            val landStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(140, 125, 211, 252)
                style = Paint.Style.STROKE
                strokeWidth = 0.9f
            }

            val countries = try {
                loadCountries(context)
            } catch (_: Exception) {
                emptyList()
            }

            val countryPath = Path()
            for (country in countries) {
                val isVisited = visitedIsoCodes.contains(country.iso)
                val fillPaint = if (isVisited) visitedFillPaint else landFillPaint

                for (coords in country.polygons) {
                    val numPoints = coords.size / 2
                    var hasVisiblePoint = false

                    for (i in 0 until numPoints) {
                        val lon = Math.toRadians(coords[i * 2].toDouble() - centerLon)
                        val lat = Math.toRadians(coords[i * 2 + 1].toDouble())
                        val y0 = sin(lat)
                        val z0 = cos(lat) * cos(lon)
                        val z = y0 * sinTilt + z0 * cosTilt
                        if (z >= 0.0) {
                            hasVisiblePoint = true
                            break
                        }
                    }
                    if (!hasVisiblePoint) continue

                    countryPath.reset()
                    for (i in 0 until numPoints) {
                        val lon = Math.toRadians(coords[i * 2].toDouble() - centerLon)
                        val lat = Math.toRadians(coords[i * 2 + 1].toDouble())
                        val cosLat = cos(lat)
                        var x = cosLat * sin(lon)
                        val y0 = sin(lat)
                        val z0 = cosLat * cos(lon)
                        var y = y0 * cosTilt - z0 * sinTilt
                        val z = y0 * sinTilt + z0 * cosTilt

                        if (z < 0.0) {
                            val d = hypot(x, y)
                            if (d > 1e-6) {
                                x /= d
                                y /= d
                            }
                        }

                        val px = (cx + x * radius).toFloat()
                        val py = (cy - y * radius).toFloat()
                        if (i == 0) countryPath.moveTo(px, py) else countryPath.lineTo(px, py)
                    }
                    countryPath.close()

                    canvas.drawPath(countryPath, fillPaint)
                    canvas.drawPath(countryPath, landStrokePaint)
                }
            }

            canvas.restore()

            // 5. Bordo luminoso della sfera
            val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(140, 56, 189, 248)
                style = Paint.Style.STROKE
                strokeWidth = 2.2f
            }
            canvas.drawCircle(cx, cy, radius, rimPaint)

            return bitmap
        }
    }
}