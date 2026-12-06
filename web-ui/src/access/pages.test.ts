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
import { canAccessPage, visiblePages, homePage, AccessUser } from './pages';

describe('RBAC Central Page Registry (web-ui/src/access/pages.ts)', () => {
  const adminUser: AccessUser = {
    username: 'admin',
    roles: ['ROLE_ADMIN'],
    permissions: ['admin:logs', 'admin:users'],
  };

  const managerUser: AccessUser = {
    username: 'manager',
    roles: ['ROLE_MANAGER'],
    permissions: ['po:read', 'po:create'],
  };

  const operatorUser: AccessUser = {
    username: 'operator',
    roles: ['ROLE_ENTRY_OPERATOR'],
    permissions: ['inventory:create'],
  };

  const plainUser: AccessUser = {
    username: 'viewer',
    roles: ['ROLE_USER'],
    permissions: ['inventory:read'],
  };

  it('T3: allows all tabs for ADMIN user', () => {
    expect(canAccessPage(adminUser, 'dashboard')).toBe(true);
    expect(canAccessPage(adminUser, 'inventory')).toBe(true);
    expect(canAccessPage(adminUser, 'orders')).toBe(true);
    expect(canAccessPage(adminUser, 'reservations')).toBe(true);
    expect(canAccessPage(adminUser, 'chat')).toBe(true);
    expect(canAccessPage(adminUser, 'logging')).toBe(true);
    expect(canAccessPage(adminUser, 'users')).toBe(true);
    expect(canAccessPage(adminUser, 'catalog-service')).toBe(true);
    expect(canAccessPage(adminUser, 'forecasting-service')).toBe(true);
    expect(canAccessPage(adminUser, 'grafana')).toBe(true);
    expect(canAccessPage(adminUser, 'prometheus')).toBe(true);

    expect(homePage(adminUser)).toBe('dashboard');
  });

  it('T3: allows manager tabs for MANAGER user, excluding strictly admin logging', () => {
    expect(canAccessPage(managerUser, 'dashboard')).toBe(true);
    expect(canAccessPage(managerUser, 'orders')).toBe(true);
    expect(canAccessPage(managerUser, 'users')).toBe(true);
    expect(canAccessPage(managerUser, 'catalog-service')).toBe(true);

    // Logging is strictly ADMIN
    expect(canAccessPage(managerUser, 'logging')).toBe(false);

    expect(homePage(managerUser)).toBe('dashboard');
  });

  it('T3: restricts admin and tool tabs for plain USER (Viewer)', () => {
    expect(canAccessPage(plainUser, 'dashboard')).toBe(true);
    expect(canAccessPage(plainUser, 'inventory')).toBe(true);
    expect(canAccessPage(plainUser, 'reservations')).toBe(true);
    expect(canAccessPage(plainUser, 'chat')).toBe(true);

    // Restricted for plain USER
    expect(canAccessPage(plainUser, 'logging')).toBe(false);
    expect(canAccessPage(plainUser, 'users')).toBe(false);
    expect(canAccessPage(plainUser, 'catalog-service')).toBe(false);
    expect(canAccessPage(plainUser, 'forecasting-service')).toBe(false);
    expect(canAccessPage(plainUser, 'grafana')).toBe(false);
    expect(canAccessPage(plainUser, 'prometheus')).toBe(false);

    const visible = visiblePages(plainUser).map((p) => p.id);
    expect(visible).toEqual(['dashboard', 'inventory', 'reservations', 'chat']);
    expect(homePage(plainUser)).toBe('dashboard');
  });

  it('returns false and empty list for null user', () => {
    expect(canAccessPage(null, 'dashboard')).toBe(false);
    expect(visiblePages(null)).toEqual([]);
    expect(homePage(null)).toBe('dashboard');
  });
});
