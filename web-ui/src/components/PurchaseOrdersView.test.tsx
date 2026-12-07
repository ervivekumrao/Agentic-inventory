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
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { PurchaseOrdersView } from './PurchaseOrdersView';
import { AuthProvider } from '../context/AuthContext';
import * as purchaseOrdersApi from '../api/purchaseOrders';
import * as suppliersApi from '../api/suppliers';

vi.mock('../api/purchaseOrders');
vi.mock('../api/suppliers');

describe('PurchaseOrdersView Component', () => {
  const managerUser = { username: 'testuser', roles: ['ROLE_MANAGER'], permissions: ['po:read', 'po:create', 'po:approve'] };

  const renderWithProviders = (ui: React.ReactElement) => {
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0, staleTime: 0 } } });
    return render(
      <QueryClientProvider client={queryClient}>
        <AuthProvider initialUser={managerUser}>{ui}</AuthProvider>
      </QueryClientProvider>
    );
  };

  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(suppliersApi.getSuppliers).mockResolvedValue([
      { id: 10, code: 'SUPP-GLOBAL', name: 'Global Logistics', contactEmail: 'ops@global.com', leadTimeDays: 3 },
    ]);
    vi.mocked(purchaseOrdersApi.getPurchaseOrders).mockResolvedValue([
      {
        id: 1,
        orderNumber: 'PO-0001',
        supplierCode: 'SUPP-GLOBAL',
        status: 'DRAFT',
        createdAt: '2026-05-20T10:00:00Z',
        items: [{ sku: 'LAPTOP-PRO', quantity: 20, unitPrice: 1200 }],
      },
    ]);
  });

  it('renders purchase orders list and supports approving draft POs', async () => {
    vi.mocked(purchaseOrdersApi.approvePurchaseOrder).mockResolvedValue({
      id: 1,
      orderNumber: 'PO-0001',
      supplierCode: 'SUPP-GLOBAL',
      status: 'APPROVED',
      createdAt: '2026-05-20T10:00:00Z',
      items: [],
    });

    renderWithProviders(<PurchaseOrdersView />);

    await waitFor(() => {
      expect(screen.getByText('PO-0001')).toBeInTheDocument();
      expect(screen.getByText('DRAFT')).toBeInTheDocument();
    });

    const approveBtn = screen.getByRole('button', { name: /Approve/i });
    fireEvent.click(approveBtn);

    await waitFor(() => {
      expect(purchaseOrdersApi.approvePurchaseOrder).toHaveBeenCalledWith('PO-0001');
    });
  });

  it('supports receiving purchase order items into inventory', async () => {
    vi.mocked(purchaseOrdersApi.receivePurchaseOrder).mockResolvedValue({
      id: 1,
      orderNumber: 'PO-0001',
      supplierCode: 'SUPP-GLOBAL',
      status: 'RECEIVED',
      createdAt: '2026-05-20T10:00:00Z',
      items: [],
    });

    vi.mocked(purchaseOrdersApi.getPurchaseOrders).mockResolvedValue([
      {
        id: 1,
        orderNumber: 'PO-0001',
        supplierCode: 'SUPP-GLOBAL',
        status: 'APPROVED',
        createdAt: '2026-05-20T10:00:00Z',
        items: [{ sku: 'LAPTOP-PRO', quantity: 20, unitPrice: 1200 }],
      },
    ]);

    renderWithProviders(<PurchaseOrdersView />);

    await waitFor(() => {
      expect(screen.getByText('PO-0001')).toBeInTheDocument();
      expect(screen.getByText('APPROVED')).toBeInTheDocument();
    });

    const receiveBtn = screen.getByRole('button', { name: /Receive/i });
    fireEvent.click(receiveBtn);

    await waitFor(() => {
      expect(purchaseOrdersApi.receivePurchaseOrder).toHaveBeenCalledWith('PO-0001', expect.any(String));
    });
  });
});
