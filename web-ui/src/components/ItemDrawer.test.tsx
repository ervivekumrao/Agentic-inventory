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
import { ItemDrawer } from './ItemDrawer';
import { AuthProvider } from '../context/AuthContext';
import * as inventoryApi from '../api/inventory';
import * as locationsApi from '../api/locations';

vi.mock('../api/inventory');
vi.mock('../api/locations');
vi.mock('../api/client', () => ({
  createIdempotencyKey: () => 'mock-idemp-key',
  normalizeError: (err: any) => {
    if (err?.response?.status === 409) {
      return { status: 409, message: 'Someone else changed this item. Reload required before saving.' };
    }
    return { status: err?.response?.status || 500, message: err?.message || 'An error occurred' };
  },
  apiClient: {
    get: vi.fn(),
    post: vi.fn(),
    put: vi.fn(),
    delete: vi.fn(),
  },
  createIdempotencyHeader: vi.fn().mockReturnValue({ 'Idempotency-Key': 'mock-key' }),
}));

describe('ItemDrawer Component', () => {
  const mockItem = {
    id: 1,
    sku: 'TEST-SKU-200',
    quantity: 100,
    reorderThreshold: 20,
    warehouseLocation: 'WH-1',
  };

  const managerUser = {
    username: 'testuser',
    roles: ['ROLE_MANAGER'],
    permissions: ['inventory:read', 'inventory:update', 'inventory:adjust', 'inventory:delete'],
  };

  const renderWithProviders = (ui: React.ReactElement) => {
    const queryClient = new QueryClient({
      defaultOptions: { queries: { retry: false, gcTime: 0, staleTime: 0 } },
    });
    return render(
      <QueryClientProvider client={queryClient}>
        <AuthProvider initialUser={managerUser}>{ui}</AuthProvider>
      </QueryClientProvider>
    );
  };

  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(locationsApi.getLocations).mockResolvedValue([
      { code: 'WH-1', name: 'Warehouse 1' },
      { code: 'WH-2', name: 'Warehouse 2' },
    ]);
  });

  it('renders Details tab with item attributes', async () => {
    renderWithProviders(
      <ItemDrawer isOpen={true} item={mockItem} onClose={vi.fn()} onRefresh={vi.fn()} />
    );

    expect(screen.getByText('TEST-SKU-200')).toBeInTheDocument();
    expect(screen.getByLabelText(/Reorder Threshold/i)).toHaveValue(20);
  });

  it('shows 409 conflict error message and reload button when concurrent update occurs', async () => {
    vi.mocked(inventoryApi.updateInventoryItem).mockRejectedValue({
      response: {
        status: 409,
        data: {
          error: 'The inventory item was modified concurrently by another transaction. Please retry.',
        },
      },
    });

    renderWithProviders(
      <ItemDrawer isOpen={true} item={mockItem} onClose={vi.fn()} onRefresh={vi.fn()} />
    );

    const reorderInput = screen.getByLabelText(/Reorder Threshold/i);
    fireEvent.change(reorderInput, { target: { value: '25' } });

    const saveBtn = screen.getByRole('button', { name: /Save Changes/i });
    fireEvent.click(saveBtn);

    await waitFor(() => {
      expect(screen.getByText(/Someone else changed this item/i)).toBeInTheDocument();
      expect(screen.getByRole('button', { name: /Reload Latest Data/i })).toBeInTheDocument();
    });
  });

  it('submits stock adjustment with quantityChange, transactionType, and referenceId', async () => {
    vi.mocked(inventoryApi.adjustStock).mockResolvedValue({
      ...mockItem,
      quantity: 110,
    });

    renderWithProviders(
      <ItemDrawer isOpen={true} item={mockItem} onClose={vi.fn()} onRefresh={vi.fn()} />
    );

    const adjustTab = screen.getByRole('button', { name: /Adjust Stock/i });
    fireEvent.click(adjustTab);

    const qtyInput = screen.getByLabelText(/Quantity Change/i);
    fireEvent.change(qtyInput, { target: { value: '10' } });

    const refInput = screen.getByLabelText(/Reference ID/i);
    fireEvent.change(refInput, { target: { value: 'CYCLE-COUNT-01' } });

    const submitBtn = screen.getByRole('button', { name: /Confirm Stock Adjustment/i });
    fireEvent.click(submitBtn);

    await waitFor(() => {
      expect(inventoryApi.adjustStock).toHaveBeenCalledWith(
        'TEST-SKU-200',
        {
          quantityChange: 10,
          transactionType: 'ADJUSTMENT',
          referenceId: 'CYCLE-COUNT-01',
        },
        expect.any(String)
      );
    });
  });

  it('fetches transaction history on History tab', async () => {
    vi.mocked(inventoryApi.getInventoryTransactions).mockResolvedValue({
      content: [
        {
          id: 101,
          sku: 'TEST-SKU-200',
          transactionType: 'PURCHASE_RECEIPT',
          quantityChange: 50,
          referenceId: 'PO-99',
          timestamp: '2026-02-15T12:00:00Z',
          createdBy: 'admin',
        },
      ],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
      last: true,
    });

    renderWithProviders(
      <ItemDrawer isOpen={true} item={mockItem} onClose={vi.fn()} onRefresh={vi.fn()} />
    );

    const historyTab = screen.getByRole('button', { name: /History/i });
    fireEvent.click(historyTab);

    await waitFor(() => {
      expect(screen.getByText('PURCHASE_RECEIPT')).toBeInTheDocument();
      expect(screen.getByText(/PO-99/)).toBeInTheDocument();
    });
  });

  it('displays per-location table and submits stock transfer on Locations tab', async () => {
    vi.mocked(inventoryApi.getInventoryLocations).mockResolvedValue([
      { id: 1, sku: 'TEST-SKU-200', locationId: 'WH-1', lotId: 'LOT-A', onHandQuantity: 70, reservedQuantity: 0, safetyStockQuantity: 0, availableToPromise: 70 },
      { id: 2, sku: 'TEST-SKU-200', locationId: 'WH-2', lotId: 'LOT-B', onHandQuantity: 30, reservedQuantity: 0, safetyStockQuantity: 0, availableToPromise: 30 },
    ]);

    vi.mocked(inventoryApi.transferStock).mockResolvedValue({
      sku: 'TEST-SKU-200',
      fromLocationId: 'WH-1',
      toLocationId: 'WH-2',
      lotId: 'LOT-A',
      transferredQuantity: 15,
      fromRemainingQuantity: 55,
      toNewQuantity: 45,
      totalItemQuantity: 100,
      referenceId: 'REF-01',
    });

    renderWithProviders(
      <ItemDrawer isOpen={true} item={mockItem} onClose={vi.fn()} onRefresh={vi.fn()} />
    );

    const locationsTab = screen.getByRole('button', { name: /Locations/i });
    fireEvent.click(locationsTab);

    await waitFor(() => {
      expect(screen.getAllByText('WH-1').length).toBeGreaterThan(0);
      expect(screen.getAllByText('70').length).toBeGreaterThan(0);
      expect(screen.getAllByText('WH-2').length).toBeGreaterThan(0);
      expect(screen.getAllByText('30').length).toBeGreaterThan(0);
      const fromSelect = screen.getByLabelText(/From Location/i) as HTMLSelectElement;
      expect(fromSelect.value).toBe('WH-1');
    });

    const toLocSelect = screen.getByLabelText(/To Location/i);
    fireEvent.change(toLocSelect, { target: { value: 'WH-2' } });

    const transferQtyInput = screen.getByLabelText(/Transfer Quantity/i);
    fireEvent.change(transferQtyInput, { target: { value: '15' } });

    const executeBtn = screen.getByRole('button', { name: /Transfer Stock/i });
    fireEvent.click(executeBtn);

    await waitFor(() => {
      expect(inventoryApi.transferStock).toHaveBeenCalledWith(
        {
          sku: 'TEST-SKU-200',
          fromLocationId: 'WH-1',
          toLocationId: 'WH-2',
          quantity: 15,
          referenceId: undefined,
        },
        expect.any(String)
      );
    });
  });
});
