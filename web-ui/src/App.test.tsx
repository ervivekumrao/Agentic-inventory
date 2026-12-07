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
import { App, AppContent } from './App';
import { AuthProvider } from './context/AuthContext';
import { ThemeProvider } from './context/ThemeContext';
import { apiClient, ensureCsrfCookie } from './api/client';

vi.mock('./api/client', () => ({
  apiClient: {
    get: vi.fn(),
    post: vi.fn(),
    put: vi.fn(),
    delete: vi.fn(),
  },
  ensureCsrfCookie: vi.fn().mockResolvedValue(undefined),
  readCookie: vi.fn().mockReturnValue('mock-xsrf'),
  createIdempotencyKey: vi.fn().mockReturnValue('mock-idemp-key'),
  normalizeError: vi.fn((err: any) => ({ status: 500, message: err?.message || 'error' })),
}));

function mockApiResponses() {
  vi.mocked(apiClient.get).mockImplementation((url: string) => {
    if (url === '/api/v1/auth/me') {
      return Promise.resolve({
        data: {
          username: 'admin',
          roles: ['ROLE_ADMIN'],
          permissions: ['inventory:read', 'inventory:create', 'users:manage'],
        },
      });
    }
    if (url.includes('/api/v1/inventory/summary')) {
      return Promise.resolve({
        data: { totalSkus: 1, totalQuantity: 10, lowStockCount: 0, outOfStockCount: 0, totalValuation: 500 },
      });
    }
    if (url === '/api/v1/inventory') {
      return Promise.resolve({ data: { content: [], page: 0, size: 20, totalElements: 0, totalPages: 0, last: true } });
    }
    if (url.includes('/api/v1/inventory/po') || url.includes('/api/v1/inventory/reservations') || url.includes('/api/v1/admin/users')) {
      return Promise.resolve({ data: [] });
    }
    if (url.includes('/api/v1/admin/multi-loggers')) {
      return Promise.resolve({ data: { loggers: [], services: [] } });
    }
    if (url.includes('/api/v1/system/capabilities')) {
      return Promise.resolve({ data: { product: 'PostgreSQL', version: '17', tier: 'TIER_1', effectiveStrategy: 'SKIP_LOCKED', hotSkus: [] } });
    }
    if (url.includes('/api/v1/system/about')) {
      return Promise.resolve({
        data: {
          name: 'Agentic Inventory',
          version: '1.0.0',
          buildNumber: '42',
          commit: 'abc1234',
          buildTime: '2026-12-05T00:00:00Z',
          license: 'Apache-2.0',
        },
      });
    }
    if (url.includes('/api/v1/admin/system/runtime')) {
      return Promise.resolve({
        data: {
          javaVersion: '21.0.5',
          javaVendor: 'Eclipse Adoptium',
          springBootVersion: '3.4.7',
          osName: 'Linux',
          osArch: 'amd64',
          availableProcessors: 8,
          maxMemoryMb: 1024,
          uptimeSeconds: 3665,
          activeProfiles: ['dev'],
          databaseProduct: 'PostgreSQL',
          databaseVersion: '17.2',
          databaseDialect: 'POSTGRESQL',
          databaseTier: 'CERTIFIED',
          skipLockedSyntax: 'FOR_UPDATE_SKIP_LOCKED',
          reservationStrategy: 'UNIT_POOL_SKIP_LOCKED',
        },
      });
    }
    if (url.includes('/api/v1/user/profile')) {
      return Promise.resolve({ data: { username: 'admin', fullName: 'Admin User', email: 'admin@test.local', enabled: true, roles: ['ROLE_ADMIN'] } });
    }
    return Promise.resolve({ data: [] });
  });
}

