# Configuration Reference

This page documents all environment variables recognized by Agentic Inventory microservices.

| Environment Variable | Service | Default (Dev) | Required in Prod | Description |
|---|---|---|---|---|
| `SPRING_DATASOURCE_URL` | Inventory | `jdbc:postgresql://localhost:5432/inventory` | Yes | JDBC URL for primary database |
| `SPRING_DATASOURCE_USERNAME` | Inventory | `inventory` | Yes | Database user |
| `SPRING_DATASOURCE_PASSWORD` | Inventory | `inventory` | Yes | Database password |
| `SPRING_DATASOURCE_DRIVER_CLASS_NAME` | Inventory | `org.postgresql.Driver` | No | JDBC driver class |
| `DB_HOST` | Inventory | `localhost` | No | Database host |
| `DB_PORT` | Inventory | `5432` | No | Database port |
| `DB_NAME` | Inventory | `inventory` | No | Database name |
| `HIKARI_MAX_POOL_SIZE` | Inventory | `30` | No | HikariCP max connection pool size |
| `HIKARI_MIN_IDLE` | Inventory | `5` | No | HikariCP min idle connections |
| `SPRING_FLYWAY_ENABLED` | Inventory | `true` | No | Enable Flyway migrations at startup |
| `SPRING_JPA_HIBERNATE_DDL_AUTO` | Inventory | `validate` | No | Hibernate DDL strategy |
| `SPRING_JPA_SHOW_SQL` | Inventory | `false` | No | Enable SQL logging |
| `SPRING_JPA_PROPERTIES_HIBERNATE_DIALECT` | Inventory | (auto) | No | Explicit Hibernate dialect override |
| `KAFKA_HOST` | Inventory | `localhost` | No | Kafka broker hostname |
| `KAFKA_PORT` | Inventory | `9092` | No | Kafka broker port |
| `FORECASTING_SERVICE_URL` | Inventory | `http://localhost:8083` | Yes | Forecasting FastAPI service endpoint |
| `CATALOG_SERVICE_URL` | Inventory | `http://localhost:8082` | Yes | Catalog Spring Boot service endpoint |
| `GRAFANA_URL` | Inventory | `http://localhost:3000` | No | Grafana dashboard URL |
| `PROMETHEUS_URL` | Inventory | `http://localhost:9090` | No | Prometheus metrics URL |
| `SERVER_PORT` | Inventory / Catalog / Forecasting | `8081` | No | HTTP server port |
| `INVENTORY_DB_TYPE` | Inventory | `AUTO` | No | Database dialect mode (POSTGRESQL, MYSQL, MARIADB, ORACLE, SQLSERVER, DB2) |
| `FLASH_SALE_GATE_ENABLED` | Inventory | `false` | No | Enable flash-sale admission gate |
| `INVENTORY_WEBHOOK_ENABLED` | Inventory | `true` | No | Enable HMAC webhook notifications |
| `WEBHOOK_HMAC_SECRET` | Inventory | `dev-webhook-hmac-secret-change-in-prod` | Yes | Webhook HMAC signing key |
| `OTEL_TRACING_SAMPLING_PROBABILITY` | Inventory | `1.0` | No | OpenTelemetry trace sample rate |
| `OTEL_EXPORTER_OTLP_ENDPOINT` | Inventory | `http://localhost:4318/v1/traces` | No | OTLP collector endpoint |
| `METRICS_SCRAPE_TOKEN` | Inventory / Catalog | (none) | No | Scrape token for `/actuator/prometheus` |
| `ALLOWED_ORIGINS` | Inventory / Catalog / Forecasting | `http://localhost:5173,http://localhost:8081` | Yes | Allowed CORS origin CSV |
| `APP_PRODUCT_NAME` | Inventory / All | `Agentic Inventory` | No | Configurable product display name |
| `APP_PRODUCT_SHORT_NAME` | Inventory / All | (empty) | No | Configurable short product name |
| `APP_PRODUCT_TAGLINE` | Inventory / All | (empty) | No | Configurable marketing tagline |
| `APP_ORGANIZATION_NAME` | Inventory / All | (empty) | No | Configurable organization name |
| `APP_SUPPORT_URL` | Inventory / All | (empty) | No | Configurable support URL |
| `APP_EMAIL_DOMAIN` | Inventory / All | `example.com` | No | Configurable default enterprise email domain |
| `APP_SEED_EMAIL_DOMAIN` | Inventory | (empty) | No | Domain used to seed initial user emails |
| `APP_BRANDING_LOGO_DIR` | Inventory | (empty) | No | Directory path for custom logo assets |
| `APP_ALLOWED_EMAIL_DOMAINS` | Inventory | (empty) | No | Whitelist of allowed email domains for users |
| `MCP_SERVER_NAME` | Forecasting | `AgenticInventory` | No | Configurable FastMCP server name |
| `APP_JWT_SECRET` | Inventory | (none) | Yes | HMAC SHA-256 JWT secret key (min 32 bytes) |
| `APP_JWT_EXPIRATION_MS` | Inventory | `900000` | No | Access token expiration (ms) |
| `APP_JWT_REFRESH_EXPIRATION_MS` | Inventory | `604800000` | No | Refresh token expiration (ms) |
| `APP_SECURITY_COOKIE_SECURE` | Inventory | `auto` | No | Cookie `Secure` attribute mode |
| `APP_SECURITY_ADMIN_USER` | Inventory | `admin` | No | Seed admin username |
| `APP_SECURITY_ADMIN_PASSWORD` | Inventory | `admin123` | Yes | Seed admin password |
| `APP_SECURITY_MANAGER_PASSWORD` | Inventory | `manager123` | Yes | Seed manager password |
| `APP_SECURITY_DEFAULT_ADMIN_PASSWORD` | Inventory | `admin123` | Yes | Seed admin password |
| `APP_SECURITY_DEFAULT_MANAGER_PASSWORD` | Inventory | `manager123` | Yes | Seed manager password |
| `APP_SECURITY_DEFAULT_OPERATOR_PASSWORD` | Inventory | `operator123` | Yes | Seed operator password |
| `APP_SECURITY_DEFAULT_VIEWER_PASSWORD` | Inventory | `viewer123` | Yes | Seed viewer password |
| `GRPC_INTERNAL_AUTH_TOKEN` | Inventory / Forecasting | `internal-secret-token` | Yes | Internal gRPC auth token |
| `CATALOG_GRPC_HOST` | Inventory | `localhost` | No | Catalog gRPC host |
| `CATALOG_GRPC_PORT` | Inventory | `9090` | No | Catalog gRPC port |
| `FORECASTING_GRPC_HOST` | Inventory | `localhost` | No | Forecasting gRPC host |
| `FORECASTING_GRPC_PORT` | Inventory | `9091` | No | Forecasting gRPC port |
| `SPRING_DATA_MONGODB_URI` | Catalog | `mongodb://localhost:27017/catalog` | Yes | MongoDB connection URI |
| `MONGO_HOST` | Catalog | `localhost` | No | MongoDB host |
| `MONGO_PORT` | Catalog | `27017` | No | MongoDB port |
| `MONGO_DB` | Catalog | `catalog` | No | MongoDB database name |
| `MONGO_PASSWORD` | Catalog | `catalog123` | Yes | MongoDB password |
| `INVENTORY_SERVICE_URL` | Forecasting / MCP | `http://localhost:8081` | Yes | Inventory service REST endpoint |
| `FORECASTING_API_KEY` | Forecasting | (none) | Yes | API key for forecasting endpoints |
| `OPENAI_API_KEY` | Forecasting | (none) | No | OpenAI API key |
| `LLM_API_KEY` | Forecasting | (none) | No | Generic LLM API key |
| `LLM_BASE_URL` | Forecasting | (none) | No | OpenAI-compatible LLM endpoint |
| `CONTAINER_ENGINE` | Setup Scripts | `podman` | No | Container engine selection (`podman` default, `docker` explicit) |
| `COMPOSE_CMD` | Setup Scripts | (none) | No | Full manual compose CLI command override |
| `ANTHROPIC_API_KEY` | Forecasting | (none) | No | Anthropic Claude API key |
| `ANTHROPIC_BASE_URL` | Forecasting | `https://api.anthropic.com` | No | Anthropic API base URL override |
| `GEMINI_API_KEY` | Forecasting | (none) | No | Google Gemini API key |
| `GEMINI_BASE_URL` | Forecasting | `https://generativelanguage.googleapis.com` | No | Gemini API base URL override |
| `LLM_MODEL` | Forecasting | (none) | No | Active LLM model identifier |
| `APP_ENV` | Forecasting | `dev` | No | Python app runtime environment (`dev`/`prod`) |
| `GRPC_SERVER_PORT` | Forecasting | `9090` | No | gRPC server port |
| `BASE_URL` | Forecasting / Web UI | (none) | No | Public base URL |
| `VITE_DEMO_MODE` | Web UI | `true` | No | Web UI fast pilot demo bar toggle |
| `VITE_CATALOG_SERVICE_URL` | Web UI | `http://localhost:8082` | No | Web UI catalog service URL |
| `VITE_FORECASTING_SERVICE_URL` | Web UI | `http://localhost:8083` | No | Web UI forecasting service URL |
| `VITE_GRAFANA_URL` | Web UI | `http://localhost:3000` | No | Web UI Grafana URL |
| `VITE_PROMETHEUS_URL` | Web UI | `http://localhost:9090` | No | Web UI Prometheus URL |

