#!/usr/bin/env node
// Prints the next release version (highest v* tag + bump). Usage: node next-version.mjs [patch|minor|major]
import { execSync } from 'node:child_process';

const bump = (process.argv[2] || 'patch').toLowerCase();
if (!['patch', 'minor', 'major'].includes(bump)) {
  console.error(`Unknown bump "${bump}" (expected patch|minor|major)`);
  process.exit(1);
}

let tags = '';
try {
  tags = execSync('git tag --list "v*"', { encoding: 'utf8' });
} catch {
  tags = '';
}

let best = null;
for (const raw of tags.split(/\r?\n/)) {
  const m = /^v(\d+)\.(\d+)\.(\d+)$/.exec(raw.trim());
  if (!m) continue;
  const v = [Number(m[1]), Number(m[2]), Number(m[3])];
  if (
    !best ||
    v[0] > best[0] ||
    (v[0] === best[0] && (v[1] > best[1] || (v[1] === best[1] && v[2] > best[2])))
  ) {
    best = v;
  }
}

let [major, minor, patch] = best || [0, 0, 0];
if (bump === 'major') {
  major += 1;
  minor = 0;
  patch = 0;
} else if (bump === 'minor') {
  minor += 1;
  patch = 0;
} else {
  patch += 1;
}

console.log(`${major}.${minor}.${patch}`);
