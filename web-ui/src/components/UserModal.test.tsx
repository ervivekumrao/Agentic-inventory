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
import { UserModal } from './UserModal';

describe('UserModal', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('validates password length and creates a new user with toggled roles', async () => {
    const onSave = vi.fn().mockResolvedValue(undefined);
    const onClose = vi.fn();

    render(<UserModal isOpen={true} onClose={onClose} onSave={onSave} />);

    fireEvent.change(screen.getByPlaceholderText('e.g. john_doe'), { target: { value: 'alice' } });
    fireEvent.change(screen.getByPlaceholderText('••••••••'), { target: { value: 'short' } });
    fireEvent.submit(screen.getByRole('button', { name: /Create User/i }).closest('form')!);

    await waitFor(() => {
      expect(screen.getByText(/Password must be at least 8 characters long/i)).toBeInTheDocument();
    });
    expect(onSave).not.toHaveBeenCalled();

    fireEvent.change(screen.getByPlaceholderText('••••••••'), { target: { value: 'StrongPass123!' } });
    fireEvent.change(screen.getByPlaceholderText('e.g. Johnathan Doe'), { target: { value: 'Alice Smith' } });
    fireEvent.change(screen.getByPlaceholderText('e.g. john@agenticinventory.com'), {
      target: { value: 'alice@agenticinventory.com' },
    });

    // Toggle Inventory Manager role on
    fireEvent.click(screen.getByText('Inventory Manager'));

    fireEvent.click(screen.getByRole('button', { name: /Create User/i }));

    await waitFor(() => {
      expect(onSave).toHaveBeenCalledWith({
        username: 'alice',
        password: 'StrongPass123!',
        fullName: 'Alice Smith',
        email: 'alice@agenticinventory.com',
        roles: ['ROLE_USER', 'ROLE_MANAGER'],
      });
      expect(onClose).toHaveBeenCalledTimes(1);
    });
  });

  it('edits an existing user and surfaces save errors', async () => {
    const onSave = vi.fn().mockRejectedValueOnce(new Error('Role conflict'));
    const onClose = vi.fn();

    render(
      <UserModal
        isOpen={true}
        onClose={onClose}
        user={{
          id: 9,
          username: 'bob',
          fullName: 'Bob Original',
          email: 'bob@test.local',
          enabled: true,
          roles: ['ROLE_ADMIN'],
        }}
        onSave={onSave}
      />
    );

    expect(screen.getByText('Edit User: bob')).toBeInTheDocument();
    fireEvent.change(screen.getByPlaceholderText('e.g. Johnathan Doe'), { target: { value: 'Bob Updated' } });
    fireEvent.click(screen.getByRole('button', { name: /Save Changes/i }));

    await waitFor(() => {
      expect(onSave).toHaveBeenCalledWith(
        {
          fullName: 'Bob Updated',
          email: 'bob@test.local',
          roles: ['ROLE_ADMIN'],
        },
        9
      );
      expect(screen.getByText('Role conflict')).toBeInTheDocument();
    });
    expect(onClose).not.toHaveBeenCalled();
  });
});
