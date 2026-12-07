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
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { UserProfileModal } from './UserProfileModal';
import * as usersApi from '../api/users';
import { vi, describe, it, expect, beforeEach } from 'vitest';

vi.mock('../api/users');

describe('UserProfileModal Component', () => {
  const mockProfile = {
    id: 1,
    username: 'admin',
    fullName: 'Administrator',
    email: 'admin@agenticinventory.com',
    enabled: true,
    roles: ['ROLE_ADMIN']
  };

  beforeEach(() => {
    vi.clearAllMocks();
    (usersApi.getMyProfile as any).mockResolvedValue(mockProfile);
  });

  it('renders profile details when open', async () => {
    render(
      <UserProfileModal
        isOpen={true}
        onClose={vi.fn()}
        currentUser={mockProfile}
      />
    );

    expect(screen.getByText('My Account & Security Settings')).toBeInTheDocument();
    expect(screen.getByDisplayValue('Administrator')).toBeInTheDocument();
    expect(screen.getByDisplayValue('admin@agenticinventory.com')).toBeInTheDocument();
  });

  it('submits updated profile details', async () => {
    (usersApi.updateMyProfile as any).mockResolvedValue({
      ...mockProfile,
      fullName: 'New Admin Name'
    });

    render(
      <UserProfileModal
        isOpen={true}
        onClose={vi.fn()}
        currentUser={mockProfile}
      />
    );

    const nameInput = screen.getByDisplayValue('Administrator');
    fireEvent.change(nameInput, { target: { value: 'New Admin Name' } });

    const saveButton = screen.getByText('Save Profile');
    fireEvent.click(saveButton);

    await waitFor(() => {
      expect(usersApi.updateMyProfile).toHaveBeenCalledWith({
        fullName: 'New Admin Name',
        email: 'admin@agenticinventory.com'
      });
      expect(screen.getByText('Profile updated successfully.')).toBeInTheDocument();
    });
  });
});
