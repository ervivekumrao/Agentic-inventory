# ADR 0024: Internal gRPC Microservice Communication Architecture

## Status
Accepted

## Context
Previously, synchronous communication between microservices (`inventory-service` $\rightarrow$ `catalog-service` and `inventory-service` $\rightarrow$ `forecasting-service`) was conducted exclusively via HTTP/1.1 REST endpoints with JSON payloads.
While JSON is simple and human-readable for external client integration, internal RPC calls over REST/JSON incur higher serialization overhead, connection establishment latency, and verbose wire payloads.

## Decision
We adopt a **Hybrid Ingress / Hybrid Communication Architecture**:

1. **External Ingress (Public & React Web UI)**:
   - External web clients (`web-ui`), Swagger UI, and external integrations communicate with `inventory-service` using **REST over HTTP with JSON payloads** (`/api/**` over port `8081`).

2. **Internal RPC (Microservice-to-Microservice)**:
   - Internal synchronous RPC between `inventory-service`, `catalog-service` (port `9082`), and `forecasting-service` (port `9083`) uses **gRPC over HTTP/2 with Protocol Buffers (Protobuf)** binary serialization.

3. **Protocol Buffer Contracts**:
   - `proto/catalog/v1/catalog.proto`: Strongly typed RPC contracts for catalog lookups and item detail retrieval.
   - `proto/forecasting/v1/forecasting.proto`: Strongly typed RPC contracts for AI demand forecasting and user feedback telemetry.

4. **Resilient Fallback Mechanism**:
   - `inventory-service` maintains automatic fallback to HTTP/REST if an internal gRPC channel is unreachable during rolling updates or network partition.

5. **Asynchronous Event Streaming**:
   - Outbox event streaming and audit logging continue to use Apache Kafka (`inventory-stock-events`).

## Consequences
### Positive
- **High Throughput & Low Latency**: HTTP/2 TCP multiplexing and binary Protobuf encoding reduce internal wire payload size by 60-80% and lower RPC latency.
- **Strict Contract Enforcement**: `.proto` schema definitions generate strongly typed stubs in both Java and Python, preventing DTO field drift.
- **Backward Compatibility**: Web UI and external REST consumers remain 100% unaffected.

### Negative
- **Build Pipeline Step**: Requires Protobuf compilation step (`protoc`) in Gradle and Python build scripts.
