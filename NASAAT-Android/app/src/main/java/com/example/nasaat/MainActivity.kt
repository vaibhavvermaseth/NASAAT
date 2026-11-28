package com.example.nasaat

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.nasaat.data.Asteroid
import com.example.nasaat.data.AsteroidRepository
import com.example.nasaat.data.ThreatClassifier
import com.example.nasaat.data.ThreatPrediction
import com.example.nasaat.ui.AppPalette
import com.example.nasaat.ui.DistanceUnit
import com.example.nasaat.ui.OrbitalRadarCanvas
import com.example.nasaat.ui.formatDistance
import kotlin.math.roundToInt

private val APP_PALETTES = listOf(
    AppPalette(
        name = "Deep Space",
        bg = Color(0xFF060913),
        sidebar = Color(0xFF0C1222),
        card = Color(0xFF0F172A),
        border = Color(0xFF1E293B),
        text = Color(0xFFE2E8F0),
        muted = Color(0xFF94A3B8),
        plotBg = Color(0xFF0B1120),
        grid = Color(0xFF1E293B),
        accent = Color(0xFF38BDF8),
        threat = Color(0xFFFF4B5C),
        safe = Color(0xFF34D399),
        sun = Color(0xFFFBBF24),
        bgAst = Color(0xFF94A3B8),
        bgHaz = Color(0xFFFB7185),
    ),
    AppPalette(
        name = "Daylight Lab",
        bg = Color(0xFFF8FAFC),
        sidebar = Color(0xFFEEF2F6),
        card = Color(0xFFFFFFFF),
        border = Color(0xFFCBD5E1),
        text = Color(0xFF0F172A),
        muted = Color(0xFF475569),
        plotBg = Color(0xFFFFFFFF),
        grid = Color(0xFFE2E8F0),
        accent = Color(0xFF0284C7),
        threat = Color(0xFFDC2626),
        safe = Color(0xFF059669),
        sun = Color(0xFFD97706),
        bgAst = Color(0xFF64748B),
        bgHaz = Color(0xFFE11D48),
    ),
    AppPalette(
        name = "Colorblind-Safe",
        bg = Color(0xFF0B1120),
        sidebar = Color(0xFF111827),
        card = Color(0xFF1E293B),
        border = Color(0xFF334155),
        text = Color(0xFFF8FAFC),
        muted = Color(0xFFCBD5E1),
        plotBg = Color(0xFF0F172A),
        grid = Color(0xFF334155),
        accent = Color(0xFF56B4E9),
        threat = Color(0xFFD55E00),
        safe = Color(0xFF009E73),
        sun = Color(0xFFF0E442),
        bgAst = Color(0xFF999999),
        bgHaz = Color(0xFFE69F00),
    ),
    AppPalette(
        name = "Amber Observatory",
        bg = Color(0xFF120D08),
        sidebar = Color(0xFF1A120B),
        card = Color(0xFF231910),
        border = Color(0xFF422F1D),
        text = Color(0xFFFEF3C7),
        muted = Color(0xFFD6B98C),
        plotBg = Color(0xFF17100A),
        grid = Color(0xFF332417),
        accent = Color(0xFFF59E0B),
        threat = Color(0xFFEF4444),
        safe = Color(0xFF10B981),
        sun = Color(0xFFFDE047),
        bgAst = Color(0xFFA8A29E),
        bgHaz = Color(0xFFFB923C),
    ),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            var paletteIdx by remember { mutableIntStateOf(0) }
            val palette = APP_PALETTES[paletteIdx]
            val scheme = if (palette.name == "Daylight Lab") {
                lightColorScheme(
                    background = palette.bg,
                    surface = palette.card,
                    primary = palette.accent,
                    onBackground = palette.text,
                    onSurface = palette.text,
                )
            } else {
                darkColorScheme(
                    background = palette.bg,
                    surface = palette.card,
                    primary = palette.accent,
                    onBackground = palette.text,
                    onSurface = palette.text,
                )
            }
            MaterialTheme(colorScheme = scheme) {
                NasaatApp(
                    palette = palette,
                    onCyclePalette = { paletteIdx = (paletteIdx + 1) % APP_PALETTES.size },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NasaatApp(palette: AppPalette, onCyclePalette: () -> Unit) {
    val context = LocalContext.current
    val asteroids = remember { AsteroidRepository.loadAsteroids(context) }
    val classifier = remember { ThreatClassifier(context) }

    if (asteroids.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize().background(palette.bg),
            contentAlignment = Alignment.Center,
        ) {
            Text("No asteroids found in assets/asteroids.csv", color = palette.threat)
        }
        return
    }

    var selected by remember { mutableStateOf(asteroids.first()) }
    var dropdownExpanded by remember { mutableStateOf(false) }
    var animate by remember { mutableStateOf(true) }
    var realtimeMode by remember { mutableStateOf(false) }
    var fullscreen by remember { mutableStateOf(false) }
    var showWhatIfSheet by remember { mutableStateOf(false) }
    var showHelpDialog by remember { mutableStateOf(false) }
    var unit by remember { mutableStateOf(DistanceUnit.AU) }

    var diameter by remember(selected) { mutableDoubleStateOf(selected.diameterAvgKm.coerceIn(0.01, 5.0)) }
    var velocity by remember(selected) { mutableDoubleStateOf(selected.relativeVelocityKps.coerceIn(1.0, 50.0)) }
    var missDist by remember(selected) { mutableDoubleStateOf(selected.missDistanceAu.coerceIn(0.001, 0.5)) }
    var moid by remember(selected) { mutableDoubleStateOf(selected.moidAu.coerceIn(0.001, 0.5)) }
    var semiMajor by remember(selected) { mutableDoubleStateOf(selected.semiMajorAxisAu.coerceIn(0.5, 4.0)) }
    var eccentricity by remember(selected) { mutableDoubleStateOf(selected.eccentricity.coerceIn(0.0, 0.9)) }

    val prediction = remember(selected, diameter, velocity, missDist, moid, semiMajor, eccentricity) {
        classifier.predict(
            absoluteMagnitudeH = selected.absoluteMagnitudeH,
            diameterAvgKm = diameter,
            relativeVelocityKps = velocity,
            missDistanceAu = missDist,
            moidAu = moid,
            semiMajorAxisAu = semiMajor,
            eccentricity = eccentricity,
            inclinationDeg = selected.inclinationDeg,
        )
    }

    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    Scaffold(
        containerColor = palette.bg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = palette.sidebar,
                    titleContentColor = palette.text,
                ),
                title = {
                    Column {
                        Text("☄️ NASAAT", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text(palette.name, fontSize = 10.sp, color = palette.muted)
                    }
                },
                actions = {
                    OutlinedButton(
                        onClick = {
                            unit = DistanceUnit.entries[(unit.ordinal + 1) % DistanceUnit.entries.size]
                        },
                        modifier = Modifier.padding(end = 4.dp),
                    ) {
                        Text(unit.label, fontSize = 11.sp, color = palette.accent)
                    }
                    OutlinedButton(
                        onClick = onCyclePalette,
                        modifier = Modifier.padding(end = 4.dp),
                    ) {
                        Text("🎨", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { showHelpDialog = true },
                        modifier = Modifier.padding(end = 4.dp),
                    ) {
                        Text("?", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = palette.accent)
                    }
                    Button(
                        onClick = { fullscreen = !fullscreen },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.card),
                        modifier = Modifier.padding(end = 6.dp),
                    ) {
                        Text(if (fullscreen) "Exit" else "⛶", fontSize = 12.sp, color = palette.text)
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showWhatIfSheet = true },
                containerColor = palette.accent,
                contentColor = palette.bg,
            ) {
                Text("⚙ What-If", fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 14.dp))
            }
        },
    ) { innerPadding ->
        val contentModifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
            .padding(10.dp)

        if (fullscreen) {
            Column(modifier = contentModifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RadarControlBar(
                    animate = animate,
                    onAnimateChange = { animate = it },
                    realtime = realtimeMode,
                    onRealtimeChange = { realtimeMode = it },
                    palette = palette,
                )
                OrbitalRadarCanvas(
                    bgAsteroids = asteroids.take(10),
                    selected = selected,
                    semiMajorAxis = semiMajor,
                    eccentricity = eccentricity,
                    diameterKm = diameter,
                    isThreat = prediction.isHazardous,
                    animate = animate,
                    realtimeMode = realtimeMode,
                    unit = unit,
                    palette = palette,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
            }
        } else if (isLandscape) {
            // Landscape: spacious 2-pane layout (Radar left, Controls & Telemetry right).
            Row(modifier = contentModifier, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(modifier = Modifier.weight(1.35f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    RadarControlBar(
                        animate = animate,
                        onAnimateChange = { animate = it },
                        realtime = realtimeMode,
                        onRealtimeChange = { realtimeMode = it },
                        palette = palette,
                    )
                    OrbitalRadarCanvas(
                        bgAsteroids = asteroids.take(10),
                        selected = selected,
                        semiMajorAxis = semiMajor,
                        eccentricity = eccentricity,
                        diameterKm = diameter,
                        isThreat = prediction.isHazardous,
                        animate = animate,
                        realtimeMode = realtimeMode,
                        unit = unit,
                        palette = palette,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AsteroidDropdown(asteroids, selected, dropdownExpanded, { dropdownExpanded = it }) { selected = it }
                    KpiGrid(prediction, selected, missDist, unit, palette)
                    FeatureImportanceCard(prediction, palette)
                    Spacer(modifier = Modifier.height(60.dp))
                }
            }
        } else {
            // Portrait: clean vertical flow with non-crowded spacing.
            Column(
                modifier = contentModifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AsteroidDropdown(asteroids, selected, dropdownExpanded, { dropdownExpanded = it }) { selected = it }
                KpiGrid(prediction, selected, missDist, unit, palette)
                RadarControlBar(
                    animate = animate,
                    onAnimateChange = { animate = it },
                    realtime = realtimeMode,
                    onRealtimeChange = { realtimeMode = it },
                    palette = palette,
                )
                OrbitalRadarCanvas(
                    bgAsteroids = asteroids.take(10),
                    selected = selected,
                    semiMajorAxis = semiMajor,
                    eccentricity = eccentricity,
                    diameterKm = diameter,
                    isThreat = prediction.isHazardous,
                    animate = animate,
                    realtimeMode = realtimeMode,
                    unit = unit,
                    palette = palette,
                    modifier = Modifier.fillMaxWidth().height(340.dp),
                )
                FeatureImportanceCard(prediction, palette)
                Spacer(modifier = Modifier.height(64.dp))
            }
        }
    }

    if (showWhatIfSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showWhatIfSheet = false },
            sheetState = sheetState,
            containerColor = palette.sidebar,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("What-If Simulator", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = palette.text)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = {
                                diameter = selected.diameterAvgKm.coerceIn(0.01, 5.0)
                                velocity = selected.relativeVelocityKps.coerceIn(1.0, 50.0)
                                missDist = selected.missDistanceAu.coerceIn(0.001, 0.5)
                                moid = selected.moidAu.coerceIn(0.001, 0.5)
                                semiMajor = selected.semiMajorAxisAu.coerceIn(0.5, 4.0)
                                eccentricity = selected.eccentricity.coerceIn(0.0, 0.9)
                            },
                        ) {
                            Text("↺ Reset", color = palette.accent, fontWeight = FontWeight.SemiBold)
                        }
                        Text(
                            text = if (prediction.isHazardous) "⚠️ HAZARDOUS (${(prediction.probability * 100).roundToInt()}%)"
                            else "✅ SAFE (${(prediction.probability * 100).roundToInt()}%)",
                            color = if (prediction.isHazardous) palette.threat else palette.safe,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                WhatIfSlider("Avg Diameter (km)", diameter, 0.01..5.0, palette) { diameter = it }
                WhatIfSlider("Velocity (km/s)", velocity, 1.0..50.0, palette) { velocity = it }
                WhatIfSlider("Miss Distance (${unit.label})", missDist, 0.001..0.5, palette, displayText = formatDistance(missDist, unit, 3)) { missDist = it }
                WhatIfSlider("MOID (${unit.label})", moid, 0.001..0.5, palette, displayText = formatDistance(moid, unit, 3)) { moid = it }
                WhatIfSlider("Semi-Major Axis (${unit.label})", semiMajor, 0.5..4.0, palette, displayText = formatDistance(semiMajor, unit, 2)) { semiMajor = it }
                WhatIfSlider("Eccentricity", eccentricity, 0.0..0.9, palette) { eccentricity = it }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    if (showHelpDialog) {
        GlossaryDialog(palette = palette, threshold = prediction.threshold) { showHelpDialog = false }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AsteroidDropdown(
    asteroids: List<Asteroid>,
    selected: Asteroid,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSelect: (Asteroid) -> Unit,
) {
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = onExpandedChange) {
        OutlinedTextField(
            value = selected.name,
            onValueChange = {},
            readOnly = true,
            label = { Text("Target Asteroid") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { onExpandedChange(false) }) {
            asteroids.forEach { ast ->
                DropdownMenuItem(
                    text = { Text(ast.name) },
                    onClick = {
                        onSelect(ast)
                        onExpandedChange(false)
                    },
                )
            }
        }
    }
}

@Composable
private fun RadarControlBar(
    animate: Boolean,
    onAnimateChange: (Boolean) -> Unit,
    realtime: Boolean,
    onRealtimeChange: (Boolean) -> Unit,
    palette: AppPalette,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.card, RoundedCornerShape(10.dp))
            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("⏱️ 1:1 Real-Time", fontSize = 12.sp, color = palette.text)
            Switch(checked = realtime, onCheckedChange = onRealtimeChange)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Animate", fontSize = 12.sp, color = palette.text)
            Switch(checked = animate, onCheckedChange = onAnimateChange)
        }
    }
}

@Composable
private fun KpiGrid(
    prediction: ThreatPrediction,
    selected: Asteroid,
    missDistAu: Double,
    unit: DistanceUnit,
    palette: AppPalette,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KpiCard(
                title = "ML Verdict",
                value = if (prediction.isHazardous) "⚠️ HAZARDOUS" else "✅ SAFE",
                accent = if (prediction.isHazardous) palette.threat else palette.safe,
                palette = palette,
                modifier = Modifier.weight(1f),
            )
            KpiCard(
                title = "Threat Prob",
                value = "${(prediction.probability * 100).roundToInt()}% (>${(prediction.threshold * 100).roundToInt()}%)",
                accent = palette.accent,
                palette = palette,
                modifier = Modifier.weight(1f),
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KpiCard(
                title = "NASA Truth",
                value = if (selected.isHazardous) "Hazardous" else "Safe",
                accent = palette.text,
                palette = palette,
                modifier = Modifier.weight(1f),
            )
            KpiCard(
                title = "Miss Distance",
                value = formatDistance(missDistAu, unit, 3),
                accent = palette.text,
                palette = palette,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun FeatureImportanceCard(prediction: ThreatPrediction, palette: AppPalette) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.card, RoundedCornerShape(12.dp))
            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Why the Model Decided This", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = palette.text)
        val maxImp = prediction.featureImportances.maxOfOrNull { it.second }?.coerceAtLeast(0.01) ?: 1.0
        prediction.featureImportances.forEach { (label, score) ->
            Column {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(label, fontSize = 11.sp, color = palette.muted)
                    Text("${(score * 100).roundToInt()}%", fontSize = 11.sp, color = palette.accent)
                }
                LinearProgressIndicator(
                    progress = { (score / maxImp).toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(5.dp),
                    color = palette.accent,
                    trackColor = palette.border,
                )
            }
        }
    }
}

@Composable
private fun KpiCard(title: String, value: String, accent: Color, palette: AppPalette, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(palette.card, RoundedCornerShape(10.dp))
            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
            .padding(10.dp),
    ) {
        Text(title, fontSize = 11.sp, color = palette.muted)
        Spacer(modifier = Modifier.height(3.dp))
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = accent)
    }
}

