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
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { ExternalServiceView, formatClientUrl } from './ExternalServiceView';
import * as systemApi from '../api/system';
import { ThemeProvider } from '../context/ThemeContext';

vi.mock('../api/system');

describe('ExternalServiceView Component', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    (systemApi.getSystemTools as any).mockResolvedValue([]);
  });

  it('formats service URLs correctly for hostnames', () => {
    expect(formatClientUrl('http://catalog-service:8082/swagger-ui/index.html')).toContain('http://localhost:8082/swagger-ui/index.html');
    expect(formatClientUrl('')).toBe('');
  });

  it('renders default service configuration for catalog-service', async () => {
    render(
      <ThemeProvider>
        <ExternalServiceView serviceId="catalog-service" />
      </ThemeProvider>
    );

    await waitFor(() => {
      expect(screen.getByText('Catalog Service API (Swagger UI)')).toBeInTheDocument();
      expect(screen.getByText('Open in New Window')).toBeInTheDocument();
    });

    const iframe = screen.getByTitle('Catalog Service API (Swagger UI)');
    expect(iframe).toBeInTheDocument();
  });

  it('renders custom tool configuration when system tools API returns results', async () => {
    (systemApi.getSystemTools as any).mockResolvedValue([
      { id: 'grafana', label: 'Custom Grafana Instance', url: 'http://grafana:3000' },
    ]);

    render(
      <ThemeProvider>
        <ExternalServiceView serviceId="grafana" />
      </ThemeProvider>
    );

    await waitFor(() => {
      expect(screen.getByText('Custom Grafana Instance')).toBeInTheDocument();
    });
  });

  it('reloads iframe on Reload button click', async () => {
    render(
      <ThemeProvider>
        <ExternalServiceView serviceId="prometheus" />
      </ThemeProvider>
    );

    await waitFor(() => {
      expect(screen.getByText('Prometheus Time-Series Engine')).toBeInTheDocument();
    });

    const reloadBtn = screen.getByTitle('Reload frame');
    fireEvent.click(reloadBtn);

    expect(screen.getByTitle('Prometheus Time-Series Engine')).toBeInTheDocument();
  });
});
