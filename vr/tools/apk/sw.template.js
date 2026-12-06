// MAGIA FRACTA (APK build only): offline cache. Every bundled file is cached on first launch, so the game keeps
// loading even if the in-app server was stopped by the system while the browser was in front.
// The cache name and the file list below are filled in by tools/apk/prepare-www.mjs.
const CACHE = '__CACHE__';
const FILES = __FILES__;

self.addEventListener('install', (e) => {
  e.waitUntil(caches.open(CACHE).then((c) => c.addAll(FILES)).then(() => self.skipWaiting()));
});

self.addEventListener('activate', (e) => {
  e.waitUntil(caches.keys()
    .then((keys) => Promise.all(keys.filter((k) => k !== CACHE).map((k) => caches.delete(k))))
    .then(() => self.clients.claim()));
});

self.addEventListener('fetch', (e) => {
  const req = e.request;
  if (req.method !== 'GET') return;
  const url = new URL(req.url);
  if (url.origin !== self.location.origin) return;               // online play (PeerJS) etc. goes to the network
  if (req.mode === 'navigate') {
    // network first: after an APK update the live server's index.html (the new build) wins over the cached copy;
    // with the server gone (connection refused, instant on loopback) the cached page is used
    e.respondWith(fetch(req).catch(async () =>
      (await caches.match(req, { ignoreSearch: true })) || (await caches.match('./index.html')) || Response.error()));
    return;
  }
  e.respondWith((async () => {
    const hit = await caches.match(req, { ignoreSearch: true });
    return hit || fetch(req);
  })());
});
