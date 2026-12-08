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

import contextvars
import hmac
import logging
import os
import re
import uuid
from fastapi import FastAPI, HTTPException
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel, Field, model_validator
import numpy as np
import pandas as pd
from typing import List, Optional, Dict, Any
from app.secrets import get_secret
from app.agent import InventoryAIAgent
from app.mcp_server import (
    mcp,
    get_low_stock_reorder_list,
    forecast_sku_demand,
    get_inventory_valuation,
    lookup_sku_details,
    query_inventory_agent
)

_correlation_id_ctx: contextvars.ContextVar[str] = contextvars.ContextVar("correlation_id", default="-")
_trace_id_ctx: contextvars.ContextVar[str] = contextvars.ContextVar("trace_id", default="-")
_TRACEPARENT_RE = re.compile(r"^[0-9a-f]{2}-([0-9a-f]{32})-([0-9a-f]{16})-[0-9a-f]{2}$", re.IGNORECASE)


class TraceContextFilter(logging.Filter):
    def filter(self, record: logging.LogRecord) -> bool:
        record.correlation_id = _correlation_id_ctx.get()
        record.trace_id = _trace_id_ctx.get()
        return True


# Configure structured logging for Python FastAPI
logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s [%(levelname)s] [corr=%(correlation_id)s trace=%(trace_id)s] %(name)s - %(message)s"
)
_trace_filter = TraceContextFilter()
for _handler in logging.getLogger().handlers:
    _handler.addFilter(_trace_filter)
logger = logging.getLogger("app.main")
logger.addFilter(_trace_filter)

from app.branding import PRODUCT_NAME, MCP_SERVER_NAME

app = FastAPI(
    title=f"{PRODUCT_NAME} AI & Forecasting Service",
    description="Provides AI-driven demand forecasting, stock anomaly detection, and human-like RAG/LLM inventory assistant insights.",
    version="1.0.0"
)

from app.forecaster import compute_forecast
from app.grpc_server import start_grpc_server, stop_grpc_server

_grpc_server = None


@app.on_event("startup")
def on_startup():
    global _grpc_server
    _grpc_server = start_grpc_server(port=9083)


@app.on_event("shutdown")
def on_shutdown():
    stop_grpc_server(_grpc_server)

# Enable CORS for web dashboard access securely without wildcard origins (CWE-942)
allowed_origins_env = os.getenv("ALLOWED_ORIGINS", "http://localhost:8081,http://localhost:8080,http://127.0.0.1:8081,http://localhost:5173,http://localhost:3000")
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
async def trace_context_middleware(request: Request, call_next):
    traceparent = (request.headers.get("traceparent") or "").strip()
    correlation_id = (request.headers.get("X-Correlation-ID") or "").strip()
    trace_id = "-"

    match = _TRACEPARENT_RE.match(traceparent)
    if match:
        trace_id = match.group(1).lower()
    elif correlation_id:
        trace_id = correlation_id

    if not correlation_id:
        correlation_id = trace_id if trace_id != "-" else str(uuid.uuid4())

    corr_token = _correlation_id_ctx.set(correlation_id)
    trace_token = _trace_id_ctx.set(trace_id)
    try:
        response = await call_next(request)
        response.headers["X-Correlation-ID"] = correlation_id
        response.headers["Content-Security-Policy"] = "frame-ancestors 'self' http://localhost:* http://127.0.0.1:*;"
        if traceparent:
            response.headers["traceparent"] = traceparent
        return response
    finally:
        _correlation_id_ctx.reset(corr_token)
        _trace_id_ctx.reset(trace_token)


@app.middleware("http")
async def verify_api_key_middleware(request: Request, call_next):
    required_api_key = get_secret("FORECASTING_API_KEY")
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
    try:
        res = compute_forecast(
            sku=req.sku,
            historical_sales=req.historical_sales,
            horizon=req.horizon,
            lead_time_days=req.lead_time_days,
        )
    except ValueError as ve:
        logger.warning(
            "Insufficient historical sales provided for SKU: %s (count: %d). Rejecting forecast request.",
            req.sku,
            len(req.historical_sales) if req.historical_sales else 0,
        )
        raise HTTPException(status_code=422, detail=str(ve))

    logger.debug(
        "Forecast calculated for SKU %s: trend=%s, ROP=%.1f, horizon=%d",
        req.sku,
        res["trend"],
        res["reorder_point_recommendation"],
        req.horizon,
    )

    return ForecastResponse(
        sku=res["sku"],
        horizon=res["horizon"],
        predictions=res["predictions"],
        confidence_score=res["confidence_score"],
        trend=res["trend"],
        safety_stock_recommendation=res["safety_stock_recommendation"],
        reorder_point_recommendation=res["reorder_point_recommendation"],
        anomalies=res["anomalies"],
        confidence_interval_lower=res["confidence_interval_lower"],
        confidence_interval_upper=res["confidence_interval_upper"],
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
    logger.info("AI inventory assistant query received (len: %d)", len(req.query) if req.query else 0)
    logger.debug("AI query raw content: '%s'", req.query)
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
        "mcp_server_name": MCP_SERVER_NAME,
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
