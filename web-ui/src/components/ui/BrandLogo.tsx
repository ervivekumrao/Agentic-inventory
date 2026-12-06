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

interface BrandLogoProps {
  size?: number;
  variant?: 'symbol' | 'light' | 'dark';
  alt?: string;
  className?: string;
}

export const BrandLogo: React.FC<BrandLogoProps> = ({
  size = 36,
  variant = 'symbol',
  alt = '',
  className = '',
}) => {
  const logoFileName =
    variant === 'light'
      ? 'logo-light.svg'
      : variant === 'dark'
      ? 'logo-dark.svg'
      : 'logo-symbol.svg';

  const baseUrl = import.meta.env.BASE_URL || '/';
  const cleanBaseUrl = baseUrl.endsWith('/') ? baseUrl : `${baseUrl}/`;
  const logoPath = `${cleanBaseUrl}assets/logo/${logoFileName}`;

  return (
    <img
      src={logoPath}
      alt={alt}
      width={size}
      height={size}
      className={`shrink-0 object-contain rounded-xl ${className}`}
      style={{ width: `${size}px`, height: `${size}px` }}
    />
  );
};

export default BrandLogo;