@Composable
private fun WhatIfSlider(
    label: String,
    value: Double,
    range: ClosedFloatingPointRange<Double>,
    palette: AppPalette,
    displayText: String? = null,
    onChange: (Double) -> Unit,
) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontSize = 13.sp, color = palette.text)
            Text(displayText ?: "%.3f".format(value), fontSize = 13.sp, color = palette.accent)
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.toDouble()) },
            valueRange = range.start.toFloat()..range.endInclusive.toFloat(),
            colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent),
        )
    }
}

@Composable
private fun GlossaryDialog(palette: AppPalette, threshold: Double, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = { Text("Glossary & Threat Math", fontWeight = FontWeight.Bold, color = palette.text) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Threat Probability Formula", fontWeight = FontWeight.Bold, color = palette.accent, fontSize = 13.sp)
                Text(
                    "P(Hazardous | x) = (1 / T) * sum_{t=1..T} [ n_haz(t, x) / n_total(t, x) ]\n" +
                        "Verdict = HAZARDOUS if P >= ${(threshold * 100).roundToInt()}%",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = palette.text,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.plotBg, RoundedCornerShape(8.dp))
                        .padding(8.dp),
                )
                Text(
                    "Each of the T Random Forest decision trees routes the 8 asteroid features to a leaf node; the final probability is the average hazardous fraction across all trees.",
                    fontSize = 11.sp,
                    color = palette.muted,
                )
                Text("Orbital & Position Math", fontWeight = FontWeight.Bold, color = palette.accent, fontSize = 13.sp)
                Text(
                    "Kepler's Eq: M = E - e*sin(E)\n" +
                        "Distance:   r = a * (1 - e*cos(E))\n" +
                        "Vis-Viva:   v = 29.7847 * sqrt(2/r - 1/a) km/s",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = palette.text,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.plotBg, RoundedCornerShape(8.dp))
                        .padding(8.dp),
                )
                TermItem("AU (Astronomical Unit)", "Average Earth–Sun distance (~149.6 million km).", palette)
                TermItem("LD (Lunar Distance)", "Average Earth–Moon distance (~384,400 km).", palette)
                TermItem("MOID", "Minimum Orbit Intersection Distance between the asteroid's orbit and Earth's orbit.", palette)
                TermItem("Semi-Major Axis (a)", "Half the longest diameter of the elliptical orbit.", palette)
                TermItem("Eccentricity (e)", "How stretched the orbit is (0 = circle, near 1 = very elongated).", palette)
                TermItem("1:1 Real-Time", "Moves asteroids at true real-time speed; pinch-zoom in (up to 25x) to see live motion.", palette)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Got it", color = palette.accent) }
        },
    )
}

@Composable
private fun TermItem(term: String, desc: String, palette: AppPalette) {
    Column {
        Text(term, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = palette.text)
        Text(desc, fontSize = 11.sp, color = palette.muted)
    }
}
