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
import { InventoryTable } from './InventoryTable';
import { AuthProvider } from '../context/AuthContext';
import * as inventoryApi from '../api/inventory';
import * as locationsApi from '../api/locations';

vi.mock('../api/inventory');
vi.mock('../api/locations');

describe('InventoryTable Component (Server-Side Pagination & Filtering)', () => {
  const managerUser = { username: 'testuser', roles: ['ROLE_MANAGER'], permissions: ['inventory:read'] };

  const renderWithProviders = (ui: React.ReactElement) => {
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    return render(
      <QueryClientProvider client={queryClient}>
        <AuthProvider initialUser={managerUser}>{ui}</AuthProvider>
      </QueryClientProvider>
    );
  };

  beforeEach(() => {
    window.history.replaceState(null, '', '/');
    vi.clearAllMocks();
    vi.mocked(locationsApi.getLocations).mockResolvedValue([
      { code: 'WH-1', name: 'Warehouse 1' },
      { code: 'WH-2', name: 'Warehouse 2' },
    ]);
    vi.mocked(inventoryApi.getInventory).mockResolvedValue({
      content: [
        { id: 1, sku: 'LAPTOP-PRO-15', quantity: 50, reorderThreshold: 10, warehouseLocation: 'WH-1' },
      ],
      page: 0,
      size: 25,
      totalElements: 1,
      totalPages: 1,
      last: true,
    });
  });

  it('triggers API call with debounced q parameter when typing in search box', async () => {
    renderWithProviders(<InventoryTable />);

    await waitFor(() => {
      expect(inventoryApi.getInventory).toHaveBeenCalledWith({
        q: undefined,
        location: undefined,
        lowStock: undefined,
        sort: 'sku,asc',
        page: 0,
        size: 25,
      });
    });

    const searchInput = screen.getByPlaceholderText(/Filter by SKU Code.../i);
    fireEvent.change(searchInput, { target: { value: 'LAPTOP' } });

    await waitFor(() => {
      expect(inventoryApi.getInventory).toHaveBeenCalledWith({
        q: 'LAPTOP',
        location: undefined,
        lowStock: undefined,
        sort: 'sku,asc',
        page: 0,
        size: 25,
      });
    });
  });

  it('triggers API call with location and lowStock filter params', async () => {
    renderWithProviders(<InventoryTable />);

    await waitFor(() => {
      expect(screen.getByText('LAPTOP-PRO-15')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Low Stock Only/i }));

    await waitFor(() => {
      expect(inventoryApi.getInventory).toHaveBeenCalledWith({
        q: undefined,
        location: undefined,
        lowStock: true,
        sort: 'sku,asc',
        page: 0,
        size: 25,
      });
    });
  });

  it('triggers API call with updated page size', async () => {
    renderWithProviders(<InventoryTable />);

    await waitFor(() => {
      expect(screen.getByText('LAPTOP-PRO-15')).toBeInTheDocument();
    });

    const pageSizeSelect = screen.getByRole('combobox', { name: /Page Size/i });
    fireEvent.change(pageSizeSelect, { target: { value: '50' } });

    await waitFor(() => {
      expect(inventoryApi.getInventory).toHaveBeenCalledWith({
        q: undefined,
        location: undefined,
        lowStock: undefined,
        sort: 'sku,asc',
        page: 0,
        size: 50,
      });
    });
  });
});
