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

import hmac
import logging
import os
from fastapi import FastAPI, HTTPException
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel, Field, model_validator
import numpy as np
import pandas as pd
from typing import List, Optional, Dict, Any
from app.agent import InventoryAIAgent
from app.mcp_server import (
    mcp,
    get_low_stock_reorder_list,
    forecast_sku_demand,
    get_inventory_valuation,
    lookup_sku_details,
    query_inventory_agent
)

# Configure structured logging for Python FastAPI
logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s [%(levelname)s] %(name)s - %(message)s"
)
logger = logging.getLogger("app.main")

app = FastAPI(
    title="Smart Inventory AI & Forecasting Service",
    description="Provides AI-driven demand forecasting, stock anomaly detection, and human-like RAG/LLM inventory assistant insights.",
    version="1.0.0"
)

# Enable CORS for web dashboard access securely without wildcard origins (CWE-942)
allowed_origins_env = os.getenv("ALLOWED_ORIGINS", "http://localhost:8080,http://127.0.0.1:8080,http://localhost:3000")
allowed_origins = [origin.strip() for origin in allowed_origins_env.split(",") if origin.strip()]

app.add_middleware(
    CORSMiddleware,
    allow_origins=allowed_origins,
    allow_credentials=False,
    allow_methods=["GET", "POST", "PUT", "DELETE", "OPTIONS"],
    allow_headers=["*"],
)

from fastapi import Request
from fastapi.responses import JSONResponse

@app.middleware("http")
async def verify_api_key_middleware(request: Request, call_next):
    required_api_key = os.getenv("FORECASTING_API_KEY")
    allow_insecure_dev = os.getenv("ALLOW_INSECURE_DEV", "false").lower() == "true"
    exempt_paths = ["/health", "/docs", "/openapi.json", "/redoc"]

    if request.url.path not in exempt_paths:
        if not allow_insecure_dev:
            if not required_api_key:
                return JSONResponse(status_code=401, content={"detail": "Unauthorized: FORECASTING_API_KEY is not configured on server."})
            provided_key = request.headers.get("X-API-KEY") or ""
            if not hmac.compare_digest(provided_key, required_api_key):
                return JSONResponse(status_code=401, content={"detail": "Unauthorized: Invalid or missing X-API-KEY header."})
    return await call_next(request)

agent = InventoryAIAgent()

class LoggerLevelRequest(BaseModel):
    level: str

class LlmProviderSwitchRequest(BaseModel):
    provider: str
    model: Optional[str] = None

class ForecastRequest(BaseModel):
    sku: str = Field(..., max_length=128)
    historical_sales: List[float] = Field(..., max_length=1000)
    horizon: int = Field(14, ge=1, le=365)
    lead_time_days: int = Field(5, ge=0, le=180)

class ForecastResponse(BaseModel):
    sku: str
    horizon: int
    predictions: List[float]
    confidence_score: float
    trend: str
    safety_stock_recommendation: Optional[float] = None
    reorder_point_recommendation: Optional[float] = None
    anomalies: Optional[List[int]] = None
    confidence_interval_lower: Optional[List[float]] = None
    confidence_interval_upper: Optional[List[float]] = None

class ForecastBacktestRequest(BaseModel):
    sku: str = Field(..., max_length=128)
    historical_sales: List[float] = Field(..., max_length=1000)
    holdout_periods: int = Field(7, ge=1, le=365)

class ForecastBacktestResponse(BaseModel):
    sku: str
    holdout_periods: int
    wape: float
    mase: float
    naive_baseline_wape: float
    actuals: List[float]
    predictions: List[float]

class AIAgentQueryRequest(BaseModel):
    query: str
    inventory_context: Optional[List[Dict[str, Any]]] = None
    catalog_context: Optional[List[Dict[str, Any]]] = None
    system_instruction: Optional[str] = None
    conversation_history: Optional[List[Dict[str, str]]] = None

    @model_validator(mode="before")
    @classmethod
    def handle_camel_case(cls, values: Any) -> Any:
        if isinstance(values, dict):
            if "inventoryContext" in values and "inventory_context" not in values:
                values["inventory_context"] = values["inventoryContext"]
            if "catalogContext" in values and "catalog_context" not in values:
                values["catalog_context"] = values["catalogContext"]
            if "systemInstruction" in values and "system_instruction" not in values:
                values["system_instruction"] = values["systemInstruction"]
            if "conversationHistory" in values and "conversation_history" not in values:
                values["conversation_history"] = values["conversationHistory"]
            if "inventory_context" not in values or values["inventory_context"] is None:
                values["inventory_context"] = []
        return values

