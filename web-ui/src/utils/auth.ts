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

import { User } from '../context/AuthContext';
import { TabType } from '../components/Navbar';

export function isTabAuthorized(tab: TabType, user: User | null): boolean {
  if (!user) return false;

  const rawAuthorities = [
    ...(user.roles || []),
    ...(user.permissions || []),
  ];

  const normalizedRoles = rawAuthorities
    .map((r) => String(r).toUpperCase())
    .map((r) => (r.startsWith('ROLE_') ? r.replace('ROLE_', '') : r));

  const permissionsList = rawAuthorities.map((p) => String(p).toLowerCase());

  const isAdmin = normalizedRoles.some((r) => r === 'ADMIN');
  const isAdminOrManager = normalizedRoles.some((r) => r === 'ADMIN' || r === 'MANAGER');
  const isOperator = normalizedRoles.some((r) => r === 'OPERATOR' || r === 'ENTRY_OPERATOR');

  switch (tab) {
    case 'dashboard':
    case 'inventory':
    case 'reservations':
    case 'chat':
      return true;

    case 'orders':
      return isAdminOrManager || isOperator || permissionsList.some((p) => p.startsWith('po:'));

    case 'logging':
      // Strictly ADMIN - matches Spring Security .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
      return isAdmin || permissionsList.includes('admin:logs');

    case 'users':
      return isAdminOrManager || permissionsList.includes('admin:users');

    case 'catalog-service':
    case 'forecasting-service':
    case 'grafana':
    case 'prometheus':
      return isAdminOrManager || permissionsList.some((p) => p.startsWith('tools:'));

    default:
      return true;
  }
}
