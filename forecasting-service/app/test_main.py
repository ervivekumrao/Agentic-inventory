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

import os
os.environ["ALLOW_INSECURE_DEV"] = "true"

from fastapi.testclient import TestClient
from app.main import app

client = TestClient(app)

def test_health_check():
    response = client.get("/health")
    assert response.status_code == 200
    assert response.json() == {"status": "healthy", "service": "forecasting-ai-service"}

def test_forecast_demand():
    payload = {
        "sku": "SKU-001",
        "historical_sales": [10.0, 12.0, 15.0, 14.0, 16.0],
        "horizon": 7,
        "lead_time_days": 5
    }
    response = client.post("/forecast", json=payload)
    assert response.status_code == 200
    data = response.json()
    assert data["sku"] == "SKU-001"
    assert data["horizon"] == 7
    assert len(data["predictions"]) == 7
    assert "safety_stock_recommendation" in data
    assert data["safety_stock_recommendation"] is not None
    assert "reorder_point_recommendation" in data
    assert "confidence_interval_lower" in data

def test_forecast_demand_empty():
    payload = {
        "sku": "SKU-EMPTY",
        "historical_sales": [],
        "horizon": 5
    }
    response = client.post("/forecast", json=payload)
    assert response.status_code == 422
    assert "Insufficient historical sales data" in response.json()["detail"]

def test_forecast_backtest():
    payload = {
        "sku": "SKU-BACKTEST",
        "historical_sales": [10.0, 12.0, 15.0, 14.0, 16.0, 18.0, 20.0, 22.0, 21.0, 23.0],
        "holdout_periods": 3
    }
    response = client.post("/forecast/backtest", json=payload)
    assert response.status_code == 200
    data = response.json()
    assert data["sku"] == "SKU-BACKTEST"
    assert data["holdout_periods"] == 3
    assert "wape" in data
    assert "mase" in data
    assert len(data["actuals"]) == 3
    assert len(data["predictions"]) == 3

def test_ai_inventory_assistant_low_stock():
    payload = {
        "query": "Which items are low in stock?",
        "inventory_context": [
            {"sku": "SKU-001", "name": "Laptop", "quantity": 3, "reorderThreshold": 10},
            {"sku": "SKU-002", "name": "Mouse", "quantity": 50, "reorderThreshold": 10}
        ]
    }
    response = client.post("/api/ai/inventory-assistant", json=payload)
    assert response.status_code == 200
    data = response.json()
    assert data["risk_level"] in ["HIGH", "CRITICAL"]
    assert "SKU-001" in data["answer"]

def test_ai_agent_chat_camel_case_compatibility():
    # Validates that Java's camelCase payload works seamlessly without 422 error
    payload = {
        "query": "Which items are low in stock?",
        "inventoryContext": [
            {"sku": "SKU-001", "name": "Laptop", "quantity": 3, "reorderThreshold": 10},
            {"sku": "SKU-002", "name": "Mouse", "quantity": 50, "reorderThreshold": 10}
        ],
        "catalogContext": [
            {"sku": "SKU-001", "price": 1000.0, "category": "Electronics"}
        ]
    }
    response = client.post("/api/ai/agent/chat", json=payload)
    assert response.status_code == 200
    data = response.json()
    assert data["risk_level"] in ["HIGH", "CRITICAL"]
    assert "SKU-001" in data["answer"]

def test_ai_agent_chat_top_n_sorted():
    payload = {
        "query": "can you show top 10 inventory data sorted by quantity",
        "inventoryContext": [
            {"sku": "SKU-001", "name": "Laptop", "quantity": 10, "reorderThreshold": 5, "price": 1000.0, "warehouseLocation": "Warehouse-North"},
            {"sku": "SKU-002", "name": "Mouse", "quantity": 50, "reorderThreshold": 10, "price": 25.0, "warehouseLocation": "Warehouse-South"}
        ]
    }
    response = client.post("/api/ai/agent/chat", json=payload)
    assert response.status_code == 200
    data = response.json()
    assert "Sorted by Quantity Descending" in data["answer"]
    assert "SKU-002" in data["answer"]
    assert data["answer"].index("SKU-002") < data["answer"].index("SKU-001")

def test_ai_agent_chat_which_item_has_highest_value():
    payload = {
        "query": "which item has highest value",
        "inventoryContext": [
            {"sku": "SKU-MONITOR", "name": "4K Monitor", "quantity": 50, "reorderThreshold": 10, "price": 300.0, "warehouseLocation": "Central-Hub"},
            {"sku": "SKU-LAPTOP", "name": "Laptop Pro", "quantity": 2, "reorderThreshold": 10, "price": 1500.0, "warehouseLocation": "Warehouse-North"}
        ]
    }
    response = client.post("/api/ai/agent/chat", json=payload)
    assert response.status_code == 200
    data = response.json()
    assert "Highest Value Inventory Item Analysis" in data["answer"]
    assert "SKU-MONITOR" in data["answer"]
    assert "SKU-LAPTOP" in data["answer"]