class AIAgentQueryResponse(BaseModel):
    answer: str
    recommendations: List[str]
    risk_level: str
    riskLevel: Optional[str] = None
    tool_calls: Optional[List[Dict[str, Any]]] = None
    toolCalls: Optional[List[Dict[str, Any]]] = None
    data_scope: Optional[Dict[str, Any]] = None
    dataScope: Optional[Dict[str, Any]] = None
    unverified: Optional[bool] = False

class UserFeedbackRequest(BaseModel):
    original_query: Optional[str] = None
    originalQuery: Optional[str] = None
    user_correction: Optional[str] = None
    userCorrection: Optional[str] = None
    corrected_intent: Optional[str] = "CUSTOM_SORT_FILTER"
    correctedIntent: Optional[str] = "CUSTOM_SORT_FILTER"
    sort_field: Optional[str] = None
    sortField: Optional[str] = None
    sort_order: Optional[str] = None
    sortOrder: Optional[str] = None
    rating: Optional[str] = "THUMBS_DOWN"

    @model_validator(mode="before")
    @classmethod
    def handle_camel_case_feedback(cls, values: Any) -> Any:
        if isinstance(values, dict):
            if "originalQuery" in values and "original_query" not in values:
                values["original_query"] = values["originalQuery"]
            if "userCorrection" in values and "user_correction" not in values:
                values["user_correction"] = values["userCorrection"]
            if "correctedIntent" in values and "corrected_intent" not in values:
                values["corrected_intent"] = values["correctedIntent"]
            if "sortField" in values and "sort_field" not in values:
                values["sort_field"] = values["sortField"]
            if "sortOrder" in values and "sort_order" not in values:
                values["sort_order"] = values["sortOrder"]
        return values

@app.post("/admin/llm")
def switch_llm_provider(req: LlmProviderSwitchRequest):
    """
    Atomically updates active LLM provider configuration at runtime.
    """
    try:
        from app.llm.registry import get_llm_provider
        new_provider = get_llm_provider(req.provider, req.model)
        agent.active_provider = new_provider
        logger.info("Switched LLM provider to '%s' with model '%s'", req.provider, req.model)
        return {
            "status": "SUCCESS",
            "active_provider": req.provider,
            "active_model": req.model or os.getenv("LLM_MODEL")
        }
    except ValueError as ve:
        raise HTTPException(status_code=400, detail=str(ve))
    except Exception as e:
        raise HTTPException(status_code=500, detail=f"Failed to switch LLM provider: {e}")

# --- REST Logging Management Endpoints ---

@app.get("/api/admin/loggers")
def get_loggers():
    """
    Returns a dictionary of all registered Python loggers and their effective / configured log levels.
    """
    logger.debug("GET /api/admin/loggers requested")
    loggers_info = {}
    root_logger = logging.getLogger()
    loggers_info["root"] = {
        "effectiveLevel": logging.getLevelName(root_logger.getEffectiveLevel()),
        "configuredLevel": logging.getLevelName(root_logger.level) if root_logger.level != logging.NOTSET else "NOTSET"
    }

    # Pre-register app loggers if not yet accessed
    for app_name in ["app.main", "app.agent", "uvicorn", "uvicorn.access", "fastapi"]:
        logging.getLogger(app_name)

    for name in sorted(logging.Logger.manager.loggerDict.keys()):
        log_obj = logging.getLogger(name)
        loggers_info[name] = {
            "effectiveLevel": logging.getLevelName(log_obj.getEffectiveLevel()),
            "configuredLevel": logging.getLevelName(log_obj.level) if log_obj.level != logging.NOTSET else "NOTSET"
        }
    return {"loggers": loggers_info}

@app.get("/api/admin/loggers/{logger_name}")
def get_logger_level(logger_name: str):
    """
    Retrieves effective and configured log level for a specific logger.
    """
    logger.debug("GET /api/admin/loggers/%s requested", logger_name)
    log_obj = logging.getLogger(logger_name if logger_name != "root" else "")
    return {
        "name": logger_name,
        "effectiveLevel": logging.getLevelName(log_obj.getEffectiveLevel()),
        "configuredLevel": logging.getLevelName(log_obj.level) if log_obj.level != logging.NOTSET else "NOTSET"
    }

