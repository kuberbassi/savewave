const {
  useState,
  useEffect,
  useRef
} = React;
const HISTORY_STORAGE_LIMIT = 50;
const HISTORY_PAGE_SIZE = 8;
const RESOLVE_TIMEOUT_MS = 30000;
const {
  releasesUrl: APP_INSTALL_URL
} = window.SavewaveConfig;

// Custom Brutalist Dialogue Modal Component
const BrutalistModal = ({
  isOpen,
  title,
  message,
  onClose,
  primaryAction,
  secondaryAction
}) => {
  const dialogRef = useRef(null);
  useEffect(() => {
    if (!isOpen) return;
    const previousFocus = document.activeElement;
    const dialog = dialogRef.current;
    dialog?.querySelector('button')?.focus();
    const trapFocus = event => {
      if (event.key !== 'Tab') return;
      const buttons = [...dialog.querySelectorAll('button:not(:disabled)')];
      if (!buttons.length) return;
      const first = buttons[0];
      const last = buttons[buttons.length - 1];
      if (event.shiftKey && document.activeElement === first) {
        event.preventDefault();
        last.focus();
      } else if (!event.shiftKey && document.activeElement === last) {
        event.preventDefault();
        first.focus();
      }
    };
    dialog?.addEventListener('keydown', trapFocus);
    return () => {
      dialog?.removeEventListener('keydown', trapFocus);
      previousFocus?.focus?.();
    };
  }, [isOpen]);
  if (!isOpen) return null;
  return /*#__PURE__*/React.createElement("div", {
    className: "fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/80 backdrop-blur-sm",
    role: "presentation"
  }, /*#__PURE__*/React.createElement("div", {
    ref: dialogRef,
    className: "paper-dark-texture border-2 border-[#e03d27] p-6 max-w-md w-full shadow-2xl btn-chamfer animate-in fade-in zoom-in-95 duration-200",
    role: "alertdialog",
    "aria-modal": "true",
    "aria-labelledby": "notice-title",
    "aria-describedby": "notice-message"
  }, /*#__PURE__*/React.createElement("div", {
    className: "flex items-center gap-2 mb-3"
  }, /*#__PURE__*/React.createElement("span", {
    className: "w-2.5 h-2.5 bg-[#e03d27] rounded-full animate-pulse"
  }), /*#__PURE__*/React.createElement("span", {
    id: "notice-title",
    className: "font-mono text-xs uppercase tracking-widest text-[#e03d27] font-bold"
  }, title || 'SYSTEM NOTICE')), /*#__PURE__*/React.createElement("p", {
    id: "notice-message",
    className: "font-mono text-xs text-zinc-200 leading-relaxed mb-6"
  }, message), /*#__PURE__*/React.createElement("div", {
    className: "modal-actions"
  }, primaryAction && /*#__PURE__*/React.createElement("button", {
    onClick: primaryAction.onClick,
    className: "btn-chamfer font-mono text-xs uppercase font-bold bg-[#e03d27] text-white hover:bg-[#b82a17] py-3 px-4 border border-white/20 transition-all cursor-pointer"
  }, primaryAction.label), secondaryAction && /*#__PURE__*/React.createElement("button", {
    onClick: secondaryAction.onClick,
    className: "btn-chamfer font-mono text-xs uppercase font-bold bg-transparent text-white hover:bg-white/10 py-3 px-4 border border-white/30 transition-all cursor-pointer"
  }, secondaryAction.label), /*#__PURE__*/React.createElement("button", {
    onClick: onClose,
    className: "btn-chamfer font-mono text-xs uppercase font-bold bg-[#202024] text-white hover:bg-[#2c2c31] py-3 px-4 border border-white/20 transition-all cursor-pointer"
  }, primaryAction ? 'LATER' : 'OK'))));
};

// Reusable Official SVG Platform Icons
const PlatformIcon = ({
  name,
  className = "w-5 h-5"
}) => {
  switch (name) {
    case 'YOUTUBE':
      return /*#__PURE__*/React.createElement("svg", {
        className: `${className} text-red-500`,
        viewBox: "0 0 24 24",
        fill: "currentColor"
      }, /*#__PURE__*/React.createElement("path", {
        d: "M23.498 6.186a3.016 3.016 0 0 0-2.122-2.136C19.505 3.545 12 3.545 12 3.545s-7.505 0-9.377.505A3.017 3.017 0 0 0 .502 6.186C0 8.07 0 12 0 12s0 3.93.502 5.814a3.016 3.016 0 0 0 2.122 2.136c1.871.505 9.376.505 9.376.505s7.505 0 9.377-.505a3.015 3.015 0 0 0 2.122-2.136C24 15.93 24 12 24 12s0-3.93-.502-5.814zM9.545 15.568V8.432L15.818 12l-6.273 3.568z"
      }));
    case 'SPOTIFY':
      return /*#__PURE__*/React.createElement("svg", {
        className: `${className} text-emerald-500`,
        viewBox: "0 0 24 24",
        fill: "currentColor"
      }, /*#__PURE__*/React.createElement("path", {
        d: "M12 0C5.376 0 0 5.376 0 12s5.376 12 12 12 12-5.376 12-12S18.624 0 12 0zm5.521 17.34c-.24.359-.66.48-1.021.24-2.82-1.74-6.36-2.101-10.561-1.141-.418.122-.779-.179-.899-.539-.12-.421.18-.78.54-.9 4.56-1.021 8.52-.6 11.64 1.32.42.18.479.659.301 1.02zm1.44-3.3c-.301.42-.841.6-1.262.3-3.239-1.98-8.159-2.58-11.939-1.38-.479.12-1.02-.12-1.14-.6-.12-.48.12-1.021.6-1.141 C9.6 9.9 15 10.561 18.72 12.84c.361.181.54.78.241 1.2zm.12-3.36C15.24 8.4 8.82 8.16 5.16 9.301c-.6.18-.1.2-1.02-.36-.18-.6.36-1.02 1.02-1.2 4.2-1.261 11.28-1.02 15.721 1.621.539.3.719 1.02.419 1.56-.299.421-1.02.599-1.559.3z"
      }));
    case 'INSTAGRAM':
      return /*#__PURE__*/React.createElement("svg", {
        className: `${className} text-pink-500`,
        viewBox: "0 0 24 24",
        fill: "currentColor"
      }, /*#__PURE__*/React.createElement("path", {
        d: "M12 2.163c3.204 0 3.584.012 4.85.07 3.252.148 4.771 1.691 4.919 4.919.058 1.265.069 1.645.069 4.849 0 3.205-.012 3.584-.069 4.849-.149 3.225-1.664 4.771-4.919 4.919-1.266.058-1.644.07-4.85.07-3.204 0-3.584-.012-4.849-.07-3.26-.149-4.771-1.699-4.919-4.92-.058-1.265-.07-1.644-.07-4.849 0-3.204.013-3.583.07-4.849.149-3.227 1.664-4.771 4.919-4.919 1.266-.057 1.645-.069 4.849-.069zM12 0C8.741 0 8.333.014 7.053.072 2.695.272.273 2.69.073 7.052.014 8.333 0 8.741 0 12c0 3.259.014 3.668.072 4.948.2 4.358 2.618 6.78 6.98 6.98 1.281.058 1.689.072 4.948.072 3.259 0 3.668-.014 4.948-.072 4.354-.2 6.782-2.618 6.979-6.98.059-1.28.073-1.689.073-4.948 0-3.259-.014-3.667-.072-4.947-.196-4.354-2.617-6.78-6.979-6.98C15.668.014 15.259 0 12 0zm0 5.838a6.162 6.162 0 100 12.324 6.162 6.162 0 000-12.324zM12 16a4 4 0 110-8 4 4 0 010 8zm6.406-11.845a1.44 1.44 0 100 2.881 1.44 1.44 0 000-2.881z"
      }));
    case 'TWITTER':
      return /*#__PURE__*/React.createElement("svg", {
        className: `${className} text-white`,
        viewBox: "0 0 24 24",
        fill: "currentColor"
      }, /*#__PURE__*/React.createElement("path", {
        d: "M18.244 2.25h3.308l-7.227 8.26 8.502 11.24H16.17l-5.214-6.817L4.99 21.75H1.68l7.73-8.835L1.254 2.25H8.08l4.713 6.231zm-1.161 17.52h1.833L7.084 4.126H5.117z"
      }));
    case 'SOUNDCLOUD':
      return /*#__PURE__*/React.createElement("svg", {
        className: `${className} text-[#ff7800]`,
        viewBox: "0 0 24 24",
        fill: "currentColor",
        role: "img",
        "aria-label": "SoundCloud"
      }, /*#__PURE__*/React.createElement("path", {
        d: "M23.999 14.165c-.052 1.796-1.612 3.169-3.4 3.169h-8.18a.68.68 0 0 1-.675-.683V7.862a.747.747 0 0 1 .452-.724s.75-.513 2.333-.513a5.364 5.364 0 0 1 2.763.755 5.433 5.433 0 0 1 2.57 3.54c.282-.08.574-.121.868-.12.884 0 1.73.358 2.347.992s.948 1.49.922 2.373ZM10.721 8.421c.247 2.98.427 5.697 0 8.672a.264.264 0 0 1-.53 0c-.395-2.946-.22-5.718 0-8.672a.264.264 0 0 1 .53 0ZM9.072 9.448c.285 2.659.37 4.986-.006 7.655a.277.277 0 0 1-.55 0c-.331-2.63-.256-5.02 0-7.655a.277.277 0 0 1 .556 0Zm-1.663-.257c.27 2.726.39 5.171 0 7.904a.266.266 0 0 1-.532 0c-.38-2.69-.257-5.21 0-7.904a.266.266 0 0 1 .532 0Zm-1.647.77a26.108 26.108 0 0 1-.008 7.147.272.272 0 0 1-.542 0 27.955 27.955 0 0 1 0-7.147.275.275 0 0 1 .55 0Zm-1.67 1.769c.421 1.865.228 3.5-.029 5.388a.257.257 0 0 1-.514 0c-.21-1.858-.398-3.549 0-5.389a.272.272 0 0 1 .543 0Zm-1.655-.273c.388 1.897.26 3.508-.01 5.412-.026.28-.514.283-.54 0-.244-1.878-.347-3.54-.01-5.412a.283.283 0 0 1 .56 0Zm-1.668.911c.4 1.268.257 2.292-.026 3.572a.257.257 0 0 1-.514 0c-.241-1.262-.354-2.312-.023-3.572a.283.283 0 0 1 .563 0Z"
      }));
    case 'DRIVE':
      return /*#__PURE__*/React.createElement("img", {
        src: "https://img.icons8.com/?size=100&id=eKDChMKt75eu&format=png&color=000000",
        className: className,
        alt: "Google Drive"
      });
    case 'DROPBOX':
      return /*#__PURE__*/React.createElement("svg", {
        className: `${className} text-blue-400`,
        viewBox: "0 0 24 24",
        fill: "currentColor"
      }, /*#__PURE__*/React.createElement("path", {
        d: "M6 2l6 3.927L6 9.854 0 5.927 6 2zm12 0l6 3.927-6 3.927-6-3.927L18 2zM0 13.78l6-3.927 6 3.927-6 3.927-6-3.927zm24 0l-6-3.927-6 3.927 6 3.927 6-3.927zM6 19.162l6-3.927 6 3.927-6 3.927-6-3.927z"
      }));
    case 'FACEBOOK':
      return /*#__PURE__*/React.createElement("svg", {
        className: `${className} text-blue-500`,
        viewBox: "0 0 24 24",
        fill: "currentColor"
      }, /*#__PURE__*/React.createElement("path", {
        d: "M24 12.073c0-6.627-5.373-12-12-12s-12 5.373-12 12c0 5.99 4.388 10.954 10.125 11.854v-8.385H7.078v-3.47h3.047V9.43c0-3.007 1.792-4.669 4.533-4.669 1.312 0 2.686.235 2.686.235v2.953H15.83c-1.491 0-1.956.925-1.956 1.874v2.25h3.328l-.532 3.47h-2.796v8.385C19.612 23.027 24 18.062 24 12.073z"
      }));
    case 'THREADS':
      return /*#__PURE__*/React.createElement("svg", {
        className: `${className} text-white`,
        viewBox: "0 0 16 16",
        fill: "currentColor"
      }, /*#__PURE__*/React.createElement("path", {
        d: "M6.321 6.016c-.27-.18-1.166-.802-1.166-.802.756-1.081 1.753-1.502 3.132-1.502.975 0 1.803.327 2.394.948s.928 1.509 1.005 2.644q.492.207.905.484c1.109.745 1.719 1.86 1.719 3.137 0 2.716-2.226 5.075-6.256 5.075C4.594 16 1 13.987 1 7.994 1 2.034 4.482 0 8.044 0 9.69 0 13.55.243 15 5.036l-1.36.353C12.516 1.974 10.163 1.43 8.006 1.43c-3.565 0-5.582 2.171-5.582 6.79 0 4.143 2.254 6.343 5.63 6.343 2.777 0 4.847-1.443 4.847-3.556 0-1.438-1.208-2.127-1.27-2.127-.236 1.234-.868 3.31-3.644 3.31-1.618 0-3.013-1.118-3.013-2.582 0-2.09 1.984-2.847 3.55-2.847.586 0 1.294.04 1.663.114 0-.637-.54-1.728-1.9-1.728-1.25 0-1.566.405-1.967.868ZM8.716 8.19c-2.04 0-2.304.87-2.304 1.416 0 .878 1.043 1.168 1.6 1.168 1.02 0 2.067-.282 2.232-2.423a6.2 6.2 0 0 0-1.528-.161"
      }));
    case 'GITHUB':
      return /*#__PURE__*/React.createElement("svg", {
        className: `${className} text-white hover:text-zinc-300 transition-colors`,
        viewBox: "0 0 24 24",
        fill: "currentColor"
      }, /*#__PURE__*/React.createElement("path", {
        fillRule: "evenodd",
        clipRule: "evenodd",
        d: "M12 2C6.477 2 2 6.484 2 12.017c0 4.425 2.865 8.18 6.839 9.504.5.092.682-.217.682-.483 0-.237-.008-.868-.013-1.703-2.782.605-3.369-1.343-3.369-1.343-.454-1.158-1.11-1.466-1.11-1.466-.908-.62.069-.608.069-.608 1.003.07 1.53 1.032 1.53 1.032.892 1.53 2.341 1.088 2.91.832.092-.647.35-1.088.636-1.338-2.22-.253-4.555-1.113-4.555-4.951 0-1.093.39-1.988 1.029-2.688-.103-.253-.446-1.272.098-2.65 0 0 .84-.27 2.75 1.026A9.564 9.564 0 0112 6.844c.85.004 1.705.115 2.504.337 1.909-1.296 2.747-1.027 2.747-1.027.546 1.379.202 2.398.1 2.651.64.7 1.028 1.595 1.028 2.688 0 3.848-2.339 4.695-4.566 4.943.359.309.678.92.678 1.855 0 1.338-.012 2.419-.012 2.747 0 .268.18.58.688.482A10.019 10.019 0 0022 12.017C22 6.484 17.522 2 12 2z"
      }));
    case 'WEBSITE':
      return /*#__PURE__*/React.createElement("svg", {
        className: `${className} text-white hover:text-zinc-300 transition-colors`,
        viewBox: "0 0 24 24",
        fill: "none",
        stroke: "currentColor",
        strokeWidth: "2",
        strokeLinecap: "round",
        strokeLinejoin: "round"
      }, /*#__PURE__*/React.createElement("circle", {
        cx: "12",
        cy: "12",
        r: "10"
      }), /*#__PURE__*/React.createElement("line", {
        x1: "2",
        y1: "12",
        x2: "22",
        y2: "12"
      }), /*#__PURE__*/React.createElement("path", {
        d: "M12 2a15.3 15.3 0 0 1 4 10 15.3 15.3 0 0 1-4 10 15.3 15.3 0 0 1-4-10 15.3 15.3 0 0 1 4-10z"
      }));
    case 'DIRECT':
      return /*#__PURE__*/React.createElement("svg", {
        className: `${className} text-zinc-300`,
        viewBox: "0 0 24 24",
        fill: "none",
        stroke: "currentColor",
        strokeWidth: "2"
      }, /*#__PURE__*/React.createElement("path", {
        d: "M13 2H6a2 2 0 00-2 2v16a2 2 0 002 2h12a2 2 0 002-2V9z"
      }), /*#__PURE__*/React.createElement("polyline", {
        points: "13 2 13 9 20 9"
      }));
    default:
      return /*#__PURE__*/React.createElement("svg", {
        className: `${className} text-zinc-400`,
        viewBox: "0 0 24 24",
        fill: "none",
        stroke: "currentColor",
        strokeWidth: "2"
      }, /*#__PURE__*/React.createElement("path", {
        d: "M12 2v20M2 12h20"
      }));
  }
};

