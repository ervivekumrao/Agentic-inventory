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

export type PageId =
  | 'dashboard'
  | 'inventory'
  | 'orders'
  | 'reservations'
  | 'chat'
  | 'logging'
  | 'users'
  | 'catalog-service'
  | 'forecasting-service'
  | 'grafana'
  | 'prometheus';

export interface AccessUser {
  username: string;
  roles: string[];
  permissions?: string[];
  attributes?: Record<string, string[]>;
}

export interface PageDef {
  id: PageId;
  label: string;
  group: 'core' | 'admin' | 'tools';
  requires: (u: AccessUser) => boolean;
}

const getAuthorities = (u: AccessUser): string[] => {
  const roles = (u.roles || []).map((r) => String(r).toUpperCase());
  const permissions = (u.permissions || []).map((p) => String(p).toLowerCase());
  return [...roles, ...permissions];
};

const hasPermission = (u: AccessUser, perm: string): boolean => {
  const auths = getAuthorities(u);
  return auths.includes(perm.toLowerCase());
};

const hasRole = (u: AccessUser, role: string): boolean => {
  const auths = getAuthorities(u);
  const target = role.toUpperCase();
  const targetWithPrefix = target.startsWith('ROLE_') ? target : `ROLE_${target}`;
  const targetWithoutPrefix = target.replace(/^ROLE_/, '');
  return auths.some(
    (a) => a === target || a === targetWithPrefix || a === targetWithoutPrefix
  );
};

const isAdminOrManager = (u: AccessUser): boolean =>
  hasRole(u, 'ADMIN') || hasRole(u, 'MANAGER');

export const PAGES: PageDef[] = [
  {
    id: 'dashboard',
    label: 'Dashboard',
    group: 'core',
    requires: () => true,
  },
  {
    id: 'inventory',
    label: 'Stock Operations',
    group: 'core',
    requires: () => true,
  },
  {
    id: 'orders',
    label: 'Purchase Orders',
    group: 'core',
    requires: (u) =>
      isAdminOrManager(u) ||
      hasRole(u, 'OPERATOR') ||
      hasRole(u, 'ENTRY_OPERATOR') ||
      hasPermission(u, 'po:read') ||
      hasPermission(u, 'po:create'),
  },
  {
    id: 'reservations',
    label: 'Reservations',
    group: 'core',
    requires: () => true,
  },
  {
    id: 'chat',
    label: 'AI Workspace',
    group: 'core',
    requires: () => true,
  },
  {
    id: 'logging',
    label: 'Log Admin',
    group: 'admin',
    requires: (u) => hasRole(u, 'ADMIN') || hasPermission(u, 'admin:logs'),
  },
  {
    id: 'users',
    label: 'Users',
    group: 'admin',
    requires: (u) => isAdminOrManager(u) || hasPermission(u, 'admin:users'),
  },
  {
    id: 'catalog-service',
    label: 'Catalog Service',
    group: 'tools',
    requires: (u) => isAdminOrManager(u) || hasPermission(u, 'tools:catalog'),
  },
  {
    id: 'forecasting-service',
    label: 'Forecasting Service',
    group: 'tools',
    requires: (u) => isAdminOrManager(u) || hasPermission(u, 'tools:forecasting'),
  },
  {
    id: 'grafana',
    label: 'Grafana',
    group: 'tools',
    requires: (u) => isAdminOrManager(u) || hasPermission(u, 'tools:grafana'),
  },
  {
    id: 'prometheus',
    label: 'Prometheus',
    group: 'tools',
    requires: (u) => isAdminOrManager(u) || hasPermission(u, 'tools:prometheus'),
  },
];

export const canAccessPage = (u: AccessUser | null, id: PageId): boolean => {
  if (!u) return false;
  const page = PAGES.find((p) => p.id === id);
  return page ? page.requires(u) : false;
};

export const visiblePages = (u: AccessUser | null): PageDef[] => {
  if (!u) return [];
  return PAGES.filter((p) => p.requires(u));
};

export const homePage = (u: AccessUser | null): PageId | null => {
  const visible = visiblePages(u);
  return visible[0]?.id ?? 'dashboard';
};
