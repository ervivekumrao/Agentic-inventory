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

import { describe, it, expect, beforeEach, vi } from 'vitest';
import { apiClient } from './client';
import {
  getInventory,
  getInventorySummary,
  getInventoryBySku,
  createInventoryItem,
  updateInventoryItem,
  adjustStock,
  deleteInventoryItem,
  getInventoryTransactions,
  getInventoryLocations,
  transferStock,
} from './inventory';
import { getLocations, createLocation } from './locations';
import {
  getPurchaseOrders,
  getPurchaseOrder,
  createPurchaseOrder,
  approvePurchaseOrder,
  receivePurchaseOrder,
} from './purchaseOrders';
import { getSuppliers, createSupplier } from './suppliers';
import { getSystemAbout, getAdminSystemRuntime } from './system';
import {
  getUsers,
  createUser,
  updateUser,
  updateUserStatus,
  updateUserRoles,
  getRoles,
  getMyProfile,
  updateMyProfile,
  updateMyPassword,
} from './users';

vi.mock('./client', async (importOriginal) => {
  const actual = await importOriginal<typeof import('./client')>();
  return {
    ...actual,
    apiClient: {
      get: vi.fn(),
      post: vi.fn(),
      put: vi.fn(),
      delete: vi.fn(),
    },
  };
});

