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
import { CsvImportWizard } from './CsvImportWizard';
import { AuthProvider } from '../context/AuthContext';
import * as apiClientModule from '../api/client';

vi.mock('../api/client', async () => {
  const actual = await vi.importActual('../api/client');
  return {
    ...actual,
    apiClient: {
      post: vi.fn(),
    },
  };
});

describe('CsvImportWizard Component', () => {
  const managerUser = { username: 'testuser', roles: ['ROLE_MANAGER'], permissions: ['inventory:import'] };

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
  });

  it('renders step 1 with upload input and delta import note for MANAGER', () => {
    renderWithProviders(<CsvImportWizard isOpen={true} onClose={vi.fn()} onSuccess={vi.fn()} />);

    expect(screen.getByText(/CSV Bulk Import Wizard/i)).toBeInTheDocument();
    expect(screen.getByText(/Download CSV Template/i)).toBeInTheDocument();
    expect(screen.getByText(/IMPORT_ADJUSTMENT/i)).toBeInTheDocument();
  });

  it('shows header error when selected CSV file lacks mandatory sku column', async () => {
    renderWithProviders(<CsvImportWizard isOpen={true} onClose={vi.fn()} onSuccess={vi.fn()} />);

    const badFile = new File(['quantity,warehouse\n10,WH-1'], 'bad.csv', { type: 'text/csv' });
    const input = screen.getByLabelText(/Choose File/i) as HTMLInputElement;

    fireEvent.change(input, { target: { files: [badFile] } });

    await waitFor(() => {
      expect(screen.getByText(/CSV Header missing required 'sku' column/i)).toBeInTheDocument();
    });
  });

  it('parses valid CSV, renders step 2 preview, and submits file to import API', async () => {
    const mockPost = vi.mocked(apiClientModule.apiClient.post);
    mockPost.mockResolvedValue({
      data: {
        success: true,
        totalRecords: 1,
        importedRecords: 1,
        failedRecords: 0,
        durationMs: 120,
        message: 'Successfully bulk imported 1 of 1 items in 120 ms',
        errors: [],
      },
    });

    const handleSuccess = vi.fn();

    renderWithProviders(<CsvImportWizard isOpen={true} onClose={vi.fn()} onSuccess={handleSuccess} />);

    const validCsvContent = 'sku,quantity,reorder_threshold,warehouse_location\nLAPTOP-01,25,5,WH-1';
    const validFile = new File([validCsvContent], 'inventory.csv', { type: 'text/csv' });

    const input = screen.getByLabelText(/Choose File/i);
    fireEvent.change(input, { target: { files: [validFile] } });

    await waitFor(() => {
      expect(screen.getByText('2. Preview & Validate')).toBeInTheDocument();
      expect(screen.getByText('LAPTOP-01')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Confirm & Upload/i }));

    await waitFor(() => {
      expect(mockPost).toHaveBeenCalledWith('/api/v1/inventory/import/file', expect.any(FormData), expect.any(Object));
      expect(screen.getByText(/Successfully bulk imported 1 of 1 items in 120 ms/i)).toBeInTheDocument();
      expect(handleSuccess).toHaveBeenCalled();
    });
  });

  it('handles partial-failure response with error log download option', async () => {
    const mockPost = vi.mocked(apiClientModule.apiClient.post);
    mockPost.mockResolvedValue({
      data: {
        success: false,
        totalRecords: 2,
        importedRecords: 1,
        failedRecords: 1,
        durationMs: 250,
        message: 'Bulk import finished with errors: 1 imported, 1 failed',
        errors: ['Line 2: Quantity cannot be negative: -5'],
      },
    });

    renderWithProviders(<CsvImportWizard isOpen={true} onClose={vi.fn()} onSuccess={vi.fn()} />);

    const validCsvContent = 'sku,quantity\nITEM-A,10\nITEM-B,-5';
    const validFile = new File([validCsvContent], 'inventory_partial.csv', { type: 'text/csv' });

    const input = screen.getByLabelText(/Choose File/i);
    fireEvent.change(input, { target: { files: [validFile] } });

    await waitFor(
      () => {
        expect(screen.getByRole('button', { name: /Confirm & Upload/i })).toBeInTheDocument();
      },
      { timeout: 3000 }
    );

    fireEvent.click(screen.getByRole('button', { name: /Confirm & Upload/i }));

    await waitFor(() => {
      expect(screen.getByText(/Line 2: Quantity cannot be negative: -5/i)).toBeInTheDocument();
      expect(screen.getByText(/Download Error Log/i)).toBeInTheDocument();
    });
  });
});
