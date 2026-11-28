"""Dark-themed Streamlit dashboard for Asteroid Threat Classification & 2D Orbital Radar."""

import json
import pickle
from datetime import datetime, timezone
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

PALETTES = {
    "Deep Space (Dark)": {
        "bg": "#060913",
        "sidebar": "#0c1222",
        "card": "#0f172a",
        "border": "#1e293b",
        "text": "#e2e8f0",
        "muted": "#94a3b8",
        "plot_bg": "#0b1120",
        "grid": "#1e293b",
        "zero": "#334155",
        "accent": "#38bdf8",
        "threat": "#ff4b5c",
        "safe": "#34d399",
        "sun": "#fbbf24",
        "bg_ast": "#94a3b8",
        "bg_haz": "#fb7185",
        "plotly_template": "plotly_dark",
    },
    "Daylight Lab (Light)": {
        "bg": "#f8fafc",
        "sidebar": "#eef2f6",
        "card": "#ffffff",
        "border": "#cbd5e1",
        "text": "#0f172a",
        "muted": "#475569",
        "plot_bg": "#ffffff",
        "grid": "#e2e8f0",
        "zero": "#94a3b8",
        "accent": "#0284c7",
        "threat": "#dc2626",
        "safe": "#059669",
        "sun": "#d97706",
        "bg_ast": "#64748b",
        "bg_haz": "#e11d48",
        "plotly_template": "plotly_white",
    },
    "Colorblind-Safe (Okabe-Ito)": {
        "bg": "#0b1120",
        "sidebar": "#111827",
        "card": "#1e293b",
        "border": "#334155",
        "text": "#f8fafc",
        "muted": "#cbd5e1",
        "plot_bg": "#0f172a",
        "grid": "#334155",
        "zero": "#64748b",
        "accent": "#56b4e9",
        "threat": "#d55e00",
        "safe": "#009e73",
        "sun": "#f0e442",
        "bg_ast": "#999999",
        "bg_haz": "#e69f00",
        "plotly_template": "plotly_dark",
    },
    "Amber Observatory (Dark)": {
        "bg": "#120d08",
        "sidebar": "#1a120b",
        "card": "#231910",
        "border": "#422f1d",
        "text": "#fef3c7",
        "muted": "#d6b98c",
        "plot_bg": "#17100a",
        "grid": "#332417",
        "zero": "#5c4028",
        "accent": "#f59e0b",
        "threat": "#ef4444",
        "safe": "#10b981",
        "sun": "#fde047",
        "bg_ast": "#a8a29e",
        "bg_haz": "#fb923c",
        "plotly_template": "plotly_dark",
    },
}


