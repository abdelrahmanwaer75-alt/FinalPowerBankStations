/**
 * Browser notifications for rental updates.
 *
 * The site shows an operating-system notification for every new account
 * notification while a tab is open (a rental running out, a return being
 * reviewed). The service worker in /sw.js does the showing so the alert still
 * appears when the tab is in the background.
 */
import {
  notificationBody,
  notificationTitle,
} from "../i18n/notificationCopy.js";

const SEEN_KEY = "pb_notified_ids";
const MAX_SEEN = 50;

export function notificationsSupported() {
  return (
    typeof window !== "undefined" &&
    "Notification" in window &&
    "serviceWorker" in navigator
  );
}

export function notificationPermission() {
  if (!notificationsSupported()) return "unsupported";
  return Notification.permission;
}

export async function enableBrowserNotifications() {
  if (!notificationsSupported()) return "unsupported";
  const permission = await Notification.requestPermission();
  if (permission === "granted") await registerWorker();
  return permission;
}

let workerPromise = null;

export function registerWorker() {
  if (!notificationsSupported()) return Promise.resolve(null);
  if (!workerPromise) {
    workerPromise = navigator.serviceWorker
      .register("/sw.js")
      .catch(() => null);
  }
  return workerPromise;
}

function readSeen() {
  try {
    const raw = JSON.parse(localStorage.getItem(SEEN_KEY) || "[]");
    return Array.isArray(raw) ? raw : [];
  } catch (error) {
    return [];
  }
}

function writeSeen(ids) {
  try {
    localStorage.setItem(SEEN_KEY, JSON.stringify(ids.slice(-MAX_SEEN)));
  } catch (error) {
    /* storage can be blocked; the next visit re-notifies once */
  }
}

async function show(title, body, url) {
  const registration = await registerWorker();
  const payload = {
    type: "notify",
    title,
    body,
    url,
    tag: `pb-${Date.now()}`,
  };
  if (registration?.active) {
    registration.active.postMessage(payload);
    return true;
  }
  try {
    new Notification(title, { body, icon: "/images/icon-192.png" });
    return true;
  } catch (error) {
    return false;
  }
}

/** Shows a notification for each unread item that has not been shown yet. */
export async function notifyNewItems(items) {
  if (notificationPermission() !== "granted") return 0;
  if (!Array.isArray(items) || items.length === 0) return 0;
  const seen = readSeen();
  const fresh = items.filter(
    (item) =>
      item?.id && !seen.includes(item.id) && !(item.read || item.isRead),
  );
  if (fresh.length === 0) return 0;
  const lang = document.documentElement.lang === "ar" ? "ar" : "en";
  for (const item of fresh.slice(0, 3)) {
    await show(
      notificationTitle(item.title, lang) || "PowerBank Stations",
      notificationBody(item.message || item.body || "", lang),
      "/pages/customer/notifications.html",
    );
  }
  writeSeen([...seen, ...fresh.map((item) => item.id)]);
  return fresh.length;
}
