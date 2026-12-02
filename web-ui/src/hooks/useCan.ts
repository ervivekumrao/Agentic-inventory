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

import { useAuth } from '../context/AuthContext';

export type Permission =
  | 'inventory:create'
  | 'inventory:adjust'
  | 'inventory:import'
  | 'inventory:delete'
  | 'po:create';

export function useCan(permission: Permission): boolean {
  const { user } = useAuth();
  if (!user || !user.roles) {
    return false;
  }

  const normalizedRoles = user.roles.map((r) => r.toUpperCase().replace('ROLE_', ''));

  const hasRole = (...roles: string[]) => roles.some((role) => normalizedRoles.includes(role));

  switch (permission) {
    case 'inventory:create':
    case 'inventory:adjust':
    case 'po:create':
      return hasRole('ADMIN', 'MANAGER', 'ENTRY_OPERATOR');
    case 'inventory:import':
      return hasRole('ADMIN', 'MANAGER');
    case 'inventory:delete':
      return hasRole('ADMIN');
    default:
      return false;
  }
}
