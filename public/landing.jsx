const { version: BUNDLED_VERSION, platforms: PLATFORMS, releasesUrl: RELEASE_PAGE } = window.SavewaveConfig;

const iconPaths = {"arrow-up-right": "M200,64V168a8,8,0,0,1-16,0V83.31L69.66,197.66a8,8,0,0,1-11.32-11.32L172.69,72H88a8,8,0,0,1,0-16H192A8,8,0,0,1,200,64Z", "arrow-down": "M205.66,149.66l-72,72a8,8,0,0,1-11.32,0l-72-72a8,8,0,0,1,11.32-11.32L120,196.69V40a8,8,0,0,1,16,0V196.69l58.34-58.35a8,8,0,0,1,11.32,11.32Z", "link-simple": "M165.66,90.34a8,8,0,0,1,0,11.32l-64,64a8,8,0,0,1-11.32-11.32l64-64A8,8,0,0,1,165.66,90.34ZM215.6,40.4a56,56,0,0,0-79.2,0L106.34,70.45a8,8,0,0,0,11.32,11.32l30.06-30a40,40,0,0,1,56.57,56.56l-30.07,30.06a8,8,0,0,0,11.31,11.32L215.6,119.6a56,56,0,0,0,0-79.2ZM138.34,174.22l-30.06,30.06a40,40,0,1,1-56.56-56.57l30.05-30.05a8,8,0,0,0-11.32-11.32L40.4,136.4a56,56,0,0,0,79.2,79.2l30.06-30.07a8,8,0,0,0-11.32-11.31Z", "check-circle": "M173.66,98.34a8,8,0,0,1,0,11.32l-56,56a8,8,0,0,1-11.32,0l-24-24a8,8,0,0,1,11.32-11.32L112,148.69l50.34-50.35A8,8,0,0,1,173.66,98.34ZM232,128A104,104,0,1,1,128,24,104.11,104.11,0,0,1,232,128Zm-16,0a88,88,0,1,0-88,88A88.1,88.1,0,0,0,216,128Z", "youtube-logo": "M164.44,121.34l-48-32A8,8,0,0,0,104,96v64a8,8,0,0,0,12.44,6.66l48-32a8,8,0,0,0,0-13.32ZM120,145.05V111l25.58,17ZM234.33,69.52a24,24,0,0,0-14.49-16.4C185.56,39.88,131,40,128,40s-57.56-.12-91.84,13.12a24,24,0,0,0-14.49,16.4C19.08,79.5,16,97.74,16,128s3.08,48.5,5.67,58.48a24,24,0,0,0,14.49,16.41C69,215.56,120.4,216,127.34,216h1.32c6.94,0,58.37-.44,91.18-13.11a24,24,0,0,0,14.49-16.41c2.59-10,5.67-28.22,5.67-58.48S236.92,79.5,234.33,69.52Zm-15.49,113a8,8,0,0,1-4.77,5.49c-31.65,12.22-85.48,12-86,12H128c-.54,0-54.33.2-86-12a8,8,0,0,1-4.77-5.49C34.8,173.39,32,156.57,32,128s2.8-45.39,5.16-54.47A8,8,0,0,1,41.93,68c30.52-11.79,81.66-12,85.85-12h.27c.54,0,54.38-.18,86,12a8,8,0,0,1,4.77,5.49C221.2,82.61,224,99.43,224,128S221.2,173.39,218.84,182.47Z", "instagram-logo": "M128,80a48,48,0,1,0,48,48A48.05,48.05,0,0,0,128,80Zm0,80a32,32,0,1,1,32-32A32,32,0,0,1,128,160ZM176,24H80A56.06,56.06,0,0,0,24,80v96a56.06,56.06,0,0,0,56,56h96a56.06,56.06,0,0,0,56-56V80A56.06,56.06,0,0,0,176,24Zm40,152a40,40,0,0,1-40,40H80a40,40,0,0,1-40-40V80A40,40,0,0,1,80,40h96a40,40,0,0,1,40,40ZM192,76a12,12,0,1,1-12-12A12,12,0,0,1,192,76Z", "spotify-logo": "M128,24A104,104,0,1,0,232,128,104.11,104.11,0,0,0,128,24Zm0,192a88,88,0,1,1,88-88A88.1,88.1,0,0,1,128,216Zm31.07-46.26a8,8,0,0,1-10.81,3.33,42.79,42.79,0,0,0-40.52,0,8,8,0,0,1-7.48-14.14,59.33,59.33,0,0,1,55.48,0A8,8,0,0,1,159.07,169.74Zm32-56a8,8,0,0,1-10.83,3.29,110.62,110.62,0,0,0-104.46,0,8,8,0,0,1-7.54-14.12,126.67,126.67,0,0,1,119.54,0A8,8,0,0,1,191.06,113.76Zm-16,28a8,8,0,0,1-10.82,3.3,77,77,0,0,0-72.48,0,8,8,0,0,1-7.52-14.12,93,93,0,0,1,87.52,0A8,8,0,0,1,175.06,141.76Z", "soundcloud-logo": "M24,120v48a8,8,0,0,1-16,0V120a8,8,0,0,1,16,0ZM48,88a8,8,0,0,0-8,8v96a8,8,0,0,0,16,0V96A8,8,0,0,0,48,88Zm32-8a8,8,0,0,0-8,8V192a8,8,0,0,0,16,0V88A8,8,0,0,0,80,80Zm32-32a8,8,0,0,0-8,8V192a8,8,0,0,0,16,0V56A8,8,0,0,0,112,48Zm110.84,58.34A80,80,0,0,0,144,40a8,8,0,0,0,0,16,63.76,63.76,0,0,1,63.68,57.53,8,8,0,0,0,6.44,7A32,32,0,0,1,208,184H144a8,8,0,0,0,0,16h64a48,48,0,0,0,14.84-93.66Z", "file": "M213.66,82.34l-56-56A8,8,0,0,0,152,24H56A16,16,0,0,0,40,40V216a16,16,0,0,0,16,16H200a16,16,0,0,0,16-16V88A8,8,0,0,0,213.66,82.34ZM160,51.31,188.69,80H160ZM200,216H56V40h88V88a8,8,0,0,0,8,8h48V216Z", "windows-logo": "M208,136H128a8,8,0,0,0-8,8v57.45a8,8,0,0,0,6.57,7.88l80,14.54A7.61,7.61,0,0,0,208,224a8,8,0,0,0,8-8V144A8,8,0,0,0,208,136Zm-8,70.41-64-11.63V152h64ZM96,136H32a8,8,0,0,0-8,8v40a8,8,0,0,0,6.57,7.87l64,11.64a8.54,8.54,0,0,0,1.43.13,8,8,0,0,0,8-8V144A8,8,0,0,0,96,136Zm-8,50.05-48-8.73V152H88ZM213.13,33.86a8,8,0,0,0-6.56-1.73l-80,14.55A8,8,0,0,0,120,54.55V112a8,8,0,0,0,8,8h80a8,8,0,0,0,8-8V40A8,8,0,0,0,213.13,33.86ZM200,104H136V61.22l64-11.63ZM101.13,54.22a8,8,0,0,0-6.56-1.73l-64,11.64A8,8,0,0,0,24,72v40a8,8,0,0,0,8,8H96a8,8,0,0,0,8-8V60.36A8,8,0,0,0,101.13,54.22ZM88,104H40V78.68L88,70Z", "android-logo": "M176,148a12,12,0,1,1-12-12A12,12,0,0,1,176,148ZM92,136a12,12,0,1,0,12,12A12,12,0,0,0,92,136Zm148,24v24a16,16,0,0,1-16,16H32a16,16,0,0,1-16-16V161.13A113.38,113.38,0,0,1,51.4,78.72L26.34,53.66A8,8,0,0,1,37.66,42.34L63.82,68.5a111.43,111.43,0,0,1,128.55-.19l26-26a8,8,0,0,1,11.32,11.32L204.82,78.5c.75.71,1.5,1.43,2.24,2.17A111.25,111.25,0,0,1,240,160Zm-16,0a96,96,0,0,0-96-96h-.34C74.91,64.18,32,107.75,32,161.13V184H224Z", "github-logo": "M208.31,75.68A59.78,59.78,0,0,0,202.93,28,8,8,0,0,0,196,24a59.75,59.75,0,0,0-48,24H124A59.75,59.75,0,0,0,76,24a8,8,0,0,0-6.93,4,59.78,59.78,0,0,0-5.38,47.68A58.14,58.14,0,0,0,56,104v8a56.06,56.06,0,0,0,48.44,55.47A39.8,39.8,0,0,0,96,192v8H72a24,24,0,0,1-24-24A40,40,0,0,0,8,136a8,8,0,0,0,0,16,24,24,0,0,1,24,24,40,40,0,0,0,40,40H96v16a8,8,0,0,0,16,0V192a24,24,0,0,1,48,0v40a8,8,0,0,0,16,0V192a39.8,39.8,0,0,0-8.44-24.53A56.06,56.06,0,0,0,216,112v-8A58.14,58.14,0,0,0,208.31,75.68ZM200,112a40,40,0,0,1-40,40H112a40,40,0,0,1-40-40v-8a41.74,41.74,0,0,1,6.9-22.48A8,8,0,0,0,80,73.83a43.81,43.81,0,0,1,.79-33.58,43.88,43.88,0,0,1,32.32,20.06A8,8,0,0,0,119.82,64h32.35a8,8,0,0,0,6.74-3.69,43.87,43.87,0,0,1,32.32-20.06A43.81,43.81,0,0,1,192,73.83a8.09,8.09,0,0,0,1,7.65A41.72,41.72,0,0,1,200,104Z", "envelope-simple": "M224,48H32a8,8,0,0,0-8,8V192a16,16,0,0,0,16,16H216a16,16,0,0,0,16-16V56A8,8,0,0,0,224,48ZM203.43,64,128,133.15,52.57,64ZM216,192H40V74.19l82.59,75.71a8,8,0,0,0,10.82,0L216,74.19V192Z", "copyright": "M128,24A104,104,0,1,0,232,128,104.11,104.11,0,0,0,128,24Zm0,192a88,88,0,1,1,88-88A88.1,88.1,0,0,1,128,216ZM96,128a32,32,0,0,0,57.6,19.2,8,8,0,0,1,12.8,9.61,48,48,0,1,1,0-57.62,8,8,0,0,1-12.8,9.61A32,32,0,0,0,96,128Z", "play-circle": "M128,24A104,104,0,1,0,232,128,104.11,104.11,0,0,0,128,24Zm0,192a88,88,0,1,1,88-88A88.1,88.1,0,0,1,128,216Zm48.24-94.78-64-40A8,8,0,0,0,100,88v80a8,8,0,0,0,12.24,6.78l64-40a8,8,0,0,0,0-13.56ZM116,153.57V102.43L156.91,128Z", "download-simple": "M224,144v64a8,8,0,0,1-8,8H40a8,8,0,0,1-8-8V144a8,8,0,0,1,16,0v56H208V144a8,8,0,0,1,16,0Zm-101.66,5.66a8,8,0,0,0,11.32,0l40-40a8,8,0,0,0-11.32-11.32L136,124.69V32a8,8,0,0,0-16,0v92.69L93.66,98.34a8,8,0,0,0-11.32,11.32Z", "asterisk": "M214.86,180.12a8,8,0,0,1-11,2.74L136,142.13V216a8,8,0,0,1-16,0V142.13L52.12,182.86a8,8,0,1,1-8.23-13.72L112.45,128,43.89,86.86a8,8,0,1,1,8.23-13.72L120,113.87V40a8,8,0,0,1,16,0v73.87l67.88-40.73a8,8,0,1,1,8.23,13.72L143.55,128l68.56,41.14A8,8,0,0,1,214.86,180.12Z"};
const Icon = ({ name }) => <svg className="sw-icon" viewBox="0 0 256 256" fill="currentColor" aria-hidden="true"><path d={iconPaths[name]} /></svg>;
const sourceIcons = { YOUTUBE: 'youtube-logo', INSTAGRAM: 'instagram-logo', SPOTIFY: 'spotify-logo', SOUNDCLOUD: 'soundcloud-logo' };

