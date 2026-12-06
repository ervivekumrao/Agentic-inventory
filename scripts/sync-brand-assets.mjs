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

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

const rootDir = path.resolve(__dirname, '..');
const srcLogoDir = path.join(rootDir, 'docs', 'assets', 'logo');
const destLogoDir = path.join(rootDir, 'web-ui', 'public', 'assets', 'logo');
const destFaviconIco = path.join(rootDir, 'web-ui', 'public', 'favicon.ico');

if (!fs.existsSync(srcLogoDir)) {
  console.error(`❌ Source logo directory not found: ${srcLogoDir}`);
  process.exit(1);
}

fs.mkdirSync(destLogoDir, { recursive: true });

const filesToCopy = [
  'favicon.svg',
  'favicon.ico',
  'logo-symbol.svg',
  'logo-light.svg',
  'logo-dark.svg',
  'site.webmanifest',
  'apple-touch-icon.png',
  'android-chrome-192x192.png',
  'android-chrome-512x512.png',
  'favicon-16x16.png',
  'favicon-32x32.png',
];

let copiedCount = 0;
for (const file of filesToCopy) {
  const srcPath = path.join(srcLogoDir, file);
  const destPath = path.join(destLogoDir, file);
  if (fs.existsSync(srcPath)) {
    fs.copyFileSync(srcPath, destPath);
    copiedCount++;
  } else {
    console.warn(`⚠️ Warning: Master logo asset missing: ${file}`);
  }
}

const masterFaviconIco = path.join(srcLogoDir, 'favicon.ico');
if (fs.existsSync(masterFaviconIco)) {
  fs.copyFileSync(masterFaviconIco, destFaviconIco);
}

console.log(`✅ Synced ${copiedCount} brand logo assets to web-ui/public/assets/logo/`);
