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

import { describe, it, expect } from 'vitest';
import { isTabAuthorized } from './auth';
import { User } from '../context/AuthContext';

describe('Role-Based Access Control (RBAC) Tab Authorization', () => {
  const adminUser: User = {
    username: 'admin',
    roles: ['ROLE_ADMIN'],
    permissions: ['admin:logs', 'admin:users'],
  };

  const managerUser: User = {
    username: 'manager',
    roles: ['ROLE_MANAGER'],
    permissions: ['po:read', 'po:create'],
  };

  const operatorUser: User = {
    username: 'operator',
    roles: ['ROLE_ENTRY_OPERATOR'],
    permissions: ['inventory:create', 'inventory:update'],
  };

  const plainUser: User = {
    username: 'user',
    roles: ['ROLE_USER'],
    permissions: [],
  };

  it('allows all tabs for ADMIN user', () => {
    expect(isTabAuthorized('dashboard', adminUser)).toBe(true);
    expect(isTabAuthorized('inventory', adminUser)).toBe(true);
    expect(isTabAuthorized('orders', adminUser)).toBe(true);
    expect(isTabAuthorized('reservations', adminUser)).toBe(true);
    expect(isTabAuthorized('chat', adminUser)).toBe(true);
    expect(isTabAuthorized('logging', adminUser)).toBe(true);
    expect(isTabAuthorized('users', adminUser)).toBe(true);
    expect(isTabAuthorized('catalog-service', adminUser)).toBe(true);
    expect(isTabAuthorized('forecasting-service', adminUser)).toBe(true);
    expect(isTabAuthorized('grafana', adminUser)).toBe(true);
    expect(isTabAuthorized('prometheus', adminUser)).toBe(true);
  });

  it('allows authorized tabs for MANAGER user', () => {
    expect(isTabAuthorized('dashboard', managerUser)).toBe(true);
    expect(isTabAuthorized('inventory', managerUser)).toBe(true);
    expect(isTabAuthorized('orders', managerUser)).toBe(true);
    expect(isTabAuthorized('users', managerUser)).toBe(true);
    expect(isTabAuthorized('catalog-service', managerUser)).toBe(true);

    // Logging Admin is strictly for ADMIN
    expect(isTabAuthorized('logging', managerUser)).toBe(false);
  });

  it('restricts admin and tool tabs for plain USER (Viewer)', () => {
    expect(isTabAuthorized('dashboard', plainUser)).toBe(true);
    expect(isTabAuthorized('inventory', plainUser)).toBe(true);
    expect(isTabAuthorized('reservations', plainUser)).toBe(true);
    expect(isTabAuthorized('chat', plainUser)).toBe(true);

    // Restricted for plain USER
    expect(isTabAuthorized('logging', plainUser)).toBe(false);
    expect(isTabAuthorized('users', plainUser)).toBe(false);
    expect(isTabAuthorized('catalog-service', plainUser)).toBe(false);
    expect(isTabAuthorized('forecasting-service', plainUser)).toBe(false);
    expect(isTabAuthorized('grafana', plainUser)).toBe(false);
    expect(isTabAuthorized('prometheus', plainUser)).toBe(false);
  });

  it('returns false for null user', () => {
    expect(isTabAuthorized('dashboard', null)).toBe(false);
    expect(isTabAuthorized('logging', null)).toBe(false);
  });
});
