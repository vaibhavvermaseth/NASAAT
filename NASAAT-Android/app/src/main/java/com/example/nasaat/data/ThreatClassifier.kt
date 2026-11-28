package com.example.nasaat.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class ThreatPrediction(
    val probability: Double,
    val isHazardous: Boolean,
    val threshold: Double,
    val featureImportances: List<Pair<String, Double>>,
)

private class DecisionTree(
    val childrenLeft: IntArray,
    val childrenRight: IntArray,
    val feature: IntArray,
    val threshold: DoubleArray,
    val leafProbs: DoubleArray,
) {
    fun predictProbability(features: DoubleArray): Double {
        var node = 0
        while (childrenLeft[node] != -1) {
            val featIdx = feature[node]
            node = if (features[featIdx] <= threshold[node]) {
                childrenLeft[node]
            } else {
                childrenRight[node]
            }
        }
        return leafProbs[node]
    }
}

/**
 * Evaluates the exported scikit-learn Random Forest 100% offline on Android.
 */
class ThreatClassifier(context: Context, assetName: String = "forest_model.json") {

    private val featureNames: List<String>
    private val decisionThreshold: Double
    private val featureImportances: List<Pair<String, Double>>
    private val trees: List<DecisionTree>

    init {
        val jsonText = context.assets.open(assetName).bufferedReader().use { it.readText() }
        val root = JSONObject(jsonText)

        decisionThreshold = root.getDouble("threshold")
        featureNames = root.getJSONArray("features").toStringList()

        val impArr = root.getJSONArray("feature_importances")
        featureImportances = featureNames.mapIndexed { idx, name ->
            humanLabel(name) to impArr.getDouble(idx)
        }.sortedByDescending { it.second }

        val treesArr = root.getJSONArray("trees")
        trees = List(treesArr.length()) { i ->
            val obj = treesArr.getJSONObject(i)
            DecisionTree(
                childrenLeft = obj.getJSONArray("children_left").toIntArray(),
                childrenRight = obj.getJSONArray("children_right").toIntArray(),
                feature = obj.getJSONArray("feature").toIntArray(),
                threshold = obj.getJSONArray("threshold").toDoubleArray(),
                leafProbs = obj.getJSONArray("leaf_probs").toDoubleArray(),
            )
        }
    }

    fun predict(
        absoluteMagnitudeH: Double,
        diameterAvgKm: Double,
        relativeVelocityKps: Double,
        missDistanceAu: Double,
        moidAu: Double,
        semiMajorAxisAu: Double,
        eccentricity: Double,
        inclinationDeg: Double,
    ): ThreatPrediction {
        val vector = doubleArrayOf(
            absoluteMagnitudeH,
            diameterAvgKm,
            relativeVelocityKps,
            missDistanceAu,
            moidAu,
            semiMajorAxisAu,
            eccentricity,
            inclinationDeg,
        )
        val avgProb = trees.sumOf { it.predictProbability(vector) } / trees.size.coerceAtLeast(1)
        return ThreatPrediction(
            probability = avgProb,
            isHazardous = avgProb >= decisionThreshold,
            threshold = decisionThreshold,
            featureImportances = featureImportances,
        )
    }

    private fun humanLabel(col: String): String = when (col) {
        "absolute_magnitude_h" -> "Magnitude (H)"
        "diameter_avg_km" -> "Avg Diameter (km)"
        "relative_velocity_kps" -> "Velocity (km/s)"
        "miss_distance_au" -> "Miss Distance (AU)"
        "moid_au" -> "MOID (AU)"
        "semi_major_axis_au" -> "Semi-Major Axis (AU)"
        "eccentricity" -> "Eccentricity"
        "inclination_deg" -> "Inclination (°)"
        else -> col
    }
}

private fun JSONArray.toStringList(): List<String> = List(length()) { getString(it) }
private fun JSONArray.toIntArray(): IntArray = IntArray(length()) { getInt(it) }
private fun JSONArray.toDoubleArray(): DoubleArray = DoubleArray(length()) { getDouble(it) }
