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
import { Navbar } from './Navbar';
import { AuthProvider } from '../context/AuthContext';
import { ThemeProvider } from '../context/ThemeContext';
import { getSystemAbout, getAdminSystemRuntime } from '../api/system';

vi.mock('../api/system', () => ({
  getSystemAbout: vi.fn(),
  getAdminSystemRuntime: vi.fn(),
}));

describe('Navbar Component', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    (getSystemAbout as any).mockResolvedValue({
      name: 'Smart Inventory',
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
      databaseVersion: '16.4',
      databaseDialect: 'POSTGRESQL',
      databaseTier: 'CERTIFIED',
      skipLockedSyntax: 'FOR_UPDATE_SKIP_LOCKED',
      reservationStrategy: 'UNIT_POOL_SKIP_LOCKED',
    });
  });

  it('does not display version or Enterprise badges directly on navbar and disables + New item for viewer', () => {
    const onNewItem = vi.fn();

    render(
      <ThemeProvider>
        <AuthProvider initialUser={{ username: 'viewer', roles: ['ROLE_USER'], permissions: ['inventory:read'] }}>
          <Navbar
            activeTab="dashboard"
            setActiveTab={vi.fn()}
            onOpenLogin={vi.fn()}
            onNewItem={onNewItem}
          />
        </AuthProvider>
      </ThemeProvider>
    );

    expect(screen.queryByText(/v1\.0/i)).not.toBeInTheDocument();
    expect(screen.queryByText(/Enterprise/i)).not.toBeInTheDocument();

    const newItemButton = screen.getByRole('button', { name: /\+ New item/i });
    expect(newItemButton).toBeDisabled();
    expect(newItemButton).toHaveAttribute('title', expect.stringMatching(/Requires Operator, Manager or Admin/i));

    fireEvent.click(newItemButton);
    expect(onNewItem).not.toHaveBeenCalled();
  });

  it('opens closable Project Information modal with build basics only for viewer (no runtime/DB details)', async () => {
    render(
      <ThemeProvider>
        <AuthProvider initialUser={{ username: 'viewer', roles: ['ROLE_USER'], permissions: ['inventory:read'] }}>
          <Navbar
            activeTab="dashboard"
            setActiveTab={vi.fn()}
            onOpenLogin={vi.fn()}
          />
        </AuthProvider>
      </ThemeProvider>
    );

    const projectIconButton = screen.getByRole('button', { name: /Project Information/i });
    fireEvent.click(projectIconButton);

    await waitFor(() => {
      expect(screen.getByRole('dialog')).toBeInTheDocument();
      expect(screen.getByText('About Smart Inventory')).toBeInTheDocument();
      expect(screen.getByText('0.0.1-alpha')).toBeInTheDocument();
      expect(screen.getByText(/#42 \(abc1234\)/)).toBeInTheDocument();
    });

    expect(getAdminSystemRuntime).not.toHaveBeenCalled();
    expect(screen.queryByText(/Java 21\.0\.5/)).not.toBeInTheDocument();
    expect(screen.queryByText(/PostgreSQL 16\.4/)).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /^Close$/i }));
    await waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
  });

  it('opens Project Information modal with JVM and DB runtime details for ADMIN', async () => {
    render(
      <ThemeProvider>
        <AuthProvider initialUser={{ username: 'admin', roles: ['ROLE_ADMIN'], permissions: ['inventory:read'] }}>
          <Navbar
            activeTab="dashboard"
            setActiveTab={vi.fn()}
            onOpenLogin={vi.fn()}
          />
        </AuthProvider>
      </ThemeProvider>
    );

    fireEvent.click(screen.getByRole('button', { name: /Project Information/i }));

    await waitFor(() => {
      expect(screen.getByRole('dialog')).toBeInTheDocument();
      expect(screen.getByText(/Java 21\.0\.5/)).toBeInTheDocument();
      expect(screen.getByText(/PostgreSQL 16\.4 \(POSTGRESQL\)/)).toBeInTheDocument();
    });

    expect(getAdminSystemRuntime).toHaveBeenCalledTimes(1);
  });

  it('enables + New item for operator and shows role & permissions in avatar menu', () => {
    const onNewItem = vi.fn();

    render(
      <ThemeProvider>
        <AuthProvider
          initialUser={{
            username: 'operator',
            roles: ['ROLE_ENTRY_OPERATOR'],
            permissions: ['inventory:read', 'inventory:create', 'inventory:adjust'],
          }}
        >
          <Navbar
            activeTab="dashboard"
            setActiveTab={vi.fn()}
            onOpenLogin={vi.fn()}
            onNewItem={onNewItem}
          />
        </AuthProvider>
      </ThemeProvider>
    );

    expect(screen.getByText('Operator')).toBeInTheDocument();

    const newItemButton = screen.getByRole('button', { name: /\+ New item/i });
    expect(newItemButton).toBeEnabled();
    fireEvent.click(newItemButton);
    expect(onNewItem).toHaveBeenCalledTimes(1);

    fireEvent.click(screen.getByRole('button', { name: /User Account Menu/i }));
    expect(screen.getByText('Your permissions')).toBeInTheDocument();
    expect(screen.getByText('inventory:create')).toBeInTheDocument();
  });
});
