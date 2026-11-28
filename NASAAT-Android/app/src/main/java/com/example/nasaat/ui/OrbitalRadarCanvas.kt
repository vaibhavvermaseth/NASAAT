package com.example.nasaat.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.nasaat.data.Asteroid
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

data class AppPalette(
    val name: String,
    val bg: Color,
    val sidebar: Color,
    val card: Color,
    val border: Color,
    val text: Color,
    val muted: Color,
    val plotBg: Color,
    val grid: Color,
    val accent: Color,
    val threat: Color,
    val safe: Color,
    val sun: Color,
    val bgAst: Color,
    val bgHaz: Color,
)

enum class DistanceUnit(val label: String) {
    AU("AU"),
    METRIC("km"),
    LUNAR("LD"),
}

fun formatDistance(au: Double, unit: DistanceUnit, decimals: Int = 4): String = when (unit) {
    DistanceUnit.AU -> "%.${decimals}f AU".format(au)
    DistanceUnit.METRIC -> {
        val km = au * 149_597_870.7
        if (abs(km) >= 1_000_000.0) "%.2f M km".format(km / 1_000_000.0) else "%,.0f km".format(km)
    }
    DistanceUnit.LUNAR -> "%.1f LD".format(au / 0.002569555)
}

fun formatCoord(au: Double, unit: DistanceUnit): String = when (unit) {
    DistanceUnit.AU -> "%+.4f".format(au)
    DistanceUnit.METRIC -> "%+.1fM".format((au * 149_597_870.7) / 1_000_000.0)
    DistanceUnit.LUNAR -> "%+.0f".format(au / 0.002569555)
}

data class OrbitPoint(val x: Float, val y: Float)

data class LiveTelemetry(
    val xAu: Double,
    val yAu: Double,
    val rAu: Double,
    val earthDistAu: Double,
    val speedKps: Double,
)

fun currentDaysSinceJ2000(): Double {
    val jdNow = System.currentTimeMillis() / 86_400_000.0 + 2_440_587.5
    return jdNow - 2_451_545.0
}

fun solveKeplerPosition(
    a: Double,
    e: Double,
    wDeg: Double,
    oDeg: Double,
    iDeg: Double,
    meanAnomalyDeg: Double,
): DoubleArray {
    val aSafe = max(a, 0.1)
    val eSafe = e.coerceIn(0.0, 0.95)
    val mRad = ((meanAnomalyDeg % 360.0 + 360.0) % 360.0) * PI / 180.0

    var eccAnom = if (eSafe < 0.8) mRad else PI
    repeat(7) {
        val f = eccAnom - eSafe * sin(eccAnom) - mRad
        val fp = 1.0 - eSafe * cos(eccAnom)
        eccAnom -= f / max(fp, 1e-9)
    }

    val trueAnom = 2.0 * atan2(
        sqrt(1.0 + eSafe) * sin(eccAnom / 2.0),
        sqrt(1.0 - eSafe) * cos(eccAnom / 2.0),
    )
    val r = aSafe * (1.0 - eSafe * cos(eccAnom))
    val w = wDeg * PI / 180.0
    val o = oDeg * PI / 180.0
    val inc = iDeg * PI / 180.0
    val u = w + trueAnom

    val x = r * (cos(o) * cos(u) - sin(o) * sin(u) * cos(inc))
    val y = r * (sin(o) * cos(u) + cos(o) * sin(u) * cos(inc))
    val speed = 29.7847 * sqrt(max(2.0 / r - 1.0 / aSafe, 0.0))
    return doubleArrayOf(x, y, r, speed)
}

private fun computeOrbitPoints(
    a: Double,
    e: Double,
    wDeg: Double,
    oDeg: Double,
    iDeg: Double,
    steps: Int = 160,
): List<OrbitPoint> {
    val aSafe = max(a, 0.15)
    val eSafe = e.coerceIn(0.0, 0.94)
    val w = wDeg * PI / 180.0
    val o = oDeg * PI / 180.0
    val inc = iDeg * PI / 180.0
    return List(steps) { idx ->
        val nu = 2.0 * PI * idx / steps
        val r = (aSafe * (1.0 - eSafe * eSafe)) / (1.0 + eSafe * cos(nu))
        val u = w + nu
        val x = (r * (cos(o) * cos(u) - sin(o) * sin(u) * cos(inc))).toFloat()
        val y = (r * (sin(o) * cos(u) + cos(o) * sin(u) * cos(inc))).toFloat()
        OrbitPoint(x, y)
    }
}

