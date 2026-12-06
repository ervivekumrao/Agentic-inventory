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

import { renderHook } from '@testing-library/react';
import { describe, it, expect } from 'vitest';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { useCan, Permission } from './useCan';
import { AuthProvider } from '../context/AuthContext';
import React from 'react';

describe('useCan hook', () => {
  const getPermissionsForRole = (roles: string[]) => {
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    const wrapper = ({ children }: { children: React.ReactNode }) => (
      <QueryClientProvider client={queryClient}>
        <AuthProvider initialUser={{ username: 'testuser', roles }}>{children}</AuthProvider>
      </QueryClientProvider>
    );

    const permissions: Record<Permission, boolean> = {
      'inventory:read': renderHook(() => useCan('inventory:read'), { wrapper }).result.current,
      'inventory:create': renderHook(() => useCan('inventory:create'), { wrapper }).result.current,
      'inventory:adjust': renderHook(() => useCan('inventory:adjust'), { wrapper }).result.current,
      'inventory:import': renderHook(() => useCan('inventory:import'), { wrapper }).result.current,
      'inventory:delete': renderHook(() => useCan('inventory:delete'), { wrapper }).result.current,
      'po:create': renderHook(() => useCan('po:create'), { wrapper }).result.current,
      'po:approve': renderHook(() => useCan('po:approve'), { wrapper }).result.current,
      'users:manage': renderHook(() => useCan('users:manage'), { wrapper }).result.current,
    };

    return permissions;
  };

  it('grants all permissions for ADMIN role', () => {
    const perms = getPermissionsForRole(['ROLE_ADMIN']);
    expect(perms['inventory:read']).toBe(true);
    expect(perms['inventory:create']).toBe(true);
    expect(perms['inventory:adjust']).toBe(true);
    expect(perms['inventory:import']).toBe(true);
    expect(perms['inventory:delete']).toBe(true);
    expect(perms['po:create']).toBe(true);
    expect(perms['po:approve']).toBe(true);
    expect(perms['users:manage']).toBe(true);
  });

  it('grants create, adjust, import, po:create, po:approve but NOT delete for MANAGER role', () => {
    const perms = getPermissionsForRole(['ROLE_MANAGER']);
    expect(perms['inventory:read']).toBe(true);
    expect(perms['inventory:create']).toBe(true);
    expect(perms['inventory:adjust']).toBe(true);
    expect(perms['inventory:import']).toBe(true);
    expect(perms['inventory:delete']).toBe(false);
    expect(perms['po:create']).toBe(true);
    expect(perms['po:approve']).toBe(true);
    expect(perms['users:manage']).toBe(false);
  });

  it('grants create, adjust, po:create but NOT import or delete for ENTRY_OPERATOR role', () => {
    const perms = getPermissionsForRole(['ROLE_ENTRY_OPERATOR']);
    expect(perms['inventory:read']).toBe(true);
    expect(perms['inventory:create']).toBe(true);
    expect(perms['inventory:adjust']).toBe(true);
    expect(perms['inventory:import']).toBe(false);
    expect(perms['inventory:delete']).toBe(false);
    expect(perms['po:create']).toBe(true);
    expect(perms['po:approve']).toBe(false);
    expect(perms['users:manage']).toBe(false);
  });

  it('denies write permissions for USER role', () => {
    const perms = getPermissionsForRole(['ROLE_USER']);
    expect(perms['inventory:read']).toBe(true);
    expect(perms['inventory:create']).toBe(false);
    expect(perms['inventory:adjust']).toBe(false);
    expect(perms['inventory:import']).toBe(false);
    expect(perms['inventory:delete']).toBe(false);
    expect(perms['po:create']).toBe(false);
    expect(perms['po:approve']).toBe(false);
    expect(perms['users:manage']).toBe(false);
  });
});
