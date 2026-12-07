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
import * as fs from 'fs';
import * as path from 'path';

const TARGET_COMPONENTS = [
  'ItemDrawer.tsx',
  'ProjectInfoModal.tsx',
  'LoginScreen.tsx',
  'NewPoModal.tsx',
  'CsvImportWizard.tsx',
];

const ALLOWLIST_PATTERNS = [
  /className="[^"]*?\b(?:bg-gradient-to|from-sky-500|to-indigo-600|to-blue-600|bg-sky-500|bg-emerald-600|bg-rose-600)\b/g,
  /text-white/,
  /text-slate-950/,
];

describe('F3 Light Theme Compliance', () => {
  it.each(TARGET_COMPONENTS)('%s contains no un-prefixed dark-only background/text classes', (componentName) => {
    const filePath = path.join(__dirname, 'components', componentName);
    if (!fs.existsSync(filePath)) {
      return;
    }
    const content = fs.readFileSync(filePath, 'utf-8');

    // Find all JSX classNames
    const classNameRegex = /className=(?:["']([^"']+)["']|\{`([^`]+)`\})/g;
    const matches: string[] = [];
    let match: RegExpExecArray | null;

    while ((match = classNameRegex.exec(content)) !== null) {
      const classStr = match[1] || match[2] || '';
      const tokens = classStr.split(/\s+/);

      for (const token of tokens) {
        if (!token) continue;
        // Check for dark-only dark background/text classes like bg-slate-950 or text-slate-100 without dark: prefix
        if (
          !token.startsWith('dark:') &&
          /^(bg-slate-(?:900|950)|text-slate-(?:100|200))$/.test(token)
        ) {
          // Check if allowed
          const isAllowed = ALLOWLIST_PATTERNS.some((pattern) => pattern.test(match![0]));
          if (!isAllowed) {
            matches.push(`Un-prefixed dark class "${token}" in: ${match[0]}`);
          }
        }
      }
    }

    expect(matches, `Found dark-only classes without dark: prefix in ${componentName}`).toEqual([]);
  });
});
