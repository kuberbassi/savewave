import type { MediaEngine } from './types';
import type { Aria2Status, DesktopSettings, DesktopUpdateInfo, DownloadRequest, MediaMode, QueueBatchResult, QueueStoreData } from '../media/types';
import { isUnavailableSource, detectSource } from '../sources/detectSource';
import { MediaEngineError } from '../media/errors';
import {
  parseCapabilities,
  parseDownloadJob,
  parseDownloadProgress,
  parseDownloadRequest,
  parseEngineStatus,
  parseReleaseInfo,
  parseResolvedMedia,
} from '../media/contracts';

type TauriInvoke = <T>(cmd: string, args?: Record<string, unknown>) => Promise<T>;
type TauriUnlisten = () => void;
type TauriListen = <T>(event: string, handler: (ev: { payload: T }) => void) => Promise<TauriUnlisten>;

declare global {
  interface Window {
    __TAURI__?: {
      core?: {
        invoke?: TauriInvoke;
      };
      event?: {
        listen?: TauriListen;
      };
    };
  }
}

export function hasTauriRuntime(): boolean {
  return typeof window !== 'undefined' && typeof window.__TAURI__?.core?.invoke === 'function';
}

function invokeTauri<T>(cmd: string, args?: Record<string, unknown>): Promise<T> {
  const invoke = window.__TAURI__?.core?.invoke;
  if (!invoke) throw new Error('TAURI_BRIDGE_UNAVAILABLE');
  return invoke<T>(cmd, args);
}

function rethrowTauriError(err: unknown): never {
  const raw = typeof err === 'string' ? err : err instanceof Error ? err.message : String(err);
  const sep = raw.indexOf(':');
  if (sep > 0) {
    const code = raw.slice(0, sep).trim();
    const msg = raw.slice(sep + 1).trim();
    if (/^[A-Z0-9_]+$/.test(code)) {
      throw new MediaEngineError(code as never, msg || undefined);
    }
  }
  throw err instanceof Error ? err : new Error(raw);
}

export class TauriMediaEngine implements MediaEngine {
  getPlatform() {
    return 'desktop' as const;
  }
  async getCapabilities() {
    return parseCapabilities(await invokeTauri('get_capabilities'));
  }
  async getEngineStatus() {
    return parseEngineStatus(await invokeTauri('get_engine_status'));
  }
  async updateYtDlp(): Promise<string> {
    return invokeTauri<string>('update_ytdlp');
  }
  async getReleaseInfo() {
    return parseReleaseInfo(await invokeTauri('get_release_info'));
  }
  async resolveMedia(url: string, mode: MediaMode = 'video') {
    if (isUnavailableSource(detectSource(url), url)) {
      throw new MediaEngineError('UNSUPPORTED_SOURCE');
    }
    try {
      return parseResolvedMedia(await invokeTauri('resolve_media', { url, mode }));
    } catch (err) {
      rethrowTauriError(err);
    }
  }
  async downloadMedia(request: DownloadRequest) {
    const input = parseDownloadRequest(request);
    if (isUnavailableSource(detectSource(input.url), input.url)) {
      throw new MediaEngineError('UNSUPPORTED_SOURCE');
    }
    try {
      return parseDownloadJob(await invokeTauri('download_media', { request: input }));
    } catch (err) {
      rethrowTauriError(err);
    }
  }
  async cancelDownload(jobId: string) {
    await invokeTauri('cancel_download', { jobId });
  }
  async getDownloadProgress(jobId: string) {
    return parseDownloadProgress(await invokeTauri('get_download_progress', { jobId }));
  }
  async authenticateInstagram(): Promise<boolean> {
    return Boolean(await invokeTauri('authenticate_instagram'));
  }
  async authenticateSite(site: string): Promise<boolean> {
    return Boolean(await invokeTauri('authenticate_site', { site }));
  }
  async openDownloadsFolder(): Promise<void> {
    await invokeTauri('open_downloads_folder');
  }
  async installWindowsUpdate(): Promise<boolean> {
    return Boolean(await invokeTauri('install_windows_update'));
  }
  async getAppVersion(): Promise<string> {
    return invokeTauri<string>('get_app_version');
  }
  async getSettings(): Promise<DesktopSettings> {
    return invokeTauri<DesktopSettings>('get_settings');
  }
  async saveSettings(next: DesktopSettings): Promise<DesktopSettings> {
    return invokeTauri<DesktopSettings>('save_settings', { next });
  }
  async getCachedUpdate(): Promise<DesktopUpdateInfo | null> {
    return invokeTauri<DesktopUpdateInfo | null>('get_cached_update');
  }
  async checkForUpdate(): Promise<DesktopUpdateInfo> {
    return invokeTauri<DesktopUpdateInfo>('check_for_update');
  }
  async downloadAndInstallUpdate(info: DesktopUpdateInfo): Promise<void> {
    await invokeTauri('download_and_install_update', { info });
  }
  async listenEvent<T>(eventName: string, handler: (payload: T) => void): Promise<TauriUnlisten> {
    const listen = window.__TAURI__?.event?.listen;
    if (!listen) return () => {};
    return listen<T>(eventName, (ev) => handler(ev.payload));
  }
  async queueList(): Promise<QueueStoreData> {
    return invokeTauri<QueueStoreData>('queue_list');
  }
  async queueAddBatch(rawUrls: string, mode: MediaMode = 'video'): Promise<QueueBatchResult> {
    return invokeTauri<QueueBatchResult>('queue_add_batch', { rawUrls, mode });
  }
  async queuePause(id: string): Promise<QueueStoreData> {
    return invokeTauri<QueueStoreData>('queue_pause', { id });
  }
  async queueResume(id: string): Promise<QueueStoreData> {
    return invokeTauri<QueueStoreData>('queue_resume', { id });
  }
  async queueRetry(id: string): Promise<QueueStoreData> {
    return invokeTauri<QueueStoreData>('queue_retry', { id });
  }
  async queueRemove(id: string): Promise<QueueStoreData> {
    return invokeTauri<QueueStoreData>('queue_remove', { id });
  }
  async queueClearCompleted(): Promise<QueueStoreData> {
    return invokeTauri<QueueStoreData>('queue_clear_completed');
  }
  async queueGetAria2Status(): Promise<Aria2Status> {
    return invokeTauri<Aria2Status>('queue_get_aria2_status');
  }
  async queueScanPageLinks(url: string): Promise<string[]> {
    return invokeTauri<string[]>('queue_scan_page_links', { url });
  }
}