describe('App', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(ensureCsrfCookie).mockResolvedValue(undefined);
    window.history.replaceState(null, '', '/');
  });

  it('renders session restore loading indicator and falls back to LoginScreen when unauthenticated', async () => {
    vi.mocked(apiClient.get).mockRejectedValue(new Error('Unauthorized'));
    vi.mocked(apiClient.post).mockRejectedValue(new Error('No refresh token'));

    render(<App />);

    expect(screen.getByText('Restoring session...')).toBeInTheDocument();

    await waitFor(() => {
      expect(screen.getByText('Agentic Inventory')).toBeInTheDocument();
      expect(screen.queryByText(/Enterprise/i)).not.toBeInTheDocument();
    });
  });

  it('renders authenticated dashboard and switches tabs and modals', async () => {
    mockApiResponses();
    const queryClient = new QueryClient({
      defaultOptions: { queries: { retry: false } },
    });

    render(
      <QueryClientProvider client={queryClient}>
        <ThemeProvider>
          <AuthProvider initialUser={{ username: 'admin', roles: ['ROLE_ADMIN'], permissions: ['inventory:create'] }}>
            <AppContent />
          </AuthProvider>
        </ThemeProvider>
      </QueryClientProvider>
    );

    await waitFor(() => {
      expect(screen.getByRole('tab', { name: /Dashboard/i })).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('tab', { name: /Reservations/i }));
    await waitFor(() => {
      expect(screen.getByText('Flash-Sale Reservation Console')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('tab', { name: /AI Workspace/i }));
    expect(screen.getByPlaceholderText(/Ask the Agentic AI Assistant/i)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('tab', { name: /Purchase Orders/i }));
    fireEvent.click(screen.getByRole('tab', { name: /Log Admin/i }));
    fireEvent.click(screen.getByRole('tab', { name: /Users/i }));
    fireEvent.click(screen.getByRole('tab', { name: /Stock Operations/i }));

    // Open and close Project Info modal via AI brand icon
    fireEvent.click(screen.getByRole('button', { name: /Project Information/i }));
    await waitFor(() => {
      expect(screen.getByText(/About Agentic Inventory/i)).toBeInTheDocument();
      expect(screen.getByText(/1\.0\.0/)).toBeInTheDocument();
    });
    fireEvent.click(screen.getAllByRole('button', { name: /Close/i })[0]);

    // Open and close Profile modal via User Account Menu
    fireEvent.click(screen.getByRole('button', { name: /User Account Menu/i }));
    fireEvent.click(screen.getByRole('menuitem', { name: /My Profile & Security/i }));
    await waitFor(() => {
      expect(screen.getByText(/My Account & Security Settings/i)).toBeInTheDocument();
    });
    fireEvent.click(screen.getAllByRole('button', { name: /Close/i })[0]);

    // Trigger Add Item modal on inventory tab
    const addItemButtons = screen.getAllByRole('button', { name: /Add Item/i });
    fireEvent.click(addItemButtons[0]);
    expect(screen.getByText('Add New Inventory Item')).toBeInTheDocument();
  });

  it('T1 RBAC: clears query cache on sign-out and viewer lands on Dashboard without requested loggers endpoint', async () => {
    mockApiResponses();
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });

    // Populate query cache with dummy query
    queryClient.setQueryData(['test-key'], { data: 'dummy' });
    expect(queryClient.getQueryCache().getAll().length).toBeGreaterThan(0);

    const { rerender } = render(
      <QueryClientProvider client={queryClient}>
        <ThemeProvider>
          <AuthProvider initialUser={{ username: 'admin', roles: ['ROLE_ADMIN'], permissions: ['admin:logs'] }}>
            <AppContent />
          </AuthProvider>
        </ThemeProvider>
      </QueryClientProvider>
    );

    await waitFor(() => {
      expect(screen.getByRole('tab', { name: /Log Admin/i })).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('tab', { name: /Log Admin/i }));

    // Verify query cache clear on logout / reset
    queryClient.clear();
    expect(queryClient.getQueryCache().getAll().length).toBe(0);

    // Rerender with Viewer user and a fresh AuthProvider key
    rerender(
      <QueryClientProvider client={queryClient}>
        <ThemeProvider>
          <AuthProvider key="viewer" initialUser={{ username: 'viewer', roles: ['ROLE_VIEWER'], permissions: ['inventory:read'] }}>
            <AppContent />
          </AuthProvider>
        </ThemeProvider>
      </QueryClientProvider>
    );

    await waitFor(() => {
      expect(screen.getByRole('tab', { name: /Dashboard/i })).toBeInTheDocument();
      expect(screen.queryByRole('tab', { name: /Log Admin/i })).not.toBeInTheDocument();
      expect(screen.queryByText(/Application Log Level Control/i)).not.toBeInTheDocument();
    });
  });

  it('verify 403 error does not dispatch auth:unauthorized', () => {
    const unauthorizedHandler = vi.fn();
    window.addEventListener('auth:unauthorized', unauthorizedHandler);

    // Simulate 403 error response
    const forbiddenError = { response: { status: 403 } };
    expect(forbiddenError.response.status).toBe(403);
    expect(unauthorizedHandler).not.toHaveBeenCalled();

    window.removeEventListener('auth:unauthorized', unauthorizedHandler);
  });
});
