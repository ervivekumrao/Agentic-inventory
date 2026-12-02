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

import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { describe, it, expect, beforeEach, vi } from 'vitest';
import React from 'react';
import { PurchaseOrdersView } from './PurchaseOrdersView';
import { AuthProvider } from '../context/AuthContext';
import * as purchaseOrdersApi from '../api/purchaseOrders';
import * as suppliersApi from '../api/suppliers';
import * as inventoryApi from '../api/inventory';

vi.mock('../api/purchaseOrders');
vi.mock('../api/suppliers');
vi.mock('../api/inventory');

describe('PurchaseOrdersView Component', () => {
  beforeEach(() => {
    localStorage.clear();
    vi.clearAllMocks();
    vi.mocked(purchaseOrdersApi.getPurchaseOrders).mockResolvedValue([
      {
        id: 1,
        orderNumber: 'PO-0001',
        supplierCode: 'SUPP-GLOBAL',
        status: 'DRAFT',
        createdAt: '2026-05-20T10:00:00Z',
        items: [{ id: 101, sku: 'LAPTOP-PRO-15', quantity: 20, unitPrice: 100 }],
      },
    ]);
    vi.mocked(suppliersApi.getSuppliers).mockResolvedValue([
      { id: 1, code: 'SUPP-GLOBAL', name: 'Global Logistics', contactEmail: 'info@global.com', leadTimeDays: 5 },
    ]);
    vi.mocked(inventoryApi.getInventory).mockResolvedValue({
      content: [
        { sku: 'LAPTOP-PRO-15', quantity: 50, reorderThreshold: 10, warehouseLocation: 'WH-1' },
        { sku: 'SMARTPHONE-X', quantity: 30, reorderThreshold: 5, warehouseLocation: 'WH-2' },
      ],
      page: 0,
      size: 200,
      totalElements: 2,
      totalPages: 1,
      last: true,
    });
  });

  const setupAuth = (role: string) => {
    localStorage.setItem('smart_inventory_jwt', 'header.eyJleHAiOjI1MjQ2MDgwMDB9.signature');
    localStorage.setItem('smart_inventory_user', JSON.stringify({ username: 'testuser', roles: [role] }));
  };

  it('renders purchase orders list and supports approving draft POs', async () => {
    setupAuth('ROLE_MANAGER');
    vi.mocked(purchaseOrdersApi.approvePurchaseOrder).mockResolvedValue({
      id: 1,
      orderNumber: 'PO-0001',
      supplierCode: 'SUPP-GLOBAL',
      status: 'APPROVED',
      createdAt: '2026-05-20T10:00:00Z',
      items: [],
    });

    render(
      <AuthProvider>
        <PurchaseOrdersView />
      </AuthProvider>
    );

    await waitFor(() => {
      expect(screen.getByText('PO-0001')).toBeInTheDocument();
      expect(screen.getByText('DRAFT')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Approve/i }));

    await waitFor(() => {
      expect(purchaseOrdersApi.approvePurchaseOrder).toHaveBeenCalledWith('PO-0001');
    });
  });

  it('allows registering a new supplier in Supplier Directory tab', async () => {
    setupAuth('ROLE_MANAGER');
    vi.mocked(suppliersApi.createSupplier).mockResolvedValue({
      id: 2,
      code: 'SUPP-NEW',
      name: 'New Supplier Solutions',
      contactEmail: 'sales@newsupp.com',
      leadTimeDays: 7,
    });

    render(
      <AuthProvider>
        <PurchaseOrdersView />
      </AuthProvider>
    );

    fireEvent.click(screen.getByRole('button', { name: /Supplier Directory/i }));

    await waitFor(() => {
      expect(screen.getByText('Global Logistics')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Add Supplier/i }));

    expect(screen.getByText('Add New Supplier')).toBeInTheDocument();

    fireEvent.change(screen.getByLabelText(/Supplier Code/i), { target: { value: 'SUPP-NEW' } });
    fireEvent.change(screen.getByLabelText(/Supplier Name/i), { target: { value: 'New Supplier Solutions' } });
    fireEvent.change(screen.getByLabelText(/Contact Email/i), { target: { value: 'sales@newsupp.com' } });
    fireEvent.change(screen.getByLabelText(/Lead Time/i), { target: { value: '7' } });

    fireEvent.click(screen.getByRole('button', { name: /Create Supplier/i }));

    await waitFor(() => {
      expect(suppliersApi.createSupplier).toHaveBeenCalledWith({
        code: 'SUPP-NEW',
        name: 'New Supplier Solutions',
        contactEmail: 'sales@newsupp.com',
        leadTimeDays: 7,
      });
    });
  });

  it('allows creating a new Purchase Order with 2 line items', async () => {
    setupAuth('ROLE_MANAGER');
    vi.mocked(purchaseOrdersApi.createPurchaseOrder).mockResolvedValue({
      id: 2,
      orderNumber: 'PO-9999',
      supplierCode: 'SUPP-GLOBAL',
      status: 'DRAFT',
      createdAt: '2026-05-20T12:00:00Z',
      items: [],
    });

    render(
      <AuthProvider>
        <PurchaseOrdersView />
      </AuthProvider>
    );

    await waitFor(() => {
      expect(screen.getByRole('button', { name: /New Purchase Order/i })).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /New Purchase Order/i }));

    await waitFor(() => {
      expect(screen.getByText('Create Purchase Order')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Add Line Item/i }));

    fireEvent.click(screen.getByRole('button', { name: /Submit Purchase Order/i }));

    await waitFor(() => {
      expect(purchaseOrdersApi.createPurchaseOrder).toHaveBeenCalled();
    });
  });

  it('displays validation errors when submitting invalid supplier form', async () => {
    setupAuth('ROLE_MANAGER');
    render(
      <AuthProvider>
        <PurchaseOrdersView />
      </AuthProvider>
    );

    fireEvent.click(screen.getByRole('button', { name: /Supplier Directory/i }));

    await waitFor(() => {
      expect(screen.getByRole('button', { name: /Add Supplier/i })).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Add Supplier/i }));

    fireEvent.click(screen.getByRole('button', { name: /Create Supplier/i }));

    await waitFor(() => {
      expect(screen.getByText('Supplier code is mandatory')).toBeInTheDocument();
      expect(screen.getByText('Supplier name is mandatory')).toBeInTheDocument();
    });
  });
});
