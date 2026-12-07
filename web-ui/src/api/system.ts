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

import { apiClient } from './client';

export interface AboutLinks {
  documentation: string;
  source: string;
  issues: string;
}

export interface SystemAboutInfo {
  name: string;
  emailDomain?: string;
  version: string;
  buildNumber: string;
  buildTime: string | null;
  commit: string;
  license: string;
  links?: AboutLinks;
}

export interface SystemRuntimeInfo {
  javaVersion: string;
  javaVendor: string;
  springBootVersion: string;
  osName: string;
  osArch: string;
  availableProcessors: number;
  maxMemoryMb: number;
  uptimeSeconds: number;
  activeProfiles: string[];
  databaseProduct: string;
  databaseVersion: string;
  databaseTier: string;
  databaseDialect: string;
  skipLockedSyntax: string;
  reservationStrategy: string;
  dependencies?: Record<string, string>;
}

export interface SystemTool {
  id: string;
  label: string;
  url: string;
  embed: boolean;
}

export async function getSystemAbout(): Promise<SystemAboutInfo> {
  const response = await apiClient.get<SystemAboutInfo>('/api/v1/system/about');
  return response.data;
}

export async function getAdminSystemRuntime(): Promise<SystemRuntimeInfo> {
  const response = await apiClient.get<SystemRuntimeInfo>('/api/v1/admin/system/runtime');
  return response.data;
}

export async function getSystemTools(): Promise<SystemTool[]> {
  try {
    const response = await apiClient.get<SystemTool[]>('/api/v1/system/tools');
    return response.data;
  } catch {
    return [
      { id: 'catalog-service', label: 'Catalog Service API (Swagger UI)', url: import.meta.env.VITE_CATALOG_SERVICE_URL || 'http://localhost:8082/swagger-ui.html', embed: true },
      { id: 'forecasting-service', label: 'Forecasting Service (FastAPI Docs)', url: import.meta.env.VITE_FORECASTING_SERVICE_URL || 'http://localhost:8083/docs', embed: true },
      { id: 'grafana', label: 'Grafana Telemetry Dashboards', url: import.meta.env.VITE_GRAFANA_URL || 'http://localhost:3000', embed: true },
      { id: 'prometheus', label: 'Prometheus Time-Series Engine', url: import.meta.env.VITE_PROMETHEUS_URL || 'http://localhost:9090', embed: true },
    ];
  }
}