def apply_palette_css(p: dict) -> None:
    """Inject theme-matched CSS so both Light and Dark palettes render cleanly."""
    st.markdown(
        f"""
        <style>
        .stApp {{ background-color: {p['bg']}; color: {p['text']}; }}
        .block-container {{ padding-top: 2.2rem; }}
        [data-testid="stSidebar"] {{ background-color: {p['sidebar']}; color: {p['text']}; }}
        [data-testid="stSidebar"] * {{ color: {p['text']}; }}
        h1, h2, h3, p, span, label {{ color: {p['text']}; }}
        [data-testid="stMetric"] {{
            background-color: {p['card']};
            border: 1px solid {p['border']};
            border-radius: 10px;
            padding: 12px 16px;
            min-height: 112px;
        }}
        [data-testid="stMetricLabel"] p {{ color: {p['muted']} !important; }}
        [data-testid="stMetricValue"] div {{ color: {p['text']} !important; }}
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
    perihelion_arg_deg: float = 0.0,
    asc_node_deg: float = 0.0,
    inclination_deg: float = 0.0,
    num_points: int = 180,
) -> tuple[np.ndarray, np.ndarray]:
    """Compute 2D ecliptic top-down (x, y) coordinates in AU for a Keplerian ellipse."""
    e = float(np.clip(eccentricity, 0.0, 0.95))
    a = max(float(semi_major_axis), 0.1)
    nu = np.linspace(0, 2 * np.pi, num_points)
    r = (a * (1.0 - e**2)) / (1.0 + e * np.cos(nu))

    omega = np.deg2rad(perihelion_arg_deg)
    cap_omega = np.deg2rad(asc_node_deg)
    inc = np.deg2rad(inclination_deg)
    u = omega + nu

    x = r * (np.cos(cap_omega) * np.cos(u) - np.sin(cap_omega) * np.sin(u) * np.cos(inc))
    y = r * (np.sin(cap_omega) * np.cos(u) + np.cos(cap_omega) * np.sin(u) * np.cos(inc))
    return x, y


def solve_kepler_position(
    semi_major_axis: float,
    eccentricity: float,
    perihelion_arg_deg: float,
    asc_node_deg: float,
    inclination_deg: float,
    mean_anomaly_deg: float,
) -> tuple[float, float, float, float]:
    """Solve Kepler's equation to return (x_au, y_au, r_au, speed_kps)."""
    a = max(float(semi_major_axis), 0.1)
    e = float(np.clip(eccentricity, 0.0, 0.95))
    m_rad = np.deg2rad(mean_anomaly_deg % 360.0)

    # Newton-Raphson solver for M = E - e * sin(E).
    ecc_anom = m_rad if e < 0.8 else np.pi
    for _ in range(7):
        f = ecc_anom - e * np.sin(ecc_anom) - m_rad
        f_prime = 1.0 - e * np.cos(ecc_anom)
        ecc_anom -= f / max(f_prime, 1e-9)

    true_anom = 2.0 * np.arctan2(
        np.sqrt(1.0 + e) * np.sin(ecc_anom / 2.0),
        np.sqrt(1.0 - e) * np.cos(ecc_anom / 2.0),
    )
    r_au = a * (1.0 - e * np.cos(ecc_anom))

    omega = np.deg2rad(perihelion_arg_deg)
    cap_omega = np.deg2rad(asc_node_deg)
    inc = np.deg2rad(inclination_deg)
    u = omega + true_anom

    x_au = r_au * (np.cos(cap_omega) * np.cos(u) - np.sin(cap_omega) * np.sin(u) * np.cos(inc))
    y_au = r_au * (np.sin(cap_omega) * np.cos(u) + np.cos(cap_omega) * np.sin(u) * np.cos(inc))
    # Vis-viva equation: v = 29.7847 * sqrt(2/r - 1/a) km/s.
    speed_kps = 29.7847 * float(np.sqrt(max(2.0 / r_au - 1.0 / a, 0.0)))
    return float(x_au), float(y_au), float(r_au), float(speed_kps)


def format_distance(au: float, unit: str, decimals: int = 4) -> str:
    """Format an Astronomical Unit distance into AU, Metric (km), or Lunar (LD)."""
    if unit == "Metric (km)":
        km = au * 149_597_870.7
        return f"{km / 1_000_000.0:.2f} M km" if abs(km) >= 1_000_000.0 else f"{km:,.0f} km"
    if unit == "Lunar (LD)":
        return f"{au / 0.002569555:.1f} LD"
    return f"{au:.{decimals}f} AU"


def current_days_since_j2000() -> float:
    """Return days elapsed since J2000.0 (2000-01-01 12:00 UTC)."""
    now_ts = datetime.now(timezone.utc).timestamp()
    jd_now = now_ts / 86400.0 + 2440587.5
    return jd_now - 2451545.0


def build_orbital_radar_html(
    bg_asteroids: pd.DataFrame,
    selected_row: pd.Series,
    selected_name: str,
    semi_major_axis: float,
    eccentricity: float,
    diameter_km: float,
    velocity_kps: float,
    miss_distance_au: float,
    moid_au: float,
    is_threat: bool,
    threat_prob: float,
    animate: bool,
    realtime_mode: bool,
    palette: dict,
    radar_height: int = 560,
) -> tuple[str, dict]:
    """Build a client-side animated 2D Plotly radar HTML and return live telemetry."""
    fig = go.Figure()
    days_j2000 = current_days_since_j2000()

    # Trace 0: Sun at origin.
    fig.add_trace(
        go.Scatter(
            x=[0],
            y=[0],
            mode="markers+text",
            marker=dict(size=18, color=palette["sun"], line=dict(width=2, color=palette["border"])),
            text=["Sun"],
            textposition="bottom center",
            textfont=dict(color=palette["text"], size=11),
            name="Sun",
        )
    )

    # Earth J2000 real-time mean anomaly & orbit.
    earth_m0 = (357.52911 + 0.98560028 * days_j2000) % 360.0
    earth_x, earth_y = compute_2d_orbit(1.0, 0.0167086, perihelion_arg_deg=102.9373, num_points=240)
    ex0, ey0, _, earth_speed = solve_kepler_position(
        1.0, 0.0167086, 102.9373, 0.0, 0.0, earth_m0
    )

    fig.add_trace(
        go.Scatter(
            x=earth_x,
            y=earth_y,
            mode="lines",
            line=dict(color=palette["accent"], width=1.5, dash="dot"),
            name="Earth Orbit (1 AU)",
        )
    )
    earth_trace_idx = len(fig.data)
    fig.add_trace(
        go.Scatter(
            x=[ex0],
            y=[ey0],
            mode="markers",
            marker=dict(size=11, color=palette["accent"], line=dict(width=1.5, color=palette["text"])),
            hovertemplate=f"<b>Earth</b><br>X: %{{x:.5f}} AU<br>Y: %{{y:.5f}} AU<br>Speed: {earth_speed:.2f} km/s<extra></extra>",
            name="Earth",
        )
    )

    max_extent = 1.3
    bg_orbits_js: list[dict] = []
    bg_x_init, bg_y_init, bg_hover, bg_colors = [], [], [], []

    # 10 background asteroids with Keplerian orbits + real-time positions.
    for _, bg in bg_asteroids.iterrows():
        if bg["name"] == selected_name:
            continue
        bg_a = float(bg["semi_major_axis_au"])
        bg_e = float(bg["eccentricity"])
        bg_w = float(bg.get("perihelion_arg_deg", 0.0))
        bg_o = float(bg.get("asc_node_deg", 0.0))
        bg_i = float(bg.get("inclination_deg", 0.0))
        bg_period = float(bg.get("orbital_period_days") or (365.25 * (max(bg_a, 0.1) ** 1.5)))
        bg_m0 = float(bg.get("mean_anomaly_deg", 0.0))
        bg_m_now = (bg_m0 + (360.0 / max(bg_period, 1.0)) * days_j2000) % 360.0

        ox, oy = compute_2d_orbit(bg_a, bg_e, bg_w, bg_o, bg_i, num_points=140)
        max_extent = max(max_extent, float(np.max(np.abs(ox))), float(np.max(np.abs(oy))))

        fig.add_trace(
            go.Scatter(
                x=ox,
                y=oy,
                mode="lines",
                line=dict(color=palette["muted"], width=1),
                opacity=0.25,
                hoverinfo="skip",
                showlegend=False,
            )
        )

        bx0, by0, _, b_speed = solve_kepler_position(bg_a, bg_e, bg_w, bg_o, bg_i, bg_m_now)
        b_dist_earth = float(np.hypot(bx0 - ex0, by0 - ey0))
        bg_x_init.append(bx0)
        bg_y_init.append(by0)
        bg_hover.append(
            f"<b>{bg['name']}</b><br>Orbital Speed: {b_speed:.2f} km/s<br>Dist from Earth: {b_dist_earth:.4f} AU"
        )
        bg_colors.append(palette["bg_haz"] if int(bg["is_hazardous"]) == 1 else palette["bg_ast"])
        bg_orbits_js.append(
            {
                "a": bg_a,
                "e": bg_e,
                "w": bg_w,
                "o": bg_o,
                "i": bg_i,
                "m0": bg_m_now,
                "periodDays": max(bg_period, 1.0),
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
                text=bg_hover,
                hovertemplate="%{text}<br>X: %{x:.5f} AU | Y: %{y:.5f} AU<extra></extra>",
                name="10 Active Asteroids",
            )
        )

    # Highlighted selected asteroid.
    sel_w = float(selected_row.get("perihelion_arg_deg", 0.0))
    sel_o = float(selected_row.get("asc_node_deg", 0.0))
    sel_i = float(selected_row.get("inclination_deg", 0.0))
    sel_period = float(selected_row.get("orbital_period_days") or (365.25 * (max(semi_major_axis, 0.1) ** 1.5)))
    sel_m0 = float(selected_row.get("mean_anomaly_deg", 0.0))
    sel_m_now = (sel_m0 + (360.0 / max(sel_period, 1.0)) * days_j2000) % 360.0

    ast_x, ast_y = compute_2d_orbit(semi_major_axis, eccentricity, sel_w, sel_o, sel_i, num_points=200)
    max_extent = max(max_extent, float(np.max(np.abs(ast_x))), float(np.max(np.abs(ast_y)))) * 1.1
    ax0, ay0, ar0, sel_speed = solve_kepler_position(
        semi_major_axis, eccentricity, sel_w, sel_o, sel_i, sel_m_now
    )
    earth_dist_au = float(np.hypot(ax0 - ex0, ay0 - ey0))
    earth_dist_km = earth_dist_au * 149_597_870.7
    earth_dist_ld = earth_dist_au / 0.002569555

    orbit_color = palette["threat"] if is_threat else palette["safe"]
    marker_size = float(np.clip(10 + diameter_km * 3.0, 10, 22))
    verdict_text = "HAZARDOUS" if is_threat else "SAFE"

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
            x=[ax0],
            y=[ay0],
            mode="markers",
            marker=dict(
                size=marker_size,
                color=orbit_color,
                symbol="diamond",
                line=dict(width=1.5, color=palette["text"]),
            ),
            hovertemplate=(
                f"<b>{selected_name}</b> ({verdict_text} • {threat_prob * 100:.1f}%)<br>"
                f"Diameter: {diameter_km:.2f} km | Rel. Vel: {velocity_kps:.1f} km/s<br>"
                f"Orbital Speed: {sel_speed:.2f} km/s | Sun Dist: {ar0:.4f} AU<br>"
                f"Earth Dist (Live): {earth_dist_au:.4f} AU ({earth_dist_ld:.1f} LD)<br>"
                f"Miss Dist: {miss_distance_au:.4f} AU | MOID: {moid_au:.4f} AU<br>"
                f"Coords: (%{{x:.5f}}, %{{y:.5f}}) AU<extra></extra>"
            ),
            name=selected_name,
        )
    )

    fig.update_layout(
        template=palette["plotly_template"],
        paper_bgcolor=palette["bg"],
        plot_bgcolor=palette["plot_bg"],
        font=dict(color=palette["text"]),
        height=radar_height,
        margin=dict(l=20, r=20, t=30, b=80),
        uirevision="constant",
        xaxis=dict(
            title="X (AU)",
            range=[-max_extent, max_extent],
            gridcolor=palette["grid"],
            zerolinecolor=palette["zero"],
        ),
        yaxis=dict(
            title="Y (AU)",
            range=[-max_extent, max_extent],
            scaleanchor="x",
            scaleratio=1,
            gridcolor=palette["grid"],
            zerolinecolor=palette["zero"],
        ),
        legend=dict(
            orientation="h",
            yanchor="top",
            y=-0.14,
            xanchor="center",
            x=0.5,
            bgcolor=palette["card"],
            bordercolor=palette["border"],
            borderwidth=1,
        ),
    )

    fig_json = fig.to_json()
    sim_data = json.dumps(
        {
            "earth": {
                "a": 1.0,
                "e": 0.0167086,
                "w": 102.9373,
                "o": 0.0,
                "i": 0.0,
                "m0": earth_m0,
                "periodDays": 365.256,
                "idx": earth_trace_idx,
            },
            "bg": bg_orbits_js,
            "bgIdx": bg_trace_idx,
            "ast": {
                "a": semi_major_axis,
                "e": eccentricity,
                "w": sel_w,
                "o": sel_o,
                "i": sel_i,
                "m0": sel_m_now,
                "periodDays": max(sel_period, 1.0),
                "idx": ast_trace_idx,
            },
            "animate": animate,
            "realtime": realtime_mode,
            "maxExtent": max_extent,
        }
    )

    plotly_js = pyo.get_plotlyjs()
    html = f"""
    <!DOCTYPE html>
    <html>
    <head>
      <meta charset="utf-8" />
      <style>
        body {{ margin: 0; background-color: {palette['bg']}; overflow: hidden; font-family: sans-serif; }}
        #reset-view-btn {{
          position: absolute;
          bottom: 14px;
          left: 14px;
          z-index: 1000;
          background: {palette['card']};
          color: {palette['accent']};
          border: 1px solid {palette['border']};
          border-radius: 8px;
          padding: 5px 10px;
          font-size: 12px;
          font-weight: 600;
          cursor: pointer;
        }}
      </style>
      <script>{plotly_js}</script>
    </head>
    <body>
      <button id="reset-view-btn" title="Reset Radar Zoom & Pan">↺ Reset View</button>
      <div id="radar" style="width: 100%; height: {radar_height}px;"></div>
      <script>
        const fig = {fig_json};
        const sim = {sim_data};
        const el = document.getElementById("radar");
        document.getElementById("reset-view-btn").addEventListener("click", () => {{
          Plotly.relayout(el, {{
            "xaxis.range": [-sim.maxExtent, sim.maxExtent],
            "yaxis.range": [-sim.maxExtent, sim.maxExtent]
          }});
        }});

        function solveKeplerXY(orbit, daysElapsed) {{
          const mDeg = (orbit.m0 + (360.0 / orbit.periodDays) * daysElapsed) % 360.0;
          const mRad = (mDeg * Math.PI) / 180.0;
          const e = Math.min(Math.max(orbit.e, 0.0), 0.95);
          let E = e < 0.8 ? mRad : Math.PI;
          for (let k = 0; k < 6; k++) {{
            const f = E - e * Math.sin(E) - mRad;
            const fp = 1.0 - e * Math.cos(E);
            E -= f / Math.max(fp, 1e-9);
          }}
          const nu = 2.0 * Math.atan2(
            Math.sqrt(1.0 + e) * Math.sin(E / 2.0),
            Math.sqrt(1.0 - e) * Math.cos(E / 2.0)
          );
          const r = orbit.a * (1.0 - e * Math.cos(E));
          const w = (orbit.w * Math.PI) / 180.0;
          const o = (orbit.o * Math.PI) / 180.0;
          const inc = (orbit.i * Math.PI) / 180.0;
          const u = w + nu;
          const x = r * (Math.cos(o) * Math.cos(u) - Math.sin(o) * Math.sin(u) * Math.cos(inc));
          const y = r * (Math.sin(o) * Math.cos(u) + Math.cos(o) * Math.sin(u) * Math.cos(inc));
          return [x, y];
        }}

        let pauseUntil = 0;
        el.addEventListener("wheel", () => {{ pauseUntil = performance.now() + 350; }}, {{ passive: true }});

        Plotly.newPlot(el, fig.data, fig.layout, {{responsive: true, scrollZoom: true}}).then(() => {{
          el.on("plotly_relayout", () => {{ pauseUntil = performance.now() + 300; }});
          if (!sim.animate) return;
          const startMs = performance.now();
          const daysPerSec = sim.realtime ? (1.0 / 86400.0) : 25.0;
          const tickMs = sim.realtime ? 350 : 110;

          setInterval(() => {{
            const now = performance.now();
            if (now < pauseUntil) return;
            const elapsedSec = (now - startMs) / 1000.0;
            const daysElapsed = elapsedSec * daysPerSec;

            const [ex, ey] = solveKeplerXY(sim.earth, daysElapsed);
            const [ax, ay] = solveKeplerXY(sim.ast, daysElapsed);

            const traceIndices = [sim.earth.idx, sim.ast.idx];
            const xUpdates = [[ex], [ax]];
            const yUpdates = [[ey], [ay]];

            if (sim.bgIdx !== null && sim.bg.length > 0) {{
              const bx = [];
              const by = [];
              for (const b of sim.bg) {{
                const [px, py] = solveKeplerXY(b, daysElapsed);
                bx.push(px);
                by.push(py);
              }}
              traceIndices.push(sim.bgIdx);
              xUpdates.push(bx);
              yUpdates.push(by);
            }}

            Plotly.restyle(el, {{x: xUpdates, y: yUpdates}}, traceIndices);
          }}, tickMs);
        }});
      </script>
    </body>
    </html>
    """
    telemetry = {
        "x_au": ax0,
        "y_au": ay0,
        "r_au": ar0,
        "speed_kps": sel_speed,
        "earth_speed_kps": earth_speed,
        "earth_dist_au": earth_dist_au,
        "earth_dist_km": earth_dist_km,
        "earth_dist_ld": earth_dist_ld,
    }
    return html, telemetry


