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
import { render, screen, waitFor } from '@testing-library/react';
import { describe, it, expect, beforeEach, afterEach, vi } from 'vitest';
import { BrandingProvider, useBranding } from './BrandingContext';
import { DEFAULT_BRANDING } from './defaults';

const ConsumerComponent: React.FC = () => {
  const branding = useBranding();
  return (
    <div>
      <span data-testid="product-name">{branding.productName}</span>
      <span data-testid="email-domain">{branding.emailDomain}</span>
      <span data-testid="custom-logo">{String(branding.customLogo)}</span>
    </div>
  );
};

describe('BrandingContext', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('renders default branding on fetch failure', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new Error('Network error')));

    render(
      <BrandingProvider>
        <ConsumerComponent />
      </BrandingProvider>
    );

    await waitFor(() => {
      expect(screen.getByTestId('product-name').textContent).toBe(DEFAULT_BRANDING.productName);
      expect(screen.getByTestId('email-domain').textContent).toBe(DEFAULT_BRANDING.emailDomain);
    });
  });

  it('fetches and applies custom branding successfully', async () => {
    const customBranding = {
      productName: 'Acme Stock System',
      shortName: 'Acme Stock',
      tagline: 'Precision Inventory',
      organization: 'Acme Corp',
      supportUrl: 'https://support.acme.example',
      emailDomain: 'acme.example',
      customLogo: true,
    };

    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue({
        ok: true,
        json: async () => customBranding,
      })
    );

    render(
      <BrandingProvider>
        <ConsumerComponent />
      </BrandingProvider>
    );

    await waitFor(() => {
      expect(screen.getByTestId('product-name').textContent).toBe('Acme Stock System');
      expect(screen.getByTestId('email-domain').textContent).toBe('acme.example');
      expect(screen.getByTestId('custom-logo').textContent).toBe('true');
      expect(document.title).toBe('Acme Stock System');
    });
  });
});
