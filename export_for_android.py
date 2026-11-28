"""Export the trained scikit-learn Random Forest to a portable JSON format for Android."""

import json
import pickle


def _serialize_tree(estimator) -> dict:
    """Convert a single sklearn DecisionTreeClassifier into flat arrays for Kotlin."""
    tree = estimator.tree_
    leaf_probs: list[float] = []
    for node_values in tree.value:
        counts = node_values[0]
        total = float(counts.sum())
        prob_hazardous = float(counts[1] / total) if total > 0 else 0.0
        leaf_probs.append(round(prob_hazardous, 6))

    return {
        "children_left": tree.children_left.tolist(),
        "children_right": tree.children_right.tolist(),
        "feature": tree.feature.tolist(),
        "threshold": [round(float(t), 6) for t in tree.threshold],
        "leaf_probs": leaf_probs,
    }


def export_model(model_path: str = "model.pkl", output_path: str = "forest_model.json") -> None:
    """Load model.pkl and write a Kotlin-friendly forest_model.json file."""
    with open(model_path, "rb") as f:
        bundle = pickle.load(f)

    model = bundle["model"]
    payload = {
        "features": bundle["features"],
        "threshold": float(bundle["threshold"]),
        "feature_importances": [round(float(x), 6) for x in model.feature_importances_],
        "trees": [_serialize_tree(est) for est in model.estimators_],
    }

    with open(output_path, "w", encoding="utf-8") as f:
        json.dump(payload, f)

    print(
        f"Exported {len(payload['trees'])} decision trees "
        f"({len(payload['features'])} features) to {output_path}."
    )


if __name__ == "__main__":
    export_model()