## Branding Configuration

Branding parameters allow customization of display names, taglines, support links, email domains, and logo assets across services and UIs.

### Spring Boot YAML Mapping (`config/application.yml`)
The canonical property keys in Spring Boot are nested under `app.branding`:

```yaml
app:
  branding:
    product-name: ${APP_PRODUCT_NAME:Agentic Inventory}
    short-name: ${APP_PRODUCT_SHORT_NAME:}
    tagline: ${APP_PRODUCT_TAGLINE:}
    organization: ${APP_ORGANIZATION_NAME:}
    support-url: ${APP_SUPPORT_URL:}
    email-domain: ${APP_EMAIL_DOMAIN:example.com}
    logo-dir: ${APP_BRANDING_LOGO_DIR:}
    seed:
      email-domain: ${APP_SEED_EMAIL_DOMAIN:}
    users:
      allowed-email-domains: ${APP_ALLOWED_EMAIL_DOMAINS:}
```

### Environment File Example (`.env`)

```env
APP_PRODUCT_NAME="Acme Inventory"
APP_PRODUCT_SHORT_NAME="Acme"
APP_PRODUCT_TAGLINE="Real-Time Supply Chain Hub"
APP_ORGANIZATION_NAME="Acme Corp"
APP_SUPPORT_URL="https://support.acme.example"
APP_EMAIL_DOMAIN="acme.example"
APP_SEED_EMAIL_DOMAIN="acme.example"
APP_ALLOWED_EMAIL_DOMAINS="acme.example,subsidiary.example"
APP_BRANDING_LOGO_DIR="/app/branding"
MCP_SERVER_NAME="AcmeMCPServer"
```