def main() -> None:
    st.title("☄️ NASAAT — NASA Asteroid Tracker")
    st.caption("Powered by NASA NeoWs API, Recall-Optimized Random Forest, and Plotly 2D")

    df = load_asteroids()
    bundle = load_model_bundle()
    model = bundle["model"]
    feature_cols = bundle["features"]
    threshold = bundle["threshold"]

    # Sidebar: Color Palette, Units, Asteroid selection, and What-If overrides.
    st.sidebar.header("Appearance & Units")
    palette_name = st.sidebar.selectbox("Color Palette", list(PALETTES.keys()))
    unit_mode = st.sidebar.selectbox("Distance Units", ["AU", "Metric (km)", "Lunar (LD)"])
    palette = PALETTES[palette_name]
    apply_palette_css(palette)

    st.sidebar.header("Target Selection")
    selected_name = st.sidebar.selectbox("Choose a NASA Asteroid", df["name"].tolist())
    row = df[df["name"] == selected_name].iloc[0]

    st.sidebar.header("What-If Simulator")
    defaults = {
        "wf_diam": float(min(row["diameter_avg_km"], 5.0)),
        "wf_vel": float(min(row["relative_velocity_kps"], 50.0)),
        "wf_miss": float(min(row["miss_distance_au"], 0.5)),
        "wf_moid": float(min(row["moid_au"], 0.5)),
        "wf_sma": float(np.clip(row["semi_major_axis_au"], 0.5, 4.0)),
        "wf_ecc": float(np.clip(row["eccentricity"], 0.0, 0.9)),
    }
    if st.session_state.get("wf_target") != selected_name:
        st.session_state["wf_target"] = selected_name
        st.session_state.update(defaults)

    def _reset_what_if() -> None:
        st.session_state.update(defaults)

    st.sidebar.button("↺ Reset Sliders", on_click=_reset_what_if, use_container_width=True)

    diameter = st.sidebar.slider("Avg Diameter (km)", 0.01, 5.0, step=0.01, key="wf_diam")
    velocity = st.sidebar.slider("Relative Velocity (km/s)", 1.0, 50.0, step=0.5, key="wf_vel")
    miss_dist = st.sidebar.slider("Miss Distance (AU)", 0.001, 0.5, step=0.005, key="wf_miss")
    moid = st.sidebar.slider("MOID (AU)", 0.001, 0.5, step=0.005, key="wf_moid")
    semi_major = st.sidebar.slider("Semi-Major Axis (AU)", 0.5, 4.0, step=0.05, key="wf_sma")
    eccentricity = st.sidebar.slider("Orbital Eccentricity", 0.0, 0.9, step=0.01, key="wf_ecc")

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

    # Radar controls: Animate, Real-Time 1:1 Positions, Fullscreen, & Glossary.
    ctrl_title, ctrl_rt, ctrl_anim, ctrl_full, ctrl_help = st.columns([2.1, 1.15, 0.8, 0.85, 0.85])
    ctrl_title.subheader(f"2D Top-Down Solar System Radar — {selected_name}")
    realtime_mode = ctrl_rt.toggle("⏱️ Real-Time (1:1)", value=False)
    animate = ctrl_anim.toggle("Animate", value=True)
    fullscreen_radar = ctrl_full.toggle("⛶ Fullscreen", value=False)
    with ctrl_help.popover("❓ Glossary"):
        st.markdown("### Threat Probability Formula")
        st.latex(r"P(\text{Hazardous} \mid \mathbf{x}) = \frac{1}{T}\sum_{t=1}^{T}\frac{n_{t,\text{haz}}(\mathbf{x})}{n_{t,\text{total}}(\mathbf{x})}")
        st.caption(f"Verdict is **HAZARDOUS** when $P \\ge {threshold * 100:.0f}\\%$ (Recall-optimized Random Forest).")
        st.markdown("### Orbital & Position Math")
        st.latex(r"M = E - e\sin E, \quad r = a(1 - e\cos E), \quad v = 29.7847\sqrt{\frac{2}{r} - \frac{1}{a}}\text{ km/s}")
        st.markdown(
            "- **AU (Astronomical Unit):** Average Earth–Sun distance (~149.6M km).\n"
            "- **LD (Lunar Distance):** Average Earth–Moon distance (~384,400 km).\n"
            "- **MOID:** Minimum Orbit Intersection Distance between the asteroid's orbit and Earth's orbit.\n"
            "- **Semi-Major Axis (a):** Half the longest diameter of the elliptical orbit.\n"
            "- **Eccentricity (e):** Orbit stretch (0 = circle, near 1 = very elongated).\n"
            "- **1:1 Real-Time:** Advances at true real-time speed; zoom in closely to watch live motion."
        )

    bg_asteroids = df.head(10)
    radar_height = 740 if fullscreen_radar else 560
    radar_html, telemetry = build_orbital_radar_html(
        bg_asteroids=bg_asteroids,
        selected_row=row,
        selected_name=selected_name,
        semi_major_axis=semi_major,
        eccentricity=eccentricity,
        diameter_km=diameter,
        velocity_kps=velocity,
        miss_distance_au=miss_dist,
        moid_au=moid,
        is_threat=is_threat,
        threat_prob=threat_prob,
        animate=animate,
        realtime_mode=realtime_mode,
        palette=palette,
        radar_height=radar_height,
    )

    def _render_radar() -> None:
        mode_label = "Live 1:1 Keplerian" if realtime_mode else "Live Telemetry"
        coord_scale = 149.5978707 if unit_mode == "Metric (km)" else (1.0 / 0.002569555 if unit_mode == "Lunar (LD)" else 1.0)
        coord_suffix = "M km" if unit_mode == "Metric (km)" else ("LD" if unit_mode == "Lunar (LD)" else "AU")
        st.caption(
            f"**{mode_label} ({unit_mode})** — "
            f"Earth Distance: `{format_distance(telemetry['earth_dist_au'], unit_mode)}` • "
            f"Sun Distance: `{format_distance(telemetry['r_au'], unit_mode)}` • "
            f"Orbital Speed: `{telemetry['speed_kps']:.2f} km/s` • "
            f"Coords: `({telemetry['x_au'] * coord_scale:+.3f}, {telemetry['y_au'] * coord_scale:+.3f}) {coord_suffix}`"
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
                marker_color=palette["accent"],
            )
        )
        imp_fig.update_layout(
            template=palette["plotly_template"],
            paper_bgcolor=palette["bg"],
            plot_bgcolor=palette["plot_bg"],
            font=dict(color=palette["text"]),
            height=340,
            margin=dict(l=10, r=10, t=10, b=10),
            xaxis_title="Random Forest Importance",
        )
        st.plotly_chart(imp_fig, use_container_width=True)

        st.subheader("Orbital Snapshot")
        st.write(
            f"- **Semi-Major Axis:** `{format_distance(semi_major, unit_mode, 2)}`\n"
            f"- **Eccentricity:** `{eccentricity:.2f}`\n"
            f"- **Inclination:** `{float(row['inclination_deg']):.1f}°`\n"
            f"- **MOID:** `{format_distance(moid, unit_mode, 4)}`\n"
            f"- **Miss Distance:** `{format_distance(miss_dist, unit_mode, 4)}`"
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
