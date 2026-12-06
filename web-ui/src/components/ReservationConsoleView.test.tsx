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
import { ReservationConsoleView } from './ReservationConsoleView';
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

describe('ReservationConsoleView', () => {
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
  });

  it('renders empty state when there are no active reservations', async () => {
    vi.mocked(apiClient.get).mockResolvedValueOnce({ data: [] });

    renderWithProviders(
      <ReservationConsoleView />,
      { username: 'admin', roles: ['ROLE_ADMIN'], permissions: ['inventory:read'] }
    );

    await waitFor(() => {
      expect(screen.getByText(/No active pending reservations found/i)).toBeInTheDocument();
    });
  });

  it('displays active reservations and supports claim and release actions', async () => {
    vi.mocked(apiClient.get).mockResolvedValue({
      data: [
        {
          id: 1,
          reservationId: 'RES-101',
          sku: 'FLASH-GPU-01',
          quantity: 4,
          status: 'PENDING_PAYMENT',
          expiresAt: '2026-12-05T10:30:00Z',
          createdAt: '2026-12-05T10:15:00Z',
        },
        {
          id: 2,
          reservationId: 'RES-102',
          sku: 'FLASH-CPU-02',
          quantity: 1,
          status: 'CLAIMED',
          expiresAt: '',
          createdAt: '2026-12-05T10:10:00Z',
        },
      ],
    });
    vi.mocked(apiClient.post).mockResolvedValue({ data: {} });

    renderWithProviders(
      <ReservationConsoleView />,
      { username: 'operator', roles: ['ROLE_ENTRY_OPERATOR'], permissions: ['inventory:read'] }
    );

    await waitFor(() => {
      expect(screen.getByText('RES-101')).toBeInTheDocument();
      expect(screen.getByText('FLASH-GPU-01')).toBeInTheDocument();
      expect(screen.getByText('RES-102')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /^Claim$/i }));
    await waitFor(() => {
      expect(apiClient.post).toHaveBeenCalledWith('/api/v1/inventory/reservations/claim/RES-101');
    });

    fireEvent.click(screen.getByRole('button', { name: /^Release$/i }));
    await waitFor(() => {
      expect(apiClient.post).toHaveBeenCalledWith('/api/v1/inventory/reservations/release/RES-101');
    });
  });

  it('shows error banner when loading active reservations fails', async () => {
    vi.mocked(apiClient.get).mockRejectedValueOnce({
      response: { data: { message: 'Reservation service unavailable' } },
    });

    renderWithProviders(
      <ReservationConsoleView />,
      { username: 'admin', roles: ['ROLE_ADMIN'], permissions: ['inventory:read'] }
    );

    await waitFor(() => {
      expect(screen.getByText('Reservation service unavailable')).toBeInTheDocument();
    });
  });
});
