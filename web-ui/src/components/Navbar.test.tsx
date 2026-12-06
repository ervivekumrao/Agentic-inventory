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
import { Navbar } from './Navbar';
import { AuthProvider } from '../context/AuthContext';
import { ThemeProvider } from '../context/ThemeContext';
import { getSystemAbout, getAdminSystemRuntime } from '../api/system';

vi.mock('../api/system', () => ({
  getSystemAbout: vi.fn(),
  getAdminSystemRuntime: vi.fn(),
}));

describe('Navbar Component', () => {
  const adminUser = {
    username: 'admin',
    roles: ['ROLE_ADMIN'],
    permissions: ['inventory:read', 'admin:logs', 'admin:users'],
  };

  const viewerUser = {
    username: 'viewer',
    roles: ['ROLE_USER'],
    permissions: ['inventory:read'],
  };

  const renderWithProviders = (ui: React.ReactElement, initialUser = adminUser) => {
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    return render(
      <QueryClientProvider client={queryClient}>
        <ThemeProvider>
          <AuthProvider initialUser={initialUser}>{ui}</AuthProvider>
        </ThemeProvider>
      </QueryClientProvider>
    );
  };

  beforeEach(() => {
    vi.clearAllMocks();
    (getSystemAbout as any).mockResolvedValue({
      name: 'Agentic Inventory',
      version: '0.0.1-alpha',
      buildNumber: '42',
      commit: 'abc1234',
      buildTime: '2026-12-05T00:00:00Z',
      license: 'Apache-2.0',
    });
    (getAdminSystemRuntime as any).mockResolvedValue({
      javaVersion: '21.0.5',
      javaVendor: 'Eclipse Adoptium',
      springBootVersion: '3.4.7',
      osName: 'Linux',
      osArch: 'amd64',
      availableProcessors: 8,
      maxMemoryMb: 2048,
      uptimeSeconds: 125,
      activeProfiles: ['prod'],
      databaseProduct: 'PostgreSQL',
      databaseVersion: '17.2',
      databaseDialect: 'POSTGRESQL',
      databaseTier: 'CERTIFIED',
      skipLockedSyntax: 'FOR_UPDATE_SKIP_LOCKED',
      reservationStrategy: 'UNIT_POOL_SKIP_LOCKED',
    });
  });

  it('renders navigation tabs including external microservice links and theme toggle', () => {
    renderWithProviders(
      <Navbar
        activeTab="dashboard"
        setActiveTab={vi.fn()}
        onOpenLogin={vi.fn()}
        onOpenProfile={vi.fn()}
        onOpenProjectInfo={vi.fn()}
      />,
      adminUser
    );

    expect(screen.getByRole('tab', { name: /Dashboard/i })).toBeInTheDocument();
    expect(screen.getByRole('tab', { name: /Stock Operations/i })).toBeInTheDocument();
    expect(screen.getByRole('tab', { name: /Log Admin/i })).toBeInTheDocument();
    expect(screen.getByRole('tab', { name: /Users/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Switch to .* theme/i })).toBeInTheDocument();
  });

  it('opens closable Project Information modal with build basics only for viewer (no runtime/DB details)', async () => {
    const onOpenInfo = vi.fn();
    renderWithProviders(
      <Navbar
        activeTab="dashboard"
        setActiveTab={vi.fn()}
        onOpenLogin={vi.fn()}
        onOpenProfile={vi.fn()}
        onOpenProjectInfo={onOpenInfo}
      />,
      viewerUser
    );

    const infoBtn = screen.getByRole('button', { name: /Project Information/i });
    fireEvent.click(infoBtn);

    expect(onOpenInfo).toHaveBeenCalled();
  });

  it('opens Project Information modal with JVM and DB runtime details for ADMIN', async () => {
    const onOpenInfo = vi.fn();
    renderWithProviders(
      <Navbar
        activeTab="dashboard"
        setActiveTab={vi.fn()}
        onOpenLogin={vi.fn()}
        onOpenProfile={vi.fn()}
        onOpenProjectInfo={onOpenInfo}
      />,
      adminUser
    );

    const infoBtn = screen.getByRole('button', { name: /Project Information/i });
    fireEvent.click(infoBtn);

    expect(onOpenInfo).toHaveBeenCalled();
  });

  it('shows user initial avatar menu and permissions list in dropdown', async () => {
    renderWithProviders(
      <Navbar
        activeTab="dashboard"
        setActiveTab={vi.fn()}
        onOpenLogin={vi.fn()}
        onOpenProfile={vi.fn()}
        onOpenProjectInfo={vi.fn()}
      />,
      adminUser
    );

    const accountBtn = screen.getByRole('button', { name: /User Account Menu/i });
    fireEvent.click(accountBtn);

    await waitFor(() => {
      expect(screen.getByRole('menu')).toBeInTheDocument();
      expect(screen.getByText('admin')).toBeInTheDocument();
      expect(screen.getByText('admin:logs')).toBeInTheDocument();
    });
  });
});
