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
import { InventoryDashboard } from './InventoryDashboard';
import { AuthProvider, User } from '../context/AuthContext';
import { apiClient } from '../api/client';

vi.mock('../api/client', () => ({
  apiClient: {
    get: vi.fn(),
    post: vi.fn(),
  },
  ensureCsrfCookie: vi.fn(),
  readCookie: vi.fn(),
}));

describe('InventoryDashboard Empty State', () => {
  const renderWithProviders = (ui: React.ReactElement, initialUser?: User) => {
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    return render(
      <QueryClientProvider client={queryClient}>
        <AuthProvider initialUser={initialUser}>{ui}</AuthProvider>
      </QueryClientProvider>
    );
  };

  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(apiClient.get).mockImplementation((url: string) => {
      if (url.includes('/summary')) {
        return Promise.resolve({
          data: {
            totalSkus: 0,
            totalQuantity: 0,
            lowStockCount: 0,
            outOfStockCount: 0,
            totalValuation: 0,
          },
        });
      }
      return Promise.resolve({ data: { content: [] } });
    });
  });

  it('shows empty state with Add your first item and Import CSV disabled with tooltips for viewer', async () => {
    renderWithProviders(
      <InventoryDashboard onOpenAddItem={vi.fn()} onOpenImportCsv={vi.fn()} />,
      { username: 'testuser', roles: ['ROLE_USER'], permissions: ['inventory:read'] }
    );

    await waitFor(() => {
      expect(screen.getByText(/Your inventory is empty/i)).toBeInTheDocument();
    });

    const addBtn = screen.getByRole('button', { name: /Add your first item/i });
    const importBtn = screen.getByRole('button', { name: /Import CSV/i });

    expect(addBtn).toBeDisabled();
    expect(addBtn).toHaveAttribute('title', expect.stringMatching(/Requires Operator, Manager or Admin/i));
    expect(importBtn).toBeDisabled();
    expect(importBtn).toHaveAttribute('title', expect.stringMatching(/Requires Manager or Admin/i));
  });

  it('enables Add your first item for operator and triggers navigation callback', async () => {
    const onOpenAddItem = vi.fn();

    renderWithProviders(
      <InventoryDashboard onOpenAddItem={onOpenAddItem} onOpenImportCsv={vi.fn()} />,
      { username: 'testuser', roles: ['ROLE_ENTRY_OPERATOR'], permissions: ['inventory:read', 'inventory:create'] }
    );

    await waitFor(() => {
      expect(screen.getByText(/Your inventory is empty/i)).toBeInTheDocument();
    });

    const addBtn = screen.getByRole('button', { name: /Add your first item/i });
    expect(addBtn).toBeEnabled();
    fireEvent.click(addBtn);
    expect(onOpenAddItem).toHaveBeenCalledTimes(1);

    const importBtn = screen.getByRole('button', { name: /Import CSV/i });
    expect(importBtn).toBeDisabled();
  });

  it('enables both Add your first item and Import CSV for manager', async () => {
    const onOpenAddItem = vi.fn();
    const onOpenImportCsv = vi.fn();

    renderWithProviders(
      <InventoryDashboard onOpenAddItem={onOpenAddItem} onOpenImportCsv={onOpenImportCsv} />,
      { username: 'testuser', roles: ['ROLE_MANAGER'], permissions: ['inventory:read', 'inventory:create', 'inventory:import'] }
    );

    await waitFor(() => {
      expect(screen.getByText(/Your inventory is empty/i)).toBeInTheDocument();
    });

    const addBtn = screen.getByRole('button', { name: /Add your first item/i });
    const importBtn = screen.getByRole('button', { name: /Import CSV/i });

    expect(addBtn).toBeEnabled();
    expect(importBtn).toBeEnabled();

    fireEvent.click(importBtn);
    expect(onOpenImportCsv).toHaveBeenCalledTimes(1);
  });

  it('displays server-joined catalog valuation and stale badge when catalog is offline', async () => {
    vi.mocked(apiClient.get).mockImplementation((url: string) => {
      if (url.includes('/summary')) {
        return Promise.resolve({
          data: {
            totalSkus: 2,
            totalQuantity: 15,
            lowStockCount: 0,
            outOfStockCount: 0,
            totalValuation: 12500.5,
            pricedSkuCount: 2,
            valuationStale: true,
            categoryValuation: [{ category: 'Compute', value: 12500.5 }],
          },
        });
      }
      return Promise.resolve({ data: { content: [{ id: 1, sku: 'LAPTOP-1', quantity: 15, reorderThreshold: 5, warehouseLocation: 'WH-1' }] } });
    });

    renderWithProviders(
      <InventoryDashboard onOpenAddItem={vi.fn()} onOpenImportCsv={vi.fn()} />,
      { username: 'manager', roles: ['ROLE_MANAGER'], permissions: ['inventory:read'] }
    );

    await waitFor(() => {
      expect(screen.getByText(/\$12,500\.50/)).toBeInTheDocument();
      expect(screen.getByText('Cached / Catalog Offline')).toBeInTheDocument();
    });
  });
});
