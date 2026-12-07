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

import React, { useState, useEffect } from 'react';
import { Modal } from './ui/Modal';
import { User, CreateUserRequest, UpdateUserRequest } from '../api/types';
import { Shield, Mail, Lock, User as UserIcon, AlertCircle } from 'lucide-react';
import { useBranding } from '../branding/BrandingContext';

interface UserModalProps {
  isOpen: boolean;
  onClose: () => void;
  user?: User | null;
  onSave: (request: CreateUserRequest | UpdateUserRequest, userId?: number) => Promise<void>;
}

const AVAILABLE_ROLES = [
  { id: 'ROLE_ADMIN', label: 'Administrator', description: 'Full system access & security management' },
  { id: 'ROLE_MANAGER', label: 'Inventory Manager', description: 'Manage stock, purchase orders, & locations' },
  { id: 'ROLE_ENTRY_OPERATOR', label: 'Entry Operator', description: 'Perform stock adjustments & draft POs' },
  { id: 'ROLE_USER', label: 'Viewer', description: 'Read-only stock visibility' }
];

export const UserModal: React.FC<UserModalProps> = ({
  isOpen,
  onClose,
  user,
  onSave,
}) => {
  const branding = useBranding();
  const isEditMode = !!user;

  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [selectedRoles, setSelectedRoles] = useState<string[]>(['ROLE_USER']);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (isOpen) {
      setError(null);
      if (user) {
        setUsername(user.username);
        setPassword('');
        setFullName(user.fullName || '');
        setEmail(user.email || '');
        setSelectedRoles(user.roles && user.roles.length > 0 ? user.roles : ['ROLE_USER']);
      } else {
        setUsername('');
        setPassword('');
        setFullName('');
        setEmail('');
        setSelectedRoles(['ROLE_USER']);
      }
    }
  }, [isOpen, user]);

  const toggleRole = (roleName: string) => {
    if (selectedRoles.includes(roleName)) {
      if (selectedRoles.length === 1) {
        return; // At least one role mandatory
      }
      setSelectedRoles(selectedRoles.filter(r => r !== roleName));
    } else {
      setSelectedRoles([...selectedRoles, roleName]);
    }
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);

    if (!isEditMode && (!username.trim() || !password.trim())) {
      setError('Username and password are mandatory.');
      return;
    }
    if (!isEditMode && password.length < 8) {
      setError('Password must be at least 8 characters long.');
      return;
    }

    setLoading(true);
    try {
      if (isEditMode && user?.id) {
        await onSave({
          fullName: fullName.trim(),
          email: email.trim(),
          roles: selectedRoles
        }, user.id);
      } else {
        await onSave({
          username: username.trim(),
          password: password.trim(),
          fullName: fullName.trim(),
          email: email.trim(),
          roles: selectedRoles
        });
      }
      onClose();
    } catch (err: any) {
      setError(err.message || 'Failed to save user account.');
    } finally {
      setLoading(false);
    }
  };

  return (
    <Modal
      isOpen={isOpen}
      onClose={onClose}
      title={isEditMode ? `Edit User: ${user?.username}` : 'Create New User Account'}
    >
      <form onSubmit={handleSubmit} className="space-y-4">
        {error && (
          <div className="p-3 bg-red-50 dark:bg-red-900/30 border border-red-200 dark:border-red-800 rounded-lg flex items-center space-x-2 text-sm text-red-700 dark:text-red-300">
            <AlertCircle className="w-4 h-4 flex-shrink-0" />
            <span>{error}</span>
          </div>
        )}

        <div>
          <label className="block text-sm font-medium text-gray-700 dark:text-gray-300 mb-1">
            Username {isEditMode && '(Read-Only)'}
          </label>
          <div className="relative">
            <UserIcon className="w-4 h-4 absolute left-3 top-3 text-gray-400" />
            <input
              type="text"
              required
              disabled={isEditMode}
              value={username}
              onChange={(e) => setUsername(e.target.value)}
              placeholder="e.g. john_doe"
              className={`w-full pl-9 pr-3 py-2 border rounded-lg text-sm ${
                isEditMode
                  ? 'bg-gray-100 dark:bg-gray-800 border-gray-300 dark:border-gray-700 text-gray-500 cursor-not-allowed'
                  : 'bg-white dark:bg-gray-900 border-gray-300 dark:border-gray-700 text-gray-900 dark:text-gray-100 focus:ring-2 focus:ring-indigo-500'
              }`}
            />
          </div>
        </div>

        {!isEditMode && (
          <div>
            <label className="block text-sm font-medium text-gray-700 dark:text-gray-300 mb-1">
              Initial Password (Min 8 characters)
            </label>
            <div className="relative">
              <Lock className="w-4 h-4 absolute left-3 top-3 text-gray-400" />
              <input
                type="password"
                required
                minLength={8}
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                placeholder="••••••••"
                className="w-full pl-9 pr-3 py-2 bg-white dark:bg-gray-900 border border-gray-300 dark:border-gray-700 rounded-lg text-sm text-gray-900 dark:text-gray-100 focus:ring-2 focus:ring-indigo-500"
              />
            </div>
          </div>
        )}

        <div>
          <label className="block text-sm font-medium text-gray-700 dark:text-gray-300 mb-1">
            Full Name
          </label>
          <input
            type="text"
            value={fullName}
            onChange={(e) => setFullName(e.target.value)}
            placeholder="e.g. Johnathan Doe"
            className="w-full px-3 py-2 bg-white dark:bg-gray-900 border border-gray-300 dark:border-gray-700 rounded-lg text-sm text-gray-900 dark:text-gray-100 focus:ring-2 focus:ring-indigo-500"
          />
        </div>

        <div>
          <label className="block text-sm font-medium text-gray-700 dark:text-gray-300 mb-1">
            Email Address
          </label>
          <div className="relative">
            <Mail className="w-4 h-4 absolute left-3 top-3 text-gray-400" />
            <input
              type="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              placeholder={`e.g. john@${branding.emailDomain}`}
              className="w-full pl-9 pr-3 py-2 bg-white dark:bg-gray-900 border border-gray-300 dark:border-gray-700 rounded-lg text-sm text-gray-900 dark:text-gray-100 focus:ring-2 focus:ring-indigo-500"
            />
          </div>
        </div>

        <div>
          <label className="block text-sm font-medium text-gray-700 dark:text-gray-300 mb-2">
            Assigned Roles
          </label>
          <div className="space-y-2">
            {AVAILABLE_ROLES.map((role) => {
              const isSelected = selectedRoles.includes(role.id);
              return (
                <div
                  key={role.id}
                  onClick={() => toggleRole(role.id)}
                  className={`p-3 rounded-lg border cursor-pointer transition-colors flex items-start space-x-3 ${
                    isSelected
                      ? 'border-indigo-600 bg-indigo-50/50 dark:bg-indigo-900/20 dark:border-indigo-500'
                      : 'border-gray-200 dark:border-gray-700 hover:bg-gray-50 dark:hover:bg-gray-800'
                  }`}
                >
                  <input
                    type="checkbox"
                    checked={isSelected}
                    onChange={() => {}}
                    className="mt-0.5 rounded text-indigo-600 focus:ring-indigo-500"
                  />
                  <div>
                    <div className="flex items-center space-x-2">
                      <span className="font-medium text-sm text-gray-900 dark:text-gray-100">{role.label}</span>
                      <span className="text-xs text-gray-500 font-mono">{role.id}</span>
                    </div>
                    <p className="text-xs text-gray-500 dark:text-gray-400 mt-0.5">{role.description}</p>
                  </div>
                </div>
              );
            })}
          </div>
        </div>

        <div className="flex justify-end space-x-3 pt-4 border-t border-gray-200 dark:border-gray-700">
          <button
            type="button"
            onClick={onClose}
            className="px-4 py-2 text-sm font-medium text-gray-700 dark:text-gray-300 hover:bg-gray-100 dark:hover:bg-gray-800 rounded-lg transition-colors"
          >
            Cancel
          </button>
          <button
            type="submit"
            disabled={loading}
            className="px-4 py-2 text-sm font-medium text-white bg-indigo-600 hover:bg-indigo-700 disabled:opacity-50 rounded-lg transition-colors flex items-center space-x-2"
          >
            <Shield className="w-4 h-4" />
            <span>{loading ? 'Saving...' : (isEditMode ? 'Save Changes' : 'Create User')}</span>
          </button>
        </div>
      </form>
    </Modal>
  );
};

export default UserModal;
