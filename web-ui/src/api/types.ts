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

export interface PagedResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  last: boolean;
}

export interface InventoryItem {
  id?: number;
  sku: string;
  quantity: number;
  reorderThreshold: number;
  warehouseLocation: string;
  version?: number;
  updatedAt?: string;
  overstocked?: boolean;
}

export interface CreateInventoryItemRequest {
  sku: string;
  quantity: number;
  reorderThreshold: number;
  warehouseLocation: string;
}

export interface UpdateInventoryItemRequest {
  reorderThreshold: number;
  warehouseLocation: string;
}

export interface StockAdjustmentRequest {
  quantityChange: number;
  transactionType: string;
  referenceId?: string;
}

export interface StockTransaction {
  id?: number;
  sku: string;
  quantityChange: number;
  transactionType: string;
  referenceId: string;
  createdBy?: string;
  source?: string;
  timestamp?: string;
}

export interface StockPosition {
  id?: number;
  sku: string;
  locationId: string;
  lotId: string;
  onHandQuantity: number;
  reservedQuantity: number;
  safetyStockQuantity: number;
  availableToPromise: number;
}

export interface StockTransferRequest {
  sku: string;
  fromLocationId: string;
  toLocationId: string;
  quantity: number;
  lotId?: string;
  referenceId?: string;
}

export interface StockTransferResponse {
  sku: string;
  fromLocationId: string;
  toLocationId: string;
  lotId: string;
  transferredQuantity: number;
  fromRemainingQuantity: number;
  toNewQuantity: number;
  totalItemQuantity: number;
  referenceId: string;
}

export interface LocationEntity {
  id?: number;
  code: string;
  name: string;
  type?: string;
  capacity?: number;
}

export interface CreateLocationRequest {
  code: string;
  name: string;
  type?: string;
  capacity?: number;
}

export interface Supplier {
  id?: number;
  code: string;
  name: string;
  contactEmail: string;
  leadTimeDays: number;
}

export interface CreateSupplierRequest {
  code: string;
  name: string;
  contactEmail: string;
  leadTimeDays: number;
}

export interface PurchaseOrderItem {
  id?: number;
  sku: string;
  quantity: number;
  unitPrice?: number;
}

export interface PurchaseOrder {
  id?: number;
  orderNumber: string;
  supplierCode: string;
  supplierName?: string;
  status: 'DRAFT' | 'APPROVED' | 'RECEIVED' | 'CANCELLED';
  items: PurchaseOrderItem[];
  createdAt?: string;
  approvedAt?: string;
  receivedAt?: string;
}

export interface CreatePurchaseOrderRequest {
  orderNumber: string;
  supplierCode: string;
  items: {
    sku: string;
    orderedQuantity: number;
    unitCost?: number;
  }[];
}

export interface ApiError {
  status: number;
  message: string;
  fieldErrors?: Record<string, string>;
}

export interface RoleEntity {
  id?: number;
  name: string;
  description?: string;
}

export interface User {
  id?: number;
  username: string;
  fullName?: string;
  email?: string;
  enabled: boolean;
  roles: string[];
  createdAt?: string;
}

export interface CreateUserRequest {
  username: string;
  password?: string;
  fullName?: string;
  email?: string;
  roles: string[];
}

export interface UpdateUserRequest {
  fullName?: string;
  email?: string;
  roles?: string[];
}

export interface UserProfile {
  id?: number;
  username: string;
  fullName?: string;
  email?: string;
  enabled: boolean;
  roles: string[];
  createdAt?: string;
}

export interface UpdateProfileRequest {
  fullName?: string;
  email?: string;
}

export interface ChangePasswordRequest {
  currentPassword: string;
  newPassword: string;
}
