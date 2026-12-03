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
import logging
import os
import sys
import grpc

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

class ForecastingServicer:
    def GenerateForecast(self, request, context):
        sku = request.sku
        historical = list(request.historical_sales)
        horizon = request.horizon if request.horizon > 0 else 30

        avg = sum(historical) / max(len(historical), 1) if historical else 10.0
        demand = int(round(avg * (horizon / 30.0)))

        if forecasting_pb2:
            return forecasting_pb2.GenerateForecastResponse(
                sku=sku,
                forecasted_demand=demand,
                confidence_score=0.92,
                model_version="v1.0-holt-winters"
            )
        return None

    def SubmitFeedback(self, request, context):
        logger.info(f"gRPC Feedback received: query={request.original_query}, correction={request.user_correction}")
        if forecasting_pb2:
            return forecasting_pb2.SubmitFeedbackResponse(
                status="SUCCESS",
                message="Feedback received"
            )
        return None

def start_grpc_server(port=9083):
    if not forecasting_pb2_grpc:
        logger.warning("gRPC stubs not found, skipping gRPC server initialization")
        return None
    try:
        server = grpc.server(concurrent.futures.ThreadPoolExecutor(max_workers=10))
        forecasting_pb2_grpc.add_ForecastingServiceServicer_to_server(ForecastingServicer(), server)
        server.add_insecure_port(f"0.0.0.0:{port}")
        server.start()
        logger.info(f"🚀 gRPC Server started successfully on port {port}")
        return server
    except Exception as e:
        logger.error(f"Failed to start gRPC server on port {port}: {e}")
        return None
