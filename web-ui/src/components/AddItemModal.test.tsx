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
import { AddItemModal } from './AddItemModal';
import { AuthProvider } from '../context/AuthContext';
import * as inventoryApi from '../api/inventory';
import * as locationsApi from '../api/locations';

vi.mock('../api/inventory');
vi.mock('../api/locations');

describe('AddItemModal Component', () => {
  const managerUser = {
    username: 'testuser',
    roles: ['ROLE_MANAGER'],
    permissions: ['inventory:read', 'inventory:create'],
  };

  const renderWithProviders = (ui: React.ReactElement) => {
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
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

  it('renders modal fields correctly when open', async () => {
    renderWithProviders(<AddItemModal isOpen={true} onClose={vi.fn()} onSuccess={vi.fn()} />);

    await screen.findByRole('option', { name: /Warehouse 1/i });

    expect(screen.getByText('Add New Inventory Item')).toBeInTheDocument();
    expect(screen.getByLabelText(/SKU Code/i)).toBeInTheDocument();
    expect(screen.getByLabelText(/Initial Quantity/i)).toBeInTheDocument();
    expect(screen.getByLabelText(/Reorder Threshold/i)).toBeInTheDocument();
  });

  it('shows inline validation error when SKU is empty on submit', async () => {
    renderWithProviders(<AddItemModal isOpen={true} onClose={vi.fn()} onSuccess={vi.fn()} />);

    const submitBtn = screen.getByRole('button', { name: /Create Item/i });
    fireEvent.click(submitBtn);

    expect(screen.getByText(/SKU is mandatory/i)).toBeInTheDocument();
    expect(inventoryApi.createInventoryItem).not.toHaveBeenCalled();
  });

  it('submits exact JSON body expected by backend on valid form submission', async () => {
    vi.mocked(inventoryApi.createInventoryItem).mockResolvedValue({
      id: 1,
      sku: 'SKU-TEST-100',
      quantity: 50,
      reorderThreshold: 10,
      warehouseLocation: 'WH-1',
    });

    const onSuccessMock = vi.fn();
    const onCloseMock = vi.fn();

    renderWithProviders(<AddItemModal isOpen={true} onClose={onCloseMock} onSuccess={onSuccessMock} />);

    await screen.findByRole('option', { name: /Warehouse 1/i });

    fireEvent.change(screen.getByLabelText(/SKU Code/i), { target: { value: 'SKU-TEST-100' } });
    fireEvent.change(screen.getByLabelText(/Initial Quantity/i), { target: { value: '50' } });
    fireEvent.change(screen.getByLabelText(/Reorder Threshold/i), { target: { value: '10' } });
    fireEvent.change(screen.getByLabelText(/Warehouse Location/i), { target: { value: 'WH-1' } });

    fireEvent.click(screen.getByRole('button', { name: /Create Item/i }));

    await waitFor(() => {
      expect(inventoryApi.createInventoryItem).toHaveBeenCalledWith(
        expect.objectContaining({
          sku: 'SKU-TEST-100',
          quantity: 50,
          reorderThreshold: 10,
          warehouseLocation: 'WH-1',
        }),
        expect.any(String)
      );
      expect(onSuccessMock).toHaveBeenCalled();
      expect(onCloseMock).toHaveBeenCalled();
    });
  });

  it('displays duplicate-SKU error returned by backend', async () => {
    vi.mocked(inventoryApi.createInventoryItem).mockRejectedValue({
      isAxiosError: true,
      response: {
        status: 409,
        data: {
          error: 'An item with SKU SKU-DUP-001 already exists in the system.',
        },
      },
    });

    renderWithProviders(<AddItemModal isOpen={true} onClose={vi.fn()} onSuccess={vi.fn()} />);

    await screen.findByRole('option', { name: /Warehouse 1/i });

    fireEvent.change(screen.getByLabelText(/SKU Code/i), { target: { value: 'SKU-DUP-001' } });
    fireEvent.click(screen.getByRole('button', { name: /Create Item/i }));

    await waitFor(() => {
      expect(screen.getByText(/An item with SKU SKU-DUP-001 already exists/i)).toBeInTheDocument();
    });
  });

  it('submits immediately with fallback Warehouse-North even when locations API returns empty', async () => {
    vi.mocked(locationsApi.getLocations).mockResolvedValue([]);
    vi.mocked(inventoryApi.createInventoryItem).mockResolvedValue({
      id: 2,
      sku: 'SKU-FALLBACK-1',
      quantity: 5,
      reorderThreshold: 2,
      warehouseLocation: 'Warehouse-North',
    });

    renderWithProviders(<AddItemModal isOpen={true} onClose={vi.fn()} onSuccess={vi.fn()} />);

    fireEvent.change(screen.getByLabelText(/SKU Code/i), { target: { value: 'SKU-FALLBACK-1' } });
    fireEvent.click(screen.getByRole('button', { name: /Create Item/i }));

    await waitFor(() => {
      expect(inventoryApi.createInventoryItem).toHaveBeenCalledWith(
        expect.objectContaining({
          sku: 'SKU-FALLBACK-1',
          warehouseLocation: 'Warehouse-North',
        }),
        expect.any(String)
      );
    });
  });
});
