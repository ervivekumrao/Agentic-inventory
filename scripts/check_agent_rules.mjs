/*
 * Copyright (c) 2026 Vivek Umrao.
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
 */

// Agent rule files must be identical, so every agent tool reads the same rules.
// Usage: node scripts/check_agent_rules.mjs
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const FILES = ['AGENTS.md', '.gemini/rules.md', '.antigravity/rules.md'];
const REQUIRED = [
  'Podman', 'CONTAINER_ENGINE=docker', './scripts/setup.sh',
  'git commit', 'git push', 'NO prefixes',
];

const errors = [];
const contents = {};
for (const f of FILES) {
  const p = path.join(ROOT, f);
  if (!fs.existsSync(p)) { errors.push(`${f} is missing`); continue; }
  contents[f] = fs.readFileSync(p, 'utf-8').replace(/\r\n/g, '\n');
}
const first = Object.keys(contents)[0];
for (const f of Object.keys(contents)) {
  if (contents[f] !== contents[first]) errors.push(`${f} differs from ${first}; keep all rule files identical`);
  for (const needle of REQUIRED) {
    if (!contents[f].includes(needle)) errors.push(`${f} must mention "${needle}"`);
  }
}
const gem = path.join(ROOT, 'GEMINI.md');
if (!fs.existsSync(gem)) errors.push('GEMINI.md is missing (it must import AGENTS.md)');
else if (!fs.readFileSync(gem, 'utf-8').includes('@AGENTS.md')) errors.push('GEMINI.md must contain the line "@AGENTS.md"');

if (errors.length) {
  console.error('ERROR: agent rule files are inconsistent:');
  errors.forEach((e) => console.error(` - ${e}`));
  process.exit(1);
}
console.log('SUCCESS: agent rule files are identical and contain the required rules.');
