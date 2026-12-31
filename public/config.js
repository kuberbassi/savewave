(function () {
  'use strict';
  const platforms = [
    { name: 'YOUTUBE', label: 'YouTube', capability: 'VIDEO + AUDIO', title: 'YouTube videos, Shorts, and audio' },
    { name: 'SPOTIFY', label: 'Spotify', capability: 'SMART MATCH', title: 'Spotify tracks matched to clean recordings' },
    { name: 'SOUNDCLOUD', label: 'SoundCloud', capability: 'AUDIO', title: 'SoundCloud public audio tracks' },
    { name: 'REDDIT', label: 'Reddit', capability: 'VIDEO + AUDIO', title: 'Reddit videos and media (reddit.com, redd.it)' },
    { name: 'INSTAGRAM', label: 'Instagram Reels', capability: 'REELS', title: 'Instagram Reels; optional local login if required' },
    { name: 'TWITTER', label: 'X / Twitter', capability: 'CLIPS', title: 'X/Twitter videos; optional local login if required' },
    { name: 'FACEBOOK', label: 'Facebook', capability: 'VIDEOS', title: 'Facebook videos & Reels; optional local login if required' },
    { name: 'THREADS', label: 'Threads', capability: 'POSTS', title: 'Threads videos and posts' },
    { name: 'DIRECT', label: 'Files & Cloud', capability: 'DRIVE · DOCS · ROMS', title: '90+ formats plus public Google Drive, Docs/Sheets/Slides, Dropbox, and GitHub raw links' },
    { name: 'STREAM', label: 'Streams & Torrents', capability: 'M3U8 · MAGNET', title: 'HLS/DASH streams on both; built-in aria2c magnet & .torrent downloads on Windows' }
  ];
  window.SavewaveConfig = Object.freeze({
    version: '2.0.23',
    websiteUrl: 'https://savewave.kuberbassi.com/',
    repositoryUrl: 'https://github.com/kuberbassi/savewave',
    releasesUrl: 'https://github.com/kuberbassi/savewave/releases',
    platforms: Object.freeze(platforms.map(Object.freeze)),
    tickerItems: Object.freeze(['BEST AVAILABLE QUALITY', '16-CONNECTION DIRECT', 'GOOGLE DRIVE & DOCS', 'BUILT-IN TORRENTS', 'PAUSE & RESUME', 'LOCAL PROCESSING', 'SPOTIFY SMART MATCH'])
  });
})();
