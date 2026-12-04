# Copyright (c) 2026 Vivek Umrao.
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#     http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.

from typing import Any, Dict, List
import numpy as np
import pandas as pd


def compute_forecast(
    sku: str,
    historical_sales: List[float],
    horizon: int = 14,
    lead_time_days: int = 5,
) -> Dict[str, Any]:
    """
    Shared Holt-Winters / Croston demand forecasting kernel used by both REST and gRPC endpoints.
    """
    if not historical_sales or len(historical_sales) < 3:
        raise ValueError(
            f"Insufficient historical sales data for SKU '{sku}'. "
            "At least 3 transaction data points required to compute Holt-Winters trend and confidence intervals."
        )

    series = pd.Series(historical_sales, dtype=float)
    n = len(series)
    y = series.values
    std_dev = float(series.std()) if n > 1 else 0.0
    mean_val = float(series.mean())

    zero_count = np.sum(y == 0)
    is_intermittent = (zero_count / n) > 0.3

    predictions: List[float] = []
    lower_bound: List[float] = []
    upper_bound: List[float] = []

    if is_intermittent:
        non_zero_indices = np.where(y > 0)[0]
        if len(non_zero_indices) > 0:
            demand_sizes = y[non_zero_indices]
            intervals = np.diff(np.insert(non_zero_indices, 0, -1))
            alpha = 0.2
            z_est = demand_sizes[0]
            p_est = intervals[0] if len(intervals) > 0 else 1.0

            for i in range(1, len(demand_sizes)):
                z_est = alpha * demand_sizes[i] + (1 - alpha) * z_est
                p_est = alpha * intervals[i] + (1 - alpha) * p_est

            croston_forecast = max(0.1, z_est / max(1.0, p_est))
            for _ in range(1, horizon + 1):
                pred = round(float(croston_forecast), 2)
                margin = max(1.0, 1.96 * std_dev)
                predictions.append(pred)
                lower_bound.append(round(max(0.0, pred - margin), 2))
                upper_bound.append(round(pred + margin, 2))
            trend_str = "INTERMITTENT"
            model_version = "v1.1-croston"
        else:
            predictions = [0.0] * horizon
            lower_bound = [0.0] * horizon
            upper_bound = [0.0] * horizon
            trend_str = "STABLE"
            model_version = "v1.1-croston-zero"
    else:
        alpha, beta = 0.3, 0.1
        level = y[0]
        trend = y[1] - y[0] if n > 1 else 0.0

        for i in range(1, n):
            val = y[i]
            last_level = level
            level = alpha * val + (1 - alpha) * (level + trend)
            trend = beta * (level - last_level) + (1 - beta) * trend

        seasonal_factors = np.ones(7)
        if n >= 14:
            weekly_averages = [series[i::7].mean() for i in range(7)]
            overall_avg = series.mean()
            if overall_avg > 0:
                seasonal_factors = np.array([max(0.2, avg / overall_avg) for avg in weekly_averages])

        for step in range(1, horizon + 1):
            s_idx = (n + step - 1) % 7
            season_mult = seasonal_factors[s_idx] if n >= 14 else 1.0
            base_pred = max(0.0, level + (trend * step))
            pred = round(base_pred * season_mult, 2)
            margin = max(1.0, 1.96 * (std_dev if std_dev > 0 else 1.0) * np.sqrt(step * 0.5))
            predictions.append(pred)
            lower_bound.append(round(max(0.0, pred - margin), 2))
            upper_bound.append(round(pred + margin, 2))

        trend_str = "INCREASING" if trend > 0.2 else ("DECREASING" if trend < -0.2 else "STABLE")
        model_version = "v1.1-holt-winters-seasonal" if n >= 14 else "v1.1-holt-winters"

    anomalies: List[int] = []
    if std_dev > 0:
        z_scores = np.abs((y - mean_val) / std_dev)
        anomalies = [int(idx) for idx, z in enumerate(z_scores) if z > 2.0]

    safety_stock = round(1.65 * (std_dev if std_dev > 0 else 1.5) * np.sqrt(lead_time_days), 1)
    daily_demand = max(1.0, mean_val)
    reorder_point = round((daily_demand * lead_time_days) + safety_stock, 1)
    confidence = round(min(0.95, max(0.70, 0.90 - (std_dev / (mean_val + 1e-5) * 0.1))), 2)

    return {
        "sku": sku,
        "horizon": horizon,
        "predictions": predictions,
        "confidence_score": confidence,
        "trend": trend_str,
        "safety_stock_recommendation": safety_stock,
        "reorder_point_recommendation": reorder_point,
        "anomalies": anomalies,
        "confidence_interval_lower": lower_bound,
        "confidence_interval_upper": upper_bound,
        "model_version": model_version,
    }
