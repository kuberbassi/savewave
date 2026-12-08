const { version: BUNDLED_VERSION, platforms: PLATFORMS, releasesUrl: RELEASE_PAGE } = window.SavewaveConfig;

const OfficialIcon = ({ name }) => {
  const props = { className: `landing-official-icon icon-${name.toLowerCase()}`, viewBox: '0 0 24 24', fill: 'currentColor', 'aria-hidden': true };
  if (name === 'YOUTUBE') return <svg {...props}><path d="M23.498 6.186a3.016 3.016 0 0 0-2.122-2.136C19.505 3.545 12 3.545 12 3.545s-7.505 0-9.377.505A3.017 3.017 0 0 0 .502 6.186C0 8.07 0 12 0 12s0 3.93.502 5.814a3.016 3.016 0 0 0 2.122 2.136c1.871.505 9.376.505 9.376.505s7.505 0 9.377-.505a3.015 3.015 0 0 0 2.122-2.136C24 15.93 24 12 24 12s0-3.93-.502-5.814zM9.545 15.568V8.432L15.818 12l-6.273 3.568z" /></svg>;
  if (name === 'INSTAGRAM') return <svg {...props}><path d="M12 2.163c3.204 0 3.584.012 4.85.07 3.252.148 4.771 1.691 4.919 4.919.058 1.265.069 1.645.069 4.849 0 3.205-.012 3.584-.069 4.849-.149 3.225-1.664 4.771-4.919 4.919-1.266.058-1.644.07-4.85.07-3.204 0-3.584-.012-4.849-.07-3.26-.149-4.771-1.699-4.919-4.92-.058-1.265-.07-1.644-.07-4.849 0-3.204.013-3.583.07-4.849.149-3.227 1.664-4.771 4.919-4.919C8.417 2.175 8.796 2.163 12 2.163zm0 3.675a6.162 6.162 0 100 12.324 6.162 6.162 0 000-12.324zm0 10.162a4 4 0 110-8 4 4 0 010 8zm6.406-11.845a1.44 1.44 0 100 2.881 1.44 1.44 0 000-2.881z" /></svg>;
  if (name === 'SPOTIFY') return <svg {...props}><path d="M12 0C5.376 0 0 5.376 0 12s5.376 12 12 12 12-5.376 12-12S18.624 0 12 0zm5.521 17.34c-.24.359-.66.48-1.021.24-2.82-1.74-6.36-2.101-10.561-1.141-.418.122-.779-.179-.899-.539-.12-.421.18-.78.54-.9 4.56-1.021 8.52-.6 11.64 1.32.42.18.479.659.301 1.02zm1.44-3.3c-.301.42-.841.6-1.262.3-3.239-1.98-8.159-2.58-11.939-1.38-.479.12-1.02-.12-1.14-.6-.12-.48.12-1.021.6-1.141 4.38-1.319 9.78-.658 13.5 1.621.361.181.54.78.241 1.2zm.12-3.36C15.24 8.4 8.82 8.16 5.16 9.301c-.6.18-1.2-.18-1.38-.72-.18-.6.18-1.2.72-1.38 4.2-1.261 11.28-1.02 15.721 1.621.539.3.719 1.02.419 1.56-.299.421-1.02.599-1.559.298z" /></svg>;
  if (name === 'SOUNDCLOUD') return <svg {...props}><path d="M23.999 14.165c-.052 1.796-1.612 3.169-3.4 3.169h-8.18a.68.68 0 0 1-.675-.683V7.862a.747.747 0 0 1 .452-.724s.75-.513 2.333-.513a5.364 5.364 0 0 1 2.763.755 5.433 5.433 0 0 1 2.57 3.54c.282-.08.574-.121.868-.12.884 0 1.73.358 2.347.992s.948 1.49.922 2.373ZM10.721 8.421c.247 2.98.427 5.697 0 8.672a.264.264 0 0 1-.53 0c-.395-2.946-.22-5.718 0-8.672a.264.264 0 0 1 .53 0ZM9.072 9.448c.285 2.659.37 4.986-.006 7.655a.277.277 0 0 1-.55 0c-.331-2.63-.256-5.02 0-7.655a.277.277 0 0 1 .556 0Zm-1.663-.257c.27 2.726.39 5.171 0 7.904a.266.266 0 0 1-.532 0c-.38-2.69-.257-5.21 0-7.904a.266.266 0 0 1 .532 0Zm-1.647.77a26.108 26.108 0 0 1-.008 7.147.272.272 0 0 1-.542 0 27.955 27.955 0 0 1 0-7.147.275.275 0 0 1 .55 0Zm-1.67 1.769c.421 1.865.228 3.5-.029 5.388a.257.257 0 0 1-.514 0c-.21-1.858-.398-3.549 0-5.389a.272.272 0 0 1 .543 0Zm-1.655-.273c.388 1.897.26 3.508-.01 5.412-.026.28-.514.283-.54 0-.244-1.878-.347-3.54-.01-5.412a.283.283 0 0 1 .56 0Zm-1.668.911c.4 1.268.257 2.292-.026 3.572a.257.257 0 0 1-.514 0c-.241-1.262-.354-2.312-.023-3.572a.283.283 0 0 1 .563 0Z" /></svg>;
  return <svg {...props} fill="none" stroke="currentColor" strokeWidth="2"><path d="M13 2H6a2 2 0 00-2 2v16a2 2 0 002 2h12a2 2 0 002-2V9z" /><path d="M13 2v7h7" /></svg>;
};

