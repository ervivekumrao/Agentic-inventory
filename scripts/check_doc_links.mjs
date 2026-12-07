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

// Link checker: verifies relative links in documentation and prevents absolute file:/// links.
// Usage: node scripts/check_doc_links.mjs
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '..');

function listMarkdownFiles(dir, out = []) {
  if (!fs.existsSync(dir)) return out;
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    if (entry.name.startsWith('.') || ['node_modules', 'build', 'target', 'coverage'].includes(entry.name)) continue;
    const fullPath = path.join(dir, entry.name);
    if (entry.isDirectory()) listMarkdownFiles(fullPath, out);
    else if (entry.name.endsWith('.md')) out.push(fullPath);
  }
  return out;
}

const files = [
  ...(fs.existsSync(path.join(ROOT, 'README.md')) ? [path.join(ROOT, 'README.md')] : []),
  ...listMarkdownFiles(path.join(ROOT, 'docs')),
];

const errors = [];
const rel = (f) => path.relative(ROOT, f).replace(/\\/g, '/');

const linkRegex = /\[([^\]]+)\]\(([^)]+)\)/g;

files.forEach((file) => {
  const content = fs.readFileSync(file, 'utf-8');
  const lines = content.split(/\r?\n/);

  lines.forEach((line, lineIdx) => {
    let match;
    while ((match = linkRegex.exec(line)) !== null) {
      const target = match[2].trim();

      if (target.startsWith('file://')) {
        errors.push(`${rel(file)}:${lineIdx + 1}: Absolute file link found: "${target}" (use relative paths)`);
        continue;
      }

      if (target.startsWith('http://') || target.startsWith('https://') || target.startsWith('#') || target.startsWith('mailto:')) {
        continue;
      }

      // Remove anchor fragments
      const cleanPath = target.split('#')[0];
      if (!cleanPath) continue; // internal anchor link like (#heading)

      const resolved = path.resolve(path.dirname(file), cleanPath);
      if (!fs.existsSync(resolved)) {
        errors.push(`${rel(file)}:${lineIdx + 1}: Broken relative link "${target}" -> "${rel(resolved)}"`);
      }
    }
  });
});

if (errors.length > 0) {
  console.error('ERROR: Documentation link violations found:');
  errors.forEach((e) => console.error(` - ${e}`));
  process.exit(1);
} else {
  console.log(`SUCCESS: Checked ${files.length} markdown files, all relative links are valid.`);
}