@app.post("/api/admin/loggers/{logger_name}")
def set_logger_level(logger_name: str, req: LoggerLevelRequest):
    """
    Dynamically updates the log level of a target logger at runtime without restarting the service.
    """
    target_logger = logging.getLogger(logger_name if logger_name != "root" else "")
    level_str = req.level.upper()
    valid_levels = {
        "TRACE": logging.DEBUG,
        "DEBUG": logging.DEBUG,
        "INFO": logging.INFO,
        "WARN": logging.WARNING,
        "WARNING": logging.WARNING,
        "ERROR": logging.ERROR,
        "CRITICAL": logging.CRITICAL,
        "OFF": logging.CRITICAL + 10,
        "NOTSET": logging.NOTSET
    }
    if level_str not in valid_levels:
        raise HTTPException(status_code=400, detail=f"Invalid log level '{req.level}'. Valid levels: {list(valid_levels.keys())}")

    target_logger.setLevel(valid_levels[level_str])
    logger.info("Dynamically updated logger '%s' level to %s", logger_name, level_str)
    return {
        "name": logger_name,
        "configuredLevel": level_str,
        "effectiveLevel": logging.getLevelName(target_logger.getEffectiveLevel())
    }

# --- Service Functional Endpoints ---

@app.post("/forecast", response_model=ForecastResponse)
def forecast_demand(req: ForecastRequest):
    """
    Performs machine learning demand forecasting, trend modeling,
    statistical anomaly detection, and safety stock / reorder point calculations.
    """
    logger.info("Demand forecast requested for SKU: %s over horizon: %d days", req.sku, req.horizon)
    if not req.historical_sales or len(req.historical_sales) < 3:
        logger.warning("Insufficient historical sales provided for SKU: %s (count: %d). Rejecting forecast request.", req.sku, len(req.historical_sales) if req.historical_sales else 0)
        raise HTTPException(
            status_code=422,
            detail=f"Insufficient historical sales data for SKU '{req.sku}'. At least 3 transaction data points required to compute Holt-Winters trend and confidence intervals."
        )

    series = pd.Series(req.historical_sales, dtype=float)
    n = len(series)
    y = series.values
    std_dev = float(series.std()) if n > 1 else 0.0
    mean_val = float(series.mean())

    # 1. Advanced Model Selection: Intermittent (Croston) vs Seasonal Holt-Winters / Exponential Smoothing
    zero_count = np.sum(y == 0)
    is_intermittent = (zero_count / n) > 0.3

    predictions = []
    lower_bound = []
    upper_bound = []

    if is_intermittent:
        # Croston's Method for intermittent demand forecasting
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
            for step in range(1, req.horizon + 1):
                pred = round(float(croston_forecast), 2)
                margin = max(1.0, 1.96 * std_dev)
                predictions.append(pred)
                lower_bound.append(round(max(0.0, pred - margin), 2))
                upper_bound.append(round(pred + margin, 2))
            trend_str = "INTERMITTENT"
        else:
            predictions = [0.0] * req.horizon
            lower_bound = [0.0] * req.horizon
            upper_bound = [0.0] * req.horizon
            trend_str = "STABLE"
    else:
        # Holt-Winters / Double-Exponential Smoothing
        alpha, beta = 0.3, 0.1
        level = y[0]
        trend = y[1] - y[0] if n > 1 else 0.0

        for i in range(1, n):
            val = y[i]
            last_level = level
            level = alpha * val + (1 - alpha) * (level + trend)
            trend = beta * (level - last_level) + (1 - beta) * trend

        # Apply weekly seasonal index if history >= 14
        seasonal_factors = np.ones(7)
        if n >= 14:
            weekly_averages = [series[i::7].mean() for i in range(7)]
            overall_avg = series.mean()
            if overall_avg > 0:
                seasonal_factors = np.array([max(0.2, avg / overall_avg) for avg in weekly_averages])

        for step in range(1, req.horizon + 1):
            s_idx = (n + step - 1) % 7
            season_mult = seasonal_factors[s_idx] if n >= 14 else 1.0
            base_pred = max(0.0, level + (trend * step))
            pred = round(base_pred * season_mult, 2)
            margin = max(1.0, 1.96 * (std_dev if std_dev > 0 else 1.0) * np.sqrt(step * 0.5))
            predictions.append(pred)
            lower_bound.append(round(max(0.0, pred - margin), 2))
            upper_bound.append(round(pred + margin, 2))

        slope = trend
        trend_str = "INCREASING" if slope > 0.2 else ("DECREASING" if slope < -0.2 else "STABLE")

    # 2. Anomaly Detection (Z-score > 2.0)
    anomalies = []
    if std_dev > 0:
        z_scores = np.abs((y - mean_val) / std_dev)
        anomalies = [int(idx) for idx, z in enumerate(z_scores) if z > 2.0]

    # 3. Dynamic Safety Stock Formula (Z = 1.65 for 95% service level)
    lead_time = req.lead_time_days
    safety_stock = round(1.65 * (std_dev if std_dev > 0 else 1.5) * np.sqrt(lead_time), 1)
    daily_demand = max(1.0, mean_val)
    reorder_point = round((daily_demand * lead_time) + safety_stock, 1)

    confidence = round(min(0.95, max(0.70, 0.90 - (std_dev / (mean_val + 1e-5) * 0.1))), 2)

    logger.debug("Forecast calculated for SKU %s: trend=%s, ROP=%.1f, horizon=%d", req.sku, trend_str, reorder_point, req.horizon)

    return ForecastResponse(
        sku=req.sku,
        horizon=req.horizon,
        predictions=predictions,
        confidence_score=confidence,
        trend=trend_str,
        safety_stock_recommendation=safety_stock,
        reorder_point_recommendation=reorder_point,
        anomalies=anomalies,
        confidence_interval_lower=lower_bound,
        confidence_interval_upper=upper_bound
    )

