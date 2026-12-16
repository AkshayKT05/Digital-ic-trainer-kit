// =====================================================================
// service-worker.js: makes the installed app work offline.
//
// A service worker is a small script the browser runs in the background, between the
// page and the network. Every file request of the page passes through its 'fetch'
// handler below, so it can answer from a cache when there is no network.
//
// Strategy: NETWORK FIRST, cache as fallback.
//   - Online:  fetch the file as usual, and keep a copy in the cache. So you always get
//              the newest version (an update on GitHub Pages arrives on the next start).
//   - Offline: answer from the cache.
// On install we fill the cache with every file in PRECACHE, so the app works offline
// even for files the page did not happen to load yet.
//
// This is a classic script (not an ES module), because that works in every browser.
// =====================================================================

// Bump the version on every release: the 'activate' handler then deletes the old cache.
const CACHE_NAME = 'seventy4-v2';

// Every file the app needs. src/test/js/pwa.test.mjs checks that this list matches the
// files in src/main/resources/static/, so a new file (e.g. a new chip) can't be forgotten.
const PRECACHE = [
  './',
  './index.html',
  './style.css',
  './app.js',
  './manifest.webmanifest',
  './icons/icon.svg',
  './icons/icon-180.png',
  './icons/icon-192.png',
  './icons/icon-512.png',
  './engine/level.js',
  './engine/union-find.js',
  './engine/terminals.js',
  './engine/chip.js',
  './engine/quad-gate-chip.js',
  './engine/sequential-chip.js',
  './engine/chip-library.js',
  './engine/wiring-check.js',
  './engine/simulator.js',
  './engine/local-engine.js',
  './engine/chips/ic7400.js',
  './engine/chips/ic7402.js',
  './engine/chips/ic7404.js',
  './engine/chips/ic7408.js',
  './engine/chips/ic7432.js',
  './engine/chips/ic7486.js',
  './engine/chips/ic7483.js',
  './engine/chips/ic74151.js',
  './engine/chips/ic74153.js',
  './engine/chips/ic74138.js',
  './engine/chips/ic74139.js',
  './engine/chips/ic7474.js',
  './engine/chips/ic7476.js',
  './engine/chips/ic7495.js',
  './engine/chips/ic74194.js',
  './engine/chips/ic7490.js',
  './engine/chips/ic7493.js',
];

// 1. Install: download every file into the cache.
self.addEventListener('install', (event) => {
  event.waitUntil(
    caches.open(CACHE_NAME)
      .then((cache) => cache.addAll(PRECACHE))
      .then(() => self.skipWaiting()), // take over without waiting for old tabs to close
  );
});

// 2. Activate: delete caches of older versions, and start controlling open pages now.
self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches.keys()
      .then((names) => Promise.all(
        names.filter((name) => name !== CACHE_NAME).map((name) => caches.delete(name))))
      .then(() => self.clients.claim()),
  );
});

// 3. Fetch: network first, cache when offline.
self.addEventListener('fetch', (event) => {
  const request = event.request;
  const url = new URL(request.url);
  // Only our own static files. Leave everything else alone: other sites, and the Spring
  // Boot API (/api/...) used by ?engine=remote, which must never come from a cache.
  if (request.method !== 'GET' || url.origin !== self.location.origin || url.pathname.includes('/api/')) {
    return;
  }
  event.respondWith(networkFirst(request));
});

async function networkFirst(request) {
  const cache = await caches.open(CACHE_NAME);
  try {
    const response = await fetch(request);
    if (response.ok) {
      cache.put(request, response.clone()); // a response can be read only once, so store a copy
    }
    return response;
  } catch (error) {
    // Offline. ignoreSearch: "index.html?engine=remote" may use the cached "index.html".
    const cached = await cache.match(request, { ignoreSearch: true });
    if (cached) {
      return cached;
    }
    throw error;
  }
}
