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

import React, { createContext, useContext, useEffect, useState } from 'react';
import { BrandingInfo, DEFAULT_BRANDING } from './defaults';

interface BrandingContextType {
  branding: BrandingInfo;
}

const BrandingContext = createContext<BrandingContextType>({
  branding: DEFAULT_BRANDING,
});

export const BrandingProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [branding, setBranding] = useState<BrandingInfo>(DEFAULT_BRANDING);

  useEffect(() => {
    const controller = new AbortController();
    const timeoutId = setTimeout(() => controller.abort(), 3000);

    fetch('/api/v1/public/branding', { signal: controller.signal })
      .then((res) => {
        if (!res.ok) {
          throw new Error(`Failed to fetch branding: ${res.status}`);
        }
        return res.json();
      })
      .then((data: Partial<BrandingInfo>) => {
        setBranding({
          productName: data.productName || DEFAULT_BRANDING.productName,
          shortName: data.shortName || data.productName || DEFAULT_BRANDING.shortName,
          tagline: data.tagline ?? DEFAULT_BRANDING.tagline,
          organization: data.organization ?? DEFAULT_BRANDING.organization,
          supportUrl: data.supportUrl ?? DEFAULT_BRANDING.supportUrl,
          emailDomain: data.emailDomain || DEFAULT_BRANDING.emailDomain,
          customLogo: Boolean(data.customLogo),
        });
      })
      .catch(() => {
        setBranding(DEFAULT_BRANDING);
      })
      .finally(() => {
        clearTimeout(timeoutId);
      });
  }, []);

  useEffect(() => {
    document.title = branding.productName;
    let metaAppName = document.querySelector('meta[name="application-name"]');
    if (!metaAppName) {
      metaAppName = document.createElement('meta');
      metaAppName.setAttribute('name', 'application-name');
      document.head.appendChild(metaAppName);
    }
    metaAppName.setAttribute('content', branding.productName);

    if (branding.customLogo) {
      let linkFavicon = document.querySelector('link[rel="icon"]');
      if (linkFavicon) {
        linkFavicon.setAttribute('href', '/branding/favicon.svg');
      }
    }
  }, [branding]);

  return (
    <BrandingContext.Provider value={{ branding }}>
      {children}
    </BrandingContext.Provider>
  );
};

export function useBranding(): BrandingInfo {
  const context = useContext(BrandingContext);
  return context.branding;
}
