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
import fs from 'node:fs';
import path from 'node:path';

describe('Brand Logo Asset Parity Test (F9)', () => {
  const rootDir = path.resolve(__dirname, '../../../../');
  const masterDir = path.join(rootDir, 'docs', 'assets', 'logo');
  const publicDir = path.join(rootDir, 'web-ui', 'public', 'assets', 'logo');

  const filesToCheck = [
    'favicon.svg',
    'logo-symbol.svg',
    'logo-light.svg',
    'logo-dark.svg',
    'site.webmanifest',
  ];

  it('verifies public/assets/logo/ files exist and match master docs/assets/logo/', () => {
    for (const file of filesToCheck) {
      const masterPath = path.join(masterDir, file);
      const publicPath = path.join(publicDir, file);

      expect(fs.existsSync(masterPath), `Master logo file missing: ${file}`).toBe(true);
      expect(fs.existsSync(publicPath), `Public logo file missing: ${file}`).toBe(true);

      const masterContent = fs.readFileSync(masterPath, 'utf-8');
      const publicContent = fs.readFileSync(publicPath, 'utf-8');

      expect(publicContent, `Content mismatch for ${file}`).toBe(masterContent);
    }
  });

  it('verifies favicon.ico exists in public/ root', () => {
    const faviconPath = path.join(rootDir, 'web-ui', 'public', 'favicon.ico');
    expect(fs.existsSync(faviconPath)).toBe(true);
  });
});
