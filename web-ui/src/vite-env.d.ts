/// <reference types="vite/client" />

interface ImportMetaEnv {
  readonly VITE_DEMO_MODE?: string;
  readonly VITE_CATALOG_SERVICE_URL?: string;
  readonly VITE_FORECASTING_SERVICE_URL?: string;
  readonly VITE_GRAFANA_URL?: string;
  readonly VITE_PROMETHEUS_URL?: string;
}

interface ImportMeta {
  readonly env: ImportMetaEnv;
}