const LandingPage = () => {
  const [release, setRelease] = React.useState({ version: BUNDLED_VERSION, windowsDownloadUrl: RELEASE_PAGE, androidDownloadUrl: RELEASE_PAGE, changelogUrl: RELEASE_PAGE });
  React.useEffect(() => {
    fetch('/client-version.json', { cache: 'no-store' }).then(r => r.ok ? r.json() : Promise.reject()).then(data => {
      const safe = (url) => typeof url === 'string' && url.startsWith('https://github.com/') ? url : RELEASE_PAGE;
      setRelease({ version: /^\d+\.\d+\.\d+$/.test(data.version) ? data.version : BUNDLED_VERSION, windowsDownloadUrl: safe(data.windowsDownloadUrl || data.downloadUrl), androidDownloadUrl: safe(data.androidDownloadUrl), changelogUrl: safe(data.changelogUrl) });
    }).catch(() => {});
  }, []);
  return <div className="sw-site">
    <header className="sw-header"><a className="sw-brand" href="#top"><img src="savewave-dark.png" alt="" /><span>savewave<span className="sw-brand-dot">.</span></span></a><nav aria-label="Main navigation"><a href="#how">How it works</a><a href="#sources">Sources</a><a className="sw-nav-cta" href="#download">Get Savewave <span>?</span></a></nav></header>
    <main id="top">
      <section className="sw-hero">
        <div className="sw-hero-glow" aria-hidden="true"></div>
        <div className="sw-hero-copy"><div className="sw-eyebrow sw-enter"><span className="sw-dot"></span> YOUR MEDIA, IN YOUR HANDS <span className="sw-eyebrow-line"></span> 01 / 03</div>
          <h1 className="sw-title sw-enter">Keep the<br/><em>good stuff.</em></h1>
          <p className="sw-intro sw-enter">A little space for everything worth keeping. Save video and audio from the links you love, right to your device.</p>
          <div className="sw-actions sw-enter"><a className="sw-primary" href="#download">Get Savewave <span>?</span></a><a className="sw-secondary" href="#how">See how it works <span>?</span></a></div>
          <div className="sw-hero-note sw-enter"><span>?</span> FREE &amp; OPEN SOURCE <i></i> WINDOWS + ANDROID</div>
        </div>
        <div className="sw-art sw-enter" aria-label="Illustration of a media link being saved">
          <div className="sw-orbit sw-orbit-one"></div><div className="sw-orbit sw-orbit-two"></div><div className="sw-orbit sw-orbit-three"></div>
          <div className="sw-disc"><div className="sw-disc-inner"><img src="savewave-dark.png" alt="" /></div></div>
          <div className="sw-float sw-float-top"><span className="sw-float-icon">?</span><span><small>YOUR LINK</small><strong>Ready when you are</strong></span></div>
          <div className="sw-float sw-float-bottom"><span className="sw-check">?</span><span><small>ALL YOURS</small><strong>Saved to your device</strong></span></div>
          <span className="sw-art-label">A LITTLE LESS SCROLLING<br/>A LITTLE MORE KEEPING.</span>
          <span className="sw-spark sw-spark-one">?</span><span className="sw-spark sw-spark-two">?</span>
        </div>
        <div className="sw-hero-bottom"><span>MADE FOR THE MOMENTS YOU WANT TO KEEP</span><span>SCROLL TO EXPLORE ?</span></div>
      </section>
      <div className="sw-ribbon" aria-hidden="true"><div>GOOD FINDS DESERVE A HOME <span>?</span> SAVE IT FOR LATER <span>?</span> GOOD FINDS DESERVE A HOME <span>?</span> SAVE IT FOR LATER <span>?</span></div></div>
      <section className="sw-how sw-section" id="how"><div className="sw-section-head sw-reveal"><div><div className="sw-kicker">THE SHORT VERSION <span> / 02</span></div><h2>Three steps.<br/><em>That's it.</em></h2></div><p>No complicated setup. Just the link and a place to keep it.</p></div>
        <div className="sw-steps">{[['01','Find it.','Copy a supported link or share it to Savewave.','?'],['02','Preview it.','Choose video or audio and see what you?re saving.','?'],['03','Keep it.','Save it directly to your device, ready for later.','?']].map(([n,t,d,icon]) => <article className="sw-step sw-reveal" key={n}><div className="sw-step-top"><span>{n} / 03</span><span>{icon}</span></div><div><h3>{t}</h3><p>{d}</p></div></article>)}</div>
      </section>
      <section className="sw-sources sw-section" id="sources"><div className="sw-sources-copy sw-reveal"><div className="sw-kicker">PLAYS WELL WITH <span> / 03</span></div><h2>One place.<br/><em>Lots to love.</em></h2><p>From a favorite video to a track you want to revisit, start with a supported link.</p><a href="#download" className="sw-text-link">LET?S GET STARTED ?</a></div><div className="sw-source-grid sw-reveal">{PLATFORMS.map(p => <div className="sw-source" key={p.name}><OfficialIcon name={p.name}/><div><strong>{p.label}</strong><small>{p.capability}</small></div><span>?</span></div>)}</div></section>
      <section className="sw-download sw-section" id="download"><div className="sw-download-inner sw-reveal"><div className="sw-kicker">READY WHEN YOU ARE <span>?</span></div><h2>Find it.<br/><em>Keep it.</em></h2><p>For Windows and Android. Free to use.</p><div className="sw-download-actions"><a className="sw-download-button" href={release.windowsDownloadUrl}><span>?</span><div><strong>Download for Windows</strong><small>WINDOWS 10 / 11 ? X64</small></div><b>?</b></a><a className="sw-download-button alt" href={release.androidDownloadUrl}><span>?</span><div><strong>Download for Android</strong><small>ANDROID 10+ ? ARM64</small></div><b>?</b></a></div><div className="sw-download-foot">v{release.version} <span>?</span> <a href={release.changelogUrl}>RELEASE NOTES ?</a></div></div></section>
    </main><footer className="sw-footer"><a className="sw-brand" href="#top"><img src="savewave-dark.png" alt=""/><span>savewave<span className="sw-brand-dot">.</span></span></a><span>MADE FOR KEEPING.</span><div><a href="https://github.com/kuberbassi/savewave">GITHUB ?</a><a href="https://kuberbassi.com">KUBER BASSI ?</a></div></footer>
  </div>;
};

ReactDOM.createRoot(document.getElementById('root')).render(<LandingPage />);
