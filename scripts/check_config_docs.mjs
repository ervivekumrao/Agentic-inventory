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
const DOC_PATH = path.join(ROOT, 'docs', 'CONFIGURATION.md');

if (!fs.existsSync(DOC_PATH)) {
  console.error(`ERROR: CONFIGURATION.md not found at ${DOC_PATH}`);
  process.exit(1);
}

const docContent = fs.readFileSync(DOC_PATH, 'utf-8');

const ALLOWLIST = new Set([
  'SPRING_PROFILES_ACTIVE',
  'SPRING_PROFILES_DEFAULT',
  'PATH',
  'HOME',
  'DOCKER_HOST',
  'GITHUB_TOKEN',
  'XSRF-TOKEN',
  'X-XSRF-TOKEN',
  'JAVA_HOME',
  'NODE_ENV',
  'TESTCONTAINERS_RYUK_DISABLED',
  'GITHUB_REF_NAME',
  '__VU',
  '__ITER',
  'DOC_PATH',
  '57',
  '4',
  '17',
  'JSON',
  'PP',
  'C2',
  'JN',
  'KW',
  'DP',
  'XW',
  'VP',
]);

const envVarRegex = /\$\{([A-Z][A-Z0-9_]{1,})[^}]*\}|os\.getenv\(["']([A-Z][A-Z0-9_]{1,})["']\)|import\.meta\.env\.([A-Z0-9_]{2,})/g;

const DIRS_TO_SCAN = ['inventory-service', 'catalog-service', 'forecasting-service', 'web-ui'];

function scanDir(dir, foundVars = new Set()) {
  if (!fs.existsSync(dir)) return foundVars;
  const entries = fs.readdirSync(dir, { withFileTypes: true });
  for (const entry of entries) {
    if (entry.name.startsWith('.') || entry.name === 'node_modules' || entry.name === 'target' || entry.name === 'build') {
      continue;
    }
    const fullPath = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      scanDir(fullPath, foundVars);
    } else if (/\.(java|py|ts|tsx|js|mjs|yml|yaml)$/.test(entry.name)) {
      const content = fs.readFileSync(fullPath, 'utf-8');
      let m;
      while ((m = envVarRegex.exec(content)) !== null) {
        const varName = m[1] || m[2] || m[3];
        if (varName && varName.length >= 2 && !ALLOWLIST.has(varName)) {
          foundVars.add(varName);
        }
      }
    }
  }
  return foundVars;
}

const codeVars = new Set();
for (const subDir of DIRS_TO_SCAN) {
  scanDir(path.join(ROOT, subDir), codeVars);
}

const missingInDocs = [];

for (const v of codeVars) {
  if (!docContent.includes(`\`${v}\``)) {
    missingInDocs.push(v);
  }
}

if (missingInDocs.length > 0) {
  console.error(`ERROR: The following environment variables are present in code but missing from docs/CONFIGURATION.md:`);
  for (const v of missingInDocs) {
    console.error(` - ${v}`);
  }
  process.exit(1);
}

console.log(`SUCCESS: All ${codeVars.size} code environment variables are documented in docs/CONFIGURATION.md.`);
