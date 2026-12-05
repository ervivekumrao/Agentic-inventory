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
import { AddItemModal } from './AddItemModal';
import { AuthProvider } from '../context/AuthContext';
import * as inventoryApi from '../api/inventory';
import * as locationsApi from '../api/locations';

vi.mock('../api/inventory');
vi.mock('../api/locations');

describe('AddItemModal Component', () => {
  const managerUser = { username: 'testuser', roles: ['ROLE_MANAGER'] };

  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(locationsApi.getLocations).mockResolvedValue([
      { code: 'WH-1', name: 'Warehouse 1' },
      { code: 'WH-2', name: 'Warehouse 2' },
    ]);
  });

  it('renders modal fields correctly when open', async () => {
    render(
      <AuthProvider initialUser={managerUser}>
        <AddItemModal isOpen={true} onClose={vi.fn()} onSuccess={vi.fn()} />
      </AuthProvider>
    );

    await screen.findByRole('option', { name: /Warehouse 1/i });

    expect(screen.getByText('Add New Inventory Item')).toBeInTheDocument();
    expect(screen.getByLabelText(/SKU Code/i)).toBeInTheDocument();
    expect(screen.getByLabelText(/Initial Quantity/i)).toBeInTheDocument();
    expect(screen.getByLabelText(/Reorder Threshold/i)).toBeInTheDocument();
    expect(screen.getByLabelText(/Warehouse Location/i)).toBeInTheDocument();
  });

  it('shows inline validation error when SKU is empty on submit', async () => {
    render(
      <AuthProvider initialUser={managerUser}>
        <AddItemModal isOpen={true} onClose={vi.fn()} onSuccess={vi.fn()} />
      </AuthProvider>
    );

    await screen.findByRole('option', { name: /Warehouse 1/i });

    fireEvent.click(screen.getByRole('button', { name: /Create Item/i }));

    await waitFor(() => {
      expect(screen.getByText('SKU is mandatory')).toBeInTheDocument();
    });
  });

  it('submits exact JSON body expected by backend on valid form submission', async () => {
    vi.mocked(inventoryApi.createInventoryItem).mockResolvedValue({
      id: 1,
      sku: 'TEST-SKU-100',
      quantity: 50,
      reorderThreshold: 10,
      warehouseLocation: 'WH-1',
    });

    const handleSuccess = vi.fn();
    const handleClose = vi.fn();

    render(
      <AuthProvider initialUser={managerUser}>
        <AddItemModal isOpen={true} onClose={handleClose} onSuccess={handleSuccess} />
      </AuthProvider>
    );

    await screen.findByRole('option', { name: /Warehouse 1/i });

    fireEvent.change(screen.getByLabelText(/SKU Code/i), { target: { value: 'TEST-SKU-100' } });
    fireEvent.change(screen.getByLabelText(/Initial Quantity/i), { target: { value: '50' } });
    fireEvent.change(screen.getByLabelText(/Reorder Threshold/i), { target: { value: '10' } });

    fireEvent.click(screen.getByRole('button', { name: /Create Item/i }));

    await waitFor(() => {
      expect(inventoryApi.createInventoryItem).toHaveBeenCalledWith({
        sku: 'TEST-SKU-100',
        quantity: 50,
        reorderThreshold: 10,
        warehouseLocation: 'WH-1',
      });
      expect(handleSuccess).toHaveBeenCalled();
      expect(handleClose).toHaveBeenCalled();
    });
  });

  it('displays duplicate-SKU error returned by backend', async () => {
    vi.mocked(inventoryApi.createInventoryItem).mockRejectedValue({
      isAxiosError: true,
      response: {
        status: 400,
        data: {
          error: 'Inventory item for SKU TEST-SKU-100 already exists.',
        },
      },
    });

    render(
      <AuthProvider initialUser={managerUser}>
        <AddItemModal isOpen={true} onClose={vi.fn()} onSuccess={vi.fn()} />
      </AuthProvider>
    );

    await screen.findByRole('option', { name: /Warehouse 1/i });

    fireEvent.change(screen.getByLabelText(/SKU Code/i), { target: { value: 'TEST-SKU-100' } });
    fireEvent.click(screen.getByRole('button', { name: /Create Item/i }));

    await waitFor(() => {
      expect(screen.getByText('Inventory item for SKU TEST-SKU-100 already exists.')).toBeInTheDocument();
    });
  });

  it('submits immediately with fallback Warehouse-North even when locations API returns empty', async () => {
    vi.mocked(locationsApi.getLocations).mockResolvedValue([]);
    vi.mocked(inventoryApi.createInventoryItem).mockResolvedValue({
      id: 2,
      sku: 'FAST-E2E-SKU',
      quantity: 10,
      reorderThreshold: 5,
      warehouseLocation: 'Warehouse-North',
    });

    const handleSuccess = vi.fn();
    render(
      <AuthProvider initialUser={managerUser}>
        <AddItemModal isOpen={true} onClose={vi.fn()} onSuccess={handleSuccess} />
      </AuthProvider>
    );

    fireEvent.change(screen.getByLabelText(/SKU Code/i), { target: { value: 'FAST-E2E-SKU' } });
    fireEvent.change(screen.getByLabelText(/Initial Quantity/i), { target: { value: '10' } });
    fireEvent.change(screen.getByLabelText(/Reorder Threshold/i), { target: { value: '5' } });
    fireEvent.click(screen.getByRole('button', { name: /Create Item/i }));

    await waitFor(() => {
      expect(inventoryApi.createInventoryItem).toHaveBeenCalledWith({
        sku: 'FAST-E2E-SKU',
        quantity: 10,
        reorderThreshold: 5,
        warehouseLocation: 'Warehouse-North',
      });
      expect(handleSuccess).toHaveBeenCalled();
    });
  });
});
