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

// Diagram label lint: prevents Mermaid text from being clipped inside boxes.
// Usage: node scripts/check_diagrams.mjs
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const MAX_LINE = 22;        // characters per <br/> segment in a node label
const MAX_UPPER_LINE = 16;  // upper-case text is wider, so it gets a smaller limit
const MAX_EDGE_WORDS = 3;
const MAX_NODE_LINES = 4;
const MAX_NODES = 12;

function listFiles(dir, exts, out = []) {
  if (!fs.existsSync(dir)) return out;
  for (const e of fs.readdirSync(dir, { withFileTypes: true })) {
    if (e.name.startsWith('.') || ['node_modules', 'build', 'target', 'coverage'].includes(e.name)) continue;
    const p = path.join(dir, e.name);
    if (e.isDirectory()) listFiles(p, exts, out);
    else if (exts.some((x) => e.name.endsWith(x))) out.push(p);
  }
  return out;
}

// returns [{file, startLine, text}]
function extractDiagrams(file) {
  const raw = fs.readFileSync(file, 'utf-8').split(/\r?\n/);
  if (file.endsWith('.mmd')) return [{ file, startLine: 1, lines: raw }];
  const blocks = [];
  let cur = null;
  raw.forEach((line, i) => {
    if (!cur && /^\s*```mermaid\s*$/.test(line)) cur = { file, startLine: i + 2, lines: [] };
    else if (cur && /^\s*```\s*$/.test(line)) { blocks.push(cur); cur = null; }
    else if (cur) cur.lines.push(line);
  });
  return blocks;
}

const errors = [];
const rel = (f) => path.relative(ROOT, f).replace(/\\/g, '/');
const err = (d, idx, msg) => errors.push(`${rel(d.file)}:${d.startLine + idx}: ${msg}`);

function checkSegment(d, idx, seg, kind) {
  const letters = seg.replace(/[^A-Za-z]/g, '');
  const upper = letters.replace(/[^A-Z]/g, '');
  const isUpper = letters.length >= 6 && upper.length / letters.length >= 0.6;
  const limit = isUpper ? MAX_UPPER_LINE : MAX_LINE;
  if (seg.length > limit) err(d, idx, `${kind} line "${seg}" is ${seg.length} chars (max ${limit}); break it with <br/>`);
}

for (const file of [
  ...listFiles(path.join(ROOT, 'docs'), ['.md', '.mmd']),
  ...(fs.existsSync(path.join(ROOT, 'README.md')) ? [path.join(ROOT, 'README.md')] : []),
]) {
  for (const d of extractDiagrams(file)) {
    const first = d.lines.find((l) => l.trim() && !l.trim().startsWith('%%')) || '';
    if (!/^\s*(flowchart|graph)\b/.test(first)) continue; // sequence and state diagrams are not boxed text
    const nodeIds = new Set();
    d.lines.forEach((line, idx) => {
      const t = line.trim();
      if (!t || t.startsWith('%%') || /^(classDef|style|class|linkStyle)\b/.test(t)) return;
      if (/%%\{\s*init/.test(t)) err(d, idx, 'no %%{init}%% blocks (diagram rule 1)');
      // edge labels: -->|"text"|
      for (const m of t.matchAll(/\|\s*"([^"]*)"\s*\|/g)) {
        const label = m[1];
        if (/&/.test(label)) err(d, idx, `edge label "${label}" contains "&" or an entity; write "and"`);
        if (/[,()]/.test(label)) err(d, idx, `edge label "${label}" has a comma or parenthesis (rule 6)`);
        const words = label.replace(/<br\/?>/g, ' ').trim().split(/\s+/).length;
        if (words > MAX_EDGE_WORDS) err(d, idx, `edge label "${label}" has ${words} words (max ${MAX_EDGE_WORDS}); move detail into a table`);
        label.split(/<br\/?>/).forEach((s) => checkSegment(d, idx, s, 'edge label'));
      }
      const noEdge = t.replace(/\|\s*"[^"]*"\s*\|/g, '|');
      // node and subgraph labels
      for (const m of noEdge.matchAll(/"([^"]*)"/g)) {
        const label = m[1];
        if (/&/.test(label)) err(d, idx, `label "${label}" contains "&" or an entity (&amp; clips); write "and"`);
        const segs = label.split(/<br\/?>/);
        if (segs.length > MAX_NODE_LINES) err(d, idx, `label "${label}" has ${segs.length} lines (max ${MAX_NODE_LINES})`);
        segs.forEach((s) => checkSegment(d, idx, s, 'node'));
      }
      if (!/^subgraph\b/.test(t)) {
        for (const m of noEdge.matchAll(/(?:^|[\s>-])([A-Za-z][A-Za-z0-9_]*)\s*(?:\[\[|\(\[|\[\(|\[|\{|\(\()\s*"/g)) nodeIds.add(m[1]);
      }
    });
    if (nodeIds.size > MAX_NODES) errors.push(`${rel(d.file)}:${d.startLine}: diagram has ${nodeIds.size} nodes (max ${MAX_NODES}); split it`);
  }
}

if (errors.length) {
  console.error('ERROR: Mermaid labels that can be clipped or violate the diagram rules:');
  errors.forEach((e) => console.error(` - ${e}`));
  process.exit(1);
}
console.log('SUCCESS: all flowchart labels are within the diagram rules.');
