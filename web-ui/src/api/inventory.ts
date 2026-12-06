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

import { apiClient, createIdempotencyHeader } from './client';
import {
  InventoryItem,
  CreateInventoryItemRequest,
  UpdateInventoryItemRequest,
  StockAdjustmentRequest,
  StockTransaction,
  StockPosition,
  StockTransferRequest,
  StockTransferResponse,
  PagedResponse,
} from './types';

export interface GetInventoryParams {
  q?: string;
  location?: string;
  lowStock?: boolean;
  sort?: string;
  page?: number;
  size?: number;
}

export async function getInventory(params?: GetInventoryParams): Promise<PagedResponse<InventoryItem>> {
  const response = await apiClient.get<PagedResponse<InventoryItem>>('/api/v1/inventory', { params });
  return response.data;
}

export async function getInventorySummary(): Promise<Record<string, unknown>> {
  const response = await apiClient.get<Record<string, unknown>>('/api/v1/inventory/summary');
  return response.data;
}

export async function getInventoryBySku(sku: string): Promise<InventoryItem> {
  const response = await apiClient.get<InventoryItem>(`/api/v1/inventory/${encodeURIComponent(sku)}`);
  return response.data;
}

export async function createInventoryItem(req: CreateInventoryItemRequest, idempotencyKey?: string): Promise<InventoryItem> {
  const headers = idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : createIdempotencyHeader();
  const response = await apiClient.post<InventoryItem>('/api/v1/inventory', req, { headers });
  return response.data;
}

export async function updateInventoryItem(sku: string, req: UpdateInventoryItemRequest): Promise<InventoryItem> {
  const response = await apiClient.put<InventoryItem>(`/api/v1/inventory/${encodeURIComponent(sku)}`, req);
  return response.data;
}

export async function adjustStock(sku: string, req: StockAdjustmentRequest, idempotencyKey?: string): Promise<InventoryItem> {
  const headers = idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : createIdempotencyHeader();
  const response = await apiClient.post<InventoryItem>(`/api/v1/inventory/${encodeURIComponent(sku)}/adjust`, req, { headers });
  return response.data;
}

export async function deleteInventoryItem(sku: string): Promise<void> {
  await apiClient.delete(`/api/v1/inventory/${encodeURIComponent(sku)}`);
}

export async function getInventoryTransactions(sku: string, page = 0, size = 20): Promise<PagedResponse<StockTransaction>> {
  const response = await apiClient.get<PagedResponse<StockTransaction>>(`/api/v1/inventory/${encodeURIComponent(sku)}/transactions`, {
    params: { page, size },
  });
  return response.data;
}

export async function getInventoryLocations(sku: string): Promise<StockPosition[]> {
  const response = await apiClient.get<StockPosition[]>(`/api/v1/inventory/${encodeURIComponent(sku)}/locations`);
  return response.data;
}

export async function transferStock(req: StockTransferRequest, idempotencyKey?: string): Promise<StockTransferResponse> {
  const headers = idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : createIdempotencyHeader();
  const response = await apiClient.post<StockTransferResponse>('/api/v1/inventory/transfers', req, { headers });
  return response.data;
}
