export type PlatformType = 'web' | 'desktop' | 'android';
export type MediaMode = 'video' | 'audio';
export type MediaSource = 'youtube' | 'instagram' | 'facebook' | 'threads' | 'twitter' | 'soundcloud' | 'spotify' | 'direct' | 'unknown';
export type DownloadState = 'idle' | 'detecting' | 'resolving' | 'resolved' | 'downloading' | 'processing' | 'completed' | 'cancelled' | 'error';

export interface ResolvedMedia {
  success: true;
  platform: MediaSource;
  title: string;
  creator: string;
  thumbnail?: string | null;
  duration?: number | null;
  type: MediaMode | 'image';
  qualityLabel: string;
  sourceUrl: string;
  fallbackSourceUrls?: string[];
  selectionRequired?: boolean;
  matchOptions?: Array<{ sourceUrl: string; title: string; creator: string; duration?: number; score: number }>;
}

export interface DownloadRequest { url: string; mode: MediaMode; title?: string; source?: MediaSource; }
export interface DownloadJob { jobId: string; state: DownloadState; }
export interface DownloadProgress {
  jobId: string;
  state: DownloadState;
  percent?: number;
  downloadedBytes?: number;
  totalBytes?: number;
  speed?: number | string;
  eta?: number | string;
  filename?: string;
  filenames?: string[];
  errorCode?: string;
  errorMessage?: string;
}

export interface SourceCapability { video?: boolean; audio?: boolean; media?: boolean; smartMatch?: boolean; }
export interface PlatformCapabilities {
  platform: PlatformType;
  sources: Record<MediaSource, SourceCapability>;
}
export interface EngineStatus { available: boolean; initializing?: boolean; version: string; engineVersion?: string; ffmpegVersion?: string; aria2Available?: boolean; aria2Version?: string; updateAvailable?: boolean; error?: string; }
export interface ReleaseInfo { version: string; downloadUrl: string; windowsDownloadUrl?: string; androidDownloadUrl?: string; releaseUrl: string; changelogUrl: string; summary: string; updateAvailable: boolean; }
export interface DesktopSettings {
  autoUpdate: boolean;
  downloadDir?: string | null;
  defaultMode?: MediaMode;
  concurrentFragments?: number;
  maxHistoryItems?: number;
  onboardingCompleted?: boolean;
}
export interface DesktopUpdateInfo { currentVersion: string; latestVersion: string; updateAvailable: boolean; releaseUrl: string; downloadUrl: string | null; assetName: string | null; assetSize: number; sha256Digest: string | null; notes: string; }
export interface DesktopUpdateProgress { stage: string; downloadedBytes: number; totalBytes: number; percent: number; }

export type QueueEngine = 'direct' | 'ytdlp' | 'aria2';
export type QueueItemState = 'queued' | 'active' | 'paused' | 'verifying' | 'done' | 'error' | 'cancelled';
export interface QueueItem {
  id: string;
  url: string;
  title: string;
  mode: MediaMode;
  engine: QueueEngine;
  state: QueueItemState;
  percent?: number;
  downloadedBytes?: number;
  totalBytes?: number;
  speed?: string;
  eta?: string;
  filename?: string;
  errorMessage?: string;
  aria2GID?: string;
  createdAtMs: number;
  updatedAtMs: number;
}
export interface QueueStoreData {
  version: number;
  maxConcurrent: number;
  items: QueueItem[];
}
export interface QueueBatchResult {
  queue: QueueStoreData;
  added: number;
  rejected: string[];
}
export interface Aria2Status {
  available: boolean;
  version?: string;
  running: boolean;
  binaryPath?: string;
  message?: string;
}
