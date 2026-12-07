/*
 * Copyright (c) 2026 Vivek Umrao.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import React, { useState, useEffect, useMemo } from 'react';
import { ExternalLink, RefreshCw, AlertCircle } from 'lucide-react';
import { getSystemTools, SystemTool } from '../api/system';
import { useTheme } from '../context/ThemeContext';

export interface ServiceConfig {
  id: string;
  name: string;
  subtitle: string;
  url: string;
  description: string;
}

export function formatClientUrl(rawUrl: string): string {
  if (!rawUrl) return '';
  try {
    const urlObj = new URL(rawUrl);
    const hostname = window.location.hostname || 'localhost';
    if (
      urlObj.hostname === 'catalog-service' ||
      urlObj.hostname === 'forecasting-service' ||
      urlObj.hostname === 'inventory-service' ||
      urlObj.hostname === 'prometheus' ||
      urlObj.hostname === 'grafana'
    ) {
      urlObj.hostname = hostname;
    }
    return urlObj.toString();
  } catch {
    const hostname = window.location.hostname || 'localhost';
    return rawUrl
      .replace('catalog-service', hostname)
      .replace('forecasting-service', hostname)
      .replace('inventory-service', hostname)
      .replace('prometheus', hostname)
      .replace('grafana', hostname);
  }
}

const DEFAULT_SERVICES: Record<string, ServiceConfig> = {
  'catalog-service': {
    id: 'catalog-service',
    name: 'Catalog Service API (Swagger UI)',
    subtitle: 'OpenAPI 3.0 REST API Documentation & Interactive Console',
    url: import.meta.env.VITE_CATALOG_SERVICE_URL || 'http://localhost:8082/swagger-ui/index.html',
    description: 'Explore and test the Catalog Microservice endpoints, product schemas, and gRPC abstractions.',
  },
  'forecasting-service': {
    id: 'forecasting-service',
    name: 'Forecasting Service (FastAPI Docs)',
    subtitle: 'Demand Forecasting & Statistical ML API Documentation',
    url: import.meta.env.VITE_FORECASTING_SERVICE_URL || 'http://localhost:8083/docs',
    description: 'Explore statistical demand forecasting models, Holt-Winters exponential smoothing, and REST specifications.',
  },
  grafana: {
    id: 'grafana',
    name: 'Grafana Telemetry Dashboards',
    subtitle: 'Real-Time Metrics, JVM Telemetry & System Observability',
    url: import.meta.env.VITE_GRAFANA_URL || 'http://localhost:3000',
    description: 'Monitor microservice throughput, latency distribution, JVM GC pauses, and pod metrics.',
  },
  prometheus: {
    id: 'prometheus',
    name: 'Prometheus Time-Series Engine',
    subtitle: 'PromQL Query Console & Metric Targets',
    url: import.meta.env.VITE_PROMETHEUS_URL || 'http://localhost:9090',
    description: 'Query time-series telemetry metrics, scrape targets, and alertmanager definitions.',
  },
};

interface ExternalServiceViewProps {
  serviceId: string;
  customTools?: SystemTool[];
}

export const ExternalServiceView: React.FC<ExternalServiceViewProps> = ({ serviceId, customTools }) => {
  const { theme } = useTheme();
  const [tools, setTools] = useState<SystemTool[]>(customTools || []);

  useEffect(() => {
    if (!customTools || customTools.length === 0) {
      getSystemTools()
        .then(setTools)
        .catch(() => setTools([]));
    }
  }, [customTools]);

  const configuredTool = tools.find((t) => t.id === serviceId);
  const defaultConfig = DEFAULT_SERVICES[serviceId] || {
    id: serviceId,
    name: 'External Service',
    subtitle: 'Microservice Management Endpoint',
    url: 'http://localhost:8080',
    description: 'External service dashboard link',
  };

  const rawUrl = configuredTool?.url || defaultConfig.url;
  const clientUrl = formatClientUrl(rawUrl);

  const iframeUrl = useMemo(() => {
    if (!clientUrl) return '';
    try {
      const urlObj = new URL(clientUrl);
      const themeMode = theme === 'dark' ? 'dark' : 'light';
      urlObj.searchParams.set('theme', themeMode);
      return urlObj.toString();
    } catch {
      return clientUrl;
    }
  }, [clientUrl, theme]);

  const shouldAdaptLightFrame =
    theme === 'light' && (serviceId === 'catalog-service' || serviceId === 'prometheus');

  const config: ServiceConfig = {
    id: serviceId,
    name: configuredTool?.label || defaultConfig.name,
    subtitle: defaultConfig.subtitle,
    url: clientUrl,
    description: defaultConfig.description,
  };

  const [iframeKey, setIframeKey] = useState(0);
  const [hasError, setHasError] = useState(false);

  const handleRefresh = () => {
    setHasError(false);
    setIframeKey((prev) => prev + 1);
  };

  return (
    <div className="space-y-4">
      {/* Top Banner & Action Header */}
      <div className="p-5 rounded-2xl bg-white dark:bg-slate-900/90 border border-slate-200 dark:border-slate-800 shadow-xl flex flex-wrap items-center justify-between gap-4 transition-colors">
        <div className="space-y-1">
          <div className="flex items-center gap-2">
            <span className="w-2.5 h-2.5 rounded-full bg-emerald-500 animate-pulse" />
            <h2 className="text-lg font-bold text-slate-900 dark:text-slate-100 tracking-tight flex items-center gap-2">
              {config.name}
            </h2>
            <span className="text-[10px] font-bold px-2.5 py-0.5 rounded-full bg-sky-500/15 text-sky-600 dark:text-sky-300 border border-sky-500/30 font-mono">
              {config.url}
            </span>
          </div>
          <p className="text-xs text-slate-600 dark:text-slate-400">
            {config.subtitle} &mdash; {config.description}
          </p>
        </div>

        <div className="flex items-center gap-2">
          <button
            onClick={handleRefresh}
            title="Reload frame"
            className="flex items-center gap-1.5 px-3 py-2 rounded-xl bg-slate-100 dark:bg-slate-950 border border-slate-200 dark:border-slate-800 text-slate-700 dark:text-slate-300 hover:text-slate-900 dark:hover:text-white text-xs font-semibold transition-all cursor-pointer"
          >
            <RefreshCw className="w-3.5 h-3.5 text-sky-500" />
            Reload
          </button>

          <a
            href={iframeUrl}
            target="_blank"
            rel="noopener noreferrer"
            className="flex items-center gap-1.5 px-4 py-2 rounded-xl bg-gradient-to-r from-sky-500 to-indigo-600 hover:from-sky-400 hover:to-indigo-500 text-white text-xs font-bold shadow-lg shadow-sky-500/20 transition-all cursor-pointer"
          >
            <ExternalLink className="w-3.5 h-3.5" />
            Open in New Window
          </a>
        </div>
      </div>

      {/* Embedded Service Frame */}
      <div className="relative rounded-2xl bg-white dark:bg-slate-900/90 border border-slate-200 dark:border-slate-800 shadow-xl overflow-hidden h-[calc(100vh-13rem)] min-h-[500px]">
        {hasError ? (
          <div className="h-full flex flex-col items-center justify-center p-8 text-center space-y-4">
            <div className="p-4 rounded-full bg-amber-500/10 text-amber-500 border border-amber-500/20">
              <AlertCircle className="w-8 h-8" />
            </div>
            <div className="max-w-md space-y-2">
              <h3 className="text-base font-bold text-slate-900 dark:text-slate-100">Unable to load embedded frame</h3>
              <p className="text-xs text-slate-600 dark:text-slate-400">
                The service at <code className="text-sky-500 font-mono">{config.url}</code> may not be running locally or browser security headers restrict iframe embedding.
              </p>
            </div>
            <a
              href={iframeUrl}
              target="_blank"
              rel="noopener noreferrer"
              className="px-5 py-2.5 rounded-xl bg-sky-500 hover:bg-sky-400 text-white text-xs font-bold shadow-lg shadow-sky-500/20 flex items-center gap-2"
            >
              <ExternalLink className="w-4 h-4" />
              Open {config.name} Directly
            </a>
          </div>
        ) : (
          <iframe
            key={`${serviceId}-${theme}-${iframeKey}`}
            src={iframeUrl}
            title={config.name}
            onError={() => setHasError(true)}
            sandbox="allow-scripts allow-same-origin allow-forms allow-popups allow-modals allow-downloads"
            referrerPolicy="no-referrer"
            className={`w-full h-full border-none rounded-2xl bg-white dark:bg-slate-900 transition-all duration-300 ${
              shouldAdaptLightFrame ? 'iframe-light-adapt' : ''
            }`}
          />
        )}
      </div>
    </div>
  );
};

export default ExternalServiceView;
