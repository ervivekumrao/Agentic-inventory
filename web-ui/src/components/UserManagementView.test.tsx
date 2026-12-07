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
import { render, screen, waitFor } from '@testing-library/react';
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
      createdAt: '2026-01-01T00:00:00Z'
    },
    {
      id: 2,
      username: 'manager',
      fullName: 'Inventory Manager',
      email: 'manager@agenticinventory.com',
      enabled: true,
      roles: ['ROLE_MANAGER'],
      createdAt: '2026-01-01T00:00:00Z'
    }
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
});
