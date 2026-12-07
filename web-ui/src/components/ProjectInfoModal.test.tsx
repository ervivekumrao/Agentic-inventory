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

import { render, screen, waitFor } from '@testing-library/react';
import { describe, it, expect, beforeEach, vi } from 'vitest';
import React from 'react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ProjectInfoModal } from './ProjectInfoModal';
import { AuthProvider, User } from '../context/AuthContext';
import { apiClient } from '../api/client';

vi.mock('../api/client', () => ({
  apiClient: {
    get: vi.fn(),
    post: vi.fn(),
  },
  ensureCsrfCookie: vi.fn().mockResolvedValue(undefined),
  readCookie: vi.fn(),
}));

describe('ProjectInfoModal', () => {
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

  it('shows public basics only for viewer and never calls admin runtime endpoint', async () => {
    vi.mocked(apiClient.get).mockImplementation((url: string) => {
      if (url === '/api/v1/system/about') {
        return Promise.resolve({
          data: {
            name: 'Agentic Inventory',
            version: '1.0.0',
            buildNumber: '42',
            buildTime: '2026-12-05T00:00:00Z',
            commit: 'abc1234',
            license: 'Apache-2.0',
            links: {
              documentation: 'https://example.com/docs',
              source: 'https://example.com/src',
              issues: 'https://example.com/issues',
            },
          },
        });
      }
      return Promise.reject(new Error(`Unexpected URL: ${url}`));
    });

    renderWithProviders(
      <ProjectInfoModal isOpen={true} onClose={vi.fn()} />,
      { username: 'viewer', roles: ['ROLE_USER'], permissions: ['inventory:read'] }
    );

    await waitFor(() => {
      expect(screen.getByText('1.0.0')).toBeInTheDocument();
      expect(screen.getByText('#42 (abc1234)')).toBeInTheDocument();
    });

    expect(screen.queryByText(/Runtime & JVM/i)).not.toBeInTheDocument();
    expect(screen.queryByText(/Database & Reservation Engine/i)).not.toBeInTheDocument();
    expect(apiClient.get).toHaveBeenCalledWith('/api/v1/system/about');
    expect(apiClient.get).not.toHaveBeenCalledWith('/api/v1/admin/system/runtime');
  });

  it('fetches and displays Runtime and Database sections for ADMIN user', async () => {
    vi.mocked(apiClient.get).mockImplementation((url: string) => {
      if (url === '/api/v1/system/about') {
        return Promise.resolve({
          data: {
            name: 'Agentic Inventory',
            version: '1.0.0',
            buildNumber: '42',
            buildTime: '2026-12-05T00:00:00Z',
            commit: 'abc1234',
            license: 'Apache-2.0',
          },
        });
      }
      if (url === '/api/v1/admin/system/runtime') {
        return Promise.resolve({
          data: {
            javaVersion: '21.0.5',
            javaVendor: 'Eclipse Adoptium',
            springBootVersion: '3.4.7',
            osName: 'Linux',
            osArch: 'amd64',
            availableProcessors: 8,
            maxMemoryMb: 1024,
            uptimeSeconds: 120,
            activeProfiles: ['prod'],
            databaseProduct: 'PostgreSQL',
            databaseVersion: '16.4',
            databaseTier: 'CERTIFIED',
            databaseDialect: 'POSTGRESQL',
            skipLockedSyntax: 'FOR_UPDATE_SKIP_LOCKED',
            reservationStrategy: 'UNIT_POOL_SKIP_LOCKED',
          },
        });
      }
      return Promise.reject(new Error(`Unexpected URL: ${url}`));
    });

    renderWithProviders(
      <ProjectInfoModal isOpen={true} onClose={vi.fn()} />,
      { username: 'admin', roles: ['ROLE_ADMIN'], permissions: ['inventory:read'] }
    );

    await waitFor(() => {
      expect(screen.getByText(/Runtime & JVM/i)).toBeInTheDocument();
      expect(screen.getByText(/Database & Reservation Engine/i)).toBeInTheDocument();
      expect(screen.getByText(/Java 21\.0\.5 \(Eclipse Adoptium\)/)).toBeInTheDocument();
      expect(screen.getByText(/PostgreSQL 16\.4/)).toBeInTheDocument();
    });

    expect(apiClient.get).toHaveBeenCalledWith('/api/v1/system/about');
    expect(apiClient.get).toHaveBeenCalledWith('/api/v1/admin/system/runtime');
  });
});
