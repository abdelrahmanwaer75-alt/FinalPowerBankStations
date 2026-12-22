import { tStatic } from "../i18n/index.jsx";
import { formatMoney } from "../utils/locale.js";
import { translateServerText } from "../i18n/serverText.js";

const base = `${(import.meta.env.VITE_API_BASE_URL || "http://localhost:8080").replace(/\/$/, "")}/api`;

/**
 * Money errors come from the server in English with the amount inside the
 * sentence. The amount is kept and the wording is ours, so the Arabic page
 * reads in Arabic and the sentence says what to do next.
 */
const WALLET_ERROR_COPY = {
  INSUFFICIENT_BALANCE:
    "Your wallet balance is too low for this. You need at least {amount} in the wallet. Top up, then try again.",
  OUTSTANDING_BALANCE:
    "You still owe {amount} from an earlier rental. Settle it in your wallet, then try again.",
  TOPUP_TOO_SMALL: "The smallest top-up is {amount}. Enter that or more.",
  TOPUP_TOO_LARGE: "The largest top-up is {amount}. Enter that or less.",
  INVALID_AMOUNT: "Enter an amount in EGP greater than zero.",
  INVALID_POINTS: "Enter how many points you want to redeem, more than zero.",
  NOT_ENOUGH_POINTS: "You asked for more points than you can redeem. Enter a smaller number.",
  POINTS_NOT_REDEEMABLE: "Turning points into balance is switched off right now. Try again later.",
};

function walletMessage(code, message) {
  const template = WALLET_ERROR_COPY[code];
  if (!template) return translateServerText(message);
  const found = /EGP\s*([0-9]+(?:[.,][0-9]+)?)/i.exec(message || "");
  const amount = found ? formatMoney(found[1]) : null;
  if (template.includes("{amount}")) {
    if (!amount) return message;
    return tStatic(template, { amount });
  }
  return tStatic(template);
}

const AUTH_EVENT = "pb:auth-change";
const WARM_UP_INTERVAL_MS = 10 * 60 * 1000;
let lastWarmUpAt = 0;
let warmUpPromise = null;

function readToken(storageName) {
  try {
    return window[storageName].getItem("pb_token");
  } catch {
    return null;
  }
}

export function token() {
  if (typeof window === "undefined") return null;
  return (
    readToken("sessionStorage") || readToken("localStorage")
  );
}

function notifyAuthChange() {
  if (typeof window !== "undefined") {
    window.dispatchEvent(new CustomEvent(AUTH_EVENT));
  }
}

export function onAuthChange(handler) {
  if (typeof window === "undefined") return () => {};
  const onStorage = (event) => {
    if (!event.key || event.key === "pb_token") handler();
  };
  window.addEventListener(AUTH_EVENT, handler);
  window.addEventListener("storage", onStorage);
  return () => {
    window.removeEventListener(AUTH_EVENT, handler);
    window.removeEventListener("storage", onStorage);
  };
}

export function setToken(value, remember = false) {
  if (typeof window === "undefined") return;
  const previous = token();
  for (const storageName of [
    "sessionStorage",
    "localStorage",
  ]) {
    try {
      window[storageName].removeItem("pb_token");
    } catch {
      // Storage may be disabled by the browser; continue without persistence.
    }
  }
  if (value) {
    try {
      window[
        remember ? "localStorage" : "sessionStorage"
      ].setItem("pb_token", value);
    } catch {
      // The current page remains usable even when token persistence is blocked.
    }
  }
  if (previous !== (value || null)) {
    notifyAuthChange();
  }
}

export async function request(
  path,
  { method = "GET", body, form, signal } = {},
) {
  const headers = { Accept: "application/json" };
  if (body !== undefined) {
    headers["Content-Type"] = "application/json";
  }
  const currentToken = token();
  if (currentToken)
    headers.Authorization = `Bearer ${currentToken}`;

  let response;
  try {
    response = await fetch(`${base}${path}`, {
      method,
      headers,
      signal,
      body:
        form ||
        (body === undefined
          ? undefined
          : JSON.stringify(body)),
    });
  } catch (error) {
    if (signal?.aborted) throw error;
    // Written for the customer, not for whoever runs the server.
    throw new Error(
      tStatic(
        "We can't reach the server right now. Check your connection and try again.",
      ),
    );
  }

  const data =
    response.status === 204
      ? null
      : await response.json().catch(() => null);

  if (!response.ok) {
    if (response.status === 401) setToken(null);
    // A 403 with no body is the server rejecting the token itself, not a permission rule:
    // drop the stale token so the page can show a clean signed-out state.
    if (response.status === 403 && !data && token()) setToken(null);
    const error = new Error(
      walletMessage(
        data?.code,
        data?.message ||
          tStatic("Something went wrong. Please try again in a moment."),
      ),
    );
    error.status = response.status;
    error.code = data?.code;
    error.fields = data?.fields;
    throw error;
  }
  return data;
}

export async function fetchBlob(path, { signal } = {}) {
  const headers = {};
  const currentToken = token();
  if (currentToken)
    headers.Authorization = `Bearer ${currentToken}`;

  const response = await fetch(`${base}${path}`, {
    headers,
    signal,
  });
  if (!response.ok) {
    if (response.status === 401) setToken(null);
    throw new Error(
      `Could not load image (${response.status})`,
    );
  }
  return response.blob();
}

export const get = (path, opts) => request(path, opts);
export const post = (path, body, opts) =>
  request(path, { method: "POST", body, ...opts });
export const put = (path, body, opts) =>
  request(path, { method: "PUT", body, ...opts });
export const del = (path, opts) =>
  request(path, { method: "DELETE", ...opts });

export const query = (params) =>
  new URLSearchParams(
    Object.fromEntries(
      Object.entries(params || {}).filter(
        ([, value]) => value != null && value !== "",
      ),
    ),
  ).toString();

/**
 * One cheap request so the first real page does not pay the cold start.
 * At most once every ten minutes, and only one in flight at a time.
 */
export function warmUp() {
  if (warmUpPromise) return warmUpPromise;
  if (Date.now() - lastWarmUpAt < WARM_UP_INTERVAL_MS) {
    return Promise.resolve(true);
  }

  warmUpPromise = get("/settings/public")
    .then(() => {
      lastWarmUpAt = Date.now();
      return true;
    })
    .catch(() => false)
    .finally(() => {
      warmUpPromise = null;
    });
  return warmUpPromise;
}