@app.post("/forecast/backtest", response_model=ForecastBacktestResponse)
def backtest_forecast(req: ForecastBacktestRequest):
    """
    Evaluates forecasting accuracy against holdout actuals, returning WAPE and MASE error metrics.
    """
    sales = req.historical_sales
    holdout = req.holdout_periods

    if not sales or len(sales) <= holdout or holdout < 1:
        raise HTTPException(
            status_code=422,
            detail=f"Insufficient history for backtest. Total points: {len(sales) if sales else 0}, holdout: {holdout}."
        )

    train = sales[:-holdout]
    actuals = sales[-holdout:]

    forecast_req = ForecastRequest(sku=req.sku, historical_sales=train, horizon=holdout)
    fc_res = forecast_demand(forecast_req)
    preds = fc_res.predictions[:holdout]

    total_actual = sum(actuals)
    abs_errors = [abs(a - p) for a, p in zip(actuals, preds)]
    wape = round(sum(abs_errors) / (total_actual + 1e-5), 4)

    naive_preds = [train[-1]] * holdout
    naive_abs_errors = [abs(a - p) for a, p in zip(actuals, naive_preds)]
    naive_wape = round(sum(naive_abs_errors) / (total_actual + 1e-5), 4)

    naive_mae_in_sample = float(np.mean(np.abs(np.diff(train)))) if len(train) > 1 else 1.0
    mase = round(float(np.mean(abs_errors)) / (naive_mae_in_sample + 1e-5), 4)

    return ForecastBacktestResponse(
        sku=req.sku,
        holdout_periods=holdout,
        wape=wape,
        mase=mase,
        naive_baseline_wape=naive_wape,
        actuals=actuals,
        predictions=preds
    )

@app.post("/api/ai/inventory-assistant", response_model=AIAgentQueryResponse)
@app.post("/api/ai/agent/chat", response_model=AIAgentQueryResponse)
async def ai_inventory_assistant(req: AIAgentQueryRequest):
    """
    RAG / Agentic AI assistant that analyzes inventory and catalog context
    to answer operational questions, handle complex requests, and generate natural, human-like replies.
    """
    logger.info("AI inventory assistant query received: '%s'", req.query)
    inv_ctx = req.inventory_context or []
    data_scope = {
        "scope": "SAMPLED" if len(inv_ctx) >= 250 else "FULL",
        "rowCount": len(inv_ctx)
    }

    res = await agent.process_query(
        query=req.query,
        inventory_context=inv_ctx,
        catalog_context=req.catalog_context,
        system_instruction=req.system_instruction
    )
    logger.info("AI assistant query processed. Risk level: %s", res.get("risk_level", "LOW"))

    tool_calls = res.get("tool_calls")
    unverified = res.get("unverified", False)

    return AIAgentQueryResponse(
        answer=res.get("answer", ""),
        recommendations=res.get("recommendations", []),
        risk_level=res.get("risk_level", "LOW"),
        riskLevel=res.get("risk_level", "LOW"),
        tool_calls=tool_calls,
        toolCalls=tool_calls,
        data_scope=data_scope,
        dataScope=data_scope,
        unverified=unverified
    )

