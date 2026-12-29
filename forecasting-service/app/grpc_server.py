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

import concurrent.futures
import hmac
import logging
import os
import sys
from typing import Optional
import grpc

from app.secrets import get_secret
from app.forecaster import compute_forecast

logger = logging.getLogger(__name__)

current_dir = os.path.dirname(os.path.abspath(__file__))
if current_dir not in sys.path:
    sys.path.insert(0, current_dir)

try:
    import forecasting_pb2
    import forecasting_pb2_grpc
except ImportError:
    try:
        from app import forecasting_pb2, forecasting_pb2_grpc
    except ImportError:
        forecasting_pb2 = None
        forecasting_pb2_grpc = None

try:
    from grpc_health.v1 import health, health_pb2, health_pb2_grpc
except ImportError:
    health = None
    health_pb2 = None
    health_pb2_grpc = None


class InternalTokenServerInterceptor(grpc.ServerInterceptor):
    """Validates X-Internal-Token gRPC metadata for internal service calls while allowing health probes."""

    def __init__(self, expected_token: Optional[str] = None):
        self._explicit_token = expected_token

    def intercept_service(self, continuation, handler_call_details):
        method = handler_call_details.method or ""
        if method.startswith("/grpc.health.v1.Health/"):
            return continuation(handler_call_details)

        allow_insecure_dev = os.getenv("ALLOW_INSECURE_DEV", "false").lower() == "true"
        fallback = "internal-secret-token" if allow_insecure_dev else ""
        expected = (
            self._explicit_token
            if self._explicit_token is not None
            else get_secret("GRPC_INTERNAL_AUTH_TOKEN", fallback)
        )
        if not allow_insecure_dev and expected == "internal-secret-token":
            expected = ""
        metadata = dict(handler_call_details.invocation_metadata or [])
        provided = metadata.get("x-internal-token", "")
        if not expected or not provided or not hmac.compare_digest(provided, expected):
            logger.warning("gRPC call rejected on %s: invalid or missing x-internal-token", method)

            def reject(request, context):
                context.abort(grpc.StatusCode.UNAUTHENTICATED, "Invalid or missing X-Internal-Token")

            return grpc.unary_unary_rpc_method_handler(reject)

        return continuation(handler_call_details)


class ForecastingServicer:
    def __init__(self, feedback_store=None, pb2_module=None):
        self.feedback_store = feedback_store if feedback_store is not None else []
        self._pb2 = pb2_module or forecasting_pb2

    def GenerateForecast(self, request, context):
        sku = (request.sku or "").strip()
        if not sku:
            context.abort(grpc.StatusCode.INVALID_ARGUMENT, "SKU is required")

        historical = [float(v) for v in request.historical_sales]
        horizon = request.horizon if request.horizon > 0 else 30

        if len(historical) >= 3:
            res = compute_forecast(sku=sku, historical_sales=historical, horizon=horizon)
            demand = int(round(sum(res["predictions"])))
            confidence = float(res["confidence_score"])
            model_version = str(res["model_version"])
        else:
            avg = sum(historical) / max(len(historical), 1) if historical else 10.0
            demand = int(round(avg * horizon))
            confidence = 0.65 if historical else 0.50
            model_version = "v1.1-short-series-fallback"

        pb2 = self._pb2 or forecasting_pb2
        if pb2:
            return pb2.GenerateForecastResponse(
                sku=sku,
                forecasted_demand=demand,
                confidence_score=confidence,
                model_version=model_version,
            )
        return None

    def SubmitFeedback(self, request, context):
        query = (request.original_query or "").strip()
        if not query:
            context.abort(grpc.StatusCode.INVALID_ARGUMENT, "original_query is required")

        self.feedback_store.append({
            "original_query": query,
            "user_correction": request.user_correction,
            "corrected_intent": request.corrected_intent,
            "sort_field": request.sort_field,
            "sort_order": request.sort_order,
            "rating": request.rating,
        })
        logger.info("gRPC Feedback received: query=%s, correction=%s", query, request.user_correction)

        pb2 = self._pb2 or forecasting_pb2
        if pb2:
            return pb2.SubmitFeedbackResponse(
                status="SUCCESS",
                message="Feedback received",
            )
        return None


def create_grpc_server(
    port: int = 9083,
    bind_host: str = "0.0.0.0",
    pb2_module=None,
    pb2_grpc_module=None,
    expected_token: Optional[str] = None,
):
    grpc_mod = pb2_grpc_module or forecasting_pb2_grpc
    if not grpc_mod:
        logger.warning("gRPC stubs not found, skipping gRPC server initialization")
        return None, 0

    server = grpc.server(
        concurrent.futures.ThreadPoolExecutor(max_workers=10),
        interceptors=[InternalTokenServerInterceptor(expected_token=expected_token)],
    )
    servicer = ForecastingServicer(pb2_module=pb2_module or forecasting_pb2)
    grpc_mod.add_ForecastingServiceServicer_to_server(servicer, server)

    if health and health_pb2 and health_pb2_grpc:
        health_servicer = health.HealthServicer()
        health_pb2_grpc.add_HealthServicer_to_server(health_servicer, server)
        health_servicer.set("", health_pb2.HealthCheckResponse.SERVING)
        health_servicer.set("forecasting.v1.ForecastingService", health_pb2.HealthCheckResponse.SERVING)

    bound_port = server.add_insecure_port(f"{bind_host}:{port}")
    return server, bound_port


def start_grpc_server(port=9083):
    try:
        server, bound_port = create_grpc_server(port=port)
        if not server:
            return None
        server.start()
        logger.info(f"gRPC Server started successfully on port {bound_port}")
        return server
    except Exception as e:
        logger.error(f"Failed to start gRPC server on port {port}: {e}")
        return None


def stop_grpc_server(server, grace: int = 5):
    if server is not None:
        server.stop(grace=grace)