def test_ai_agent_chat_valuation():
    payload = {
        "query": "What is our total inventory value?",
        "inventory_context": [
            {"sku": "SKU-001", "name": "Laptop", "quantity": 10, "price": 1000.0, "reorderThreshold": 5}
        ]
    }
    response = client.post("/api/ai/agent/chat", json=payload)
    assert response.status_code == 200
    data = response.json()
    assert "10,000" in data["answer"] or "10000" in data["answer"] or "Total" in data["answer"]

def test_forecast_demand_seasonal():
    payload = {
        "sku": "SKU-SEASONAL",
        "historical_sales": [10.0, 12.0, 15.0, 14.0, 16.0, 18.0, 20.0, 11.0, 13.0, 16.0, 15.0, 17.0, 19.0, 21.0],
        "horizon": 7,
        "lead_time_days": 5
    }
    response = client.post("/forecast", json=payload)
    assert response.status_code == 200
    data = response.json()
    assert data["sku"] == "SKU-SEASONAL"
    assert data["horizon"] == 7
    assert len(data["predictions"]) == 7

def test_ai_agent_chat_lowes_value_item():
    payload = {
        "query": "lowes value item",
        "inventoryContext": [
            {"sku": "SKU-CHEAP", "name": "Cable", "quantity": 10, "reorderThreshold": 5, "price": 5.0, "warehouseLocation": "Warehouse-North"},
            {"sku": "SKU-EXPENSIVE", "name": "Server", "quantity": 10, "reorderThreshold": 2, "price": 5000.0, "warehouseLocation": "Central-Hub"}
        ]
    }
    response = client.post("/api/ai/agent/chat", json=payload)
    assert response.status_code == 200
    data = response.json()
    assert "Lowest Value Inventory Item Analysis" in data["answer"]
    assert "SKU-CHEAP" in data["answer"]
    assert data["answer"].index("SKU-CHEAP") < data["answer"].index("SKU-EXPENSIVE")

def test_active_learning_feedback():
    feedback_payload = {
        "originalQuery": "custom un-trained query test",
        "userCorrection": "show lowest unit price items",
        "correctedIntent": "CUSTOM_SORT_FILTER",
        "sortField": "price",
        "sortOrder": "asc",
        "rating": "THUMBS_DOWN"
    }
    fb_res = client.post("/api/ai/feedback", json=feedback_payload)
    assert fb_res.status_code == 200

    query_payload = {
        "query": "custom un-trained query test",
        "inventoryContext": [
            {"sku": "SKU-CHEAP", "name": "Cable", "quantity": 10, "reorderThreshold": 5, "price": 5.0, "warehouseLocation": "Warehouse-North"},
            {"sku": "SKU-EXPENSIVE", "name": "Server", "quantity": 10, "reorderThreshold": 2, "price": 5000.0, "warehouseLocation": "Central-Hub"}
        ]
    }
    chat_res = client.post("/api/ai/agent/chat", json=query_payload)
    assert chat_res.status_code == 200
    data = chat_res.json()
    assert "SKU-CHEAP" in data["answer"]
    assert data["answer"].index("SKU-CHEAP") < data["answer"].index("SKU-EXPENSIVE")

def test_admin_get_loggers():
    response = client.get("/api/admin/loggers")
    assert response.status_code == 200
    data = response.json()
    assert "loggers" in data
    assert "root" in data["loggers"]
    assert "app.main" in data["loggers"]

def test_admin_set_logger_level():
    response = client.post("/api/admin/loggers/app.agent", json={"level": "DEBUG"})
    assert response.status_code == 200
    data = response.json()
    assert data["name"] == "app.agent"
    assert data["configuredLevel"] == "DEBUG"

    get_res = client.get("/api/admin/loggers/app.agent")
    assert get_res.status_code == 200

def test_async_fake_llm_provider_route():
    from app.llm.fake import FakeLlmProvider
    from app.main import agent
    orig_provider = getattr(agent, "active_provider", None)
    fake_answer = "Mocked Fake LLM Response for Testing"
    agent.active_provider = FakeLlmProvider(answer=fake_answer)

    try:
        payload = {
            "query": "General question requiring LLM reasoning",
            "inventory_context": [{"sku": "SKU-001", "quantity": 10}]
        }
        response = client.post("/api/ai/agent/chat", json=payload)
        assert response.status_code == 200
        data = response.json()
        assert "answer" in data
        assert fake_answer in data["answer"]
    finally:
        agent.active_provider = orig_provider


def test_traceparent_and_correlation_id_propagation():
    traceparent = "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01"
    response = client.get(
        "/health",
        headers={
            "traceparent": traceparent,
            "X-Correlation-ID": "corr-abc-123"
        }
    )
    assert response.status_code == 200
    assert response.headers.get("X-Correlation-ID") == "corr-abc-123"
    assert response.headers.get("traceparent") == traceparent

