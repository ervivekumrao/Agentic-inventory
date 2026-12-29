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

import importlib
import pathlib
import sys
import grpc
import pytest
from grpc_health.v1 import health_pb2, health_pb2_grpc
from grpc_tools import protoc

from app.grpc_server import create_grpc_server, stop_grpc_server


@pytest.fixture()
def compiled_proto_modules(tmp_path: pathlib.Path):
    service_dir = pathlib.Path(__file__).resolve().parent.parent
    proto_dir = service_dir / "proto"
    proto_file = proto_dir / "forecasting" / "v1" / "forecasting.proto"
    assert proto_file.exists()

    rc = protoc.main(
        [
            "grpc_tools.protoc",
            f"-I{proto_file.parent}",
            f"-I{proto_dir}",
            f"--python_out={tmp_path}",
            f"--grpc_python_out={tmp_path}",
            str(proto_file),
        ]
    )
    assert rc == 0

    sys.path.insert(0, str(tmp_path))
    try:
        pb2 = importlib.import_module("forecasting_pb2")
        pb2_grpc = importlib.import_module("forecasting_pb2_grpc")
        yield pb2, pb2_grpc
    finally:
        if str(tmp_path) in sys.path:
            sys.path.remove(str(tmp_path))


def test_grpc_forecasting_servicer_auth_and_health(compiled_proto_modules):
    pb2, pb2_grpc = compiled_proto_modules
    server, port = create_grpc_server(
        port=0,
        bind_host="127.0.0.1",
        pb2_module=pb2,
        pb2_grpc_module=pb2_grpc,
        expected_token="test-internal-token",
    )
    assert server is not None and port > 0
    server.start()

    try:
        with grpc.insecure_channel(f"127.0.0.1:{port}") as channel:
            stub = pb2_grpc.ForecastingServiceStub(channel)
            health_stub = health_pb2_grpc.HealthStub(channel)

            # Health probe succeeds without X-Internal-Token
            health_res = health_stub.Check(health_pb2.HealthCheckRequest(service="forecasting.v1.ForecastingService"))
            assert health_res.status == health_pb2.HealthCheckResponse.SERVING

            # Missing X-Internal-Token is rejected with UNAUTHENTICATED
            with pytest.raises(grpc.RpcError) as exc_info:
                stub.GenerateForecast(
                    pb2.GenerateForecastRequest(sku="GRPC-SKU-1", historical_sales=[10, 12, 14, 16, 18], horizon=7)
                )
            assert exc_info.value.code() == grpc.StatusCode.UNAUTHENTICATED

            # Valid X-Internal-Token runs real Holt-Winters forecast
            res = stub.GenerateForecast(
                pb2.GenerateForecastRequest(sku="GRPC-SKU-1", historical_sales=[10, 12, 14, 16, 18], horizon=7),
                metadata=[("x-internal-token", "test-internal-token")],
            )
            assert res.sku == "GRPC-SKU-1"
            assert res.forecasted_demand > 0
            assert 0.70 <= res.confidence_score <= 0.95
            assert res.model_version == "v1.1-holt-winters"

            # Valid SubmitFeedback succeeds; blank original_query yields INVALID_ARGUMENT
            fb_res = stub.SubmitFeedback(
                pb2.SubmitFeedbackRequest(
                    original_query="show low stock",
                    user_correction="sort asc",
                    corrected_intent="LOW_STOCK",
                    rating="THUMBS_UP",
                ),
                metadata=[("x-internal-token", "test-internal-token")],
            )
            assert fb_res.status == "SUCCESS"

            with pytest.raises(grpc.RpcError) as invalid_fb:
                stub.SubmitFeedback(
                    pb2.SubmitFeedbackRequest(original_query="   "),
                    metadata=[("x-internal-token", "test-internal-token")],
                )
            assert invalid_fb.value.code() == grpc.StatusCode.INVALID_ARGUMENT
    finally:
        stop_grpc_server(server, grace=0)


def test_grpc_interceptor_rejects_blank_expected_token():
    from app.grpc_server import InternalTokenServerInterceptor

    class DummyDetails:
        method = "/forecasting.v1.ForecastingService/GenerateForecast"
        invocation_metadata = [("x-internal-token", "anything")]

    class DummyContext:
        def __init__(self):
            self.aborted = None
        def abort(self, code, details):
            self.aborted = (code, details)

    interceptor = InternalTokenServerInterceptor(expected_token="")
    handler = interceptor.intercept_service(lambda d: "SHOULD_NOT_RUN", DummyDetails())
    ctx = DummyContext()
    handler.unary_unary(None, ctx)
    assert ctx.aborted is not None
    assert ctx.aborted[0] == grpc.StatusCode.UNAUTHENTICATED


def test_grpc_interceptor_rejects_default_token_outside_dev(monkeypatch):
    from app.grpc_server import InternalTokenServerInterceptor

    monkeypatch.setenv("ALLOW_INSECURE_DEV", "false")
    monkeypatch.setenv("GRPC_INTERNAL_AUTH_TOKEN", "internal-secret-token")

    class DummyDetails:
        method = "/forecasting.v1.ForecastingService/GenerateForecast"
        invocation_metadata = [("x-internal-token", "internal-secret-token")]

    class DummyContext:
        def __init__(self):
            self.aborted = None
        def abort(self, code, details):
            self.aborted = (code, details)

    interceptor = InternalTokenServerInterceptor()
    handler = interceptor.intercept_service(lambda d: "SHOULD_NOT_RUN", DummyDetails())
    ctx = DummyContext()
    handler.unary_unary(None, ctx)
    assert ctx.aborted is not None
    assert ctx.aborted[0] == grpc.StatusCode.UNAUTHENTICATED


def test_proto_directory_matches_root_proto():
    service_dir = pathlib.Path(__file__).resolve().parent.parent
    repo_root = service_dir.parent
    root_proto_dir = repo_root / "proto"
    local_proto_dir = service_dir / "proto"

    root_files = {p.relative_to(root_proto_dir): p.read_bytes() for p in root_proto_dir.rglob("*.proto")}
    local_files = {p.relative_to(local_proto_dir): p.read_bytes() for p in local_proto_dir.rglob("*.proto")}
    assert root_files == local_files
