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
import { NewSupplierModal } from './NewSupplierModal';
import * as suppliersApi from '../api/suppliers';

vi.mock('../api/suppliers');

describe('NewSupplierModal Component', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('renders modal when open', () => {
    render(<NewSupplierModal isOpen={true} onClose={vi.fn()} onSuccess={vi.fn()} />);

    expect(screen.getByText('Add New Supplier')).toBeInTheDocument();
    expect(screen.getByPlaceholderText('e.g. SUPP-GLOBAL-01')).toBeInTheDocument();
    expect(screen.getByPlaceholderText('e.g. Global Tech Logistics Inc.')).toBeInTheDocument();
  });

  it('validates mandatory fields on submit', async () => {
    render(<NewSupplierModal isOpen={true} onClose={vi.fn()} onSuccess={vi.fn()} />);

    const submitButton = screen.getByText('Create Supplier');
    fireEvent.click(submitButton);

    await waitFor(() => {
      expect(screen.getByText('Supplier code is mandatory')).toBeInTheDocument();
      expect(screen.getByText('Supplier name is mandatory')).toBeInTheDocument();
    });
  });

  it('submits supplier creation successfully', async () => {
    (suppliersApi.createSupplier as any).mockResolvedValue({
      code: 'SUPP-NEW-01',
      name: 'New Global Supplier',
      contactEmail: 'supplier@global.com',
      leadTimeDays: 7,
    });

    const onSuccessMock = vi.fn();
    const onCloseMock = vi.fn();

    render(<NewSupplierModal isOpen={true} onClose={onCloseMock} onSuccess={onSuccessMock} />);

    fireEvent.change(screen.getByPlaceholderText('e.g. SUPP-GLOBAL-01'), { target: { value: 'SUPP-NEW-01' } });
    fireEvent.change(screen.getByPlaceholderText('e.g. Global Tech Logistics Inc.'), { target: { value: 'New Global Supplier' } });
    fireEvent.change(screen.getByPlaceholderText('orders@supplier.com'), { target: { value: 'supplier@global.com' } });

    const submitButton = screen.getByText('Create Supplier');
    fireEvent.click(submitButton);

    await waitFor(() => {
      expect(suppliersApi.createSupplier).toHaveBeenCalledWith({
        code: 'SUPP-NEW-01',
        name: 'New Global Supplier',
        contactEmail: 'supplier@global.com',
        leadTimeDays: 5,
      });
      expect(onSuccessMock).toHaveBeenCalled();
      expect(onCloseMock).toHaveBeenCalled();
    });
  });

  it('handles creation error', async () => {
    (suppliersApi.createSupplier as any).mockRejectedValue(new Error('Supplier code already exists'));

    render(<NewSupplierModal isOpen={true} onClose={vi.fn()} onSuccess={vi.fn()} />);

    fireEvent.change(screen.getByPlaceholderText('e.g. SUPP-GLOBAL-01'), { target: { value: 'SUPP-DUPLICATE' } });
    fireEvent.change(screen.getByPlaceholderText('e.g. Global Tech Logistics Inc.'), { target: { value: 'Duplicate Inc.' } });

    const submitButton = screen.getByText('Create Supplier');
    fireEvent.click(submitButton);

    await waitFor(() => {
      expect(screen.getByText('Supplier code already exists')).toBeInTheDocument();
    });
  });
});
