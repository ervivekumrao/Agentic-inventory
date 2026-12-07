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
import { PurchaseOrder, CreatePurchaseOrderRequest } from './types';

export async function getPurchaseOrders(): Promise<PurchaseOrder[]> {
  const response = await apiClient.get<PurchaseOrder[]>('/api/v1/inventory/po');
  return response.data;
}

export async function getPurchaseOrder(orderNumber: string): Promise<PurchaseOrder> {
  const response = await apiClient.get<PurchaseOrder>(`/api/v1/inventory/po/${encodeURIComponent(orderNumber)}`);
  return response.data;
}

export async function createPurchaseOrder(req: CreatePurchaseOrderRequest, idempotencyKey: string): Promise<PurchaseOrder> {
  const response = await apiClient.post<PurchaseOrder>('/api/v1/inventory/po', req, {
    headers: { 'Idempotency-Key': idempotencyKey },
  });
  return response.data;
}

export async function approvePurchaseOrder(orderNumber: string): Promise<PurchaseOrder> {
  const response = await apiClient.post<PurchaseOrder>(`/api/v1/inventory/po/${encodeURIComponent(orderNumber)}/approve`);
  return response.data;
}

export async function receivePurchaseOrder(orderNumber: string, idempotencyKey: string): Promise<PurchaseOrder> {
  const response = await apiClient.post<PurchaseOrder>(`/api/v1/inventory/po/${encodeURIComponent(orderNumber)}/receive`, undefined, {
    headers: { 'Idempotency-Key': idempotencyKey },
  });
  return response.data;
}
