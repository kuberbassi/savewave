import type { MediaSource } from '../media/types';
const directExtensions = /\.(mp4|webm|mp3|m4a|aac|ogg|wav|flac|jpg|jpeg|png|webp|m3u8|mpd)(?:$|[?#])/i;
const streamManifestExtensions = /\.(m3u8|mpd)(?:$|[?#])/i;
const isDomain = (host: string, domain: string) => host === domain || host.endsWith(`.${domain}`);
export function isStreamManifestUrl(value: string): boolean {
  const url = normalizeUrl(value);
  return url ? streamManifestExtensions.test(url.pathname) : false;
}
export function isMagnetUrl(value: string): boolean {
  const trimmed = String(value || '').trim();
  if (!trimmed || trimmed.length > 4096) return false;
  const lower = trimmed.toLowerCase();
  return lower.startsWith('magnet:?') && (lower.includes('xt=urn:btih:') || lower.includes('xt=urn:btmh:'));
}
export function isTorrentUrl(value: string): boolean {
  const url = normalizeUrl(value);
  return url ? url.pathname.toLowerCase().endsWith('.torrent') : false;
}
export function isAria2Link(value: string): boolean {
  return isMagnetUrl(value) || isTorrentUrl(value);
}
export function normalizeUrl(value: string): URL | null {
  try { const parsed = new URL(String(value || '').trim()); return ['http:', 'https:'].includes(parsed.protocol) ? parsed : null; } catch { return null; }
}
export function canonicalMediaUrl(value: string): string {
  const url = normalizeUrl(value);
  if (!url || !isDomain(url.hostname.toLowerCase(), 'youtube.com')) return value;
  const short = /^\/shorts\/([A-Za-z0-9_-]{11})\/?$/.exec(url.pathname);
  return short ? `https://www.youtube.com/watch?v=${short[1]}` : value;
}
export function detectSource(value: string): MediaSource {
  const url = normalizeUrl(value); if (!url) return 'unknown';
  const host = url.hostname.toLowerCase().replace(/^www\./, '');
  if (host === 'youtu.be' || isDomain(host, 'youtube.com')) return 'youtube';
  if (isDomain(host, 'instagram.com')) return 'instagram';
  if (isDomain(host, 'facebook.com') || host === 'fb.watch') return 'facebook';
  if (isDomain(host, 'threads.net')) return 'threads';
  if (isDomain(host, 'twitter.com') || host === 'x.com') return 'twitter';
  if (isDomain(host, 'soundcloud.com')) return 'soundcloud';
  if (host === 'open.spotify.com' || host === 'spotify.link' || host === 'spoti.fi') return 'spotify';
  return directExtensions.test(url.pathname) ? 'direct' : 'unknown';
}

export function isSupportedInstagramReelUrl(value: string): boolean {
  const url = normalizeUrl(value);
  if (!url) return false;
  const host = url.hostname.toLowerCase();
  return isDomain(host, 'instagram.com') && /^\/reels?\/[A-Za-z0-9_-]{5,}\/?$/.test(url.pathname);
}

export function isUnavailableSource(source: MediaSource, url?: string): boolean {
  if (source === 'instagram') return !url || !isSupportedInstagramReelUrl(url);
  return source === 'facebook' || source === 'twitter';
}
