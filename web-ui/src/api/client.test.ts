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
import { normalizeError } from './client';
import { AxiosError } from 'axios';

describe('apiClient error normalization', () => {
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
});
