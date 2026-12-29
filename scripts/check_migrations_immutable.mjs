/*
 * Copyright (c) 2026 Vivek Umrao.
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
 */

// Flyway migrations are immutable once released: a changed file breaks every existing database.
// This guard compares every migration with a committed lock file.
//   node scripts/check_migrations_immutable.mjs            check (CI)
//   node scripts/check_migrations_immutable.mjs --update   append NEW files to the lock (never edits old entries)
import fs from 'fs';
import path from 'path';
import crypto from 'crypto';
import { fileURLToPath } from 'url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const MIG_DIR = path.join(ROOT, 'inventory-service/src/main/resources/db/migration');
const LOCK = path.join(ROOT, 'inventory-service/db-migration-checksums.sha256');
const update = process.argv.includes('--update');
const PARITY_FROM = 8; // V2 to V7 exist only for PostgreSQL (legacy); every vendor shares V8 and later

const sha = (file) =>
  crypto.createHash('sha256').update(fs.readFileSync(file, 'utf-8').replace(/\r\n/g, '\n')).digest('hex');

const current = new Map(); // "vendor/V1__x.sql" -> hash
const versions = new Map(); // vendor -> Set of version numbers
for (const vendor of fs.readdirSync(MIG_DIR, { withFileTypes: true }).filter((d) => d.isDirectory())) {
  const set = new Set();
  for (const f of fs.readdirSync(path.join(MIG_DIR, vendor.name)).filter((n) => /^V\d+__.+\.sql$/.test(n)).sort()) {
    current.set(`${vendor.name}/${f}`, sha(path.join(MIG_DIR, vendor.name, f)));
    set.add(Number(f.match(/^V(\d+)__/)[1]));
  }
  versions.set(vendor.name, set);
}

const locked = new Map();
if (fs.existsSync(LOCK)) {
  for (const line of fs.readFileSync(LOCK, 'utf-8').split('\n')) {
    const m = line.match(/^([0-9a-f]{64})  (.+)$/);
    if (m) locked.set(m[2], m[1]);
  }
}

const errors = [];
for (const [name, hash] of current) {
  if (locked.has(name) && locked.get(name) !== hash) errors.push(`CHANGED: ${name} (released migrations are immutable; add a new version instead)`);
}
for (const name of locked.keys()) if (!current.has(name)) errors.push(`REMOVED: ${name}`);

// every vendor must have the same set of versions
const all = new Set([...versions.values()].flatMap((s) => [...s]).filter((v) => v >= PARITY_FROM));
for (const [vendor, set] of versions) {
  const missing = [...all].filter((v) => !set.has(v)).sort((a, b) => a - b);
  if (missing.length) errors.push(`PARITY: ${vendor} is missing version(s) ${missing.map((v) => 'V' + v).join(', ')}`);
}

const fresh = [...current.keys()].filter((n) => !locked.has(n));
if (update) {
  if (errors.length) { console.error('Refusing to update the lock while errors exist:\n - ' + errors.join('\n - ')); process.exit(1); }
  const lines = [...locked].map(([n, h]) => `${h}  ${n}`);
  for (const n of fresh) lines.push(`${current.get(n)}  ${n}`);
  fs.writeFileSync(LOCK, lines.sort((a, b) => a.slice(66).localeCompare(b.slice(66))).join('\n') + '\n');
  console.log(`Lock updated: ${fresh.length} new file(s) added, ${locked.size} existing entries untouched.`);
  process.exit(0);
}
for (const n of fresh) errors.push(`NEW: ${n} is not in the lock file; review it, then run: node scripts/check_migrations_immutable.mjs --update`);

if (errors.length) {
  console.error('ERROR: migration guard failed:');
  errors.slice(0, 12).forEach((e) => console.error(` - ${e}`));
  if (errors.length > 12) console.error(` ... and ${errors.length - 12} more`);
  process.exit(1);
}
console.log(`SUCCESS: ${current.size} migrations match the lock; all vendors have the same versions.`);
