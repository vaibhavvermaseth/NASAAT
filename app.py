"""Dark-themed Streamlit dashboard for Asteroid Threat Classification & 2D Orbital Radar."""

import json
import pickle
import numpy as np
import pandas as pd
import plotly.graph_objects as go
import plotly.offline as pyo
import streamlit as st
import streamlit.components.v1 as components

st.set_page_config(
    page_title="NASAAT — NASA Asteroid Tracker",
    page_icon="☄️",
    layout="wide",
)

# Subtle dark space styling for metric cards, equal heights, and header spacing.
st.markdown(
    """
    <style>
    .stApp { background-color: #060913; color: #e2e8f0; }
    .block-container { padding-top: 2.2rem; }
    [data-testid="stSidebar"] { background-color: #0c1222; }
    [data-testid="stMetric"] {
        background-color: #0f172a;
        border: 1px solid #1e293b;
        border-radius: 10px;
        padding: 12px 16px;
        min-height: 112px;
    }
    </style>
    """,
    unsafe_allow_html=True,
)


@st.cache_data
def load_asteroids(csv_path: str = "asteroids.csv") -> pd.DataFrame:
    """Load the cleaned NASA NeoWs asteroid dataset."""
    return pd.read_csv(csv_path)


@st.cache_resource
def load_model_bundle(model_path: str = "model.pkl") -> dict:
    """Load the trained Random Forest model, feature list, and decision threshold."""
    with open(model_path, "rb") as f:
        return pickle.load(f)


def compute_2d_orbit(
    semi_major_axis: float,
    eccentricity: float,
    orientation_deg: float = 0.0,
    num_points: int = 180,
) -> tuple[np.ndarray, np.ndarray]:
    """Compute 2D (x, y) coordinates in AU for a Keplerian ellipse with the Sun at (0, 0)."""
    e = float(np.clip(eccentricity, 0.0, 0.95))
    a = max(float(semi_major_axis), 0.1)
    theta = np.linspace(0, 2 * np.pi, num_points)
    r = (a * (1.0 - e**2)) / (1.0 + e * np.cos(theta))

    rot = np.deg2rad(orientation_deg)
    x = r * np.cos(theta + rot)
    y = r * np.sin(theta + rot)
    return x, y