@Composable
fun OrbitalRadarCanvas(
    bgAsteroids: List<Asteroid>,
    selected: Asteroid,
    semiMajorAxis: Double,
    eccentricity: Double,
    diameterKm: Double,
    isThreat: Boolean,
    animate: Boolean,
    realtimeMode: Boolean,
    unit: DistanceUnit,
    palette: AppPalette,
    modifier: Modifier = Modifier,
) {
    var daysElapsed by remember(realtimeMode) { mutableDoubleStateOf(0.0) }
    var userZoom by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    val baseDaysJ2000 = remember(selected, realtimeMode) { currentDaysSinceJ2000() }

    LaunchedEffect(animate, realtimeMode) {
        if (!animate) return@LaunchedEffect
        var lastNanos = 0L
        val daysPerSec = if (realtimeMode) (1.0 / 86_400.0) else 25.0
        while (true) {
            withFrameNanos { nanos ->
                if (lastNanos != 0L) {
                    val dt = (nanos - lastNanos) / 1_000_000_000.0
                    daysElapsed += dt * daysPerSec
                }
                lastNanos = nanos
            }
        }
    }

    val earthOrbit = remember { computeOrbitPoints(1.0, 0.0167086, 102.9373, 0.0, 0.0, 180) }
    val bgOrbits = remember(bgAsteroids, selected.name) {
        bgAsteroids.filter { it.name != selected.name }.map { ast ->
            ast to computeOrbitPoints(
                ast.semiMajorAxisAu,
                ast.eccentricity,
                ast.perihelionArgDeg,
                ast.ascNodeDeg,
                ast.inclinationDeg,
                110,
            )
        }
    }
    val targetOrbit = remember(selected, semiMajorAxis, eccentricity) {
        computeOrbitPoints(
            semiMajorAxis,
            eccentricity,
            selected.perihelionArgDeg,
            selected.ascNodeDeg,
            selected.inclinationDeg,
            180,
        )
    }

    val maxExtentAu = remember(bgOrbits, targetOrbit) {
        var m = 1.35f
        for ((_, pts) in bgOrbits) for (p in pts) m = max(m, max(abs(p.x), abs(p.y)))
        for (p in targetOrbit) m = max(m, max(abs(p.x), abs(p.y)))
        m * 1.12f
    }

    // Live Keplerian positions at baseDaysJ2000 + daysElapsed.
    val totalDays = baseDaysJ2000 + daysElapsed
    val earthMeanAnom = (357.52911 + 0.98560028 * totalDays) % 360.0
    val earthState = solveKeplerPosition(1.0, 0.0167086, 102.9373, 0.0, 0.0, earthMeanAnom)

    val selMeanAnom = (selected.meanAnomalyDeg + (360.0 / max(selected.orbitalPeriodDays, 1.0)) * totalDays) % 360.0
    val selState = solveKeplerPosition(
        semiMajorAxis,
        eccentricity,
        selected.perihelionArgDeg,
        selected.ascNodeDeg,
        selected.inclinationDeg,
        selMeanAnom,
    )
    val earthDistAu = hypot(selState[0] - earthState[0], selState[1] - earthState[1])
    val telemetry = LiveTelemetry(
        xAu = selState[0],
        yAu = selState[1],
        rAu = selState[2],
        earthDistAu = earthDistAu,
        speedKps = selState[3],
    )

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(palette.plotBg)
            .border(1.dp, palette.border, RoundedCornerShape(14.dp))
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    userZoom = (userZoom * zoom).coerceIn(0.5f, 25.0f)
                    panOffset += pan
                }
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val halfMin = (minOf(size.width, size.height) / 2f) * userZoom
            val scale = halfMin / maxExtentAu
            val cx = size.width / 2f + panOffset.x
            val cy = size.height / 2f + panOffset.y

            fun toScreen(x: Double, y: Double): Offset =
                Offset(cx + x.toFloat() * scale, cy - y.toFloat() * scale)

            // Radar grid rings & crosshairs.
            drawLine(palette.grid, Offset(0f, cy), Offset(size.width, cy), strokeWidth = 1f)
            drawLine(palette.grid, Offset(cx, 0f), Offset(cx, size.height), strokeWidth = 1f)
            for (au in 1..4) {
                drawCircle(palette.grid, radius = au * scale, center = Offset(cx, cy), style = Stroke(width = 1f))
            }

            // Background 10 asteroids.
            for ((ast, pts) in bgOrbits) {
                val path = Path().apply {
                    pts.forEachIndexed { idx, p ->
                        val s = Offset(cx + p.x * scale, cy - p.y * scale)
                        if (idx == 0) moveTo(s.x, s.y) else lineTo(s.x, s.y)
                    }
                    close()
                }
                drawPath(path, palette.muted.copy(alpha = 0.25f), style = Stroke(width = 1.2f))

                val bMean = (ast.meanAnomalyDeg + (360.0 / max(ast.orbitalPeriodDays, 1.0)) * totalDays) % 360.0
                val bState = solveKeplerPosition(
                    ast.semiMajorAxisAu, ast.eccentricity, ast.perihelionArgDeg, ast.ascNodeDeg, ast.inclinationDeg, bMean
                )
                val pos = toScreen(bState[0], bState[1])
                drawCircle(if (ast.isHazardous) palette.bgHaz else palette.bgAst, radius = 4.5f, center = pos)
            }

            // Earth 1 AU dashed orbit & marker.
            val earthPath = Path().apply {
                earthOrbit.forEachIndexed { idx, p ->
                    val s = Offset(cx + p.x * scale, cy - p.y * scale)
                    if (idx == 0) moveTo(s.x, s.y) else lineTo(s.x, s.y)
                }
                close()
            }
            drawPath(
                earthPath,
                palette.accent,
                style = Stroke(width = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)),
            )
            val earthPos = toScreen(earthState[0], earthState[1])
            drawCircle(palette.text, radius = 8.5f, center = earthPos)
            drawCircle(palette.accent, radius = 6.5f, center = earthPos)

            // Selected target orbit & marker.
            val orbitColor = if (isThreat) palette.threat else palette.safe
            val targetPath = Path().apply {
                targetOrbit.forEachIndexed { idx, p ->
                    val s = Offset(cx + p.x * scale, cy - p.y * scale)
                    if (idx == 0) moveTo(s.x, s.y) else lineTo(s.x, s.y)
                }
                close()
            }
            drawPath(targetPath, orbitColor, style = Stroke(width = 3.5f))

            val tPos = toScreen(selState[0], selState[1])
            val markerRadius = (7f + diameterKm.toFloat() * 2.5f).coerceIn(7f, 18f)
            drawCircle(palette.text, radius = markerRadius + 2f, center = tPos)
            drawCircle(orbitColor, radius = markerRadius, center = tPos)

            // Sun at center.
            drawCircle(palette.sun.copy(alpha = 0.3f), radius = 20f, center = Offset(cx, cy))
            drawCircle(palette.sun, radius = 12f, center = Offset(cx, cy))
        }

        // Top-left live coordinates & telemetry HUD (always visible!).
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
                .background(palette.card.copy(alpha = 0.88f), RoundedCornerShape(8.dp))
                .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            Text(
                text = "Coords (${unit.label}): (${formatCoord(telemetry.xAu, unit)}, ${formatCoord(telemetry.yAu, unit)})",
                color = palette.text,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Earth Dist: ${formatDistance(telemetry.earthDistAu, unit)} • Speed: %.2f km/s".format(telemetry.speedKps),
                color = palette.accent,
                fontSize = 11.sp,
            )
            Text(
                text = "Sun Dist: ${formatDistance(telemetry.rAu, unit)} • Zoom: %.1fx".format(userZoom),
                color = palette.muted,
                fontSize = 10.sp,
            )
        }

        // Bottom-left Reset View pill.
        Text(
            text = "↺ Reset",
            color = palette.accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(palette.card.copy(alpha = 0.88f))
                .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                .clickable {
                    userZoom = 1f
                    panOffset = Offset.Zero
                    daysElapsed = 0.0
                }
                .padding(horizontal = 10.dp, vertical = 5.dp),
        )

        // Bottom-right compact Legend.
        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp)
                .background(palette.card.copy(alpha = 0.88f), RoundedCornerShape(8.dp))
                .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LegendDot("Sun", palette.sun, palette.text)
            LegendDot("Earth", palette.accent, palette.text)
            LegendDot("Target", if (isThreat) palette.threat else palette.safe, palette.text)
            LegendDot("Other", palette.bgAst, palette.text)
        }
    }
}

@Composable
private fun LegendDot(label: String, dotColor: Color, textColor: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(dotColor))
        Spacer(modifier = Modifier.width(4.dp))
        Text(label, fontSize = 10.sp, color = textColor)
    }
}
