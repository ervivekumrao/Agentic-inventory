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

import React from 'react';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { NewPoModal } from './NewPoModal';
import * as purchaseOrdersApi from '../api/purchaseOrders';
import * as suppliersApi from '../api/suppliers';
import * as inventoryApi from '../api/inventory';

vi.mock('../api/purchaseOrders');
vi.mock('../api/suppliers');
vi.mock('../api/inventory');

describe('NewPoModal Component', () => {
  const mockSuppliers = [
    { code: 'SUPP-001', name: 'Acme Corp', contactEmail: 'acme@test.com', leadTimeDays: 5 },
    { code: 'SUPP-002', name: 'Beta Industries', contactEmail: 'beta@test.com', leadTimeDays: 7 },
  ];

  const mockInventory = {
    content: [
      { id: 1, sku: 'LAPTOP-PRO-15', name: 'Pro Laptop', totalStock: 50, reservedStock: 5, availableStock: 45, unitPrice: 1200, category: 'Electronics', locationCode: 'WH-MAIN' },
      { id: 2, sku: 'WIRELESS-MOUSE', name: 'Mouse', totalStock: 100, reservedStock: 10, availableStock: 90, unitPrice: 25, category: 'Electronics', locationCode: 'WH-MAIN' },
    ],
    page: 0,
    size: 200,
    totalElements: 2,
    totalPages: 1,
  };

  beforeEach(() => {
    vi.clearAllMocks();
    (suppliersApi.getSuppliers as any).mockResolvedValue(mockSuppliers);
    (inventoryApi.getInventory as any).mockResolvedValue(mockInventory);
  });

  it('renders modal when open and populates suppliers and inventory', async () => {
    render(<NewPoModal isOpen={true} onClose={vi.fn()} onSuccess={vi.fn()} />);

    expect(screen.getByText('Create Purchase Order')).toBeInTheDocument();

    await waitFor(() => {
      expect(suppliersApi.getSuppliers).toHaveBeenCalled();
      expect(inventoryApi.getInventory).toHaveBeenCalledWith({ size: 200 });
      expect(screen.getByDisplayValue('Acme Corp (SUPP-001)')).toBeInTheDocument();
    });
  });

  it('handles fallback defaults when suppliers API fails', async () => {
    (suppliersApi.getSuppliers as any).mockRejectedValue(new Error('Network error'));
    (inventoryApi.getInventory as any).mockRejectedValue(new Error('Network error'));

    render(<NewPoModal isOpen={true} onClose={vi.fn()} onSuccess={vi.fn()} />);

    await waitFor(() => {
      expect(screen.getByDisplayValue('Default Supplier (SUPP-DEFAULT)')).toBeInTheDocument();
    });
  });

  it('adds and removes line items', async () => {
    render(<NewPoModal isOpen={true} onClose={vi.fn()} onSuccess={vi.fn()} />);

    await waitFor(() => {
      expect(screen.getByText('Purchase Order Line Items (1)')).toBeInTheDocument();
    });

    const addButton = screen.getByText('Add Line Item');
    fireEvent.click(addButton);

    expect(screen.getByText('Purchase Order Line Items (2)')).toBeInTheDocument();

    const removeButtons = screen.getAllByRole('button', { name: /Remove line/i });
    expect(removeButtons).toHaveLength(2);
    fireEvent.click(removeButtons[0]);

    expect(screen.getByText('Purchase Order Line Items (1)')).toBeInTheDocument();
  });

  it('validates mandatory fields on submit', async () => {
    render(<NewPoModal isOpen={true} onClose={vi.fn()} onSuccess={vi.fn()} />);

    await waitFor(() => {
      expect(screen.getByDisplayValue('Acme Corp (SUPP-001)')).toBeInTheDocument();
    });

    const orderNumberInput = screen.getByLabelText(/Order Number/i);
    fireEvent.change(orderNumberInput, { target: { value: '' } });

    const submitButton = screen.getByText('Submit Purchase Order');
    fireEvent.click(submitButton);

    await waitFor(() => {
      expect(screen.getByText('Order number is mandatory')).toBeInTheDocument();
    });
  });

  it('submits purchase order successfully', async () => {
    (purchaseOrdersApi.createPurchaseOrder as any).mockResolvedValue({
      orderNumber: 'PO-123456',
      supplierCode: 'SUPP-001',
      status: 'PENDING',
    });

    const onSuccessMock = vi.fn();
    const onCloseMock = vi.fn();

    render(<NewPoModal isOpen={true} onClose={onCloseMock} onSuccess={onSuccessMock} />);

    await waitFor(() => {
      expect(screen.getByDisplayValue('Acme Corp (SUPP-001)')).toBeInTheDocument();
    });

    const submitButton = screen.getByText('Submit Purchase Order');
    fireEvent.click(submitButton);

    await waitFor(() => {
      expect(purchaseOrdersApi.createPurchaseOrder).toHaveBeenCalled();
      expect(onSuccessMock).toHaveBeenCalled();
      expect(onCloseMock).toHaveBeenCalled();
    });
  });

  it('handles submission error gracefully', async () => {
    (purchaseOrdersApi.createPurchaseOrder as any).mockRejectedValue(new Error('PO creation failed'));

    render(<NewPoModal isOpen={true} onClose={vi.fn()} onSuccess={vi.fn()} />);

    await waitFor(() => {
      expect(screen.getByDisplayValue('Acme Corp (SUPP-001)')).toBeInTheDocument();
    });

    const submitButton = screen.getByText('Submit Purchase Order');
    fireEvent.click(submitButton);

    await waitFor(() => {
      expect(screen.getByText('PO creation failed')).toBeInTheDocument();
    });
  });
});