### Helm Values Example (`values.yaml`)

```yaml
branding:
  productName: "Acme Inventory"
  shortName: "Acme"
  tagline: "Real-Time Supply Chain Hub"
  organization: "Acme Corp"
  supportUrl: "https://support.acme.example"
  emailDomain: "acme.example"
  seedEmailDomain: "acme.example"
  allowedEmailDomains: "acme.example,subsidiary.example"
  logoDir: "/app/branding"
  mcpServerName: "AcmeMCPServer"
```

### Database Migration Notice

Migration `V14__update_user_email_domain.sql` rewrites old `@smartinventory.com` addresses to `@agenticinventory.com` on existing databases; it changes nothing on a new install. Do not edit it.

### Production Secrets via File Mounts (*_FILE)

For Kubernetes Secrets and Docker secret mounts, all services support loading secret values directly from mounted files using `*_FILE` environment variables. When an `*_FILE` variable is configured and points to a readable file, its trimmed contents take precedence over the standard environment variable:

| File Environment Variable | Target Property / Variable | Services |
| :--- | :--- | :--- |
| `APP_JWT_SECRET_FILE` | `APP_JWT_SECRET` | Inventory |
| `WEBHOOK_HMAC_SECRET_FILE` | `WEBHOOK_HMAC_SECRET` | Inventory |
| `FORECASTING_API_KEY_FILE` | `FORECASTING_API_KEY` | Inventory / Forecasting |
| `METRICS_SCRAPE_TOKEN_FILE` | `METRICS_SCRAPE_TOKEN` | Inventory / Catalog |
| `SPRING_DATASOURCE_PASSWORD_FILE` / `DB_PASSWORD_FILE` | `SPRING_DATASOURCE_PASSWORD` | Inventory |
| `MONGO_PASSWORD_FILE` | `MONGO_PASSWORD` | Catalog |
| `GRPC_INTERNAL_AUTH_TOKEN_FILE` | `GRPC_INTERNAL_AUTH_TOKEN` | Inventory / Catalog / Forecasting |

