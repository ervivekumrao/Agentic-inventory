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

function getSourceFiles(dir: string): string[] {
  const entries = fs.readdirSync(dir, { withFileTypes: true });
  let files: string[] = [];

  for (const entry of entries) {
    const fullPath = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      files = files.concat(getSourceFiles(fullPath));
    } else if (
      (entry.name.endsWith('.ts') || entry.name.endsWith('.tsx')) &&
      !entry.name.endsWith('.test.ts') &&
      !entry.name.endsWith('.test.tsx') &&
      !entry.name.endsWith('defaults.ts')
    ) {
      files.push(fullPath);
    }
  }

  return files;
}

describe('Branding Guard Test', () => {
  it('verifies no hardcoded brand strings remain in web-ui/src', () => {
    const srcDir = path.resolve(__dirname, '..');
    const sourceFiles = getSourceFiles(srcDir);

    const forbiddenStrings = [
      'Agentic Inventory',
      'Smart Inventory',
      '@smartinventory.com',
    ];

    const violations: { file: string; line: number; text: string }[] = [];

    for (const filePath of sourceFiles) {
      const content = fs.readFileSync(filePath, 'utf-8');
      const lines = content.split('\n');

      lines.forEach((line, index) => {
        for (const forbidden of forbiddenStrings) {
          if (line.includes(forbidden)) {
            violations.push({
              file: path.relative(srcDir, filePath),
              line: index + 1,
              text: line.trim(),
            });
          }
        }
      });
    }

    if (violations.length > 0) {
      const violationSummary = violations
        .map((v) => `  ${v.file}:${v.line} -> "${v.text}"`)
        .join('\n');
      expect.fail(`Found hardcoded brand literals in web-ui/src:\n${violationSummary}`);
    }
  });
});
