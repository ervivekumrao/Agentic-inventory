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

import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '..');

// Reviewed allowlist for applied migrations, package names, legacy localStorage keys in tests, and external chart names
const ALLOWLIST_PATHS = [
  'db/migration',
  'smart_inventory_jwt',
  'smart_inventory_user',
  'com.smartinventory',
  'com/smartinventory',
  'com.ai',
  'com/ai',
  'smart-inventory',
  'SmartInventoryAgent',
  'AgenticInventoryAgent',
];

const DISALLOWED_PATTERNS = [
  /About Smart Inventory/i,
  /Smart Inventory Management System/i,
  /Smart Inventory AI & Forecasting Service/i,
];

let violations = [];

function checkFile(filePath) {
  const relPath = path.relative(ROOT, filePath).replace(/\\/g, '/');

  // Skip binary/build/git/coverage/check_naming directories and self
  if (
    relPath.startsWith('.git') ||
    relPath.includes('node_modules') ||
    relPath.includes('target') ||
    relPath.includes('build') ||
    relPath.includes('coverage') ||
    relPath.includes('db/migration') ||
    relPath.endsWith('check_naming.mjs')
  ) {
    return;
  }

  const content = fs.readFileSync(filePath, 'utf-8');
  const lines = content.split(/\r?\n/);

  lines.forEach((line, idx) => {
    for (const pattern of DISALLOWED_PATTERNS) {
      if (pattern.test(line)) {
        // Skip if line matches allowlist
        const isAllowed = ALLOWLIST_PATHS.some((allowed) => line.includes(allowed));
        if (!isAllowed) {
          violations.push(`${relPath}:${idx + 1}: ${line.trim()}`);
        }
      }
    }
  });
}

function scanDir(dir) {
  const entries = fs.readdirSync(dir, { withFileTypes: true });
  for (const entry of entries) {
    if (entry.name.startsWith('.') || entry.name === 'node_modules' || entry.name === 'target' || entry.name === 'build' || entry.name === 'coverage') {
      continue;
    }
    const fullPath = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      scanDir(fullPath);
    } else if (/\.(java|py|ts|tsx|js|mjs|yml|yaml|json|md|html)$/.test(entry.name)) {
      checkFile(fullPath);
    }
  }
}

scanDir(ROOT);

if (violations.length > 0) {
  console.error('ERROR: Legacy display name "Smart Inventory" found in user-visible files:');
  violations.forEach((v) => console.error(` - ${v}`));
  process.exit(1);
} else {
  console.log('SUCCESS: No legacy display name regressions found.');
}