describe('API Endpoint Wrappers', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('calls inventory API endpoints with expected paths and arguments', async () => {
    vi.mocked(apiClient.get).mockResolvedValue({ data: { content: [], totalElements: 0 } });
    vi.mocked(apiClient.post).mockResolvedValue({ data: { sku: 'SKU/1' } });
    vi.mocked(apiClient.put).mockResolvedValue({ data: { sku: 'SKU/1' } });
    vi.mocked(apiClient.delete).mockResolvedValue({ data: undefined });

    await getInventory({ q: 'laptop', page: 1, size: 25 });
    expect(apiClient.get).toHaveBeenCalledWith('/api/v1/inventory', {
      params: { q: 'laptop', page: 1, size: 25 },
    });

    await getInventorySummary();
    expect(apiClient.get).toHaveBeenCalledWith('/api/v1/inventory/summary');

    await getInventoryBySku('SKU/1');
    expect(apiClient.get).toHaveBeenCalledWith('/api/v1/inventory/SKU%2F1');

    await createInventoryItem({
      sku: 'SKU-1',
      quantity: 10,
      reorderThreshold: 2,
      warehouseLocation: 'WH-1',
    }, 'key-1');
    expect(apiClient.post).toHaveBeenCalledWith(
      '/api/v1/inventory',
      {
        sku: 'SKU-1',
        quantity: 10,
        reorderThreshold: 2,
        warehouseLocation: 'WH-1',
      },
      { headers: { 'Idempotency-Key': 'key-1' } }
    );

    await updateInventoryItem('SKU/1', { reorderThreshold: 5, warehouseLocation: 'WH-2' });
    expect(apiClient.put).toHaveBeenCalledWith('/api/v1/inventory/SKU%2F1', {
      reorderThreshold: 5,
      warehouseLocation: 'WH-2',
    });

    await adjustStock('SKU/1', { quantityChange: -2, transactionType: 'OUTBOUND' }, 'key-2');
    expect(apiClient.post).toHaveBeenCalledWith(
      '/api/v1/inventory/SKU%2F1/adjust',
      {
        quantityChange: -2,
        transactionType: 'OUTBOUND',
      },
      { headers: { 'Idempotency-Key': 'key-2' } }
    );

    await deleteInventoryItem('SKU/1');
    expect(apiClient.delete).toHaveBeenCalledWith('/api/v1/inventory/SKU%2F1');

    await getInventoryTransactions('SKU/1', 2, 10);
    expect(apiClient.get).toHaveBeenCalledWith('/api/v1/inventory/SKU%2F1/transactions', {
      params: { page: 2, size: 10 },
    });

    await getInventoryLocations('SKU/1');
    expect(apiClient.get).toHaveBeenCalledWith('/api/v1/inventory/SKU%2F1/locations');

    await transferStock({
      sku: 'SKU-1',
      fromLocationId: 'WH-1',
      toLocationId: 'WH-2',
      quantity: 3,
    }, 'key-3');
    expect(apiClient.post).toHaveBeenCalledWith(
      '/api/v1/inventory/transfers',
      {
        sku: 'SKU-1',
        fromLocationId: 'WH-1',
        toLocationId: 'WH-2',
        quantity: 3,
      },
      { headers: { 'Idempotency-Key': 'key-3' } }
    );
  });

  it('calls locations, suppliers, purchaseOrders, and system endpoints', async () => {
    vi.mocked(apiClient.get).mockResolvedValue({ data: [] });
    vi.mocked(apiClient.post).mockResolvedValue({ data: {} });

    await getLocations();
    expect(apiClient.get).toHaveBeenCalledWith('/api/v1/inventory/locations');

    await createLocation({ code: 'WH-3', name: 'West Hub' });
    expect(apiClient.post).toHaveBeenCalledWith('/api/v1/inventory/locations', {
      code: 'WH-3',
      name: 'West Hub',
    });

    await getSuppliers();
    expect(apiClient.get).toHaveBeenCalledWith('/api/v1/inventory/suppliers');

    await createSupplier({
      code: 'SUP-1',
      name: 'Acme',
      contactEmail: 'ops@acme.test',
      leadTimeDays: 5,
    });
    expect(apiClient.post).toHaveBeenCalledWith('/api/v1/inventory/suppliers', {
      code: 'SUP-1',
      name: 'Acme',
      contactEmail: 'ops@acme.test',
      leadTimeDays: 5,
    });

    await getPurchaseOrders();
    expect(apiClient.get).toHaveBeenCalledWith('/api/v1/inventory/po');

    await getPurchaseOrder('PO/100');
    expect(apiClient.get).toHaveBeenCalledWith('/api/v1/inventory/po/PO%2F100');

    await createPurchaseOrder({
      orderNumber: 'PO-100',
      supplierCode: 'SUP-1',
      items: [{ sku: 'SKU-1', orderedQuantity: 10 }],
    }, 'key-4');
    expect(apiClient.post).toHaveBeenCalledWith(
      '/api/v1/inventory/po',
      {
        orderNumber: 'PO-100',
        supplierCode: 'SUP-1',
        items: [{ sku: 'SKU-1', orderedQuantity: 10 }],
      },
      { headers: { 'Idempotency-Key': 'key-4' } }
    );

    await approvePurchaseOrder('PO/100');
    expect(apiClient.post).toHaveBeenCalledWith('/api/v1/inventory/po/PO%2F100/approve');

    await receivePurchaseOrder('PO/100', 'key-5');
    expect(apiClient.post).toHaveBeenCalledWith(
      '/api/v1/inventory/po/PO%2F100/receive',
      undefined,
      { headers: { 'Idempotency-Key': 'key-5' } }
    );

    await getSystemAbout();
    expect(apiClient.get).toHaveBeenCalledWith('/api/v1/system/about');

    await getAdminSystemRuntime();
    expect(apiClient.get).toHaveBeenCalledWith('/api/v1/admin/system/runtime');
  });

  it('calls user management and profile API endpoints', async () => {
    vi.mocked(apiClient.get).mockResolvedValue({ data: [] });
    vi.mocked(apiClient.post).mockResolvedValue({ data: { username: 'alice' } });
    vi.mocked(apiClient.put).mockResolvedValue({ data: { username: 'alice' } });

    await getUsers();
    expect(apiClient.get).toHaveBeenCalledWith('/api/v1/admin/users');

    await createUser({ username: 'alice', password: 'Password123!', roles: ['ROLE_USER'] });
    expect(apiClient.post).toHaveBeenCalledWith('/api/v1/admin/users', {
      username: 'alice',
      password: 'Password123!',
      roles: ['ROLE_USER'],
    });

    await updateUser(7, { fullName: 'Alice Doe', email: 'alice@example.com' });
    expect(apiClient.put).toHaveBeenCalledWith('/api/v1/admin/users/7', {
      fullName: 'Alice Doe',
      email: 'alice@example.com',
    });

    await updateUserStatus(7, false);
    expect(apiClient.put).toHaveBeenCalledWith('/api/v1/admin/users/7/status', null, {
      params: { enabled: false },
    });

    await updateUserRoles(7, ['ROLE_MANAGER']);
    expect(apiClient.put).toHaveBeenCalledWith('/api/v1/admin/users/7/roles', ['ROLE_MANAGER']);

    await getRoles();
    expect(apiClient.get).toHaveBeenCalledWith('/api/v1/admin/roles');

    await getMyProfile();
    expect(apiClient.get).toHaveBeenCalledWith('/api/v1/user/profile');

    await updateMyProfile({ fullName: 'Alice Updated', email: 'alice2@example.com' });
    expect(apiClient.put).toHaveBeenCalledWith('/api/v1/user/profile', {
      fullName: 'Alice Updated',
      email: 'alice2@example.com',
    });

    await updateMyPassword({ currentPassword: 'old', newPassword: 'newPassword123!' });
    expect(apiClient.put).toHaveBeenCalledWith('/api/v1/user/profile/password', {
      currentPassword: 'old',
      newPassword: 'newPassword123!',
    });
  });
});
