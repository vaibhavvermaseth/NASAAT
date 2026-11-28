"""Fetch Near-Earth Object (asteroid) physical and orbital data from NASA NeoWs."""

import os
import time
import pandas as pd
import requests

NEOWS_BROWSE_URL = "https://api.nasa.gov/neo/rest/v1/neo/browse"


def _select_close_approach(approaches: list[dict]) -> dict | None:
    """Return the first Earth close-approach entry, or the first entry if none."""
    if not approaches:
        return None
    for entry in approaches:
        if entry.get("orbiting_body") == "Earth":
            return entry
    return approaches[0]


def _parse_asteroid(neo: dict) -> dict | None:
    """Extract ML features and 2D orbital parameters from a single NeoWs record."""
    orbital = neo.get("orbital_data") or {}
    diameter_km = (neo.get("estimated_diameter") or {}).get("kilometers") or {}
    approach = _select_close_approach(neo.get("close_approach_data") or [])

    try:
        semi_major_axis = float(orbital["semi_major_axis"])
        eccentricity = float(orbital["eccentricity"])
        abs_mag = float(neo["absolute_magnitude_h"])
        diam_min = float(diameter_km["estimated_diameter_min"])
        diam_max = float(diameter_km["estimated_diameter_max"])
    except (KeyError, TypeError, ValueError):
        return None

    # Use Earth close-approach metrics when available; fall back to orbital MOID.
    try:
        velocity_kps = float(approach["relative_velocity"]["kilometers_per_second"])
        miss_dist_au = float(approach["miss_distance"]["astronomical"])
        approach_date = approach.get("close_approach_date", "")
    except (TypeError, KeyError, ValueError):
        velocity_kps = None
        miss_dist_au = None
        approach_date = ""

    def _opt_float(value) -> float | None:
        try:
            return float(value) if value is not None else None
        except (TypeError, ValueError):
            return None

    return {
        "id": str(neo.get("id", "")),
        "name": str(neo.get("name", "Unknown")),
        "absolute_magnitude_h": abs_mag,
        "diameter_min_km": diam_min,
        "diameter_max_km": diam_max,
        "diameter_avg_km": (diam_min + diam_max) / 2.0,
        "relative_velocity_kps": velocity_kps,
        "miss_distance_au": miss_dist_au,
        "moid_au": _opt_float(orbital.get("minimum_orbit_intersection")),
        "semi_major_axis_au": semi_major_axis,
        "eccentricity": eccentricity,
        "inclination_deg": _opt_float(orbital.get("inclination")) or 0.0,
        "perihelion_arg_deg": _opt_float(orbital.get("perihelion_argument")) or 0.0,
        "asc_node_deg": _opt_float(orbital.get("ascending_node_longitude")) or 0.0,
        "mean_anomaly_deg": _opt_float(orbital.get("mean_anomaly")) or 0.0,
        "orbital_period_days": _opt_float(orbital.get("orbital_period")),
        "close_approach_date": approach_date,
        "is_hazardous": int(bool(neo.get("is_potentially_hazardous_asteroid", False))),
    }


def fetch_asteroids(pages: int = 10, api_key: str | None = None) -> pd.DataFrame:
    """Download multiple pages of asteroid records from NASA NeoWs."""
    key = api_key or os.getenv("NASA_API_KEY", "DEMO_KEY")
    records: list[dict] = []

    for page in range(pages):
        response = requests.get(
            NEOWS_BROWSE_URL,
            params={"page": page, "size": 20, "api_key": key},
            timeout=20,
        )
        if response.status_code == 429:
            print(f"Rate limit reached on page {page}; stopping early with {len(records)} rows.")
            break
        response.raise_for_status()

        payload = response.json()
        for neo in payload.get("near_earth_objects", []):
            parsed = _parse_asteroid(neo)
            if parsed is not None:
                records.append(parsed)

        print(f"Fetched page {page + 1}/{pages} ({len(records)} asteroids collected)")
        time.sleep(0.3)

    df = pd.DataFrame(records)
    # Fill any missing close-approach velocity/distance with column medians so ML has clean inputs.
    for col in ("relative_velocity_kps", "miss_distance_au", "moid_au", "orbital_period_days"):
        if col in df.columns and df[col].isna().any():
            df[col] = df[col].fillna(df[col].median())
    return df


def main() -> None:
    df = fetch_asteroids(pages=10)
    output_path = "asteroids.csv"
    df.to_csv(output_path, index=False)
    hazardous_count = int(df["is_hazardous"].sum()) if not df.empty else 0
    print(f"Saved {len(df)} asteroids ({hazardous_count} hazardous) to {output_path}.")


if __name__ == "__main__":
    main()
