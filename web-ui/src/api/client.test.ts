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

import { describe, it, expect, beforeEach } from 'vitest';
import { apiClient, normalizeError, readCookie } from './client';
import { AxiosError } from 'axios';

describe('apiClient error normalization & cookie/CSRF configuration', () => {
  beforeEach(() => {
    localStorage.clear();
    document.cookie = 'XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/';
  });

  it('normalizes Axios error with custom error message and field errors', () => {
    const errorResponse = {
      status: 400,
      statusText: 'Bad Request',
      headers: {},
      config: {} as any,
      data: {
        error: 'Validation failed',
        errors: {
          sku: 'SKU is mandatory',
          quantity: 'Quantity cannot be negative',
        },
      },
    };

    const axiosError = new AxiosError(
      'Request failed with status code 400',
      '400',
      {} as any,
      {},
      errorResponse
    );

    const normalized = normalizeError(axiosError);

    expect(normalized.status).toBe(400);
    expect(normalized.message).toBe('Validation failed');
    expect(normalized.fieldErrors).toEqual({
      sku: 'SKU is mandatory',
      quantity: 'Quantity cannot be negative',
    });
  });

  it('normalizes standard JS Error', () => {
    const err = new Error('Network failed');
    const normalized = normalizeError(err);

    expect(normalized.status).toBe(500);
    expect(normalized.message).toBe('Network failed');
  });

  it('handles unknown non-error values', () => {
    const normalized = normalizeError('some string error');

    expect(normalized.status).toBe(500);
    expect(normalized.message).toBe('An unknown error occurred');
  });

  it('configures withCredentials and attaches X-XSRF-TOKEN on mutating requests without touching localStorage', async () => {
    expect(apiClient.defaults.withCredentials).toBe(true);
    expect(apiClient.defaults.xsrfCookieName).toBe('XSRF-TOKEN');
    expect(apiClient.defaults.xsrfHeaderName).toBe('X-XSRF-TOKEN');

    document.cookie = 'XSRF-TOKEN=csrf-secret-value; path=/';
    expect(readCookie('XSRF-TOKEN')).toBe('csrf-secret-value');

    let capturedHeaders: Record<string, any> | undefined;
    const originalAdapter = apiClient.defaults.adapter;
    apiClient.defaults.adapter = (async (config: any) => {
      capturedHeaders = config.headers as unknown as Record<string, any>;
      return {
        data: { ok: true },
        status: 200,
        statusText: 'OK',
        headers: {},
        config,
      };
    }) as any;

    try {
      await apiClient.post('/api/v1/inventory', { sku: 'TEST-1' });
      expect(capturedHeaders?.['X-XSRF-TOKEN']).toBe('csrf-secret-value');
      expect(capturedHeaders?.['Authorization']).toBeUndefined();
      expect(localStorage.getItem('smart_inventory_jwt')).toBeNull();
    } finally {
      apiClient.defaults.adapter = originalAdapter;
    }
  });

  it('does not emit auth:unauthorized on 401 from /api/v1/auth/me or /refresh, but emits on protected endpoints', async () => {
    let unauthorizedEvents = 0;
    const listener = () => {
      unauthorizedEvents += 1;
    };
    window.addEventListener('auth:unauthorized', listener);

    const originalAdapter = apiClient.defaults.adapter;
    apiClient.defaults.adapter = (async (config: any) => {
      throw new AxiosError(
        'Unauthorized',
        'ERR_BAD_REQUEST',
        config,
        {},
        { status: 401, statusText: 'Unauthorized', headers: {}, config, data: {} }
      );
    }) as any;

    try {
      await expect(apiClient.get('/api/v1/auth/me')).rejects.toBeDefined();
      await expect(apiClient.post('/api/v1/auth/refresh')).rejects.toBeDefined();
      expect(unauthorizedEvents).toBe(0);

      await expect(apiClient.get('/api/v1/inventory')).rejects.toBeDefined();
      expect(unauthorizedEvents).toBe(1);
    } finally {
      apiClient.defaults.adapter = originalAdapter;
      window.removeEventListener('auth:unauthorized', listener);
    }
  });
});
