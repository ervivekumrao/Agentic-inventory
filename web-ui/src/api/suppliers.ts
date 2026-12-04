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
import { Supplier, CreateSupplierRequest } from './types';

export async function getSuppliers(): Promise<Supplier[]> {
  const response = await apiClient.get<Supplier[]>('/api/v1/inventory/suppliers');
  return response.data;
}

export async function createSupplier(req: CreateSupplierRequest): Promise<Supplier> {
  const response = await apiClient.post<Supplier>('/api/v1/inventory/suppliers', req);
  return response.data;
}