// Reusable RIG Button
const RigButton = ({
  children,
  onClick,
  variant = 'primary',
  className = '',
  type = 'button',
  disabled = false
}) => {
  const baseStyle = "btn-chamfer font-mono text-xs uppercase tracking-wider font-bold py-3 px-6 transition-all flex items-center justify-center gap-2 cursor-pointer disabled:opacity-50 disabled:cursor-not-allowed";
  const variants = {
    primary: "bg-[#0d0d0e] text-white hover:bg-[#1a1a1d] border border-black/20",
    red: "bg-[#e03d27] text-white hover:bg-[#b82a17] border border-white/20",
    outline: "bg-transparent text-white border border-white/40 hover:bg-white/10",
    white: "bg-white text-[#0d0d0e] hover:bg-zinc-200"
  };
  return /*#__PURE__*/React.createElement("button", {
    type: type,
    onClick: onClick,
    disabled: disabled,
    className: `${baseStyle} ${variants[variant] || variants.primary} ${className}`
  }, children);
};

// Reusable RIG Card Component
const RigCard = ({
  children,
  className = ''
}) => {
  return /*#__PURE__*/React.createElement("div", {
    className: `paper-dark-texture border border-white/10 p-6 md:p-8 shadow-2xl relative overflow-hidden ${className}`
  }, children);
};
function createHistoryEntry(mediaInfo, mode, filename) {
  const now = Date.now();
  return {
    id: `${now}-${Math.random().toString(36).slice(2, 8)}`,
    title: mediaInfo.title,
    uploader: mediaInfo.creator || mediaInfo.uploader,
    platform: typeof mediaInfo.platform === 'string' ? mediaInfo.platform : 'unknown',
    thumbnail: mediaInfo.thumbnail || null,
    mode: mediaInfo.type || mode,
    timestamp: now,
    filename
  };
}

