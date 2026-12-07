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
import { render, screen, waitFor, fireEvent } from '@testing-library/react';
import { UserManagementView } from './UserManagementView';
import * as usersApi from '../api/users';
import { vi, describe, it, expect, beforeEach } from 'vitest';

vi.mock('../api/users');

describe('UserManagementView Component', () => {
  const mockUsers = [
    {
      id: 1,
      username: 'admin',
      fullName: 'Administrator',
      email: 'admin@agenticinventory.com',
      enabled: true,
      roles: ['ROLE_ADMIN'],
      createdAt: '2026-01-01T00:00:00Z',
    },
    {
      id: 2,
      username: 'manager',
      fullName: 'Inventory Manager',
      email: 'manager@agenticinventory.com',
      enabled: true,
      roles: ['ROLE_MANAGER'],
      createdAt: '2026-01-01T00:00:00Z',
    },
    {
      id: 3,
      username: 'operator',
      fullName: 'Data Operator',
      email: 'op@agenticinventory.com',
      enabled: false,
      roles: ['ROLE_ENTRY_OPERATOR'],
      createdAt: '2026-01-01T00:00:00Z',
    },
  ];

  beforeEach(() => {
    vi.clearAllMocks();
    (usersApi.getUsers as any).mockResolvedValue(mockUsers);
  });

  it('renders user management header and user table with metrics', async () => {
    render(<UserManagementView />);

    expect(screen.getByText('User & Access Management')).toBeInTheDocument();

    await waitFor(() => {
      expect(screen.getByText('Administrator')).toBeInTheDocument();
      expect(screen.getByText('Inventory Manager')).toBeInTheDocument();
      expect(screen.getByText('admin@agenticinventory.com')).toBeInTheDocument();
    });
  });

  it('filters users by search query', async () => {
    render(<UserManagementView />);

    await waitFor(() => {
      expect(screen.getByText('Administrator')).toBeInTheDocument();
    });

    const searchInput = screen.getByPlaceholderText('Search by username, name, or email...');
    fireEvent.change(searchInput, { target: { value: 'operator' } });

    expect(screen.queryByText('Administrator')).not.toBeInTheDocument();
    expect(screen.getByText('Data Operator')).toBeInTheDocument();
  });

  it('filters users by role and status select inputs', async () => {
    render(<UserManagementView />);

    await waitFor(() => {
      expect(screen.getByText('Administrator')).toBeInTheDocument();
    });

    const selects = screen.getAllByRole('combobox');
    const roleSelect = selects[0];
    const statusSelect = selects[1];

    fireEvent.change(roleSelect, { target: { value: 'ADMIN' } });
    expect(screen.getByText('Administrator')).toBeInTheDocument();
    expect(screen.queryByText('Inventory Manager')).not.toBeInTheDocument();

    fireEvent.change(roleSelect, { target: { value: 'ALL' } });
    fireEvent.change(statusSelect, { target: { value: 'DISABLED' } });
    expect(screen.getByText('Data Operator')).toBeInTheDocument();
    expect(screen.queryByText('Administrator')).not.toBeInTheDocument();
  });

  it('toggles account status successfully', async () => {
    (usersApi.updateUserStatus as any).mockResolvedValue({});

    render(<UserManagementView />);

    await waitFor(() => {
      expect(screen.getByText('Administrator')).toBeInTheDocument();
    });

    const statusBtns = screen.getAllByRole('button', { name: /Enabled|Disabled/i });
    fireEvent.click(statusBtns[0]);

    await waitFor(() => {
      expect(usersApi.updateUserStatus).toHaveBeenCalledWith(1, false);
    });
  });

  it('handles last admin status toggle error (409 Conflict)', async () => {
    const error409 = new Error('Conflict') as any;
    error409.status = 409;
    (usersApi.updateUserStatus as any).mockRejectedValue(error409);

    render(<UserManagementView />);

    await waitFor(() => {
      expect(screen.getByText('Administrator')).toBeInTheDocument();
    });

    const statusBtns = screen.getAllByRole('button', { name: /Enabled|Disabled/i });
    fireEvent.click(statusBtns[0]);

    await waitFor(() => {
      expect(screen.getByText('Cannot disable the last active administrator account.')).toBeInTheDocument();
    });
  });
});
