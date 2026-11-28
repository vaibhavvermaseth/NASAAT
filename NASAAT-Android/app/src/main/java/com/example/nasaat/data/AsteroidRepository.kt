package com.example.nasaat.data

import android.content.Context
import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * Physical and orbital parameters for a single Near-Earth Asteroid from NASA NeoWs.
 */
data class Asteroid(
    val id: String,
    val name: String,
    val absoluteMagnitudeH: Double,
    val diameterAvgKm: Double,
    val relativeVelocityKps: Double,
    val missDistanceAu: Double,
    val moidAu: Double,
    val semiMajorAxisAu: Double,
    val eccentricity: Double,
    val inclinationDeg: Double,
    val perihelionArgDeg: Double,
    val ascNodeDeg: Double,
    val meanAnomalyDeg: Double,
    val orbitalPeriodDays: Double,
    val closeApproachDate: String,
    val isHazardous: Boolean,
)

/**
 * Loads the bundled NASA asteroid catalog from Android assets.
 */
object AsteroidRepository {

    fun loadAsteroids(context: Context, assetName: String = "asteroids.csv"): List<Asteroid> {
        val result = mutableListOf<Asteroid>()
        context.assets.open(assetName).use { stream ->
            BufferedReader(InputStreamReader(stream)).use { reader ->
                val headerLine = reader.readLine() ?: return emptyList()
                val headers = parseCsvLine(headerLine)
                val colIndex = headers.withIndex().associate { it.value.trim() to it.index }

                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    val raw = line?.trim() ?: continue
                    if (raw.isEmpty()) continue
                    val cols = parseCsvLine(raw)

                    fun getStr(key: String, default: String = ""): String {
                        val idx = colIndex[key] ?: return default
                        return cols.getOrNull(idx)?.trim() ?: default
                    }

                    fun getDouble(key: String, default: Double = 0.0): Double {
                        return getStr(key).toDoubleOrNull() ?: default
                    }

                    result.add(
                        Asteroid(
                            id = getStr("id"),
                            name = getStr("name", "Unknown"),
                            absoluteMagnitudeH = getDouble("absolute_magnitude_h", 20.0),
                            diameterAvgKm = getDouble("diameter_avg_km", 0.5),
                            relativeVelocityKps = getDouble("relative_velocity_kps", 15.0),
                            missDistanceAu = getDouble("miss_distance_au", 0.1),
                            moidAu = getDouble("moid_au", 0.1),
                            semiMajorAxisAu = getDouble("semi_major_axis_au", 1.2).coerceAtLeast(0.2),
                            eccentricity = getDouble("eccentricity", 0.2).coerceIn(0.0, 0.95),
                            inclinationDeg = getDouble("inclination_deg", 5.0),
                            perihelionArgDeg = getDouble("perihelion_arg_deg", 0.0),
                            ascNodeDeg = getDouble("asc_node_deg", 0.0),
                            meanAnomalyDeg = getDouble("mean_anomaly_deg", 0.0),
                            orbitalPeriodDays = getDouble("orbital_period_days", 0.0).let {
                                if (it > 1.0) it else 365.25 * Math.pow(getDouble("semi_major_axis_au", 1.2).coerceAtLeast(0.2), 1.5)
                            },
                            closeApproachDate = getStr("close_approach_date", "N/A").ifEmpty { "N/A" },
                            isHazardous = getStr("is_hazardous") == "1",
                        )
                    )
                }
            }
        }
        return result
    }

    /** Simple RFC-4180 CSV line splitter supporting quoted values. */
    private fun parseCsvLine(line: String): List<String> {
        val cells = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        for (ch in line) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    cells.add(current.toString())
                    current.clear()
                }
                else -> current.append(ch)
            }
        }
        cells.add(current.toString())
        return cells
    }
}
