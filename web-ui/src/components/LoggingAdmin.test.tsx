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

import { render, screen, waitFor, fireEvent } from '@testing-library/react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { LoggingAdmin } from './LoggingAdmin';
import { useAuth } from '../context/AuthContext';
import { apiClient } from '../api/client';

vi.mock('../context/AuthContext', () => ({
  useAuth: vi.fn(),
}));

vi.mock('../api/client', () => ({
  apiClient: {
    get: vi.fn(),
    post: vi.fn(),
  },
}));

describe('LoggingAdmin capabilities card', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('renders database and reservation capabilities card for ADMIN', async () => {
    (useAuth as any).mockReturnValue({
      isAuthenticated: true,
      token: null,
      user: { username: 'admin', roles: ['ROLE_ADMIN'] },
    });

    (apiClient.get as any).mockImplementation((url: string) => {
      if (url === '/api/v1/admin/multi-loggers') {
        return Promise.resolve({ data: { loggers: [], services: [] } });
      }
      if (url === '/api/v1/admin/system/capabilities') {
        return Promise.resolve({
          data: {
            product: 'PostgreSQL',
            version: '16.4',
            probeResult: 'executed',
            supportsSkipLocked: true,
            skipLockedSyntax: 'FOR_UPDATE_SKIP_LOCKED',
            tier: 'CERTIFIED',
            effectiveStrategy: 'UNIT_POOL_SKIP_LOCKED',
            configuredStrategy: 'AUTO',
            flywayVendorFolder: 'postgresql',
            hotSkus: ['FLASH-1'],
            explanation: 'Using UNIT_POOL_SKIP_LOCKED (FOR_UPDATE_SKIP_LOCKED, probe=executed).',
          },
        });
      }
      if (url === '/api/v1/admin/outbox/dead-letters') {
        return Promise.resolve({ data: [] });
      }
      return Promise.reject(new Error(`Unexpected GET ${url}`));
    });

    render(<LoggingAdmin />);

    await waitFor(() => {
      expect(screen.getByText('Database & Reservation Capabilities')).toBeInTheDocument();
    });
    expect(screen.getByText('Strategy: UNIT_POOL_SKIP_LOCKED')).toBeInTheDocument();
    expect(screen.getByText('Tier: CERTIFIED')).toBeInTheDocument();
    expect(screen.getByText('postgresql')).toBeInTheDocument();
    expect(screen.getByText('FLASH-1')).toBeInTheDocument();
    expect(screen.getByText(/Using UNIT_POOL_SKIP_LOCKED/)).toBeInTheDocument();
  });

  it('renders dead-letter outbox events and triggers replay for ADMIN', async () => {
    (useAuth as any).mockReturnValue({
      isAuthenticated: true,
      token: null,
      user: { username: 'admin', roles: ['ROLE_ADMIN'] },
    });

    (apiClient.get as any).mockImplementation((url: string) => {
      if (url === '/api/v1/admin/multi-loggers') {
        return Promise.resolve({ data: { loggers: [], services: [] } });
      }
      if (url === '/api/v1/admin/system/capabilities') {
        return Promise.resolve({ data: null });
      }
      if (url === '/api/v1/admin/outbox/dead-letters') {
        return Promise.resolve({
          data: [
            {
              id: 42,
              aggregateType: 'INVENTORY',
              aggregateId: 'SKU-DLQ-1',
              eventType: 'IN',
              status: 'DEAD_LETTER',
              retryCount: 5,
              createdAt: '2026-12-04T00:00:00Z',
            },
          ],
        });
      }
      return Promise.reject(new Error(`Unexpected GET ${url}`));
    });
    (apiClient.post as any).mockResolvedValue({ data: { id: 42, status: 'PENDING' } });

    render(<LoggingAdmin />);

    await waitFor(() => {
      expect(screen.getByText('Dead-Letter Outbox Replay (1)')).toBeInTheDocument();
    });
    expect(screen.getByText('INVENTORY:SKU-DLQ-1')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Replay' }));
    await waitFor(() => {
      expect(apiClient.post).toHaveBeenCalledWith('/api/v1/admin/outbox/dead-letters/42/replay');
    });
  });
});
