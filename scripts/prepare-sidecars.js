'use strict';
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const { spawnSync } = require('child_process');

const triples = {
  'win32-x64': 'x86_64-pc-windows-msvc', 'win32-arm64': 'aarch64-pc-windows-msvc',
  'darwin-x64': 'x86_64-apple-darwin', 'darwin-arm64': 'aarch64-apple-darwin',
  'linux-x64': 'x86_64-unknown-linux-gnu', 'linux-arm64': 'aarch64-unknown-linux-gnu'
};
const target = triples[`${process.platform}-${process.arch}`];
if (!target) throw new Error(`Unsupported desktop sidecar target: ${process.platform}-${process.arch}`);

const directory = path.join(process.cwd(), 'assets', 'binaries');
fs.mkdirSync(directory, { recursive: true });
const extension = process.platform === 'win32' ? '.exe' : '';
const ytDlp = require('yt-dlp-exec/src/constants').YOUTUBE_DL_PATH;
const ffmpeg = require('ffmpeg-static');
if (!ytDlp || !fs.existsSync(ytDlp)) throw new Error('Managed yt-dlp binary is unavailable. Run npm install.');
if (!ffmpeg || !fs.existsSync(ffmpeg)) throw new Error('Managed FFmpeg binary is unavailable. Run npm install.');

const ytDlpVersion = process.env.SAVEWAVE_YTDLP_VERSION || '2026.12.06';
const update = spawnSync(ytDlp, ['--update-to', `stable@${ytDlpVersion}`], { encoding: 'utf8' });
if (update.status !== 0) {
  throw new Error(`Could not prepare yt-dlp ${ytDlpVersion}: ${(update.stderr || update.stdout || '').trim()}`);
}
const installedVersion = spawnSync(ytDlp, ['--version'], { encoding: 'utf8' });
if (installedVersion.status !== 0 || installedVersion.stdout.trim() !== ytDlpVersion) {
  throw new Error(`Expected yt-dlp ${ytDlpVersion}, received ${installedVersion.stdout.trim() || 'unknown'}`);
}
console.log(`Verified yt-dlp ${ytDlpVersion}`);

const tauriBinDir = path.join(process.cwd(), 'src-tauri', 'binaries');
fs.mkdirSync(tauriBinDir, { recursive: true });
for (const [name, source] of [['yt-dlp', ytDlp], ['ffmpeg', ffmpeg]]) {
  const filename = `${name}-${target}${extension}`;
  const destination = path.join(directory, filename);
  fs.copyFileSync(source, destination);
  const tauriDest = path.join(tauriBinDir, filename);
  fs.copyFileSync(source, tauriDest);
  if (process.platform !== 'win32') {
    fs.chmodSync(destination, 0o755);
    fs.chmodSync(tauriDest, 0o755);
  }
  console.log(`Prepared ${filename}`);
}

// Bundle verified aria2c on Windows x64 so magnet/torrent links work out of the box.
const ARIA2_VERSION = '1.37.0';
const ARIA2_WIN_X64_URL = `https://github.com/aria2/aria2/releases/download/release-${ARIA2_VERSION}/aria2-${ARIA2_VERSION}-win-64bit-build1.zip`;
const ARIA2_WIN_X64_ZIP_SHA256 = '67d015301eef0b612191212d564c5bb0a14b5b9c4796b76454276a4d28d9b288';
const ARIA2_WIN_X64_EXE_SHA256 = 'be2099c214f63a3cb4954b09a0becd6e2e34660b886d4c898d260febfe9d70c2';

function sha256File(filePath) {
  return crypto.createHash('sha256').update(fs.readFileSync(filePath)).digest('hex');
}

function ensureAria2WindowsX64() {
  if (process.platform !== 'win32' || process.arch !== 'x64') return;
  const filename = `aria2c-${target}${extension}`;
  const destination = path.join(directory, filename);
  const tauriDest = path.join(tauriBinDir, filename);

  if (fs.existsSync(tauriDest) && sha256File(tauriDest) === ARIA2_WIN_X64_EXE_SHA256) {
    if (!fs.existsSync(destination) || sha256File(destination) !== ARIA2_WIN_X64_EXE_SHA256) {
      fs.copyFileSync(tauriDest, destination);
    }
    console.log(`Verified cached ${filename} (${ARIA2_VERSION})`);
    return;
  }

  const tmpZip = path.join(directory, `aria2-${ARIA2_VERSION}.zip`);
  const tmpDir = path.join(directory, `aria2-${ARIA2_VERSION}-extract`);
  fs.rmSync(tmpDir, { recursive: true, force: true });

  const psDownload = [
    "$ErrorActionPreference = 'Stop'",
    `Invoke-WebRequest -Uri '${ARIA2_WIN_X64_URL}' -OutFile '${tmpZip.replace(/'/g, "''")}' -UseBasicParsing`,
  ].join('; ');
  const dl = spawnSync('powershell', ['-NoProfile', '-Command', psDownload], { encoding: 'utf8' });
  if (dl.status !== 0) {
    throw new Error(`Could not download aria2 ${ARIA2_VERSION}: ${(dl.stderr || dl.stdout || '').trim()}`);
  }
  const actualZipHash = sha256File(tmpZip);
  if (actualZipHash !== ARIA2_WIN_X64_ZIP_SHA256) {
    fs.rmSync(tmpZip, { force: true });
    throw new Error(`aria2 zip SHA-256 mismatch: expected ${ARIA2_WIN_X64_ZIP_SHA256}, got ${actualZipHash}`);
  }
  const psExtract = [
    "$ErrorActionPreference = 'Stop'",
    'Add-Type -AssemblyName System.IO.Compression.FileSystem',
    `[IO.Compression.ZipFile]::ExtractToDirectory('${tmpZip.replace(/'/g, "''")}', '${tmpDir.replace(/'/g, "''")}')`,
  ].join('; ');
  const ex = spawnSync('powershell', ['-NoProfile', '-Command', psExtract], { encoding: 'utf8' });
  if (ex.status !== 0) {
    fs.rmSync(tmpZip, { force: true });
    fs.rmSync(tmpDir, { recursive: true, force: true });
    throw new Error(`Could not extract aria2 ${ARIA2_VERSION}: ${(ex.stderr || ex.stdout || '').trim()}`);
  }
  const extractedExe = path.join(tmpDir, `aria2-${ARIA2_VERSION}-win-64bit-build1`, 'aria2c.exe');
  if (!fs.existsSync(extractedExe)) {
    throw new Error(`aria2c.exe missing inside downloaded archive.`);
  }
  const actualExeHash = sha256File(extractedExe);
  if (actualExeHash !== ARIA2_WIN_X64_EXE_SHA256) {
    fs.rmSync(tmpZip, { force: true });
    fs.rmSync(tmpDir, { recursive: true, force: true });
    throw new Error(`aria2c.exe SHA-256 mismatch: expected ${ARIA2_WIN_X64_EXE_SHA256}, got ${actualExeHash}`);
  }
  fs.copyFileSync(extractedExe, destination);
  fs.copyFileSync(extractedExe, tauriDest);
  fs.rmSync(tmpZip, { force: true });
  fs.rmSync(tmpDir, { recursive: true, force: true });
  console.log(`Prepared verified ${filename} (${ARIA2_VERSION})`);
}

ensureAria2WindowsX64();
