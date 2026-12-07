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

import axios, { AxiosError } from 'axios';
import { ApiError } from './types';

const MUTATING_METHODS = new Set(['POST', 'PUT', 'PATCH', 'DELETE']);

export function readCookie(name: string): string | null {
  if (typeof document === 'undefined' || !document.cookie) {
    return null;
  }
  const escaped = name.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  const match = document.cookie.match(new RegExp(`(?:^|; )${escaped}=([^;]*)`));
  return match ? decodeURIComponent(match[1]) : null;
}

export function createIdempotencyKey(): string {
  return typeof crypto !== 'undefined' && crypto.randomUUID
    ? crypto.randomUUID()
    : `idemp-${Date.now()}-${Math.random().toString(36).substring(2, 9)}`;
}

export function createIdempotencyHeader(): Record<string, string> {
  return { 'Idempotency-Key': createIdempotencyKey() };
}

export const apiClient = axios.create({
  withCredentials: true,
  xsrfCookieName: 'XSRF-TOKEN',
  xsrfHeaderName: 'X-XSRF-TOKEN',
});

apiClient.interceptors.request.use(
  (config) => {
    const method = (config.method || 'GET').toUpperCase();
    if (MUTATING_METHODS.has(method) && config.headers) {
      const xsrfToken = readCookie('XSRF-TOKEN');
      if (xsrfToken && !config.headers['X-XSRF-TOKEN']) {
        config.headers['X-XSRF-TOKEN'] = xsrfToken;
      }
    }
    return config;
  },
  (error) => Promise.reject(error)
);

export function isAuthLifecycleEndpoint(url?: string): boolean {
  if (!url) return false;
  return /\/api(?:\/v\d+)?\/auth\/(?:me|refresh|login|logout|csrf)(?:\?|$)/.test(url);
}

apiClient.interceptors.response.use(
  (response) => response,
  async (error) => {
    const originalRequest = error.config;
    const requestUrl: string | undefined = originalRequest?.url;

    if (error.response && error.response.status === 401 && !isAuthLifecycleEndpoint(requestUrl) && originalRequest && !originalRequest._retry) {
      originalRequest._retry = true;
      try {
        await ensureCsrfCookie();
        const refreshRes = await apiClient.post('/api/v1/auth/refresh');
        if (refreshRes.data?.username) {
          return apiClient.request(originalRequest);
        }
      } catch {
        // Session expired or refresh failed
      }
      window.dispatchEvent(new Event('auth:unauthorized'));
    }
    return Promise.reject(error);
  }
);

export async function ensureCsrfCookie(): Promise<void> {
  if (!readCookie('XSRF-TOKEN')) {
    await apiClient.get('/api/v1/auth/csrf').catch(() => {});
  }
}

export function normalizeError(error: unknown): ApiError {
  if (axios.isAxiosError(error)) {
    const axiosError = error as AxiosError<{
      error?: string;
      detail?: string;
      message?: string;
      errors?: Record<string, string>;
    }>;
    const response = axiosError.response;
    const status = response?.status || 500;
    const data = response?.data;
    if (status === 403) {
      return {
        status: 403,
        message: "You don't have access to this data",
        fieldErrors: data?.errors,
      };
    }
    const message = data?.error || data?.detail || data?.message || axiosError.message || 'An error occurred';
    const fieldErrors = data?.errors;

    return {
      status,
      message,
      fieldErrors,
    };
  }

  if (error instanceof Error) {
    return {
      status: 500,
      message: error.message,
    };
  }

  return {
    status: 500,
    message: 'An unknown error occurred',
  };
}