// Main Savewave Application
const SavewaveApp = () => {
  const [appVersion, setAppVersion] = useState(window.SavewaveConfig.version);
  const [activeTab, setActiveTab] = useState('downloader');
  const [url, setUrl] = useState('');
  const [platformInfo, setPlatformInfo] = useState(null);
  const [mode, setMode] = useState('video'); // 'video' | 'audio'
  const [loading, setLoading] = useState(false);
  const [resolveProgress, setResolveProgress] = useState(0);
  const [downloading, setDownloading] = useState(false);
  const [downloadProgress, setDownloadProgress] = useState(0);
  const [downloadMeta, setDownloadMeta] = useState({
    speed: null,
    eta: null
  });
  const [activeJobId, setActiveJobId] = useState(null);
  const [mediaInfo, setMediaInfo] = useState(null);
  const [resolvedInput, setResolvedInput] = useState(null);
  const [clientHistory, setClientHistory] = useState([]);
  const [visibleHistoryCount, setVisibleHistoryCount] = useState(HISTORY_PAGE_SIZE);
  const [queueData, setQueueData] = useState({
    version: 1,
    maxConcurrent: 2,
    items: []
  });
  const [batchInput, setBatchInput] = useState('');
  const [batchMode, setBatchMode] = useState('video');
  const [queueBusy, setQueueBusy] = useState(false);
  const [showSupported, setShowSupported] = useState(false);
  const engineRef = useRef(window.SavewaveCore.createMediaEngine());
  const [engineStatus, setEngineStatus] = useState({
    state: 'checking',
    platform: 'web',
    version: null
  });
  const updateCheckInFlightRef = useRef(false);
  const lastUpdateCheckAtRef = useRef(0);
  const [updatingYtDlp, setUpdatingYtDlp] = useState(false);
  const [desktopSettings, setDesktopSettings] = useState({
    autoUpdate: true
  });
  const [updateInfo, setUpdateInfo] = useState(null);
  const [installingUpdate, setInstallingUpdate] = useState(false);
  const [updateProgress, setUpdateProgress] = useState(null);
  const [updateError, setUpdateError] = useState(null);
  const desktopSettingsRef = useRef(desktopSettings);
  useEffect(() => {
    desktopSettingsRef.current = desktopSettings;
  }, [desktopSettings]);
  const activeJobRef = useRef(null);
  const lastEngineCheckRef = useRef(0);
  const engineRetryCountRef = useRef(0);

  // Modal dialog state
  const [modalConfig, setModalConfig] = useState({
    isOpen: false,
    title: '',
    message: '',
    primaryAction: null,
    secondaryAction: null
  });
  const mainContentRef = useRef(null);
  const resolveRequestRef = useRef(null);
  const downloadRequestRef = useRef(null);
  useEffect(() => () => {
    if (resolveRequestRef.current) resolveRequestRef.current.abort();
    if (downloadRequestRef.current) downloadRequestRef.current.abort();
    if (activeJobRef.current) engineRef.current.cancelDownload(activeJobRef.current).catch(() => {});
  }, []);
  const checkEngine = async (force = false) => {
    const now = Date.now();
    if (!force && now - lastEngineCheckRef.current < 30000) return;
    lastEngineCheckRef.current = now;
    setEngineStatus(current => ({
      ...current,
      state: 'checking'
    }));
    let timeoutId;
    try {
      const status = await Promise.race([engineRef.current.getEngineStatus(), new Promise((_, reject) => {
        timeoutId = setTimeout(() => reject(new Error('Engine status check timed out.')), 12000);
      })]);
      setEngineStatus({
        state: status.available ? 'ready' : status.initializing ? 'checking' : 'missing',
        platform: engineRef.current.getPlatform(),
        ...status
      });
      if (status.available) engineRetryCountRef.current = 0;
    } catch (error) {
      setEngineStatus({
        state: 'missing',
        platform: engineRef.current.getPlatform(),
        version: null,
        error: error?.message || 'Engine status check failed.'
      });
    } finally {
      clearTimeout(timeoutId);
    }
  };
  useEffect(() => {
    checkEngine(true);
    const engine = engineRef.current;
    const isDesktop = engine.getPlatform() === 'desktop';
    const unlisteners = [];
    if (isDesktop && engine.getAppVersion) {
      engine.getAppVersion().then(v => {
        if (v) setAppVersion(v);
      }).catch(() => {});
      engine.getSettings?.().then(s => {
        if (s) setDesktopSettings(s);
      }).catch(() => {});
      engine.getCachedUpdate?.().then(cached => {
        if (cached) setUpdateInfo(cached);
      }).catch(() => {});
      engine.queueList?.().then(q => {
        if (q) setQueueData(q);
      }).catch(() => {});
      const addListener = (eventName, cb) => {
        if (!engine.listenEvent) return;
        engine.listenEvent(eventName, cb).then(unlisten => {
          unlisteners.push(unlisten);
        }).catch(() => {});
      };
      addListener('settings-changed', next => {
        if (next) setDesktopSettings(next);
      });
      addListener('queue-updated', next => {
        if (next && Array.isArray(next.items)) setQueueData(next);
      });
      addListener('update-checking', active => {
        setUpdatingYtDlp(Boolean(active));
      });
      addListener('update-checked', info => {
        if (info) {
          setUpdateInfo(info);
          setUpdateError(null);
        }
      });
      addListener('update-available', info => {
        if (!info) return;
        setUpdateInfo(info);
        if (info.updateAvailable && !desktopSettingsRef.current.autoUpdate) {
          setModalConfig({
            isOpen: true,
            title: `UPDATE ${info.latestVersion} AVAILABLE`,
            message: `${info.notes || 'A new version of Savewave is ready.'} Install over this app to preserve your downloads.`,
            primaryAction: {
              label: 'INSTALL UPDATE',
              onClick: () => {
                setModalConfig(prev => ({
                  ...prev,
                  isOpen: false
                }));
                engine.downloadAndInstallUpdate(info).catch(err => {
                  setUpdateError(String(err));
                  window.SavewaveCore.openExternal(info.downloadUrl || info.releaseUrl);
                });
              }
            },
            secondaryAction: {
              label: 'RELEASE NOTES',
              onClick: () => window.SavewaveCore.openExternal(info.releaseUrl)
            }
          });
        }
      });
      addListener('update-installing', active => {
        const next = Boolean(active);
        setInstallingUpdate(next);
        if (next) {
          setUpdateError(null);
          setUpdateProgress(prev => prev || {
            stage: 'downloading',
            downloadedBytes: 0,
            totalBytes: 0,
            percent: 0
          });
        } else {
          setUpdateProgress(null);
        }
      });
      addListener('update-progress', prog => {
        if (prog) {
          setInstallingUpdate(true);
          setUpdateProgress(prog);
        }
      });
      addListener('update-error', err => {
        setInstallingUpdate(false);
        setUpdateProgress(null);
        setUpdateError(String(err || 'Update failed'));
      });
    } else {
      engine.getReleaseInfo().then(release => {
        if (!release?.updateAvailable) return;
        setModalConfig({
          isOpen: true,
          title: `UPDATE ${release.version} AVAILABLE`,
          message: `${release.summary} Android will ask you to confirm installation. Install over this app to preserve its data; do not uninstall first.`,
          primaryAction: {
            label: 'GET ANDROID UPDATE',
            onClick: () => window.SavewaveCore.openExternal(release.downloadUrl)
          },
          secondaryAction: {
            label: 'RELEASE NOTES',
            onClick: () => window.SavewaveCore.openExternal(release.changelogUrl)
          }
        });
      }).catch(() => {});
    }
    const handleVisibility = () => {
      document.documentElement.classList.toggle('app-backgrounded', document.hidden);
      if (!document.hidden) checkEngine();
    };
    handleVisibility();
    document.addEventListener('visibilitychange', handleVisibility);
    return () => {
      document.removeEventListener('visibilitychange', handleVisibility);
      unlisteners.forEach(fn => fn());
    };
  }, []);
  const updateDesktopSetting = async patch => {
    const engine = engineRef.current;
    if (!engine?.saveSettings) return;
    const prev = desktopSettings;
    const next = {
      ...desktopSettings,
      ...patch
    };
    setDesktopSettings(next);
    try {
      const saved = await engine.saveSettings(next);
      setDesktopSettings(saved);
    } catch (err) {
      setDesktopSettings(prev);
      showAlert(`Could not save setting: ${err?.message || err}`, 'SETTINGS');
    }
  };
  useEffect(() => {
    if (engineStatus.state === 'ready' || engineStatus.platform === 'web') return undefined;
    const delay = engineStatus.state === 'checking' ? 800 : 2500;
    if (engineStatus.state === 'missing' && engineRetryCountRef.current >= 5) return undefined;
    let timer = null;
    const stop = () => {
      if (timer !== null) {
        clearInterval(timer);
        timer = null;
      }
    };
    const start = () => {
      if (document.hidden || timer !== null) return;
      timer = setInterval(() => {
        if (document.hidden) {
          stop();
          return;
        }
        if (engineStatus.state === 'missing') engineRetryCountRef.current += 1;
        if (engineStatus.state === 'missing' && engineRetryCountRef.current > 5) {
          stop();
          return;
        }
        checkEngine(true);
      }, delay);
    };
    const onVisibility = () => {
      if (document.hidden) stop();else start();
    };
    start();
    document.addEventListener('visibilitychange', onVisibility);
    return () => {
      stop();
      document.removeEventListener('visibilitychange', onVisibility);
    };
  }, [engineStatus.state, engineStatus.platform]);
  const navigateToTab = tabName => {
    setActiveTab(tabName);
    if (tabName === 'history') setVisibleHistoryCount(HISTORY_PAGE_SIZE);
    if (tabName === 'queue') {
      engineRef.current.queueList?.().then(q => {
        if (q) setQueueData(q);
      }).catch(() => {});
    }
    if (tabName === 'privacy') checkEngine(true);
    if (mainContentRef.current) {
      const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
      mainContentRef.current.scrollIntoView({
        behavior: reducedMotion ? 'auto' : 'smooth'
      });
    }
  };
  const activeQueueCount = queueData.items.filter(item => item.state === 'queued' || item.state === 'active' || item.state === 'verifying').length;
  const formatBytes = bytes => {
    if (!Number.isFinite(bytes) || bytes <= 0) return null;
    if (bytes >= 1073741824) return `${(bytes / 1073741824).toFixed(2)} GiB`;
    if (bytes >= 1048576) return `${(bytes / 1048576).toFixed(1)} MiB`;
    if (bytes >= 1024) return `${Math.round(bytes / 1024)} KiB`;
    return `${bytes} B`;
  };
  const handleQueueAddBatch = async e => {
    if (e) e.preventDefault();
    const engine = engineRef.current;
    if (!engine?.queueAddBatch || !batchInput.trim() || queueBusy) return;
    setQueueBusy(true);
    try {
      const res = await engine.queueAddBatch(batchInput, batchMode);
      if (res?.queue) setQueueData(res.queue);
      if (res?.added > 0) setBatchInput('');
      if (res?.rejected?.length) {
        showAlert(`Added ${res.added} link(s). Skipped ${res.rejected.length} unsupported or invalid item(s).`, 'QUEUE');
      }
    } catch (err) {
      showAlert(err?.message || 'Could not add links to the queue.', 'QUEUE');
    } finally {
      setQueueBusy(false);
    }
  };
  const runQueueAction = async (action, id) => {
    const engine = engineRef.current;
    const fn = action === 'pause' ? engine.queuePause : action === 'resume' ? engine.queueResume : action === 'retry' ? engine.queueRetry : action === 'remove' ? engine.queueRemove : action === 'clear' ? engine.queueClearCompleted : null;
    if (!fn) return;
    try {
      const next = id !== undefined ? await fn.call(engine, id) : await fn.call(engine);
      if (next && Array.isArray(next.items)) setQueueData(next);
    } catch (err) {
      showAlert(err?.message || 'Queue action failed.', 'QUEUE');
    }
  };
  const showAlert = (message, title = 'SYSTEM NOTICE') => {
    setModalConfig({
      isOpen: true,
      title,
      message,
      primaryAction: null,
      secondaryAction: null
    });
  };
  const closeModal = () => {
    setModalConfig(prev => ({
      ...prev,
      isOpen: false
    }));
  };
  useEffect(() => {
    const onKeyDown = e => {
      if (e.key === 'Escape' && modalConfig.isOpen) closeModal();
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [modalConfig.isOpen]);
  const handleClipboardPaste = async () => {
    try {
      const text = await navigator.clipboard.readText();
      if (text && text.trim()) handleUrlChange(text.trim());
    } catch {
      showAlert('Clipboard access was denied. Paste manually with Ctrl+V.', 'CLIPBOARD');
    }
  };

  // Load local history
  useEffect(() => {
    window.SavewaveCore.listHistory().then(stored => {
      if (Array.isArray(stored)) setClientHistory(stored.slice(0, HISTORY_STORAGE_LIMIT));
    }).catch(() => {});
  }, []);
  const saveToLocalHistory = item => {
    try {
      setClientHistory(current => {
        const updated = [item, ...current].slice(0, HISTORY_STORAGE_LIMIT);
        return updated;
      });
      window.SavewaveCore.addHistory({
        id: item.id,
        title: item.title,
        platform: item.platform || 'unknown',
        thumbnail: item.thumbnail || null,
        mediaType: item.mode || 'video',
        timestamp: Date.now(),
        localReference: item.filename || undefined
      }).catch(() => {});
    } catch (_error) {
      // History is best-effort and must never interrupt a completed download.
    }
  };
  const clearLocalHistory = () => {
    setClientHistory([]);
    window.SavewaveCore.clearHistory().catch(() => {});
    setVisibleHistoryCount(HISTORY_PAGE_SIZE);
  };
  const clearInput = () => {
    if (resolveRequestRef.current) resolveRequestRef.current.abort();
    setUrl('');
    setPlatformInfo(null);
    setMediaInfo(null);
    setResolvedInput(null);
  };

  // Live platform detection
  const handleUrlChange = val => {
    if (resolveRequestRef.current) resolveRequestRef.current.abort();
    setUrl(val);
    setMediaInfo(null);
    setResolvedInput(null);
    if (!val) {
      setPlatformInfo(null);
      return;
    }
    if (engineStatus.platform === 'desktop' && val.includes('\n') && val.split('\n').filter(l => l.trim()).length > 1) {
      setPlatformInfo({
        name: 'MULTIPLE LINKS',
        icon: 'DIRECT',
        isQueueLink: true
      });
      return;
    }
    if (engineStatus.platform === 'desktop' && window.SavewaveCore.isAria2Link?.(val)) {
      setPlatformInfo({
        name: 'TORRENT',
        icon: 'DIRECT',
        isQueueLink: true
      });
      return;
    }
    if (/(?:^https?:\/\/)(?:[\w-]+\.)?(?:reddit\.com|redd\.it)(?:\/|$)/i.test(val.trim())) {
      setPlatformInfo({
        name: 'REDDIT',
        icon: 'DIRECT'
      });
      return;
    }
    const source = window.SavewaveCore.detectSource(val);
    if (source === 'spotify') {
      setPlatformInfo({
        name: 'SPOTIFY MATCH',
        icon: 'SPOTIFY',
        isAudioOnly: true
      });
      setMode('audio');
    } else if (source === 'soundcloud') {
      setPlatformInfo({
        name: 'SOUNDCLOUD',
        icon: 'SOUNDCLOUD',
        isAudioOnly: true
      });
      setMode('audio');
    } else if (source === 'youtube') {
      setPlatformInfo({
        name: 'YOUTUBE',
        icon: 'YOUTUBE'
      });
    } else if (source === 'instagram' && window.SavewaveCore.isSupportedInstagramReelUrl(val)) {
      setPlatformInfo({
        name: 'INSTAGRAM REEL',
        icon: 'INSTAGRAM'
      });
      setMode('video');
    } else if (source === 'instagram' || source === 'facebook' || source === 'twitter') {
      const labels = {
        instagram: 'INSTAGRAM POST',
        facebook: 'FACEBOOK',
        twitter: 'X / TWITTER'
      };
      setPlatformInfo({
        name: `${labels[source]} UNAVAILABLE`,
        icon: source.toUpperCase(),
        isUnavailable: true
      });
    } else if (source === 'threads') {
      setPlatformInfo({
        name: 'THREADS',
        icon: 'THREADS',
        isOriginalPost: true
      });
      setMode('video');
    } else if (source === 'direct') {
      setPlatformInfo({
        name: 'DIRECT MEDIA',
        icon: 'DIRECT',
        isDirect: true
      });
    } else {
      setPlatformInfo({
        name: 'OTHER SOURCE',
        icon: 'DIRECT'
      });
    }
  };
  const handleModeChange = nextMode => {
    if (mode === nextMode) return;
    setMode(nextMode);
    setMediaInfo(null);
    setResolvedInput(null);
  };

  // Resolve media link
  const handleResolve = async e => {
    if (e) e.preventDefault();
    const requestedUrl = url.trim();
    const requestedMode = mode;
    if (!requestedUrl || loading || updatingYtDlp) return;
    // Smart shortcut: magnet/torrent or multi-line pastes on desktop go straight to Downloads.
    if (engineStatus.platform === 'desktop' && engineRef.current?.queueAddBatch && (window.SavewaveCore.isAria2Link?.(requestedUrl) || requestedUrl.includes('\n'))) {
      try {
        const res = await engineRef.current.queueAddBatch(requestedUrl, requestedMode);
        if (res?.queue) setQueueData(res.queue);
        setUrl('');
        setPlatformInfo(null);
        navigateToTab('queue');
        if (res?.rejected?.length) {
          showAlert(`Added ${res.added} link(s). Skipped ${res.rejected.length} unsupported item(s).`, 'DOWNLOADS');
        }
      } catch (err) {
        showAlert(err?.message || 'Could not start download.', 'DOWNLOADS');
      }
      return;
    }
    if (window.SavewaveCore.isUnavailableSource(window.SavewaveCore.detectSource(requestedUrl), requestedUrl)) {
      showAlert('This source is not currently supported by Savewave.', 'SOURCE UNAVAILABLE');
      return;
    }
    if (engineStatus.state !== 'ready') {
      showAlert('The local media engine is unavailable.', 'ENGINE NOT READY');
      return;
    }
    if (resolveRequestRef.current) resolveRequestRef.current.abort();
    setLoading(true);
    setResolveProgress(12);
    setMediaInfo(null);
    const controller = new AbortController();
    resolveRequestRef.current = controller;
    const timeout = setTimeout(() => controller.abort(), RESOLVE_TIMEOUT_MS);
    const progressTimer = setInterval(() => {
      if (document.hidden) return;
      setResolveProgress(value => Math.min(value + Math.max(2, (88 - value) * 0.12), 88));
    }, 350);
    try {
      const data = await window.SavewaveCore.withAbort(engineRef.current.resolveMedia(requestedUrl, requestedMode), controller.signal);
      if (controller.signal.aborted || resolveRequestRef.current !== controller) return;
      const applyResolvedMedia = resolved => {
        setMediaInfo(resolved);
        setResolvedInput({
          url: requestedUrl,
          mode: requestedMode
        });
      };
      if (data.selectionRequired && data.matchOptions?.length === 2) {
        const remembered = window.SavewaveCore.recallSpotifyChoice(requestedUrl, data.matchOptions);
        const describe = (option, index) => `${index + 1}. ${option.title} - ${option.creator}${option.duration ? ` (${Math.floor(option.duration / 60)}:${String(Math.round(option.duration % 60)).padStart(2, '0')})` : ''}`;
        const choose = option => {
          window.SavewaveCore.rememberSpotifyChoice(requestedUrl, option.sourceUrl);
          applyResolvedMedia({
            ...data,
            selectionRequired: false,
            matchOptions: [],
            sourceUrl: option.sourceUrl,
            qualityLabel: 'Explicitly selected match'
          });
          closeModal();
        };
        if (remembered) {
          applyResolvedMedia({
            ...data,
            selectionRequired: false,
            matchOptions: [],
            sourceUrl: remembered.sourceUrl,
            qualityLabel: 'Previously selected match'
          });
        } else {
          setModalConfig({
            isOpen: true,
            title: 'CHOOSE THE CORRECT RECORDING',
            message: `Savewave found two equally strong matches and will not guess. ${data.matchOptions.map(describe).join('  •  ')}`,
            primaryAction: {
              label: 'USE OPTION 1',
              onClick: () => choose(data.matchOptions[0])
            },
            secondaryAction: {
              label: 'USE OPTION 2',
              onClick: () => choose(data.matchOptions[1])
            }
          });
        }
      } else {
        applyResolvedMedia(data);
      }
      setResolveProgress(100);
    } catch (err) {
      if (controller.signal.aborted && resolveRequestRef.current !== controller) return;
      const normalized = window.SavewaveCore.normalizeError(err);
      if (normalized.code === 'AUTH_REQUIRED' && engineRef.current?.authenticateInstagram) {
        setModalConfig({
          isOpen: true,
          title: 'INSTAGRAM LOGIN REQUIRED',
          message: 'Instagram blocked anonymous access to this Reel. Log in once to proceed; your session stays securely on your device.',
          primaryAction: {
            label: 'LOG IN TO INSTAGRAM',
            onClick: async () => {
              closeModal();
              try {
                const authed = await engineRef.current.authenticateInstagram();
                if (authed) {
                  // Retry resolving smoothly
                  setTimeout(() => handleResolve(), 300);
                } else {
                  showAlert('Instagram login was cancelled.', 'LOGIN CANCELLED');
                }
              } catch {
                showAlert('Failed to complete Instagram login.', 'LOGIN FAILED');
              }
            }
          },
          secondaryAction: {
            label: 'CANCEL',
            onClick: closeModal
          }
        });
        return;
      }
      const message = controller.signal.aborted || err && err.name === 'AbortError' ? 'The resolver took too long. Please retry in a moment.' : normalized.message;
      showAlert(message, normalized.code === 'MATCH_CONFIDENCE_LOW' ? 'MATCH NOT CONFIDENT' : 'EXTRACTION ERROR');
    } finally {
      clearTimeout(timeout);
      clearInterval(progressTimer);
      if (resolveRequestRef.current === controller) {
        resolveRequestRef.current = null;
        setTimeout(() => {
          setLoading(false);
          setResolveProgress(0);
        }, 250);
      }
    }
  };

  // Download trigger
  const startNativeDownload = async () => {
    if (!mediaInfo || !resolvedInput || mediaInfo.selectionRequired || downloading || updatingYtDlp) return;
    if (resolvedInput.url !== url.trim() || resolvedInput.mode !== mode) {
      setMediaInfo(null);
      setResolvedInput(null);
      showAlert('The link or format changed. Resolve it again before saving.', 'PREVIEW EXPIRED');
      return;
    }
    setDownloading(true);
    setDownloadProgress(12);
    const controller = new AbortController();
    downloadRequestRef.current = controller;
    try {
      const completed = await window.SavewaveCore.runDownload({
        engine: engineRef.current,
        media: mediaInfo,
        originalUrl: resolvedInput.url,
        mode,
        signal: controller.signal,
        pollIntervalMs: document.hidden ? 2000 : 750,
        onProgress: progress => {
          if (Number.isFinite(progress.percent)) setDownloadProgress(progress.percent);
          if (progress.speed || progress.eta) {
            setDownloadMeta({
              speed: progress.speed || null,
              eta: progress.eta || null
            });
          }
        },
        onJobChange: jobId => {
          activeJobRef.current = jobId;
          setActiveJobId(jobId);
        }
      });
      setDownloadProgress(100);
      saveToLocalHistory(createHistoryEntry(mediaInfo, mode, completed.filename));
      const savedCount = completed.filenames?.length || 1;
      let completionMessage = savedCount > 1 ? `${savedCount} items were saved to your Downloads folder.` : `${completed.filename || mediaInfo.title} was saved to your Downloads folder.`;
      if (savedCount === 1 && mediaInfo.platform === 'direct' && /\.webp$/i.test(completed.filename || mediaInfo.title || '')) {
        completionMessage += ' The original file is preserved. If it is animated, open it in a browser to view the animation.';
      }
      setModalConfig({
        isOpen: true,
        title: 'DOWNLOAD COMPLETE',
        message: completionMessage,
        primaryAction: engineRef.current?.openDownloadsFolder ? {
          label: 'OPEN DOWNLOADS',
          onClick: () => {
            engineRef.current.openDownloadsFolder().catch(() => {});
            closeModal();
          }
        } : null,
        secondaryAction: null
      });
    } catch (error) {
      const normalized = window.SavewaveCore.normalizeError(error);
      if (normalized.code === 'AUTH_REQUIRED' && engineRef.current?.authenticateInstagram) {
        setModalConfig({
          isOpen: true,
          title: 'INSTAGRAM LOGIN REQUIRED',
          message: 'Instagram blocked anonymous access to this Reel. Log in once to proceed; your session stays securely on your device.',
          primaryAction: {
            label: 'LOG IN TO INSTAGRAM',
            onClick: async () => {
              closeModal();
              try {
                const authed = await engineRef.current.authenticateInstagram();
                if (authed) {
                  setTimeout(() => startNativeDownload(), 300);
                } else {
                  showAlert('Instagram login was cancelled.', 'LOGIN CANCELLED');
                }
              } catch {
                showAlert('Failed to complete Instagram login.', 'LOGIN FAILED');
              }
            }
          },
          secondaryAction: {
            label: 'CANCEL',
            onClick: closeModal
          }
        });
        return;
      }
      const message = error.name === 'AbortError' ? 'Download cancelled.' : error.message && error.message !== error.code ? error.message : normalized.message;
      showAlert(message, 'DOWNLOAD ERROR');
    } finally {
      downloadRequestRef.current = null;
      activeJobRef.current = null;
      setActiveJobId(null);
      setTimeout(() => {
        setDownloading(false);
        setDownloadProgress(0);
        setDownloadMeta({
          speed: null,
          eta: null
        });
      }, 450);
    }
  };
  const cancelDownload = async () => {
    downloadRequestRef.current?.abort();
  };
  return /*#__PURE__*/React.createElement("div", {
    className: "relative z-10 min-h-screen flex flex-col justify-between"
  }, /*#__PURE__*/React.createElement("div", {
    className: "rig-scanlines-bg"
  }), /*#__PURE__*/React.createElement(BrutalistModal, {
    isOpen: modalConfig.isOpen,
    title: modalConfig.title,
    message: modalConfig.message,
    primaryAction: modalConfig.primaryAction,
    secondaryAction: modalConfig.secondaryAction,
    onClose: closeModal
  }), /*#__PURE__*/React.createElement("nav", {
    className: "relative z-20 border-b border-black/20 px-4 sm:px-6 lg:px-10 xl:px-12 py-4 md:py-5 w-full"
  }, /*#__PURE__*/React.createElement("div", {
    className: "sw-shell-inner flex items-center justify-between gap-4 w-full"
  }, /*#__PURE__*/React.createElement("div", {
    className: "flex items-center gap-3 shrink-0"
  }, /*#__PURE__*/React.createElement("img", {
    src: "savewave-dark.png",
    className: "w-9 h-9 squircle-logo",
    alt: "Savewave logo",
    width: "36",
    height: "36",
    decoding: "async"
  }), /*#__PURE__*/React.createElement("span", {
    className: "font-bold tracking-tighter text-lg sm:text-xl text-black"
  }, "SAVEWAVE")), /*#__PURE__*/React.createElement("div", {
    className: "hidden md:flex items-center gap-7 lg:gap-9 font-mono text-xs uppercase tracking-widest text-black/80 font-semibold"
  }, /*#__PURE__*/React.createElement("button", {
    onClick: () => navigateToTab('downloader'),
    className: `nav-link-item ${activeTab === 'downloader' ? 'active-nav text-black' : ''}`
  }, "Save"), engineStatus.platform === 'desktop' && /*#__PURE__*/React.createElement("button", {
    onClick: () => navigateToTab('queue'),
    className: `nav-link-item ${activeTab === 'queue' ? 'active-nav text-black' : ''}`
  }, "Downloads", activeQueueCount > 0 ? ` (${activeQueueCount})` : ''), /*#__PURE__*/React.createElement("button", {
    onClick: () => navigateToTab('history'),
    className: `nav-link-item ${activeTab === 'history' ? 'active-nav text-black' : ''}`
  }, "History"), /*#__PURE__*/React.createElement("button", {
    onClick: () => navigateToTab('privacy'),
    className: `nav-link-item ${activeTab === 'privacy' ? 'active-nav text-black' : ''}`
  }, "Settings")))), /*#__PURE__*/React.createElement("div", {
    className: `mobile-tabs relative z-20 md:hidden${engineStatus.platform === 'desktop' ? ' has-four' : ''}`,
    "aria-label": "Application sections"
  }, (engineStatus.platform === 'desktop' ? ['downloader', 'queue', 'history', 'privacy'] : ['downloader', 'history', 'privacy']).map(tab => /*#__PURE__*/React.createElement("button", {
    key: tab,
    type: "button",
    onClick: () => navigateToTab(tab),
    className: activeTab === tab ? 'is-active' : '',
    "aria-current": activeTab === tab ? 'page' : undefined
  }, tab === 'downloader' ? 'Save' : tab === 'queue' ? `Downloads${activeQueueCount > 0 ? ` (${activeQueueCount})` : ''}` : tab === 'history' ? 'History' : 'Settings'))), activeTab === 'downloader' && /*#__PURE__*/React.createElement("div", {
    className: "app-hero relative z-10 w-full px-4 sm:px-6 lg:px-10 xl:px-12 pt-8 md:pt-11 pb-7 md:pb-9"
  }, /*#__PURE__*/React.createElement("div", {
    className: "sw-shell-inner flex flex-col gap-3"
  }, /*#__PURE__*/React.createElement("h1", {
    className: "text-4xl sm:text-5xl md:text-6xl font-bold tracking-tight text-black leading-tight"
  }, "Keep the ", /*#__PURE__*/React.createElement("em", null, "good stuff.")), /*#__PURE__*/React.createElement("p", {
    className: "text-base sm:text-lg md:text-xl font-normal text-black/90 max-w-2xl leading-relaxed"
  }, "Paste a link. Preview it. Save it straight to your device."))), /*#__PURE__*/React.createElement("main", {
    ref: mainContentRef,
    className: "relative z-10 paper-dark-texture border-t border-white/10 pt-6 md:pt-8 pb-14 md:pb-20 px-4 sm:px-6 lg:px-10 xl:px-12 flex-1 scroll-mt-12 w-full"
  }, /*#__PURE__*/React.createElement("div", {
    key: `tab-${activeTab}`,
    className: "sw-shell-inner w-full tab-page-transition"
  }, activeTab === 'downloader' && /*#__PURE__*/React.createElement(RigCard, null, /*#__PURE__*/React.createElement("div", {
    className: "flex justify-between items-center gap-3 mb-4"
  }, /*#__PURE__*/React.createElement("div", {
    className: "flex items-center gap-3"
  }, /*#__PURE__*/React.createElement("span", {
    className: "font-mono text-xs uppercase tracking-widest text-zinc-400 font-semibold"
  }, "PASTE A LINK"), /*#__PURE__*/React.createElement("button", {
    type: "button",
    onClick: () => setShowSupported(open => !open),
    className: "font-mono text-[10px] uppercase tracking-wider text-zinc-400 hover:text-white border border-white/15 px-2 py-0.5 cursor-pointer transition-colors"
  }, showSupported ? 'HIDE SUPPORTED' : 'WHAT WORKS?')), /*#__PURE__*/React.createElement("span", {
    className: "font-mono text-xs text-[#e03d27] font-bold"
  }, platformInfo ? platformInfo.name : '')), showSupported && /*#__PURE__*/React.createElement("div", {
    className: "mb-5 bg-[#0d0d0e] border border-white/10 p-4 grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3 text-xs"
  }, /*#__PURE__*/React.createElement("div", null, /*#__PURE__*/React.createElement("div", {
    className: "font-mono text-[10px] uppercase text-[#e03d27] font-bold mb-1"
  }, "Videos & Reels"), /*#__PURE__*/React.createElement("p", {
    className: "text-zinc-300 leading-relaxed"
  }, "YouTube (videos & Shorts), Reddit, Instagram Reels, and Threads.")), /*#__PURE__*/React.createElement("div", null, /*#__PURE__*/React.createElement("div", {
    className: "font-mono text-[10px] uppercase text-[#e03d27] font-bold mb-1"
  }, "Music & Audio"), /*#__PURE__*/React.createElement("p", {
    className: "text-zinc-300 leading-relaxed"
  }, "Spotify songs (auto-matches the best track), SoundCloud, and audio-only YouTube links.")), /*#__PURE__*/React.createElement("div", null, /*#__PURE__*/React.createElement("div", {
    className: "font-mono text-[10px] uppercase text-[#e03d27] font-bold mb-1"
  }, "Files & Online Streams"), /*#__PURE__*/React.createElement("p", {
    className: "text-zinc-300 leading-relaxed"
  }, "Direct video, audio, image, and file links — plus online stream links.")), engineStatus.platform === 'desktop' ? /*#__PURE__*/React.createElement("div", null, /*#__PURE__*/React.createElement("div", {
    className: "font-mono text-[10px] uppercase text-[#e03d27] font-bold mb-1"
  }, "Torrents & Batch Links"), /*#__PURE__*/React.createElement("p", {
    className: "text-zinc-300 leading-relaxed"
  }, "Magnet & .torrent links work right out of the box. Paste multiple links at once in Downloads.")) : /*#__PURE__*/React.createElement("div", null, /*#__PURE__*/React.createElement("div", {
    className: "font-mono text-[10px] uppercase text-[#e03d27] font-bold mb-1"
  }, "Private & Local"), /*#__PURE__*/React.createElement("p", {
    className: "text-zinc-300 leading-relaxed"
  }, "No account, no cloud uploads — everything saves straight to your phone."))), /*#__PURE__*/React.createElement("div", {
    className: `helper-status helper-${engineStatus.state}`,
    role: "status",
    "aria-live": "polite"
  }, /*#__PURE__*/React.createElement("div", null, /*#__PURE__*/React.createElement("span", null, engineStatus.platform === 'web' ? 'WEB CAPABILITY' : 'ENGINE'), /*#__PURE__*/React.createElement("strong", null, engineStatus.state === 'ready' ? engineStatus.platform === 'web' ? 'LIMITED' : 'CONNECTED' : engineStatus.state === 'checking' ? 'CHECKING' : 'UNAVAILABLE')), engineStatus.platform === 'web' && engineStatus.state === 'ready' && /*#__PURE__*/React.createElement("div", {
    className: "helper-actions"
  }, /*#__PURE__*/React.createElement("span", null, "Direct media works here. Full source support is available in the Savewave app."), /*#__PURE__*/React.createElement("a", {
    href: APP_INSTALL_URL,
    target: "_blank",
    rel: "noopener noreferrer"
  }, /Android/i.test(navigator.userAgent) ? 'GET SAVEWAVE FOR ANDROID' : 'DOWNLOAD SAVEWAVE')), engineStatus.state === 'missing' && engineStatus.platform !== 'web' && /*#__PURE__*/React.createElement("div", {
    className: "helper-actions"
  }, /*#__PURE__*/React.createElement("span", null, engineStatus.error || 'The local engine could not start.', " Restart Savewave; if this persists, send the Android log."))), /*#__PURE__*/React.createElement("form", {
    onSubmit: handleResolve
  }, /*#__PURE__*/React.createElement("div", {
    className: "flex flex-col md:flex-row gap-3"
  }, /*#__PURE__*/React.createElement("div", {
    className: "url-control flex-1"
  }, /*#__PURE__*/React.createElement("input", {
    type: engineStatus.platform === 'desktop' ? 'text' : 'url',
    required: true,
    value: url,
    onChange: e => handleUrlChange(e.target.value),
    placeholder: engineStatus.platform === 'desktop' ? 'Paste a video, song, file, or magnet link' : 'Paste a supported media link',
    "aria-label": "Media URL",
    autoComplete: "url",
    inputMode: "url",
    className: "media-url-input text-white placeholder-zinc-500 outline-none"
  }), /*#__PURE__*/React.createElement("div", {
    className: "url-actions"
  }, !url && /*#__PURE__*/React.createElement("button", {
    type: "button",
    onClick: handleClipboardPaste,
    className: "url-action"
  }, "PASTE"), url && /*#__PURE__*/React.createElement("button", {
    type: "button",
    onClick: clearInput,
    className: "url-action"
  }, "CLEAR"))), /*#__PURE__*/React.createElement(RigButton, {
    variant: "red",
    type: "submit",
    disabled: loading || updatingYtDlp || engineStatus.state !== 'ready' || platformInfo?.isUnavailable,
    className: "py-4 px-8 shrink-0"
  }, loading ? /*#__PURE__*/React.createElement("div", {
    className: "rig-spinner"
  }) : platformInfo?.isQueueLink ? 'START' : 'GET LINK'))), loading && /*#__PURE__*/React.createElement("div", {
    className: "slim-progress mt-3",
    role: "progressbar",
    "aria-label": "Resolving media",
    "aria-valuemin": "0",
    "aria-valuemax": "100",
    "aria-valuenow": Math.round(resolveProgress)
  }, /*#__PURE__*/React.createElement("span", {
    style: {
      width: `${resolveProgress}%`
    }
  })), platformInfo?.isDirect || platformInfo?.isQueueLink || mediaInfo?.type === 'image' ? null : platformInfo && platformInfo.isUnavailable ? /*#__PURE__*/React.createElement("div", {
    className: "bg-[#0d0d0e] py-3.5 px-4 border border-white/10 mt-6 font-mono text-xs uppercase text-center text-[#e03d27] font-bold"
  }, "This source is not currently supported by Savewave.") : platformInfo && platformInfo.isAudioOnly ? /*#__PURE__*/React.createElement("div", {
    className: "bg-[#0d0d0e] py-3.5 px-4 border border-white/10 mt-6 font-mono text-xs uppercase text-center text-[#e03d27] font-bold flex items-center justify-center gap-2"
  }, /*#__PURE__*/React.createElement(PlatformIcon, {
    name: platformInfo.icon
  }), /*#__PURE__*/React.createElement("span", null, "AUDIO ONLY SOURCE DETECTED")) : platformInfo && platformInfo.isOriginalPost ? /*#__PURE__*/React.createElement("div", {
    className: "bg-[#0d0d0e] py-3.5 px-4 border border-white/10 mt-6 font-mono text-xs uppercase text-center text-[#e03d27] font-bold flex items-center justify-center gap-2"
  }, /*#__PURE__*/React.createElement(PlatformIcon, {
    name: platformInfo.icon
  }), /*#__PURE__*/React.createElement("span", null, "ORIGINAL POST MEDIA")) : /*#__PURE__*/React.createElement("div", {
    className: "grid grid-cols-2 gap-2 bg-[#0d0d0e] p-1.5 border border-white/10 mt-6 font-mono text-xs uppercase"
  }, /*#__PURE__*/React.createElement("button", {
    type: "button",
    onClick: () => handleModeChange('video'),
    className: `py-3 transition-all ${mode === 'video' ? 'bg-[#e03d27] text-white font-bold' : 'text-zinc-400 hover:text-white'}`
  }, "Video"), /*#__PURE__*/React.createElement("button", {
    type: "button",
    onClick: () => handleModeChange('audio'),
    className: `py-3 transition-all ${mode === 'audio' ? 'bg-[#e03d27] text-white font-bold' : 'text-zinc-400 hover:text-white'}`
  }, "Audio")), mediaInfo && /*#__PURE__*/React.createElement("div", {
    className: "mt-8 pt-8 border-t border-white/10 state-reveal-transition",
    "aria-live": "polite"
  }, /*#__PURE__*/React.createElement("div", {
    className: "font-mono text-[10px] tracking-widest text-emerald-400 mb-3"
  }, "READY TO SAVE"), /*#__PURE__*/React.createElement("div", {
    className: "media-preview-card bg-[#0d0d0e] border border-white/10 p-6 flex flex-col md:flex-row gap-6 items-center justify-between card-hover-lift"
  }, /*#__PURE__*/React.createElement("div", {
    className: "media-preview-main flex items-center gap-5 min-w-0 flex-1"
  }, mediaInfo.thumbnail ? /*#__PURE__*/React.createElement("img", {
    src: mediaInfo.thumbnail,
    className: "media-preview-art w-20 h-20 object-cover border border-white/15 squircle-logo shrink-0",
    alt: "Media artwork",
    width: "80",
    height: "80",
    loading: "lazy",
    decoding: "async"
  }) : /*#__PURE__*/React.createElement("div", {
    className: "media-preview-art w-20 h-20 bg-zinc-800 border border-white/15 squircle-logo flex items-center justify-center text-zinc-400 font-mono text-[10px] shrink-0 font-bold uppercase"
  }, "MEDIA"), /*#__PURE__*/React.createElement("div", {
    className: "media-preview-copy min-w-0 flex-1"
  }, /*#__PURE__*/React.createElement("h3", {
    className: "media-preview-title text-base font-bold text-white mb-1"
  }, mediaInfo.title), /*#__PURE__*/React.createElement("p", {
    className: "media-preview-creator text-xs font-mono text-zinc-400 mb-2"
  }, mediaInfo.creator || mediaInfo.uploader || 'Savewave Engine'), /*#__PURE__*/React.createElement("div", {
    className: "media-preview-meta flex flex-wrap items-center gap-x-2 gap-y-1 font-mono text-[11px] text-[#e03d27]"
  }, /*#__PURE__*/React.createElement("span", null, typeof mediaInfo.platform === 'string' ? mediaInfo.platform.toUpperCase() : mediaInfo.platform && mediaInfo.platform.name || 'WEB MEDIA'), " • ", /*#__PURE__*/React.createElement("span", null, (mediaInfo.type || mode).toUpperCase()), Number.isFinite(mediaInfo.duration) && mediaInfo.duration > 0 ? /*#__PURE__*/React.createElement(React.Fragment, null, " • ", /*#__PURE__*/React.createElement("span", null, `${Math.floor(mediaInfo.duration / 60)}:${String(Math.round(mediaInfo.duration % 60)).padStart(2, '0')}`)) : null, " • ", /*#__PURE__*/React.createElement("span", null, mediaInfo.qualityLabel || 'BEST AVAILABLE QUALITY')))), /*#__PURE__*/React.createElement("div", {
    className: "media-preview-action w-full md:w-auto shrink-0"
  }, /*#__PURE__*/React.createElement(RigButton, {
    variant: "red",
    disabled: downloading || updatingYtDlp,
    className: "w-full md:w-auto py-4 px-8 text-xs",
    onClick: startNativeDownload
  }, downloading ? `SAVING ${Math.round(downloadProgress)}%` : 'SAVE'), downloading && /*#__PURE__*/React.createElement(React.Fragment, null, /*#__PURE__*/React.createElement("div", {
    className: "slim-progress mt-2",
    role: "progressbar",
    "aria-label": "Downloading media",
    "aria-valuemin": "0",
    "aria-valuemax": "100",
    "aria-valuenow": Math.round(downloadProgress)
  }, /*#__PURE__*/React.createElement("span", {
    style: {
      width: `${downloadProgress}%`
    }
  })), (downloadMeta.speed || downloadMeta.eta) && /*#__PURE__*/React.createElement("div", {
    className: "font-mono text-[10px] text-zinc-400 mt-1 text-center"
  }, downloadMeta.speed ? downloadMeta.speed : '', downloadMeta.speed && downloadMeta.eta ? ' • ETA ' : '', downloadMeta.eta || ''), activeJobId && /*#__PURE__*/React.createElement("button", {
    type: "button",
    className: "download-cancel",
    onClick: cancelDownload
  }, "CANCEL")))))), activeTab === 'queue' && engineStatus.platform === 'desktop' && /*#__PURE__*/React.createElement(RigCard, null, /*#__PURE__*/React.createElement("div", {
    className: "flex flex-col sm:flex-row sm:justify-between sm:items-center gap-4 mb-5"
  }, /*#__PURE__*/React.createElement("div", null, /*#__PURE__*/React.createElement("h2", {
    className: "font-mono text-xs uppercase tracking-widest text-zinc-400 font-semibold"
  }, "DOWNLOADS"), /*#__PURE__*/React.createElement("small", {
    className: "text-[11px] text-zinc-500 font-mono"
  }, "Saves automatically • Pause or resume anytime • Up to ", queueData.maxConcurrent || 2, " at once")), /*#__PURE__*/React.createElement("div", {
    className: "flex items-center gap-2"
  }, queueData.items.some(i => i.state === 'done' || i.state === 'cancelled') && /*#__PURE__*/React.createElement(RigButton, {
    variant: "outline",
    className: "py-2 px-4 text-[10px]",
    onClick: () => runQueueAction('clear')
  }, "CLEAR DONE"), /*#__PURE__*/React.createElement(RigButton, {
    variant: "outline",
    className: "py-2 px-4 text-[10px]",
    onClick: () => engineRef.current?.openDownloadsFolder?.().catch(() => {})
  }, "OPEN FOLDER"))), /*#__PURE__*/React.createElement("form", {
    onSubmit: handleQueueAddBatch,
    className: "mb-6"
  }, /*#__PURE__*/React.createElement("textarea", {
    value: batchInput,
    onChange: e => setBatchInput(e.target.value),
    rows: 3,
    placeholder: "Paste one or more links (one per line) — videos, songs, files, or magnet links",
    "aria-label": "Download links",
    className: "w-full bg-[#0d0d0e] border border-white/15 p-3 font-mono text-xs text-white placeholder-zinc-500 outline-none focus:border-[#e03d27] resize-y"
  }), /*#__PURE__*/React.createElement("div", {
    className: "flex flex-col sm:flex-row sm:items-center justify-between gap-3 mt-3"
  }, /*#__PURE__*/React.createElement("div", {
    className: "inline-flex bg-[#0d0d0e] p-1 border border-white/10 font-mono text-[10px] uppercase"
  }, /*#__PURE__*/React.createElement("button", {
    type: "button",
    onClick: () => setBatchMode('video'),
    className: `px-3 py-1.5 cursor-pointer ${batchMode === 'video' ? 'bg-[#e03d27] text-white font-bold' : 'text-zinc-400 hover:text-white'}`
  }, "Video"), /*#__PURE__*/React.createElement("button", {
    type: "button",
    onClick: () => setBatchMode('audio'),
    className: `px-3 py-1.5 cursor-pointer ${batchMode === 'audio' ? 'bg-[#e03d27] text-white font-bold' : 'text-zinc-400 hover:text-white'}`
  }, "Audio")), /*#__PURE__*/React.createElement(RigButton, {
    variant: "red",
    type: "submit",
    disabled: queueBusy || !batchInput.trim(),
    className: "py-2.5 px-6 text-[11px]"
  }, queueBusy ? 'ADDING...' : 'ADD LINKS'))), queueData.items.length === 0 ? /*#__PURE__*/React.createElement("p", {
    className: "font-mono text-xs text-zinc-600"
  }, "Nothing downloading yet. Paste links above to start.") : /*#__PURE__*/React.createElement("div", {
    className: "flex flex-col gap-3"
  }, queueData.items.map(item => {
    const pct = Number.isFinite(item.percent) ? Math.round(item.percent) : null;
    const dlLabel = formatBytes(item.downloadedBytes);
    const totLabel = formatBytes(item.totalBytes);
    const stateColor = item.state === 'done' ? 'text-emerald-400' : item.state === 'active' || item.state === 'verifying' ? 'text-[#e03d27]' : item.state === 'error' ? 'text-red-400' : item.state === 'paused' ? 'text-amber-400' : 'text-zinc-400';
    const stateLabel = item.state === 'active' ? 'Downloading' : item.state === 'queued' ? 'Waiting' : item.state === 'verifying' ? 'Finishing' : item.state === 'paused' ? 'Paused' : item.state === 'done' ? 'Done' : item.state === 'error' ? 'Failed' : 'Cancelled';
    const engineLabel = item.engine === 'direct' ? 'Fast' : item.engine === 'aria2' ? 'Torrent' : 'Media';
    return /*#__PURE__*/React.createElement("div", {
      key: item.id,
      className: "bg-[#0d0d0e] border border-white/10 p-4 flex flex-col gap-2.5"
    }, /*#__PURE__*/React.createElement("div", {
      className: "flex flex-col sm:flex-row sm:items-center justify-between gap-2"
    }, /*#__PURE__*/React.createElement("div", {
      className: "min-w-0 flex-1"
    }, /*#__PURE__*/React.createElement("h4", {
      className: "text-xs font-medium text-white truncate"
    }, item.title), /*#__PURE__*/React.createElement("div", {
      className: "font-mono text-[10px] text-zinc-500 flex flex-wrap items-center gap-x-2 gap-y-0.5 mt-0.5"
    }, /*#__PURE__*/React.createElement("span", {
      className: "text-zinc-300"
    }, engineLabel), /*#__PURE__*/React.createElement("span", null, "•"), /*#__PURE__*/React.createElement("span", {
      className: stateColor
    }, stateLabel), pct !== null && (item.state === 'active' || item.state === 'paused') && /*#__PURE__*/React.createElement(React.Fragment, null, /*#__PURE__*/React.createElement("span", null, "•"), /*#__PURE__*/React.createElement("span", null, pct, "%")), (dlLabel || totLabel) && /*#__PURE__*/React.createElement(React.Fragment, null, /*#__PURE__*/React.createElement("span", null, "•"), /*#__PURE__*/React.createElement("span", null, dlLabel || '0 B', totLabel ? ` / ${totLabel}` : '')), item.speed && /*#__PURE__*/React.createElement(React.Fragment, null, /*#__PURE__*/React.createElement("span", null, "•"), /*#__PURE__*/React.createElement("span", null, item.speed)), item.eta && /*#__PURE__*/React.createElement(React.Fragment, null, /*#__PURE__*/React.createElement("span", null, "•"), /*#__PURE__*/React.createElement("span", null, item.eta, " left")))), /*#__PURE__*/React.createElement("div", {
      className: "flex items-center gap-1.5 shrink-0 font-mono text-[10px]"
    }, (item.state === 'active' || item.state === 'queued') && /*#__PURE__*/React.createElement("button", {
      type: "button",
      onClick: () => runQueueAction('pause', item.id),
      className: "px-2.5 py-1 border border-white/20 text-zinc-200 hover:bg-white/10 cursor-pointer"
    }, "PAUSE"), item.state === 'paused' && /*#__PURE__*/React.createElement("button", {
      type: "button",
      onClick: () => runQueueAction('resume', item.id),
      className: "px-2.5 py-1 border border-[#e03d27]/60 text-[#e03d27] hover:bg-[#e03d27]/15 cursor-pointer"
    }, "RESUME"), (item.state === 'error' || item.state === 'cancelled') && /*#__PURE__*/React.createElement("button", {
      type: "button",
      onClick: () => runQueueAction('retry', item.id),
      className: "px-2.5 py-1 border border-[#e03d27]/60 text-[#e03d27] hover:bg-[#e03d27]/15 cursor-pointer"
    }, "RETRY"), /*#__PURE__*/React.createElement("button", {
      type: "button",
      onClick: () => runQueueAction('remove', item.id),
      className: "px-2.5 py-1 border border-white/15 text-zinc-400 hover:text-white hover:bg-white/10 cursor-pointer"
    }, "REMOVE"))), (item.state === 'active' || item.state === 'paused') && pct !== null && /*#__PURE__*/React.createElement("div", {
      className: "slim-progress",
      role: "progressbar",
      "aria-valuemin": "0",
      "aria-valuemax": "100",
      "aria-valuenow": pct
    }, /*#__PURE__*/React.createElement("span", {
      style: {
        width: `${pct}%`
      }
    })), item.errorMessage && /*#__PURE__*/React.createElement("p", {
      className: "font-mono text-[10px] text-red-400"
    }, item.errorMessage));
  }))), activeTab === 'history' && /*#__PURE__*/React.createElement(RigCard, null, /*#__PURE__*/React.createElement("div", {
    className: "flex flex-col sm:flex-row sm:justify-between sm:items-center gap-4 mb-6"
  }, /*#__PURE__*/React.createElement("div", null, /*#__PURE__*/React.createElement("h2", {
    className: "font-mono text-xs uppercase tracking-widest text-zinc-400 font-semibold"
  }, "ON-DEVICE DOWNLOAD HISTORY"), /*#__PURE__*/React.createElement("small", {
    className: "text-[11px] text-zinc-500 font-mono"
  }, "Stored locally by this app • Never synced")), clientHistory.length > 0 && /*#__PURE__*/React.createElement(RigButton, {
    variant: "outline",
    className: "py-2 px-4 text-[10px]",
    onClick: clearLocalHistory
  }, "CLEAR HISTORY")), clientHistory.length === 0 ? /*#__PURE__*/React.createElement("p", {
    className: "font-mono text-xs text-zinc-600"
  }, "No downloads yet.") : /*#__PURE__*/React.createElement("div", {
    className: "history-list flex flex-col gap-3"
  }, clientHistory.slice(0, visibleHistoryCount).map((item, i) => /*#__PURE__*/React.createElement("div", {
    key: item.id || `${item.timestamp}-${i}`,
    className: "bg-[#0d0d0e] border border-white/10 p-4 flex flex-col sm:flex-row sm:justify-between sm:items-center gap-2 card-hover-lift"
  }, /*#__PURE__*/React.createElement("div", {
    className: "min-w-0 flex-1 pr-4"
  }, /*#__PURE__*/React.createElement("h4", {
    className: "text-xs font-medium text-white truncate"
  }, item.title), /*#__PURE__*/React.createElement("span", {
    className: "font-mono text-[11px] text-zinc-500"
  }, item.uploader || item.platform || 'Unknown source', " • ", (item.mode || item.mediaType || 'media').toUpperCase(), " • ", item.timestamp ? new Date(item.timestamp).toLocaleString() : 'Unknown time')), /*#__PURE__*/React.createElement("span", {
    className: "font-mono text-[10px] text-emerald-400 shrink-0"
  }, "SAVED"))), visibleHistoryCount < clientHistory.length && /*#__PURE__*/React.createElement(RigButton, {
    variant: "outline",
    className: "self-center mt-3 py-3 px-6",
    onClick: () => setVisibleHistoryCount(count => Math.min(count + HISTORY_PAGE_SIZE, clientHistory.length))
  }, "LOAD MORE (", clientHistory.length - visibleHistoryCount, ")"))), activeTab === 'privacy' && /*#__PURE__*/React.createElement(RigCard, null, /*#__PURE__*/React.createElement("div", {
    className: "privacy-heading"
  }, /*#__PURE__*/React.createElement("h2", null, "Your space. ", /*#__PURE__*/React.createElement("em", null, "Your media.")), /*#__PURE__*/React.createElement("p", null, "Simple, private by design.")), /*#__PURE__*/React.createElement("div", {
    className: "privacy-grid"
  }, /*#__PURE__*/React.createElement("div", {
    className: "privacy-card"
  }, /*#__PURE__*/React.createElement("h3", null, "On your device"), /*#__PURE__*/React.createElement("p", null, "Processing and download history stay on your device.")), /*#__PURE__*/React.createElement("div", {
    className: "privacy-card"
  }, /*#__PURE__*/React.createElement("h3", null, "No account"), /*#__PURE__*/React.createElement("p", null, "Savewave does not require an account or upload media to our servers.")), /*#__PURE__*/React.createElement("div", {
    className: "privacy-card"
  }, /*#__PURE__*/React.createElement("h3", null, "Your connections"), /*#__PURE__*/React.createElement("p", null, "Source sites receive your device's network requests.")), /*#__PURE__*/React.createElement("div", {
    className: "privacy-card"
  }, /*#__PURE__*/React.createElement("h3", null, "You're in control"), /*#__PURE__*/React.createElement("p", null, "Clear your local history whenever you want."))), /*#__PURE__*/React.createElement("div", {
    className: "app-maintenance mt-6 flex flex-col gap-4"
  }, /*#__PURE__*/React.createElement("div", {
    className: "flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4"
  }, /*#__PURE__*/React.createElement("div", null, /*#__PURE__*/React.createElement("h3", null, "Updates"), /*#__PURE__*/React.createElement("p", null, "Savewave v", appVersion, engineStatus.engineVersion ? `  /  yt-dlp ${engineStatus.engineVersion}` : '', installingUpdate && updateProgress ? `  •  ${updateProgress.stage.toUpperCase()} ${updateProgress.percent}%` : '', !installingUpdate && updateError ? `  •  ${updateError}` : '')), /*#__PURE__*/React.createElement(RigButton, {
    variant: "red",
    disabled: updatingYtDlp || installingUpdate || loading || downloading,
    onClick: async () => {
      if (updateCheckInFlightRef.current || updatingYtDlp || installingUpdate) return;
      if (Date.now() - lastUpdateCheckAtRef.current < 2500) return;
      lastUpdateCheckAtRef.current = Date.now();
      updateCheckInFlightRef.current = true;
      setUpdatingYtDlp(true);
      setUpdateError(null);
      try {
        const engine = engineRef.current;
        if (engine.getPlatform() === 'desktop' && engine.checkForUpdate) {
          const appCheck = engine.checkForUpdate();
          const engineCheck = engineStatus.state === 'ready' ? engine.updateYtDlp() : Promise.reject(new Error('Engine unavailable'));
          const [appResult, engineResult] = await Promise.allSettled([appCheck, engineCheck]);
          await checkEngine(true);
          const info = appResult.status === 'fulfilled' ? appResult.value : null;
          const engineSummary = engineResult.status === 'fulfilled' ? 'yt-dlp check complete.' : 'Could not check yt-dlp. Try again.';
          if (info) setUpdateInfo(info);
          if (info?.updateAvailable && info.downloadUrl && desktopSettings.autoUpdate) {
            setInstallingUpdate(true);
            await engine.downloadAndInstallUpdate(info);
            return;
          }
          if (info?.updateAvailable) {
            setModalConfig({
              isOpen: true,
              title: `SAVEWAVE ${info.latestVersion} AVAILABLE`,
              message: `${info.notes || 'A new version of Savewave is available.'} ${engineSummary}`,
              primaryAction: {
                label: 'INSTALL UPDATE',
                onClick: () => {
                  closeModal();
                  engine.downloadAndInstallUpdate(info).catch(() => window.SavewaveCore.openExternal(info.downloadUrl || info.releaseUrl));
                }
              },
              secondaryAction: {
                label: 'RELEASE NOTES',
                onClick: () => window.SavewaveCore.openExternal(info.releaseUrl)
              }
            });
          } else {
            const appSummary = info ? `Savewave v${appVersion} is up to date.` : 'Could not check for a Savewave update.';
            showAlert(`${appSummary} ${engineSummary}`, 'UPDATE CHECK');
          }
          return;
        }
        const appCheck = engine.getReleaseInfo();
        const engineCheck = engineStatus.platform === 'desktop' && engineStatus.state === 'ready' ? engine.updateYtDlp() : Promise.reject(new Error('Engine unavailable'));
        const [appResult, engineResult] = await Promise.allSettled([appCheck, engineCheck]);
        if (engineStatus.platform === 'desktop') await checkEngine(true);
        const release = appResult.status === 'fulfilled' ? appResult.value : null;
        const engineSummary = engineResult.status === 'fulfilled' ? 'yt-dlp check complete.' : 'Could not check yt-dlp. Try again.';
        if (release?.updateAvailable) {
          setModalConfig({
            isOpen: true,
            title: `SAVEWAVE ${release.version} AVAILABLE`,
            message: `${release.summary} ${engineSummary}`,
            primaryAction: {
              label: 'DOWNLOAD UPDATE',
              onClick: () => window.SavewaveCore.openExternal(release.downloadUrl)
            },
            secondaryAction: null
          });
        } else {
          const appSummary = release ? `Savewave v${appVersion} is up to date.` : 'Could not check for a Savewave update.';
          showAlert(`${appSummary} ${engineSummary}`, 'UPDATE CHECK');
        }
      } catch (err) {
        setInstallingUpdate(false);
        setUpdateProgress(null);
        const msg = err?.message || 'Could not complete the update check. Please try again.';
        setUpdateError(msg);
        showAlert(msg, 'UPDATE CHECK');
      } finally {
        updateCheckInFlightRef.current = false;
        setUpdatingYtDlp(false);
      }
    }
  }, installingUpdate ? `INSTALLING ${updateProgress?.percent || 0}%` : updatingYtDlp ? 'CHECKING...' : updateInfo?.updateAvailable ? `INSTALL v${updateInfo.latestVersion}` : 'CHECK FOR UPDATES')), engineStatus.platform === 'desktop' && /*#__PURE__*/React.createElement("div", {
    className: "flex flex-col sm:flex-row gap-4 pt-3 border-t border-white/10 font-mono text-xs text-zinc-300"
  }, /*#__PURE__*/React.createElement("label", {
    className: "flex items-center gap-2 cursor-pointer select-none"
  }, /*#__PURE__*/React.createElement("input", {
    type: "checkbox",
    checked: Boolean(desktopSettings.autoUpdate),
    onChange: e => updateDesktopSetting({
      autoUpdate: e.target.checked
    }),
    className: "accent-[#e03d27] w-4 h-4 cursor-pointer"
  }), /*#__PURE__*/React.createElement("span", null, "Automatic silent updates"))), /*#__PURE__*/React.createElement("div", {
    className: "flex items-center justify-between gap-3 pt-3 border-t border-white/10"
  }, /*#__PURE__*/React.createElement("button", {
    type: "button",
    onClick: () => window.SavewaveCore.openExternal('https://kuberbassi.com'),
    title: "kuberbassi.com",
    className: "inline-flex items-center gap-1.5 font-mono text-xs text-zinc-400 hover:text-white transition-colors cursor-pointer"
  }, /*#__PURE__*/React.createElement("svg", {
    viewBox: "0 0 256 256",
    fill: "currentColor",
    className: "w-3.5 h-3.5 opacity-75",
    "aria-hidden": "true"
  }, /*#__PURE__*/React.createElement("path", {
    d: "M128,24A104,104,0,1,0,232,128,104.11,104.11,0,0,0,128,24Zm0,192a88,88,0,1,1,88-88A88.1,88.1,0,0,1,128,216ZM96,128a32,32,0,0,0,57.6,19.2,8,8,0,0,1,12.8,9.61,48,48,0,1,1,0-57.62,8,8,0,0,1-12.8,9.61A32,32,0,0,0,96,128Z"
  })), /*#__PURE__*/React.createElement("span", null, "Kuber Bassi")), /*#__PURE__*/React.createElement("div", {
    className: "flex items-center gap-2"
  }, /*#__PURE__*/React.createElement("button", {
    type: "button",
    onClick: () => window.SavewaveCore.openExternal('https://github.com/kuberbassi/savewave'),
    "aria-label": "Savewave on GitHub",
    title: "GitHub",
    className: "inline-flex items-center justify-center w-8 h-8 rounded-full border border-white/10 bg-white/[0.04] text-zinc-300 hover:text-white hover:border-white/25 hover:bg-white/[0.09] transition-colors cursor-pointer"
  }, /*#__PURE__*/React.createElement("svg", {
    viewBox: "0 0 256 256",
    fill: "currentColor",
    className: "w-4 h-4",
    "aria-hidden": "true"
  }, /*#__PURE__*/React.createElement("path", {
    d: "M208.31,75.68A59.78,59.78,0,0,0,202.93,28,8,8,0,0,0,196,24a59.75,59.75,0,0,0-48,24H124A59.75,59.75,0,0,0,76,24a8,8,0,0,0-6.93,4,59.78,59.78,0,0,0-5.38,47.68A58.14,58.14,0,0,0,56,104v8a56.06,56.06,0,0,0,48.44,55.47A39.8,39.8,0,0,0,96,192v8H72a24,24,0,0,1-24-24A40,40,0,0,0,8,136a8,8,0,0,0,0,16,24,24,0,0,1,24,24,40,40,0,0,0,40,40H96v16a8,8,0,0,0,16,0V192a24,24,0,0,1,48,0v40a8,8,0,0,0,16,0V192a39.8,39.8,0,0,0-8.44-24.53A56.06,56.06,0,0,0,216,112v-8A58.14,58.14,0,0,0,208.31,75.68ZM200,112a40,40,0,0,1-40,40H112a40,40,0,0,1-40-40v-8a41.74,41.74,0,0,1,6.9-22.48A8,8,0,0,0,80,73.83a43.81,43.81,0,0,1,.79-33.58,43.88,43.88,0,0,1,32.32,20.06A8,8,0,0,0,119.82,64h32.35a8,8,0,0,0,6.74-3.69,43.87,43.87,0,0,1,32.32-20.06A43.81,43.81,0,0,1,192,73.83a8.09,8.09,0,0,0,1,7.65A41.72,41.72,0,0,1,200,104Z"
  }))), /*#__PURE__*/React.createElement("button", {
    type: "button",
    onClick: () => window.SavewaveCore.openExternal('mailto:me@kuberbassi.com'),
    "aria-label": "Email me@kuberbassi.com",
    title: "me@kuberbassi.com",
    className: "inline-flex items-center justify-center w-8 h-8 rounded-full border border-white/10 bg-white/[0.04] text-zinc-300 hover:text-white hover:border-white/25 hover:bg-white/[0.09] transition-colors cursor-pointer"
  }, /*#__PURE__*/React.createElement("svg", {
    viewBox: "0 0 256 256",
    fill: "currentColor",
    className: "w-4 h-4",
    "aria-hidden": "true"
  }, /*#__PURE__*/React.createElement("path", {
    d: "M224,48H32a8,8,0,0,0-8,8V192a16,16,0,0,0,16,16H216a16,16,0,0,0,16-16V56A8,8,0,0,0,224,48ZM203.43,64,128,133.15,52.57,64ZM216,192H40V74.19l82.59,75.71a8,8,0,0,0,10.82,0L216,74.19V192Z"
  }))))))))), /*#__PURE__*/React.createElement("div", {
    className: "app-wordmark"
  }, /*#__PURE__*/React.createElement("button", {
    type: "button",
    onClick: () => window.SavewaveCore.openExternal('https://savewave.kuberbassi.com/'),
    "aria-label": "Open Savewave website"
  }, "SAVEWAVE")));
};

// Render React App
const root = ReactDOM.createRoot(document.getElementById('root'));
root.render(/*#__PURE__*/React.createElement(SavewaveApp, null));
requestAnimationFrame(() => document.documentElement.classList.add('app-mounted'));
