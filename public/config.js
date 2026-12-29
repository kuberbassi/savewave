(function () {
  'use strict';
  const platforms = [
    { name: 'YOUTUBE', label: 'YouTube', capability: 'VIDEO + AUDIO', title: 'YouTube videos, Shorts, and audio' },
    { name: 'SPOTIFY', label: 'Spotify', capability: 'SMART MATCH', title: 'Spotify tracks matched to clean recordings' },
    { name: 'INSTAGRAM', label: 'Instagram Reels', capability: 'REELS', title: 'Instagram Reels; optional local login if required' },
    { name: 'REDDIT', label: 'Reddit', capability: 'VIDEO + AUDIO', title: 'Reddit videos and media (reddit.com, redd.it)' },
    { name: 'TWITTER', label: 'X / Twitter', capability: 'POSTS', title: 'X/Twitter videos; optional local login if required' },
    { name: 'FACEBOOK', label: 'Facebook', capability: 'VIDEOS', title: 'Facebook videos & Reels; optional local login if required' },
    { name: 'SOUNDCLOUD', label: 'SoundCloud', capability: 'AUDIO', title: 'SoundCloud public audio tracks' },
    { name: 'DIRECT', label: 'Files & Torrents', capability: 'FAST + MAGNET', title: 'Direct multi-part files, streams, and built-in magnet/.torrent downloads on Windows' }
  ];
  window.SavewaveConfig = Object.freeze({
    version: '2.0.17',
    websiteUrl: 'https://savewave.kuberbassi.com/',
    repositoryUrl: 'https://github.com/kuberbassi/savewave',
    releasesUrl: 'https://github.com/kuberbassi/savewave/releases',
    platforms: Object.freeze(platforms.map(Object.freeze)),
    tickerItems: Object.freeze(['BEST AVAILABLE QUALITY', 'FAST MULTI-PART', 'BUILT-IN TORRENTS', 'PAUSE & RESUME', 'LOCAL PROCESSING', 'ON-DEVICE HISTORY', 'SPOTIFY SMART MATCH'])
  });
})();
