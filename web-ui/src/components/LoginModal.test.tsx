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
import { LoginModal } from './LoginModal';
import { AuthProvider } from '../context/AuthContext';
import { apiClient, ensureCsrfCookie } from '../api/client';

vi.mock('../api/client', () => ({
  apiClient: {
    get: vi.fn(),
    post: vi.fn(),
  },
  ensureCsrfCookie: vi.fn().mockResolvedValue(undefined),
  readCookie: vi.fn(),
}));

describe('LoginModal', () => {
  const renderWithProviders = (ui: React.ReactElement) => {
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    return render(
      <QueryClientProvider client={queryClient}>
        <AuthProvider initialUser={null}>{ui}</AuthProvider>
      </QueryClientProvider>
    );
  };

  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(ensureCsrfCookie).mockResolvedValue(undefined);
  });

  it('renders nothing when closed', () => {
    const { container } = renderWithProviders(<LoginModal isOpen={false} onClose={vi.fn()} />);
    expect(container.firstChild).toBeNull();
  });

  it('submits credentials with CSRF cookie and closes modal on success', async () => {
    const onClose = vi.fn();
    vi.mocked(apiClient.post).mockResolvedValueOnce({
      data: {
        username: 'manager',
        roles: ['ROLE_MANAGER'],
        permissions: ['inventory:read'],
      },
    });

    renderWithProviders(<LoginModal isOpen={true} onClose={onClose} />);

    expect(screen.getByRole('heading', { name: 'Sign in' })).toBeInTheDocument();
    expect(screen.queryByText(/Enterprise/i)).not.toBeInTheDocument();

    fireEvent.change(screen.getByLabelText(/Username/i), { target: { value: 'manager' } });
    fireEvent.change(screen.getByLabelText(/Password/i), { target: { value: 'secret123' } });
    fireEvent.click(screen.getByRole('button', { name: /Sign In/i }));

    await waitFor(() => {
      expect(ensureCsrfCookie).toHaveBeenCalledTimes(1);
      expect(apiClient.post).toHaveBeenCalledWith('/api/v1/auth/login', {
        username: 'manager',
        password: 'secret123',
      });
      expect(onClose).toHaveBeenCalledTimes(1);
    });
  });

  it('displays error message when login fails', async () => {
    vi.mocked(apiClient.post).mockRejectedValueOnce({
      response: { data: { message: 'Invalid username or password' } },
    });

    renderWithProviders(<LoginModal isOpen={true} onClose={vi.fn()} />);

    fireEvent.change(screen.getByLabelText(/Username/i), { target: { value: 'bad' } });
    fireEvent.change(screen.getByLabelText(/Password/i), { target: { value: 'wrong' } });
    fireEvent.click(screen.getByRole('button', { name: /Sign In/i }));

    await waitFor(() => {
      expect(screen.getByText('Invalid username or password')).toBeInTheDocument();
    });
  });
});
