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
    roles: ['ROLE_ADMIN'],
  };

  beforeEach(() => {
    vi.clearAllMocks();
    (usersApi.getMyProfile as any).mockResolvedValue(mockProfile);
  });

  it('renders profile details when open', async () => {
    render(<UserProfileModal isOpen={true} onClose={vi.fn()} currentUser={mockProfile} />);

    expect(screen.getByText('My Account & Security Settings')).toBeInTheDocument();
    expect(screen.getByDisplayValue('Administrator')).toBeInTheDocument();
    expect(screen.getByDisplayValue('admin@agenticinventory.com')).toBeInTheDocument();
  });

  it('fetches profile if currentUser is not provided', async () => {
    render(<UserProfileModal isOpen={true} onClose={vi.fn()} currentUser={null} />);

    await waitFor(() => {
      expect(usersApi.getMyProfile).toHaveBeenCalled();
      expect(screen.getByDisplayValue('Administrator')).toBeInTheDocument();
    });
  });

  it('handles fetchProfile error', async () => {
    (usersApi.getMyProfile as any).mockRejectedValue(new Error('Fetch failed'));

    render(<UserProfileModal isOpen={true} onClose={vi.fn()} currentUser={null} />);

    await waitFor(() => {
      expect(screen.getByText('Failed to load profile parameters.')).toBeInTheDocument();
    });
  });

  it('submits updated profile details successfully', async () => {
    const onProfileUpdatedMock = vi.fn();
    (usersApi.updateMyProfile as any).mockResolvedValue({
      ...mockProfile,
      fullName: 'New Admin Name',
    });

    render(
      <UserProfileModal
        isOpen={true}
        onClose={vi.fn()}
        currentUser={mockProfile}
        onProfileUpdated={onProfileUpdatedMock}
      />
    );

    const nameInput = screen.getByDisplayValue('Administrator');
    fireEvent.change(nameInput, { target: { value: 'New Admin Name' } });

    const saveButton = screen.getByText('Save Profile');
    fireEvent.click(saveButton);

    await waitFor(() => {
      expect(usersApi.updateMyProfile).toHaveBeenCalledWith({
        fullName: 'New Admin Name',
        email: 'admin@agenticinventory.com',
      });
      expect(screen.getByText('Profile updated successfully.')).toBeInTheDocument();
      expect(onProfileUpdatedMock).toHaveBeenCalled();
    });
  });

  it('handles profile update error', async () => {
    (usersApi.updateMyProfile as any).mockRejectedValue(new Error('Update failed'));

    render(<UserProfileModal isOpen={true} onClose={vi.fn()} currentUser={mockProfile} />);

    const saveButton = screen.getByText('Save Profile');
    fireEvent.click(saveButton);

    await waitFor(() => {
      expect(screen.getByText('Update failed')).toBeInTheDocument();
    });
  });

  it('switches to Security tab and validates password length', async () => {
    render(<UserProfileModal isOpen={true} onClose={vi.fn()} currentUser={mockProfile} />);

    const securityTab = screen.getByText('Security & Password');
    fireEvent.click(securityTab);

    expect(screen.getByText('Current Password')).toBeInTheDocument();

    const pwdFields = document.querySelectorAll('input[type="password"]');
    fireEvent.change(pwdFields[0], { target: { value: 'OldPass123' } });
    fireEvent.change(pwdFields[1], { target: { value: 'short' } });
    fireEvent.change(pwdFields[2], { target: { value: 'short' } });

    const updatePwdBtn = screen.getByText('Update Password');
    fireEvent.click(updatePwdBtn);

    await waitFor(() => {
      expect(screen.getByText('New password must be at least 8 characters long.')).toBeInTheDocument();
    });
  });

  it('validates password mismatch on Security tab', async () => {
    render(<UserProfileModal isOpen={true} onClose={vi.fn()} currentUser={mockProfile} />);

    fireEvent.click(screen.getByText('Security & Password'));

    const pwdFields = document.querySelectorAll('input[type="password"]');
    fireEvent.change(pwdFields[0], { target: { value: 'OldPass123' } });
    fireEvent.change(pwdFields[1], { target: { value: 'NewPass123' } });
    fireEvent.change(pwdFields[2], { target: { value: 'DifferentPass' } });

    fireEvent.click(screen.getByText('Update Password'));

    await waitFor(() => {
      expect(screen.getByText('New password and confirmation do not match.')).toBeInTheDocument();
    });
  });

  it('submits password change successfully', async () => {
    (usersApi.updateMyPassword as any).mockResolvedValue({});

    render(<UserProfileModal isOpen={true} onClose={vi.fn()} currentUser={mockProfile} />);

    fireEvent.click(screen.getByText('Security & Password'));

    const pwdFields = document.querySelectorAll('input[type="password"]');
    fireEvent.change(pwdFields[0], { target: { value: 'OldPass123' } });
    fireEvent.change(pwdFields[1], { target: { value: 'NewPassword123' } });
    fireEvent.change(pwdFields[2], { target: { value: 'NewPassword123' } });

    fireEvent.click(screen.getByText('Update Password'));

    await waitFor(() => {
      expect(usersApi.updateMyPassword).toHaveBeenCalledWith({
        currentPassword: 'OldPass123',
        newPassword: 'NewPassword123',
      });
      expect(screen.getByText('Password changed successfully.')).toBeInTheDocument();
    });
  });
});