@app.post("/api/ai/agent/chat", response_model=AIAgentQueryResponse)
async def ai_agent_chat(req: AIAgentQueryRequest):
    """
    Interactive chat interface for the AI Agent.
    """
    logger.debug("Routing chat request to ai_inventory_assistant")
    return await ai_inventory_assistant(req)

@app.post("/api/ai/feedback")
def process_user_feedback(req: UserFeedbackRequest):
    """
    Ingests user interaction feedback and updates active learning memory.
    """
    payload = req.model_dump()
    logger.info("Active learning feedback received: %s", payload)
    agent.sync_feedback(payload)
    return {"status": "success", "message": "Feedback ingested into active learning memory"}

@app.get("/health")
def health_check():
    logger.debug("Health check requested")
    return {"status": "healthy", "service": "forecasting-ai-service"}


class MCPToolCallRequest(BaseModel):
    tool_name: str
    arguments: Dict[str, Any] = Field(default_factory=dict)


@app.get("/mcp/info")
def get_mcp_info():
    """
    Returns MCP server metadata and available tool declarations.
    """
    return {
        "mcp_server_name": "SmartInventoryAgent",
        "status": "active",
        "tools": [
            {
                "name": "get_low_stock_reorder_list",
                "description": "Identifies stock items below reorder point and estimates procurement deficit cost.",
                "parameters": {"deficit_multiplier": "float (default: 2.0)"}
            },
            {
                "name": "forecast_sku_demand",
                "description": "Calculates demand forecast, safety stock (Z=1.65), ROP, and anomalies.",
                "parameters": {"sku": "str", "historical_sales": "list", "horizon": "int (default: 14)", "lead_time_days": "int (default: 5)"}
            },
            {
                "name": "get_inventory_valuation",
                "description": "Computes total inventory holding valuation and warehouse asset distribution.",
                "parameters": {"inventory_context": "list"}
            },
            {
                "name": "lookup_sku_details",
                "description": "Searches for a specific SKU and returns its stock ledger card.",
                "parameters": {"sku": "str", "inventory_context": "list"}
            },
            {
                "name": "query_inventory_agent",
                "description": "Processes natural language queries via intent classification and local synthesis.",
                "parameters": {"query": "str", "inventory_context": "list (optional)"}
            }
        ]
    }


@app.post("/mcp/tools/execute")
def execute_mcp_tool(req: MCPToolCallRequest):
    """
    Direct execution endpoint for MCP tools over JSON HTTP protocol.
    """
    name = req.tool_name
    args = req.arguments
    logger.info("Executing MCP tool: '%s'", name)
    if name == "get_low_stock_reorder_list":
        return get_low_stock_reorder_list(
            inventory_context=args.get("inventory_context", []),
            deficit_multiplier=float(args.get("deficit_multiplier", 2.0))
        )
    elif name == "forecast_sku_demand":
        return forecast_sku_demand(
            sku=args.get("sku", ""),
            historical_sales=args.get("historical_sales", []),
            horizon=int(args.get("horizon", 14)),
            lead_time_days=int(args.get("lead_time_days", 5))
        )
    elif name == "get_inventory_valuation":
        return get_inventory_valuation(inventory_context=args.get("inventory_context", []))
    elif name == "lookup_sku_details":
        return lookup_sku_details(
            sku=args.get("sku", ""),
            inventory_context=args.get("inventory_context", [])
        )
    elif name == "query_inventory_agent":
        return query_inventory_agent(
            query=args.get("query", ""),
            inventory_context=args.get("inventory_context"),
            catalog_context=args.get("catalog_context")
        )
    else:
        raise HTTPException(status_code=404, detail=f"MCP tool '{name}' not found")


if __name__ == "__main__":
    import sys
    import uvicorn

    if "--mcp-stdio" in sys.argv:
        if mcp:
            print("Starting MCP Server in stdio mode...", file=sys.stderr)
            mcp.run(transport="stdio")
        else:
            print("MCP SDK not installed.", file=sys.stderr)
            sys.exit(1)
    else:
        uvicorn.run(app, host="0.0.0.0", port=8000)
