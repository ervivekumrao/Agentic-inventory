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
import { AuthProvider, useAuth } from './AuthContext';
import { apiClient } from '../api/client';

vi.mock('../api/client', () => ({
  apiClient: {
    get: vi.fn(),
    post: vi.fn(),
  },
  ensureCsrfCookie: vi.fn().mockResolvedValue(undefined),
  readCookie: vi.fn().mockReturnValue('xsrf-123'),
}));

const AuthTestHarness: React.FC = () => {
  const { user, isAuthenticated, isLoading, login, logout } = useAuth();
  if (isLoading) return <div>loading</div>;
  return (
    <div>
      <span data-testid="auth-state">{isAuthenticated ? user?.username : 'anonymous'}</span>
      <button onClick={() => login(null, 'operator', ['ROLE_ENTRY_OPERATOR'], ['inventory:create'])}>
        MockLogin
      </button>
      <button onClick={() => logout()}>MockLogout</button>
    </div>
  );
};

describe('AuthContext cookie session lifecycle', () => {
  const renderWithProviders = (ui: React.ReactElement) => {
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    return render(
      <QueryClientProvider client={queryClient}>
        {ui}
      </QueryClientProvider>
    );
  };

  beforeEach(() => {
    localStorage.clear();
    vi.clearAllMocks();
  });

  it('restores session via /api/v1/auth/me without writing anything to localStorage', async () => {
    (apiClient.get as any).mockResolvedValueOnce({
      data: { username: 'manager', roles: ['ROLE_MANAGER'], permissions: ['inventory:create'] },
    });

    renderWithProviders(
      <AuthProvider>
        <AuthTestHarness />
      </AuthProvider>
    );

    await waitFor(() => {
      expect(screen.getByTestId('auth-state')).toHaveTextContent('manager');
    });
    expect(localStorage.getItem('smart_inventory_jwt')).toBeNull();
    expect(localStorage.getItem('smart_inventory_user')).toBeNull();
  });

  it('falls back to /api/v1/auth/refresh when /api/v1/auth/me returns 401 and clears session on logout', async () => {
    (apiClient.get as any).mockRejectedValueOnce({ response: { status: 401 } });
    (apiClient.post as any).mockResolvedValueOnce({
      data: { username: 'admin', roles: ['ROLE_ADMIN'] },
    });

    renderWithProviders(
      <AuthProvider>
        <AuthTestHarness />
      </AuthProvider>
    );

    await waitFor(() => {
      expect(screen.getByTestId('auth-state')).toHaveTextContent('admin');
    });
    expect(apiClient.post).toHaveBeenCalledWith('/api/v1/auth/refresh');
    expect(localStorage.getItem('smart_inventory_jwt')).toBeNull();

    (apiClient.post as any).mockResolvedValueOnce({ data: { message: 'Logged out' } });
    fireEvent.click(screen.getByRole('button', { name: 'MockLogout' }));

    await waitFor(() => {
      expect(screen.getByTestId('auth-state')).toHaveTextContent('anonymous');
    });
    expect(apiClient.post).toHaveBeenCalledWith('/api/v1/auth/logout');
    expect(localStorage.getItem('smart_inventory_jwt')).toBeNull();
  });
});
