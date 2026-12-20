/* PowerBank Stations service worker.
 *
 * Two jobs:
 * 1. Offline support. The app shell, the built assets, the fonts, the street graphs and a bounded
 *    set of map tiles are kept in the cache, so the map and the pages still open with no network.
 *    Navigations are network-first, so a new deployment is picked up as soon as the phone is
 *    online, and fall back to the cached shell (then to the offline page) when it is not.
 *    API calls are never cached: stock and rentals must be current or absent, not stale.
 * 2. Notifications. The page asks this worker to show operating-system notifications, so the
 *    alert still appears when the tab is in the background. Clicking one focuses an open tab
 *    (or opens the page it points at).
 */
const VERSION = "pb-v2";
const SHELL_CACHE = `${VERSION}-shell`;
const ASSET_CACHE = `${VERSION}-assets`;
const TILE_CACHE = `${VERSION}-tiles`;
const TILE_LIMIT = 300;

const PRECACHE = [
  "/",
  "/index.html",
  "/offline.html",
  "/manifest.webmanifest",
  "/images/icon-192.png",
  "/images/icon-512.png",
];

self.addEventListener("install", (event) => {
  event.waitUntil(
    caches
      .open(SHELL_CACHE)
      .then((cache) => cache.addAll(PRECACHE.map((url) => new Request(url, { cache: "reload" }))))
      .catch(() => undefined)
      .then(() => self.skipWaiting()),
  );
});

self.addEventListener("activate", (event) => {
  event.waitUntil(
    caches
      .keys()
      .then((keys) =>
        Promise.all(keys.filter((key) => !key.startsWith(VERSION)).map((key) => caches.delete(key))),
      )
      .then(() => self.clients.claim()),
  );
});

/** Keeps the tile cache from growing without limit: oldest entries go first. */
async function trimTiles() {
  const cache = await caches.open(TILE_CACHE);
  const keys = await cache.keys();
  if (keys.length <= TILE_LIMIT) return;
  await Promise.all(keys.slice(0, keys.length - TILE_LIMIT).map((key) => cache.delete(key)));
}

function isTile(url) {
  return /tile\.openstreetmap\.org$/.test(url.hostname);
}

function isApi(url) {
  return url.hostname.endsWith("railway.app") || url.pathname.startsWith("/api/");
}

function isStaticAsset(url) {
  return (
    url.pathname.startsWith("/assets/") ||
    url.pathname.startsWith("/fonts/") ||
    url.pathname.startsWith("/images/") ||
    url.pathname.startsWith("/graphs/") ||
    url.pathname === "/manifest.webmanifest"
  );
}

self.addEventListener("fetch", (event) => {
  const request = event.request;
  if (request.method !== "GET") return;
  const url = new URL(request.url);

  // Fresh data only: never serve a cached station list or rental from the cache.
  if (isApi(url)) return;

  if (isTile(url)) {
    event.respondWith(
      (async () => {
        const cache = await caches.open(TILE_CACHE);
        const hit = await cache.match(request);
        const network = fetch(request)
          .then((response) => {
            // Cross-origin tiles come back opaque (status 0), so "ok" is false even on success.
            if (response && (response.ok || response.type === "opaque")) {
              cache.put(request, response.clone()).then(trimTiles).catch(() => undefined);
            }
            return response;
          })
          .catch(() => hit);
        return hit || network;
      })(),
    );
    return;
  }

  if (request.mode === "navigate") {
    event.respondWith(
      (async () => {
        try {
          const response = await fetch(request);
          if (response && response.ok) {
            const cache = await caches.open(SHELL_CACHE);
            cache.put("/index.html", response.clone()).catch(() => undefined);
          }
          return response;
        } catch {
          const cache = await caches.open(SHELL_CACHE);
          return (
            (await cache.match("/index.html")) ||
            (await cache.match("/")) ||
            (await caches.match("/offline.html")) ||
            new Response("<h1>Offline</h1>", { headers: { "Content-Type": "text/html" } })
          );
        }
      })(),
    );
    return;
  }

  if (isStaticAsset(url)) {
    event.respondWith(
      (async () => {
        const cache = await caches.open(ASSET_CACHE);
        try {
          // Network first: a cache-first asset is how a new deployment stayed invisible on a
          // phone that had the old one cached. The cache is only the offline fallback now.
          const response = await fetch(request);
          if (response && response.ok) cache.put(request, response.clone()).catch(() => undefined);
          return response;
        } catch {
          const hit = await cache.match(request);
          if (hit) return hit;
          throw new Error("offline and not cached");
        }
      })(),
    );
  }
});

self.addEventListener("message", (event) => {
  const data = event.data || {};
  if (data.type !== "notify") return;
  const title = data.title || "PowerBank Stations";
  event.waitUntil(
    self.registration.showNotification(title, {
      body: data.body || "",
      tag: data.tag || "powerbank",
      icon: "/images/icon-192.png",
      badge: "/images/icon-192.png",
      data: { url: data.url || "/pages/customer/notifications.html" },
    }),
  );
});

self.addEventListener("notificationclick", (event) => {
  event.notification.close();
  const target = event.notification.data?.url || "/";
  event.waitUntil(
    self.clients
      .matchAll({ type: "window", includeUncontrolled: true })
      .then((windows) => {
        for (const client of windows) {
          if (client.url.includes(target) && "focus" in client) {
            return client.focus();
          }
        }
        return self.clients.openWindow(target);
      }),
  );
});
