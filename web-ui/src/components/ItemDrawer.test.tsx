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
import { ItemDrawer } from './ItemDrawer';
import { AuthProvider } from '../context/AuthContext';
import * as inventoryApi from '../api/inventory';
import * as locationsApi from '../api/locations';

vi.mock('../api/inventory');
vi.mock('../api/locations');

describe('ItemDrawer Component', () => {
  const mockItem = {
    id: 1,
    sku: 'TEST-SKU-200',
    quantity: 100,
    reorderThreshold: 20,
    warehouseLocation: 'WH-1',
  };

  const managerUser = { username: 'testuser', roles: ['ROLE_MANAGER'] };

  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(locationsApi.getLocations).mockResolvedValue([
      { code: 'WH-1', name: 'Warehouse 1' },
      { code: 'WH-2', name: 'Warehouse 2' },
    ]);
  });

  it('renders Details tab with item attributes', async () => {
    render(
      <AuthProvider initialUser={managerUser}>
        <ItemDrawer isOpen={true} item={mockItem} onClose={vi.fn()} onRefresh={vi.fn()} />
      </AuthProvider>
    );

    expect(screen.getByText('TEST-SKU-200')).toBeInTheDocument();
    expect(screen.getByLabelText(/Reorder Threshold/i)).toHaveValue(20);
  });

  it('shows 409 conflict error message and reload button when concurrent update occurs', async () => {
    vi.mocked(inventoryApi.updateInventoryItem).mockRejectedValue({
      isAxiosError: true,
      response: {
        status: 409,
        data: {
          error: 'The inventory item was modified concurrently by another transaction. Please retry.',
        },
      },
    });

    render(
      <AuthProvider initialUser={managerUser}>
        <ItemDrawer isOpen={true} item={mockItem} onClose={vi.fn()} onRefresh={vi.fn()} />
      </AuthProvider>
    );

    fireEvent.click(screen.getByRole('button', { name: /Save Changes/i }));

    await waitFor(() => {
      expect(screen.getByText(/Someone else changed this item. Reload required/i)).toBeInTheDocument();
      expect(screen.getByRole('button', { name: /Reload Latest Data/i })).toBeInTheDocument();
    });
  });

  it('submits stock adjustment with quantityChange, transactionType, and referenceId', async () => {
    vi.mocked(inventoryApi.adjustStock).mockResolvedValue({
      ...mockItem,
      quantity: 110,
    });

    render(
      <AuthProvider initialUser={managerUser}>
        <ItemDrawer isOpen={true} item={mockItem} onClose={vi.fn()} onRefresh={vi.fn()} />
      </AuthProvider>
    );

    fireEvent.click(screen.getByRole('button', { name: /Adjust Stock/i }));

    fireEvent.change(screen.getByLabelText(/Quantity Change/i), { target: { value: '10' } });
    fireEvent.change(screen.getByLabelText(/Transaction Type/i), { target: { value: 'SALE' } });
    fireEvent.change(screen.getByLabelText(/Reference ID/i), { target: { value: 'PO-9001' } });

    fireEvent.click(screen.getByRole('button', { name: /Confirm Stock Adjustment/i }));

    await waitFor(() => {
      expect(inventoryApi.adjustStock).toHaveBeenCalledWith('TEST-SKU-200', {
        quantityChange: 10,
        transactionType: 'SALE',
        referenceId: 'PO-9001',
      });
      expect(screen.getByText('Stock adjusted successfully!')).toBeInTheDocument();
    });
  });

  it('fetches transaction history on History tab', async () => {
    vi.mocked(inventoryApi.getInventoryTransactions).mockResolvedValue({
      content: [
        { id: 1, sku: 'TEST-SKU-200', quantityChange: 10, transactionType: 'INITIAL', referenceId: 'SETUP' },
      ],
      page: 0,
      size: 10,
      totalElements: 1,
      totalPages: 1,
      last: true,
    });

    render(
      <AuthProvider initialUser={managerUser}>
        <ItemDrawer isOpen={true} item={mockItem} onClose={vi.fn()} onRefresh={vi.fn()} />
      </AuthProvider>
    );

    fireEvent.click(screen.getByRole('button', { name: /History/i }));

    await waitFor(() => {
      expect(inventoryApi.getInventoryTransactions).toHaveBeenCalledWith('TEST-SKU-200', 0, 10);
      expect(screen.getByText('+10 units')).toBeInTheDocument();
    });
  });

  it('displays per-location table and submits stock transfer on Locations tab', async () => {
    vi.mocked(inventoryApi.getInventoryLocations).mockResolvedValue([
      {
        id: 1,
        sku: 'TEST-SKU-200',
        locationId: 'WH-1',
        lotId: 'DEFAULT',
        onHandQuantity: 70,
        reservedQuantity: 5,
        safetyStockQuantity: 0,
        availableToPromise: 65,
      },
      {
        id: 2,
        sku: 'TEST-SKU-200',
        locationId: 'WH-2',
        lotId: 'DEFAULT',
        onHandQuantity: 30,
        reservedQuantity: 0,
        safetyStockQuantity: 0,
        availableToPromise: 30,
      },
    ]);
    vi.mocked(inventoryApi.transferStock).mockResolvedValue({
      sku: 'TEST-SKU-200',
      fromLocationId: 'WH-1',
      toLocationId: 'WH-2',
      lotId: 'DEFAULT',
      transferredQuantity: 15,
      fromRemainingQuantity: 55,
      toNewQuantity: 45,
      totalItemQuantity: 100,
      referenceId: 'XFER-99',
    });

    render(
      <AuthProvider initialUser={managerUser}>
        <ItemDrawer isOpen={true} item={mockItem} onClose={vi.fn()} onRefresh={vi.fn()} />
      </AuthProvider>
    );

    fireEvent.click(screen.getByRole('button', { name: /Locations/i }));

    await waitFor(() => {
      expect(inventoryApi.getInventoryLocations).toHaveBeenCalledWith('TEST-SKU-200');
      expect(screen.getByText('Per-Location Stock Positions')).toBeInTheDocument();
      expect(screen.getByText('65')).toBeInTheDocument();
    });

    fireEvent.change(screen.getByLabelText(/From Location/i), { target: { value: 'WH-1' } });
    fireEvent.change(screen.getByLabelText(/To Location/i), { target: { value: 'WH-2' } });
    fireEvent.change(screen.getByLabelText(/Transfer Quantity/i), { target: { value: '15' } });
    fireEvent.change(screen.getByLabelText(/Transfer Reference/i), { target: { value: 'XFER-99' } });

    fireEvent.click(screen.getByRole('button', { name: /Transfer Stock/i }));

    await waitFor(() => {
      expect(inventoryApi.transferStock).toHaveBeenCalledWith({
        sku: 'TEST-SKU-200',
        fromLocationId: 'WH-1',
        toLocationId: 'WH-2',
        quantity: 15,
        referenceId: 'XFER-99',
      });
    });
  });
});
