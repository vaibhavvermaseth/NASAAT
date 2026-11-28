package com.example.nasaat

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.nasaat.data.Asteroid
import com.example.nasaat.data.AsteroidRepository
import com.example.nasaat.data.ThreatClassifier
import com.example.nasaat.ui.OrbitalRadarCanvas
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = Color(0xFF060913),
                    surface = Color(0xFF0F172A),
                    primary = Color(0xFF38BDF8),
                    onBackground = Color(0xFFE2E8F0),
                    onSurface = Color(0xFFE2E8F0),
                ),
            ) {
                NasaatApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NasaatApp() {
    val context = LocalContext.current
    val asteroids = remember { AsteroidRepository.loadAsteroids(context) }
    val classifier = remember { ThreatClassifier(context) }

    if (asteroids.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize().background(Color(0xFF060913)),
            contentAlignment = Alignment.Center,
        ) {
            Text("No asteroids found in assets/asteroids.csv", color = Color(0xFFF87171))
        }
        return
    }

    var selected by remember { mutableStateOf(asteroids.first()) }
    var dropdownExpanded by remember { mutableStateOf(false) }
    var animate by remember { mutableStateOf(true) }
    var fullscreen by remember { mutableStateOf(false) }
    var showWhatIfSheet by remember { mutableStateOf(false) }

    // What-If Simulator states initialized from the selected asteroid.
    var diameter by remember(selected) { mutableDoubleStateOf(selected.diameterAvgKm.coerceIn(0.01, 5.0)) }
    var velocity by remember(selected) { mutableDoubleStateOf(selected.relativeVelocityKps.coerceIn(1.0, 50.0)) }
    var missDist by remember(selected) { mutableDoubleStateOf(selected.missDistanceAu.coerceIn(0.001, 0.5)) }
    var moid by remember(selected) { mutableDoubleStateOf(selected.moidAu.coerceIn(0.001, 0.5)) }
    var semiMajor by remember(selected) { mutableDoubleStateOf(selected.semiMajorAxisAu.coerceIn(0.5, 4.0)) }
    var eccentricity by remember(selected) { mutableDoubleStateOf(selected.eccentricity.coerceIn(0.0, 0.9)) }

    val prediction = remember(
        selected, diameter, velocity, missDist, moid, semiMajor, eccentricity,
    ) {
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

    Scaffold(
        containerColor = Color(0xFF060913),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF0C1222)),
                title = {
                    Column {
                        Text("☄️ NASAAT", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("NASA Asteroid Tracker", fontSize = 11.sp, color = Color(0xFF94A3B8))
                    }
                },
                actions = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Anim", fontSize = 12.sp, color = Color(0xFF94A3B8))
                        Switch(checked = animate, onCheckedChange = { animate = it })
                        Button(
                            onClick = { fullscreen = !fullscreen },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                            modifier = Modifier.padding(horizontal = 6.dp),
                        ) {
                            Text(if (fullscreen) "Exit Full" else "⛶ Full", fontSize = 12.sp)
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showWhatIfSheet = true },
                containerColor = Color(0xFF38BDF8),
                contentColor = Color(0xFF060913),
            ) {
                Text("⚙ What-If", fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 14.dp))
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(12.dp)
                .let { if (fullscreen) it else it.verticalScroll(rememberScrollState()) },
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Asteroid Picker Dropdown.
            ExposedDropdownMenuBox(
                expanded = dropdownExpanded,
                onExpandedChange = { dropdownExpanded = !dropdownExpanded },
            ) {
                OutlinedTextField(
                    value = selected.name,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Target Asteroid") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                )
                ExposedDropdownMenu(
                    expanded = dropdownExpanded,
                    onDismissRequest = { dropdownExpanded = false },
                ) {
                    asteroids.forEach { ast ->
                        DropdownMenuItem(
                            text = { Text(ast.name) },
                            onClick = {
                                selected = ast
                                dropdownExpanded = false
                            },
                        )
                    }
                }
            }

            if (!fullscreen) {
                // Compact 2x2 KPI grid for mobile screens.
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KpiCard(
                        title = "ML Verdict",
                        value = if (prediction.isHazardous) "⚠️ HAZARDOUS" else "✅ SAFE",
                        accent = if (prediction.isHazardous) Color(0xFFFF4B5C) else Color(0xFF34D399),
                        modifier = Modifier.weight(1f),
                    )
                    KpiCard(
                        title = "Threat Prob",
                        value = "${(prediction.probability * 100).roundToInt()}% (>${(prediction.threshold * 100).roundToInt()}%)",
                        accent = Color(0xFF38BDF8),
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KpiCard(
                        title = "NASA Truth",
                        value = if (selected.isHazardous) "Hazardous" else "Safe",
                        accent = Color(0xFFE2E8F0),
                        modifier = Modifier.weight(1f),
                    )
                    KpiCard(
                        title = "Close Approach",
                        value = selected.closeApproachDate,
                        accent = Color(0xFFE2E8F0),
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // 2D Animated Solar System Radar.
            OrbitalRadarCanvas(
                bgAsteroids = asteroids.take(10),
                selectedName = selected.name,
                semiMajorAxis = semiMajor,
                eccentricity = eccentricity,
                orientationDeg = selected.perihelionArgDeg + selected.ascNodeDeg,
                diameterKm = diameter,
                isThreat = prediction.isHazardous,
                animate = animate,
                modifier = if (fullscreen) {
                    Modifier.fillMaxWidth().weight(1f)
                } else {
                    Modifier.fillMaxWidth().height(360.dp)
                },
            )

            if (!fullscreen) {
                // Feature Importance Card.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0F172A), RoundedCornerShape(12.dp))
                        .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(12.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Why the Model Decided This", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    val maxImp = prediction.featureImportances.maxOfOrNull { it.second }?.coerceAtLeast(0.01) ?: 1.0
                    prediction.featureImportances.forEach { (label, score) ->
                        Column {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(label, fontSize = 12.sp, color = Color(0xFFCBD5E1))
                                Text("${(score * 100).roundToInt()}%", fontSize = 12.sp, color = Color(0xFF38BDF8))
                            }
                            LinearProgressIndicator(
                                progress = { (score / maxImp).toFloat().coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(6.dp),
                                color = Color(0xFF38BDF8),
                                trackColor = Color(0xFF1E293B),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(64.dp))
            }
        }
    }

    // Collapsible What-If Simulator Bottom Sheet (works in both Normal and Fullscreen mode!).
    if (showWhatIfSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showWhatIfSheet = false },
            sheetState = sheetState,
            containerColor = Color(0xFF0C1222),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("What-If Simulator", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(
                        text = if (prediction.isHazardous) "⚠️ HAZARDOUS (${(prediction.probability * 100).roundToInt()}%)"
                        else "✅ SAFE (${(prediction.probability * 100).roundToInt()}%)",
                        color = if (prediction.isHazardous) Color(0xFFFF4B5C) else Color(0xFF34D399),
                        fontWeight = FontWeight.Bold,
                    )
                }
                WhatIfSlider("Avg Diameter (km)", diameter, 0.01..5.0) { diameter = it }
                WhatIfSlider("Velocity (km/s)", velocity, 1.0..50.0) { velocity = it }
                WhatIfSlider("Miss Distance (AU)", missDist, 0.001..0.5) { missDist = it }
                WhatIfSlider("MOID (AU)", moid, 0.001..0.5) { moid = it }
                WhatIfSlider("Semi-Major Axis (AU)", semiMajor, 0.5..4.0) { semiMajor = it }
                WhatIfSlider("Eccentricity", eccentricity, 0.0..0.9) { eccentricity = it }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun KpiCard(title: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(Color(0xFF0F172A), RoundedCornerShape(10.dp))
            .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(10.dp))
            .padding(10.dp),
    ) {
        Text(title, fontSize = 11.sp, color = Color(0xFF94A3B8))
        Spacer(modifier = Modifier.height(4.dp))
        Text(value, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = accent)
    }
}

@Composable
private fun WhatIfSlider(
    label: String,
    value: Double,
    range: ClosedFloatingPointRange<Double>,
    onChange: (Double) -> Unit,
) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontSize = 13.sp, color = Color(0xFFCBD5E1))
            Text("%.3f".format(value), fontSize = 13.sp, color = Color(0xFF38BDF8))
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.toDouble()) },
            valueRange = range.start.toFloat()..range.endInclusive.toFloat(),
            colors = SliderDefaults.colors(thumbColor = Color(0xFF38BDF8), activeTrackColor = Color(0xFF38BDF8)),
        )
    }
}
