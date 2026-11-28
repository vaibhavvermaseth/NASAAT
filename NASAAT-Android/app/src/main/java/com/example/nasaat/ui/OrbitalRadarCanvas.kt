package com.example.nasaat.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.nasaat.data.Asteroid
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

private data class OrbitPoint(val x: Float, val y: Float)

private fun computeOrbitPoints(
    semiMajorAxis: Double,
    eccentricity: Double,
    orientationDeg: Double,
    steps: Int = 140,
): List<OrbitPoint> {
    val a = max(semiMajorAxis, 0.15)
    val e = eccentricity.coerceIn(0.0, 0.94)
    val rot = orientationDeg * PI / 180.0
    return List(steps) { i ->
        val theta = 2.0 * PI * i / steps
        val r = (a * (1.0 - e * e)) / (1.0 + e * cos(theta))
        val x = (r * cos(theta + rot)).toFloat()
        val y = (r * sin(theta + rot)).toFloat()
        OrbitPoint(x, y)
    }
}

@Composable
fun OrbitalRadarCanvas(
    bgAsteroids: List<Asteroid>,
    selectedName: String,
    semiMajorAxis: Double,
    eccentricity: Double,
    orientationDeg: Double,
    diameterKm: Double,
    isThreat: Boolean,
    animate: Boolean,
    modifier: Modifier = Modifier,
) {
    var simPhase by remember { mutableFloatStateOf(0f) }
    var userZoom by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(animate) {
        if (!animate) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                if (lastNanos != 0L) {
                    val dt = (nanos - lastNanos) / 1_000_000_000f
                    simPhase += dt * 0.65f
                }
                lastNanos = nanos
            }
        }
    }

    val earthOrbit = remember { computeOrbitPoints(1.0, 0.0167, 0.0, 140) }
    val bgOrbits = remember(bgAsteroids, selectedName) {
        bgAsteroids.filter { it.name != selectedName }.map { ast ->
            val rot = ast.perihelionArgDeg + ast.ascNodeDeg
            Triple(
                ast,
                computeOrbitPoints(ast.semiMajorAxisAu, ast.eccentricity, rot, 100),
                (1.0 / max(ast.semiMajorAxisAu, 0.3).pow(1.5)).coerceIn(0.3, 3.0).toFloat(),
            )
        }
    }
    val targetOrbit = remember(semiMajorAxis, eccentricity, orientationDeg) {
        computeOrbitPoints(semiMajorAxis, eccentricity, orientationDeg, 140)
    }
    val targetSpeed = (1.0 / max(semiMajorAxis, 0.3).pow(1.5)).coerceIn(0.3, 3.0).toFloat()

    // Compute max orbital extent in AU so everything fits cleanly.
    val maxExtentAu = remember(bgOrbits, targetOrbit) {
        var m = 1.35f
        for ((_, pts, _) in bgOrbits) {
            for (p in pts) m = max(m, max(abs(p.x), abs(p.y)))
        }
        for (p in targetOrbit) m = max(m, max(abs(p.x), abs(p.y)))
        m * 1.12f
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF0B1120))
            .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(14.dp))
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    userZoom = (userZoom * zoom).coerceIn(0.5f, 4.0f)
                    panOffset += pan
                }
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val halfMin = (minOf(size.width, size.height) / 2f) * userZoom
            val scale = halfMin / maxExtentAu
            val cx = size.width / 2f + panOffset.x
            val cy = size.height / 2f + panOffset.y

            fun toScreen(p: OrbitPoint): Offset = Offset(cx + p.x * scale, cy - p.y * scale)

            // Radar grid rings (1 AU, 2 AU, ...) and crosshairs.
            val ringColor = Color(0xFF1E293B)
            drawLine(ringColor, Offset(0f, cy), Offset(size.width, cy), strokeWidth = 1f)
            drawLine(ringColor, Offset(cx, 0f), Offset(cx, size.height), strokeWidth = 1f)
            for (au in 1..4) {
                drawCircle(
                    color = ringColor,
                    radius = au * scale,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1f),
                )
            }

            // Background 10 asteroids: subtle orbits + moving markers.
            for ((ast, pts, speed) in bgOrbits) {
                val path = Path().apply {
                    pts.forEachIndexed { idx, p ->
                        val s = toScreen(p)
                        if (idx == 0) moveTo(s.x, s.y) else lineTo(s.x, s.y)
                    }
                    close()
                }
                drawPath(path, Color(0x3894A3B8), style = Stroke(width = 1.2f))

                val idx = (((simPhase * speed * 25f) + ast.meanAnomalyDeg.toFloat()).toInt() % pts.size + pts.size) % pts.size
                val pos = toScreen(pts[idx])
                val dotColor = if (ast.isHazardous) Color(0xFFFB7185) else Color(0xFF94A3B8)
                drawCircle(dotColor, radius = 4.5f, center = pos)
            }

            // Earth 1 AU dashed orbit & marker.
            val earthPath = Path().apply {
                earthOrbit.forEachIndexed { idx, p ->
                    val s = toScreen(p)
                    if (idx == 0) moveTo(s.x, s.y) else lineTo(s.x, s.y)
                }
                close()
            }
            drawPath(
                earthPath,
                Color(0xFF38BDF8),
                style = Stroke(
                    width = 2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f),
                ),
            )
            val earthIdx = ((simPhase * 25f).toInt() % earthOrbit.size + earthOrbit.size) % earthOrbit.size
            val earthPos = toScreen(earthOrbit[earthIdx])
            drawCircle(Color.White, radius = 8.5f, center = earthPos)
            drawCircle(Color(0xFF38BDF8), radius = 6.5f, center = earthPos)

            // Selected target asteroid orbit & marker.
            val orbitColor = if (isThreat) Color(0xFFFF4B5C) else Color(0xFF22D3EE)
            val astColor = if (isThreat) Color(0xFFFF2E4C) else Color(0xFF34D399)
            val targetPath = Path().apply {
                targetOrbit.forEachIndexed { idx, p ->
                    val s = toScreen(p)
                    if (idx == 0) moveTo(s.x, s.y) else lineTo(s.x, s.y)
                }
                close()
            }
            drawPath(targetPath, orbitColor, style = Stroke(width = 3.5f))

            val tIdx = ((simPhase * targetSpeed * 25f).toInt() % targetOrbit.size + targetOrbit.size) % targetOrbit.size
            val tPos = toScreen(targetOrbit[tIdx])
            val markerRadius = (7f + diameterKm.toFloat() * 2.5f).coerceIn(7f, 18f)
            drawCircle(Color.White, radius = markerRadius + 2f, center = tPos)
            drawCircle(astColor, radius = markerRadius, center = tPos)

            // Sun at center.
            drawCircle(Color(0x44FBBF24), radius = 20f, center = Offset(cx, cy))
            drawCircle(Color(0xFFFBBF24), radius = 12f, center = Offset(cx, cy))
        }

        Text(
            text = "Pinch to zoom • Drag to pan",
            color = Color(0xFF64748B),
            fontSize = 11.sp,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(10.dp),
        )
    }
}