def build_orbital_radar_html(
    bg_asteroids: pd.DataFrame,
    selected_name: str,
    semi_major_axis: float,
    eccentricity: float,
    orientation_deg: float,
    diameter_km: float,
    is_threat: bool,
    animate: bool,
    radar_height: int = 560,
) -> str:
    """Build a zero-flicker, client-side animated 2D Plotly orbital radar HTML."""
    fig = go.Figure()

    # Trace 0: Sun at origin.
    fig.add_trace(
        go.Scatter(
            x=[0],
            y=[0],
            mode="markers+text",
            marker=dict(size=18, color="#fbbf24", line=dict(width=3, color="#f59e0b")),
            text=["Sun"],
            textposition="bottom center",
            textfont=dict(color="#fde68a", size=11),
            name="Sun",
        )
    )

    # Trace 1: Earth orbit, Trace 2: Earth marker.
    earth_x, earth_y = compute_2d_orbit(1.0, 0.0167, orientation_deg=0.0, num_points=180)
    fig.add_trace(
        go.Scatter(
            x=earth_x,
            y=earth_y,
            mode="lines",
            line=dict(color="#38bdf8", width=1.5, dash="dot"),
            name="Earth Orbit (1 AU)",
        )
    )
    earth_trace_idx = len(fig.data)
    fig.add_trace(
        go.Scatter(
            x=[float(earth_x[0])],
            y=[float(earth_y[0])],
            mode="markers",
            marker=dict(size=11, color="#38bdf8", line=dict(width=1.5, color="#ffffff")),
            name="Earth",
        )
    )

    max_extent = 1.3
    bg_orbits_js: list[dict] = []
    bg_x_init, bg_y_init, bg_names, bg_colors = [], [], [], []

    # 10 background asteroids rotating along their defined trajectories.
    for _, bg in bg_asteroids.iterrows():
        if bg["name"] == selected_name:
            continue
        bg_a = float(bg["semi_major_axis_au"])
        bg_e = float(bg["eccentricity"])
        bg_rot = float(bg.get("perihelion_arg_deg", 0.0)) + float(bg.get("asc_node_deg", 0.0))
        ox, oy = compute_2d_orbit(bg_a, bg_e, orientation_deg=bg_rot, num_points=180)
        max_extent = max(max_extent, float(np.max(np.abs(ox))), float(np.max(np.abs(oy))))

        fig.add_trace(
            go.Scatter(
                x=ox,
                y=oy,
                mode="lines",
                line=dict(color="rgba(148, 163, 184, 0.22)", width=1),
                hoverinfo="skip",
                showlegend=False,
            )
        )

        speed_factor = max(0.3, min(3.0, 1.0 / (max(bg_a, 0.3) ** 1.5)))
        phase = float(bg.get("mean_anomaly_deg", 0.0))
        bg_x_init.append(float(ox[0]))
        bg_y_init.append(float(oy[0]))
        bg_names.append(bg["name"])
        bg_colors.append("#fb7185" if int(bg["is_hazardous"]) == 1 else "#94a3b8")
        bg_orbits_js.append(
            {
                "x": ox.tolist(),
                "y": oy.tolist(),
                "speed": speed_factor,
                "phase": phase,
            }
        )

    bg_trace_idx = None
    if bg_x_init:
        bg_trace_idx = len(fig.data)
        fig.add_trace(
            go.Scatter(
                x=bg_x_init,
                y=bg_y_init,
                mode="markers",
                marker=dict(size=6, color=bg_colors, opacity=0.85),
                text=bg_names,
                hovertemplate="%{text}<extra></extra>",
                name="10 Active Asteroids",
            )
        )

    # Highlighted selected asteroid (updates in real time with slider changes).
    ast_x, ast_y = compute_2d_orbit(
        semi_major_axis, eccentricity, orientation_deg=orientation_deg, num_points=180
    )
    max_extent = max(max_extent, float(np.max(np.abs(ast_x))), float(np.max(np.abs(ast_y)))) * 1.1
    ast_speed = max(0.3, min(3.0, 1.0 / (max(semi_major_axis, 0.3) ** 1.5)))

    orbit_color = "#ff4b5c" if is_threat else "#22d3ee"
    ast_color = "#ff2e4c" if is_threat else "#34d399"
    marker_size = float(np.clip(9 + diameter_km * 3.0, 9, 22))

    fig.add_trace(
        go.Scatter(
            x=ast_x,
            y=ast_y,
            mode="lines",
            line=dict(color=orbit_color, width=2.5),
            name=f"{selected_name} Orbit",
        )
    )
    ast_trace_idx = len(fig.data)
    fig.add_trace(
        go.Scatter(
            x=[float(ast_x[0])],
            y=[float(ast_y[0])],
            mode="markers",
            marker=dict(
                size=marker_size,
                color=ast_color,
                symbol="diamond",
                line=dict(width=1.5, color="#ffffff"),
            ),
            name=selected_name,
        )
    )

    fig.update_layout(
        template="plotly_dark",
        paper_bgcolor="#060913",
        plot_bgcolor="#0b1120",
        height=radar_height,
        margin=dict(l=20, r=20, t=30, b=80),
        xaxis=dict(
            title="X (AU)",
            range=[-max_extent, max_extent],
            gridcolor="#1e293b",
            zerolinecolor="#334155",
        ),
        yaxis=dict(
            title="Y (AU)",
            range=[-max_extent, max_extent],
            scaleanchor="x",
            scaleratio=1,
            gridcolor="#1e293b",
            zerolinecolor="#334155",
        ),
        legend=dict(
            orientation="h",
            yanchor="top",
            y=-0.14,
            xanchor="center",
            x=0.5,
            bgcolor="rgba(15, 23, 42, 0.85)",
        ),
    )

    fig_json = fig.to_json()
    sim_data = json.dumps(
        {
            "earth": {"x": earth_x.tolist(), "y": earth_y.tolist(), "idx": earth_trace_idx},
            "bg": bg_orbits_js,
            "bgIdx": bg_trace_idx,
            "ast": {
                "x": ast_x.tolist(),
                "y": ast_y.tolist(),
                "speed": ast_speed,
                "idx": ast_trace_idx,
            },
            "animate": animate,
        }
    )

    plotly_js = pyo.get_plotlyjs()
    return f"""
    <!DOCTYPE html>
    <html>
    <head>
      <meta charset="utf-8" />
      <style>body {{ margin: 0; background-color: #060913; overflow: hidden; }}</style>
      <script>{plotly_js}</script>
    </head>
    <body>
      <div id="radar" style="width: 100%; height: {radar_height}px;"></div>
      <script>
        const fig = {fig_json};
        const sim = {sim_data};
        const el = document.getElementById("radar");
        Plotly.newPlot(el, fig.data, fig.layout, {{responsive: true}}).then(() => {{
          if (!sim.animate) return;
          let step = 0;
          setInterval(() => {{
            step += 0.6;
            const eLen = sim.earth.x.length;
            const eIdx = Math.floor(step) % eLen;

            const aLen = sim.ast.x.length;
            const aIdx = Math.floor(step * sim.ast.speed) % aLen;

            const traceIndices = [sim.earth.idx, sim.ast.idx];
            const xUpdates = [[sim.earth.x[eIdx]], [sim.ast.x[aIdx]]];
            const yUpdates = [[sim.earth.y[eIdx]], [sim.ast.y[aIdx]]];

            if (sim.bgIdx !== null && sim.bg.length > 0) {{
              const bx = [];
              const by = [];
              for (const b of sim.bg) {{
                const bIdx = Math.floor(step * b.speed + b.phase) % b.x.length;
                bx.push(b.x[bIdx]);
                by.push(b.y[bIdx]);
              }}
              traceIndices.push(sim.bgIdx);
              xUpdates.push(bx);
              yUpdates.push(by);
            }}

            Plotly.restyle(el, {{x: xUpdates, y: yUpdates}}, traceIndices);
          }}, 50);
        }});
      </script>
    </body>
    </html>
    """


