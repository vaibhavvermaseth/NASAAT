"""Train a Recall-optimized Random Forest classifier for asteroid threat detection."""

import pickle
import pandas as pd
from sklearn.ensemble import RandomForestClassifier
from sklearn.metrics import classification_report, f1_score, precision_score, recall_score
from sklearn.model_selection import GridSearchCV, StratifiedKFold, train_test_split

FEATURE_COLUMNS = [
    "absolute_magnitude_h",
    "diameter_avg_km",
    "relative_velocity_kps",
    "miss_distance_au",
    "moid_au",
    "semi_major_axis_au",
    "eccentricity",
    "inclination_deg",
]
TARGET_COLUMN = "is_hazardous"
DECISION_THRESHOLD = 0.35


def load_dataset(csv_path: str = "asteroids.csv") -> tuple[pd.DataFrame, pd.Series]:
    """Load asteroid features and hazardous target labels from CSV."""
    df = pd.read_csv(csv_path)
    df = df.dropna(subset=FEATURE_COLUMNS + [TARGET_COLUMN]).copy()
    X = df[FEATURE_COLUMNS]
    y = df[TARGET_COLUMN].astype(int)
    return X, y


def train_recall_optimized_forest(X_train: pd.DataFrame, y_train: pd.Series) -> RandomForestClassifier:
    """Tune a balanced Random Forest using cross-validation scored on Recall."""
    base_model = RandomForestClassifier(class_weight="balanced", random_state=42)
    param_grid = {
        "n_estimators": [100, 200],
        "max_depth": [4, 6, None],
        "min_samples_leaf": [1, 3, 5],
    }
    cv = StratifiedKFold(n_splits=5, shuffle=True, random_state=42)
    search = GridSearchCV(
        estimator=base_model,
        param_grid=param_grid,
        scoring="recall",
        cv=cv,
        n_jobs=-1,
    )
    search.fit(X_train, y_train)
    print(f"Best CV Recall: {search.best_score_:.3f} with params: {search.best_params_}")
    return search.best_estimator_


def evaluate_model(
    model: RandomForestClassifier,
    X_test: pd.DataFrame,
    y_test: pd.Series,
    threshold: float = DECISION_THRESHOLD,
) -> None:
    """Print test-set Recall, Precision, F1, and full classification report."""
    probs = model.predict_proba(X_test)[:, 1]
    preds = (probs >= threshold).astype(int)

    print(f"\n--- Test Set Evaluation (threshold={threshold:.2f}) ---")
    print(f"Recall:    {recall_score(y_test, preds, zero_division=0):.3f}")
    print(f"Precision: {precision_score(y_test, preds, zero_division=0):.3f}")
    print(f"F1 Score:  {f1_score(y_test, preds, zero_division=0):.3f}\n")
    print(classification_report(y_test, preds, target_names=["Safe", "Hazardous"], zero_division=0))


def main() -> None:
    X, y = load_dataset("asteroids.csv")
    X_train, X_test, y_train, y_test = train_test_split(
        X, y, test_size=0.25, stratify=y, random_state=42
    )

    model = train_recall_optimized_forest(X_train, y_train)
    evaluate_model(model, X_test, y_test, threshold=DECISION_THRESHOLD)

    artifact = {
        "model": model,
        "features": FEATURE_COLUMNS,
        "threshold": DECISION_THRESHOLD,
    }
    with open("model.pkl", "wb") as f:
        pickle.dump(artifact, f)
    print("Saved trained model bundle to model.pkl.")


if __name__ == "__main__":
    main()