const LandingPage = () => {
  const year = new Date().getFullYear();
  const copyrightYear = year > 2026 ? `2026-${String(year).slice(-2)}` : '2026';
  const [compactHeader, setCompactHeader] = React.useState(false);
  React.useEffect(() => {
    const updateHeader = () => setCompactHeader(current => current ? window.scrollY > 24 : window.scrollY > 80);
    updateHeader();
    window.addEventListener('scroll', updateHeader, { passive: true });
    return () => window.removeEventListener('scroll', updateHeader);
  }, []);
  const [release, setRelease] = React.useState({ version: BUNDLED_VERSION, windowsDownloadUrl: RELEASE_PAGE, androidDownloadUrl: RELEASE_PAGE, changelogUrl: RELEASE_PAGE });
  React.useEffect(() => {
    const REPO = 'kuberbassi/savewave';
    const trustedAssetUrl = (asset) => {
      if (!asset || typeof asset.browser_download_url !== 'string') return '';
      try {
        const url = new URL(asset.browser_download_url);
        return url.origin === 'https://github.com' && url.pathname.startsWith(`/${REPO}/releases/download/`) ? url.href : '';
      } catch {
        return '';
      }
    };
    const pickAsset = (assets, patterns) => {
      for (const pattern of patterns) {
        const match = assets.find(a => pattern.test(a.name || '') && trustedAssetUrl(a));
        if (match) return trustedAssetUrl(match);
      }
      return '';
    };
    fetch(`https://api.github.com/repos/${REPO}/releases/latest`, { headers: { Accept: 'application/vnd.github+json' } })
      .then(r => r.ok ? r.json() : Promise.reject())
      .then(data => {
        const assets = Array.isArray(data.assets) ? data.assets : [];
        const rawVersion = typeof data.tag_name === 'string' ? data.tag_name.replace(/^v/i, '') : '';
        const releaseUrl = typeof data.html_url === 'string' && data.html_url.startsWith(`https://github.com/${REPO}/releases/`) ? data.html_url : RELEASE_PAGE;
        setRelease({
          version: /^\d+\.\d+\.\d+$/.test(rawVersion) ? rawVersion : BUNDLED_VERSION,
          windowsDownloadUrl: pickAsset(assets, [/-windows-x64-setup\.exe$/i, /[_-]x64-setup\.exe$/i]) || releaseUrl,
          // Mobile browsers can stall at 100% on GitHub's direct APK redirect, so open the latest release page.
          androidDownloadUrl: releaseUrl,
          changelogUrl: releaseUrl,
        });
      })
      .catch(() => {
        fetch('client-version.json', { cache: 'no-store' }).then(r => r.ok ? r.json() : Promise.reject()).then(data => {
          const safe = (url) => typeof url === 'string' && url.startsWith('https://github.com/') ? url : RELEASE_PAGE;
          setRelease({ version: /^\d+\.\d+\.\d+$/.test(data.version) ? data.version : BUNDLED_VERSION, windowsDownloadUrl: safe(data.windowsDownloadUrl || data.downloadUrl), androidDownloadUrl: safe(data.changelogUrl) || RELEASE_PAGE, changelogUrl: safe(data.changelogUrl) });
        }).catch(() => {});
      });
  }, []);
  return <div className="sw-site" id="top">
    <div className="sw-header-slot"><header className={`sw-header ${compactHeader ? 'is-compact' : ''}`}><a className="sw-brand" href="#top" aria-label={compactHeader ? 'Savewave, back to top' : 'Savewave home'}><img src="savewave-dark.png" alt="" /><span>savewave<span className="sw-brand-dot">.</span></span></a><nav aria-label="Main navigation" aria-hidden={compactHeader}><a href="#how" tabIndex={compactHeader ? -1 : undefined}>How it works</a><a href="#sources" tabIndex={compactHeader ? -1 : undefined}>Sources</a><a className="sw-nav-cta" href="#download" tabIndex={compactHeader ? -1 : undefined}><span className="sw-nav-label">Get Savewave</span><Icon name="arrow-up-right" /></a></nav></header></div>
    <main>
      <section className="sw-hero">
        <div className="sw-hero-glow" aria-hidden="true"></div>
        <div className="sw-hero-copy">
          <h1 className="sw-title sw-enter">Keep the<br/><em>good stuff.</em></h1>
          <p className="sw-intro sw-enter">Fast, private media &amp; file saving for Windows and Android. Videos, music, direct files, pause/resume Downloads, and built-in torrents on Windows.</p>
          <div className="sw-actions sw-enter"><a className="sw-primary" href="#download">Get Savewave <Icon name="arrow-up-right" /></a><a className="sw-secondary" href="#how">See how it works <Icon name="arrow-down" /></a></div>

        </div>
        <div className="sw-art sw-enter" aria-label="Illustration of a media link being saved">
          <div className="sw-orbit sw-orbit-one"></div><div className="sw-orbit sw-orbit-two"></div><div className="sw-orbit sw-orbit-three"></div>
          <div className="sw-disc"><div className="sw-disc-inner"><img src="savewave-dark.png" alt="" /></div></div>
          <div className="sw-float sw-float-top"><span className="sw-float-icon"><Icon name="link-simple" /></span><span><small>YOUR LINK</small><strong>Ready when you are</strong></span></div>
          <div className="sw-float sw-float-bottom"><span className="sw-check"><Icon name="check-circle" /></span><span><small>ALL YOURS</small><strong>Saved to your device</strong></span></div>


        </div>

      </section>
      <div className="sw-ribbon" aria-hidden="true"><div className="sw-ribbon-track">{[0,1].map(copy => <div className="sw-ribbon-group" key={copy}>{[0,1,2,3].map(item => <React.Fragment key={item}><span>Save what you love</span><Icon name="asterisk" /></React.Fragment>)}</div>)}</div></div>
      <section className="sw-how sw-section" id="how"><div className="sw-section-head sw-reveal"><div><h2>Three steps.<br/><em>That's it.</em></h2></div><p>Savewave resolves your link, previews the result, and selects an available format for your chosen mode.</p></div>
        <div className="sw-steps">{[['01','Find it.','Copy a link or share it to Savewave.','link-simple'],['02','Preview it.','Resolve the link and choose video or audio.','play-circle'],['03','Keep it.','Save it to your device.','download-simple']].map(([n,t,d,icon]) => <article className="sw-step sw-reveal" key={n}><div className="sw-step-top"><span>{n}</span><Icon name={icon} /></div><div><h3>{t}</h3><p>{d}</p></div></article>)}</div>
      </section>
      <section className="sw-sources sw-section" id="sources"><div className="sw-sources-copy sw-reveal"><h2>One place.<br/><em>Lots to love.</em></h2><p>Save from supported platforms and direct links. For Spotify tracks, the Rust matcher compares metadata with available YouTube recordings and asks when a choice is needed.</p><a href="#download" className="sw-text-link">Get started</a></div><div className="sw-source-grid sw-reveal">{PLATFORMS.map(p => <div className="sw-source" key={p.name}><Icon name={sourceIcons[p.name] || "file"} /><div><strong>{p.label}</strong><small>{p.capability}</small></div></div>)}</div></section>
      <section className="sw-how sw-section sw-technology" id="technology"><div className="sw-section-head sw-reveal"><div><h2>Made to work<br/><em>together.</em></h2></div><p>Two apps, one shared Rust core. Built for your device, with the details handled locally.</p></div>
        <div className="sw-steps">{[['01','A smarter match.','Spotify track metadata is matched against YouTube Music with trap rejection and cross-script support.','link-simple'],['02','Faster & safer.','Multi-part direct downloads write straight to disk with pause and resume — plus built-in aria2c for magnet links on Windows.','play-circle'],['03','Built for both.','Windows uses Tauri and React with a persistent Downloads queue. Android stays lean with Kotlin, Compose, and shared Rust matching.','download-simple']].map(([n,t,d,icon]) => <article className="sw-step sw-reveal" key={n}><div className="sw-step-top"><span>{n}</span><Icon name={icon} /></div><div><h3>{t}</h3><p>{d}</p></div></article>)}</div>
        <a className="sw-text-link sw-tech-link" href="https://github.com/kuberbassi/savewave#how-it-works">Explore the architecture and matching details <Icon name="arrow-up-right" /></a>
      </section>
      <section className="sw-download sw-section" id="download"><div className="sw-download-inner sw-reveal"><h2>Find it.<br/><em>Keep it.</em></h2><p>For Windows and Android. Free to use.</p><div className="sw-download-actions"><a className="sw-download-button" href={release.windowsDownloadUrl}><Icon name="windows-logo" /><div><strong>Download for Windows</strong><small>Windows 10/11</small></div><Icon name="arrow-up-right" /></a><a className="sw-download-button alt" href={release.androidDownloadUrl}><Icon name="android-logo" /><div><strong>Download for Android</strong><small>Android 10+</small></div><Icon name="arrow-up-right" /></a></div><div className="sw-version">v{release.version}</div><a className="sw-release-fallback" href={release.changelogUrl}>Downloads on GitHub <Icon name="arrow-up-right" /></a></div></section>
    </main><footer className="sw-footer"><div className="sw-copyright"><Icon name="copyright" /><span>{copyrightYear}</span><a href="https://kuberbassi.com">Kuber Bassi</a></div><div className="sw-footer-links"><a href="https://github.com/kuberbassi/savewave" aria-label="Savewave on GitHub"><Icon name="github-logo" /></a><a href="mailto:me@kuberbassi.com" aria-label="Email Kuber Bassi"><Icon name="envelope-simple" /></a></div></footer>
  </div>;
};

ReactDOM.createRoot(document.getElementById('root')).render(<LandingPage />);