def main() -> None:
    st.title("☄️ NASAAT — NASA Asteroid Tracker")
    st.caption("Powered by NASA NeoWs API, Recall-Optimized Random Forest, and Plotly 2D")

    df = load_asteroids()
    bundle = load_model_bundle()
    model = bundle["model"]
    feature_cols = bundle["features"]
    threshold = bundle["threshold"]

    # Sidebar: Asteroid selection and optional What-If overrides.
    st.sidebar.header("Target Selection")
    selected_name = st.sidebar.selectbox("Choose a NASA Asteroid", df["name"].tolist())
    row = df[df["name"] == selected_name].iloc[0]

    st.sidebar.header("What-If Simulator")
    diameter = st.sidebar.slider(
        "Avg Diameter (km)", 0.01, 5.0, float(min(row["diameter_avg_km"], 5.0)), 0.01
    )
    velocity = st.sidebar.slider(
        "Relative Velocity (km/s)", 1.0, 50.0, float(min(row["relative_velocity_kps"], 50.0)), 0.5
    )
    miss_dist = st.sidebar.slider(
        "Miss Distance (AU)", 0.001, 0.5, float(min(row["miss_distance_au"], 0.5)), 0.005
    )
    moid = st.sidebar.slider(
        "MOID (AU)", 0.001, 0.5, float(min(row["moid_au"], 0.5)), 0.005
    )
    semi_major = st.sidebar.slider(
        "Semi-Major Axis (AU)", 0.5, 4.0, float(np.clip(row["semi_major_axis_au"], 0.5, 4.0)), 0.05
    )
    eccentricity = st.sidebar.slider(
        "Orbital Eccentricity", 0.0, 0.9, float(np.clip(row["eccentricity"], 0.0, 0.9)), 0.01
    )

    # Build feature vector matching the exact training column order.
    sample = pd.DataFrame(
        [
            {
                "absolute_magnitude_h": float(row["absolute_magnitude_h"]),
                "diameter_avg_km": diameter,
                "relative_velocity_kps": velocity,
                "miss_distance_au": miss_dist,
                "moid_au": moid,
                "semi_major_axis_au": semi_major,
                "eccentricity": eccentricity,
                "inclination_deg": float(row["inclination_deg"]),
            }
        ]
    )[feature_cols]

    threat_prob = float(model.predict_proba(sample)[0, 1])
    is_threat = threat_prob >= threshold

    # Top KPI row.
    col1, col2, col3, col4 = st.columns(4)
    verdict = "⚠️ HAZARDOUS" if is_threat else "✅ SAFE"
    col1.metric("ML Threat Verdict", verdict)
    col2.metric(
        "Threat Probability",
        f"{threat_prob * 100:.1f}%",
        f"Threshold: {threshold * 100:.0f}%",
        delta_color="off",
    )
    col3.metric("NASA Ground Truth", "Hazardous" if int(row["is_hazardous"]) == 1 else "Safe")
    col4.metric("Close Approach Date", str(row.get("close_approach_date") or "N/A"))

    # Radar controls: Animate & Fullscreen toggle (keeps collapsible What-If sidebar live!).
    ctrl_title, ctrl_anim, ctrl_full = st.columns([3, 1, 1])
    ctrl_title.subheader(f"2D Top-Down Solar System Radar — {selected_name}")
    animate = ctrl_anim.toggle("Animate Orbits", value=True)
    fullscreen_radar = ctrl_full.toggle("⛶ Fullscreen", value=False)

    orientation = float(row.get("perihelion_arg_deg", 0.0)) + float(row.get("asc_node_deg", 0.0))
    bg_asteroids = df.head(10)
    radar_height = 740 if fullscreen_radar else 560

    def _render_radar() -> None:
        radar_html = build_orbital_radar_html(
            bg_asteroids=bg_asteroids,
            selected_name=selected_name,
            semi_major_axis=semi_major,
            eccentricity=eccentricity,
            orientation_deg=orientation,
            diameter_km=diameter,
            is_threat=is_threat,
            animate=animate,
            radar_height=radar_height,
        )
        components.html(radar_html, height=radar_height + 15)

    def _render_model_info() -> None:
        st.subheader("Why the Model Decided This")
        label_map = {
            "absolute_magnitude_h": "Magnitude (H)",
            "diameter_avg_km": "Avg Diameter (km)",
            "relative_velocity_kps": "Velocity (km/s)",
            "miss_distance_au": "Miss Distance (AU)",
            "moid_au": "MOID (AU)",
            "semi_major_axis_au": "Semi-Major Axis (AU)",
            "eccentricity": "Eccentricity",
            "inclination_deg": "Inclination (°)",
        }
        importances = pd.Series(
            model.feature_importances_,
            index=[label_map.get(c, c) for c in feature_cols],
        ).sort_values()
        imp_fig = go.Figure(
            go.Bar(
                x=importances.values,
                y=importances.index,
                orientation="h",
                marker_color="#38bdf8",
            )
        )
        imp_fig.update_layout(
            template="plotly_dark",
            paper_bgcolor="#060913",
            plot_bgcolor="#0b1120",
            height=340,
            margin=dict(l=10, r=10, t=10, b=10),
            xaxis_title="Random Forest Importance",
        )
        st.plotly_chart(imp_fig, use_container_width=True)

        st.subheader("Orbital Snapshot")
        st.write(
            f"- **Semi-Major Axis:** `{semi_major:.2f} AU`\n"
            f"- **Eccentricity:** `{eccentricity:.2f}`\n"
            f"- **Inclination:** `{float(row['inclination_deg']):.1f}°`\n"
            f"- **MOID:** `{moid:.4f} AU`"
        )

    if fullscreen_radar:
        _render_radar()
        with st.expander("Model Feature Importance & Orbital Snapshot", expanded=False):
            _render_model_info()
    else:
        radar_col, info_col = st.columns([2.2, 1])
        with radar_col:
            _render_radar()
        with info_col:
            _render_model_info()


if __name__ == "__main__":
    main()
