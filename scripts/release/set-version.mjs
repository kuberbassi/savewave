#!/usr/bin/env node
// Stamps one version into every version file. Usage: node set-version.mjs <X.Y.Z>
import { readFileSync, writeFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const version = process.argv[2];
const m = /^(\d+)\.(\d+)\.(\d+)$/.exec(version || '');
if (!m) {
  console.error('Usage: node set-version.mjs <X.Y.Z>');
  process.exit(1);
}
const [major, minor, patch] = [Number(m[1]), Number(m[2]), Number(m[3])];
// Matches the historic scheme (2.0.4 -> 2000400) so codes stay monotonic.
if (minor > 99 || patch > 99) {
  throw new Error('minor/patch must be < 100 for monotonic Android versionCode');
}
const versionCode = major * 1_000_000 + minor * 10_000 + patch * 100;
const root = join(dirname(fileURLToPath(import.meta.url)), '..', '..');
const REPO = 'https://github.com/kuberbassi/savewave';

function edit(rel, fn) {
  const file = join(root, rel);
  const before = readFileSync(file, 'utf8');
  const after = fn(before);
  if (after === before && !before.includes(version)) {
    throw new Error(`No version found to stamp in ${rel}`);
  }
  if (after !== before) writeFileSync(file, after);
  console.log(`stamped ${rel}`);
}

function sub(text, re, replacement, label) {
  if (!re.test(text)) throw new Error(`Pattern not found: ${label}`);
  return text.replace(re, replacement);
}

// package.json (top-level "version" only)
edit('package.json', (t) => sub(t, /("version"\s*:\s*")[^"]+(")/, `$1${version}$2`, 'package.json'));

// package-lock.json (root + packages[""])
edit('package-lock.json', (t) => {
  const json = JSON.parse(t);
  json.version = version;
  if (json.packages && json.packages['']) json.packages[''].version = version;
  const eol = t.includes('\r\n') ? '\r\n' : '\n';
  return JSON.stringify(json, null, 2).replace(/\n/g, eol) + (t.endsWith('\n') ? eol : '');
});

// Cargo workspace + desktop crate
edit('Cargo.toml', (t) => sub(t, /(\[workspace\.package\][^\[]*?\nversion\s*=\s*")[^"]+(")/, `$1${version}$2`, 'Cargo.toml'));
edit('src-tauri/Cargo.toml', (t) => sub(t, /(\[package\][^\[]*?\nversion\s*=\s*")[^"]+(")/, `$1${version}$2`, 'src-tauri/Cargo.toml'));
edit('Cargo.lock', (t) => {
  let out = t;
  for (const name of ['savewave-core', 'savewave-android-jni', 'savewave-desktop']) {
    out = sub(out, new RegExp(`(name = "${name}"\\r?\\nversion = ")[^"]+(")`), `$1${version}$2`, `Cargo.lock ${name}`);
  }
  return out;
});
edit('crates/savewave-core/src/lib.rs', (t) => sub(t, /(pub const APP_VERSION: &str = ")[^"]+(")/, `$1${version}$2`, 'APP_VERSION'));
edit('src-tauri/tauri.conf.json', (t) => sub(t, /("version"\s*:\s*")[^"]+(")/, `$1${version}$2`, 'tauri.conf.json'));

// Android
edit('android/app/build.gradle', (t) => {
  let out = sub(t, /(versionCode\s+)\d+/, `$1${versionCode}`, 'versionCode');
  out = sub(out, /(versionName\s+")[^"]+(")/, `$1${version}$2`, 'versionName');
  return out;
});
edit('android/app/src/main/java/com/kuberbassi/savewave/ui/SavewaveApp.kt', (t) =>
  sub(t, /(private const val APP_VERSION = ")[^"]+(")/, `$1${version}$2`, 'SavewaveApp APP_VERSION'));

// Web
edit('public/config.js', (t) => sub(t, /(version:\s*')[^']+(')/, `$1${version}$2`, 'config.js'));
edit('public/client-version.json', (t) => {
  const json = JSON.parse(t);
  const tag = `v${version}`;
  json.version = version;
  json.downloadUrl = `${REPO}/releases/tag/${tag}`;
  json.windowsDownloadUrl = `${REPO}/releases/download/${tag}/Savewave-${version}-windows-x64-setup.exe`;
  json.androidDownloadUrl = `${REPO}/releases/download/${tag}/Savewave-${version}-android-universal.apk`;
  json.releaseUrl = `${REPO}/releases/tag/${tag}`;
  json.changelogUrl = `${REPO}/releases/tag/${tag}`;
  const eol = t.includes('\r\n') ? '\r\n' : '\n';
  return JSON.stringify(json, null, 2).replace(/\n/g, eol) + eol;
});

console.log(`Version set to ${version} (android versionCode ${versionCode})`);
