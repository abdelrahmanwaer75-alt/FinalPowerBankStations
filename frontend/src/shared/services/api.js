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

function warmUp() {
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

async function fetchBlob(path, { signal } = {}) {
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

const get = (path, opts) => request(path, opts);
const post = (path, body, opts) =>
  request(path, { method: "POST", body, ...opts });
const put = (path, body, opts) =>
  request(path, { method: "PUT", body, ...opts });
const del = (path, opts) =>
  request(path, { method: "DELETE", ...opts });

const query = (params) =>
  new URLSearchParams(
    Object.fromEntries(
      Object.entries(params || {}).filter(
        ([, value]) => value != null && value !== "",
      ),
    ),
  ).toString();

export const api = {
  warmUp,
  auth: {
    login: (body) => post("/auth/login", body),
    /** Second step for an account with an authenticator: the challenge from login plus the code. */
    loginWithTwoFactor: (challengeToken, code) =>
      post("/auth/login/2fa", { challengeToken, code }),
    register: (body) => post("/auth/register", body),
    verify: (body) => post("/auth/verify", body),
    resend: (identifier) =>
      post("/auth/resend-verification", { identifier }),
    forgot: (identifier) =>
      post("/auth/forgot-password", { identifier }),
    reset: (body) => post("/auth/reset-password", body),
    logout: () => post("/auth/logout"),
  },
  customer: {
    me: (opts) => get("/customers/me", opts),
    /** Profile and unread badge in one request: one round trip instead of two on every page. */
    bootstrap: (opts) => get("/customers/me/bootstrap", opts),
    points: (opts) => get("/customers/me/points", opts),
    /** Balance, gift balance, the numbers in force and the last movements. */
    wallet: (opts) => get("/wallet", opts),
    walletEntries: (opts) => get("/wallet/entries", opts),
    walletTopUps: (opts) => get("/wallet/topups", opts),
    requestTopUp: (body) => post("/wallet/topups", body),
    cancelTopUp: (id) => post(`/wallet/topups/${id}/cancel`),
    twoFactor: {
      status: (opts) => get("/customers/me/2fa", opts),
      setup: () => post("/customers/me/2fa/setup", {}),
      enable: (code) => post("/customers/me/2fa/enable", { code }),
      disable: (code) => post("/customers/me/2fa/disable", { code }),
      newRecoveryCodes: (code) => post("/customers/me/2fa/recovery-codes", { code }),
    },
    sessions: {
      list: (opts) => get("/customers/me/sessions", opts),
      revoke: (id) => request(`/customers/me/sessions/${id}`, { method: "DELETE" }),
      revokeOthers: () => request("/customers/me/sessions", { method: "DELETE" }),
    },
    update: (body) => put("/customers/me", body),
    avatar: {
      /** The photo bytes; needs the signed-in token, so it is fetched, not linked. */
      blob: (opts) => fetchBlob("/customers/me/avatar", opts),
      upload: (file) => {
        const form = new FormData();
        form.append("file", file);
        return request("/customers/me/avatar", { method: "POST", form });
      },
      remove: () => request("/customers/me/avatar", { method: "DELETE" }),
    },
    topUpReceipt: {
      upload: (id, file) => {
        const form = new FormData();
        form.append("file", file);
        return request(`/wallet/topups/${id}/receipt`, { method: "POST", form });
      },
      blob: (id, opts) => fetchBlob(`/wallet/topups/${id}/receipt`, opts),
    },
    changePassword: (currentPassword, newPassword) =>
      post(
        "/customers/me/password",
        typeof currentPassword === "object"
          ? currentPassword
          : { currentPassword, newPassword },
      ),
  },
  settings: { public: () => get("/settings/public") },
  complaints: {
    create: (form, opts) => request("/complaints", { method: "POST", form, ...opts }),
  },
  stations: {
    list: (opts) => get("/stations", opts),
    get: (id, opts) => get(`/stations/${id}`, opts),
    nearby: (lat, lng, radiusKm = 10) =>
      get(
        `/stations/nearby?${query({ lat, lng, radiusKm })}`,
      ),
    availability: (id, opts) =>
      get(`/stations/${id}/availability`, opts),
  },
  pricing: {
    active: (opts) => get("/pricing/active", opts),
  },
  reservations: {
    create: (stationId, durationMinutes = 15) =>
      post("/reservations", { stationId, durationMinutes }),
    active: (opts) => get("/reservations/active", opts),
    get: (id, opts) => get(`/reservations/${id}`, opts),
    cancel: (id) => del(`/reservations/${id}`),
  },
  waitlist: {
    mine: (opts) => get("/waitlist", opts),
    join: (stationId) => post("/waitlist", { stationId }),
    leave: (id) => del(`/waitlist/${id}`),
  },
  rentals: {
    start: (reservationId, hours) =>
      post("/rentals/start", { reservationId, hours }),
    active: (opts) => get("/rentals/active", opts),
    history: (opts) => get("/rentals", opts),
    get: (id, opts) => get(`/rentals/${id}`, opts),
  },
  returns: {
    create: (rentalId, returnStationId) =>
      post("/returns", { rentalId, returnStationId }),
    get: (id, opts) => get(`/returns/${id}`, opts),
    status: (id, opts) =>
      get(`/returns/${id}/status`, opts),
    upload: (id, files) => {
      const form = new FormData();
      [...files].forEach((file) =>
        form.append("files", file),
      );
      return request(`/returns/${id}/images`, {
        method: "POST",
        form,
      });
    },
  },
  notifications: {
    list: (opts) => get("/notifications", opts),
    count: (opts) =>
      get("/notifications/unread-count", opts),
    read: (id) => post(`/notifications/${id}/read`),
    readAll: () => post("/notifications/read-all"),
  },
  admin: {
    dashboard: () => get("/admin/reports/summary"),
    /** Station list plus the return/maintenance counts in one round trip. */
    overview: (opts) => get("/admin/overview", opts),
    stations: (opts) => get("/admin/stations", opts),
    powerBanks: (opts) => get("/admin/powerbanks", opts),
    staff: (opts) => get("/admin/staff", opts),
    removeStaff: (id) => request(`/admin/staff/${id}`, { method: "DELETE" }),
    createStation: (body) => post("/admin/stations", body),
    updateStation: (id, body) =>
      put(`/admin/stations/${id}`, body),
    addBanks: (id, count) =>
      post(`/admin/stations/${id}/powerbanks`, { count }),
    /** Deletes one station and its units, or refuses and says what is still using it. */
    deleteStation: (id) => del(`/admin/stations/${id}`),
    /** Deletes several customers; the answer lists what went and what was skipped, with the reason. */
    bulkDeleteCustomers: (ids) => post("/admin/customers/bulk-delete", { ids }),
    /** Deletes several; the answer lists what went and what was skipped, with the reason. */
    bulkDeleteStations: (ids) =>
      post("/admin/stations/bulk-delete", { ids }),
    /** The 500-station demo network: what it would create, what exists now, and one action each way. */
    /** The wallet: the numbers in force, the switch, the requests, and putting balance on an account. */
    /** The customer book: everyone registered, what they spent, what they hold, their points. */
    customersOverview: (params) => get(`/admin/customers/overview?${query(params)}`),
    deleteCustomer: (id) => request(`/admin/customers/${id}`, { method: "DELETE" }),
    /** A staff member's own name and email, and the changes waiting for the owner. */
    myProfileChanges: () => get("/admin/profile/changes"),
    startEmailChange: (email) => post("/admin/profile/email/start", { email }),
    verifyEmailChange: (code) => post("/admin/profile/email/verify", { code }),
    changeStaffName: (fullName) => post("/admin/profile/name", { fullName }),
    changeStaffMobile: (phone) => post("/admin/profile/mobile", { phone }),
    changeStaffRole: (role) => post("/admin/profile/role", { role }),
    pendingProfileChanges: () => get("/admin/profile/changes/pending"),
    approveProfileChange: (id, note) =>
      post(`/admin/profile/changes/${id}/approve`, { note }),
    rejectProfileChange: (id, note) =>
      post(`/admin/profile/changes/${id}/reject`, { note }),
    wallet: () => get("/admin/wallet"),
    walletEnabled: () => get("/admin/wallet/enabled"),
    setWalletEnabled: (enabled) => put("/admin/wallet/enabled", { enabled }),
    saveWalletSettings: (body) => put("/admin/wallet/settings", body),
    approveTopUp: (id, note) => post(`/admin/wallet/topups/${id}/approve`, { note }),
    rejectTopUp: (id, note) => post(`/admin/wallet/topups/${id}/reject`, { note }),
    adjustWallet: (userId, amount, note) =>
      post(`/admin/wallet/accounts/${userId}/adjust`, { amount, note }),
    walletAccount: (userId) => get(`/admin/wallet/accounts/${userId}`),
    reverseWalletEntry: (entryId, note) =>
      post(`/admin/wallet/entries/${entryId}/reverse`, { note }),
    seedPreview: () => get("/admin/stations/seed/preview"),
    seedStatus: () => get("/admin/stations/seed"),
    runSeed: () => post("/admin/stations/seed"),
    removeSeed: () =>
      request("/admin/stations/seed", { method: "DELETE" }),
    thinPreview: (target = 500) =>
      get(`/admin/stations/seed/thin/preview?target=${target}`),
    thinApply: (target = 500) =>
      post(`/admin/stations/seed/thin?target=${target}&confirm=true`),
    // No status asks for the whole open queue: waiting for a photo, waiting for a
    // review, or needing a manual look.
    returns: (status) =>
      get(status ? `/admin/returns?status=${status}` : "/admin/returns"),
    topUpReceipt: (id, opts) =>
      fetchBlob(`/admin/wallet/topups/${id}/receipt`, opts),
    returnImageBlob: (returnId, imageId, opts) =>
      fetchBlob(
        `/admin/returns/${returnId}/images/${imageId}`,
        opts,
      ),
    maintenanceImages: (id, opts) =>
      get(`/admin/maintenance/${id}/images`, opts),
    maintenanceImageBlob: (id, imageId, opts) =>
      fetchBlob(`/admin/maintenance/${id}/images/${imageId}`, opts),
    review: (id, action, notes) =>
      post(`/admin/returns/${id}/${action}`, { notes }),
    requests: () => get("/admin/account-requests"),
    submitRequest: (body) =>
      post("/admin/account-requests", body),
    decideRequest: (id, action, notes) =>
      post(`/admin/account-requests/${id}/${action}`, {
        notes,
      }),
    audit: (params) => get(`/admin/audit?${query(params)}`),
    reports: () =>
      Promise.all([
        get("/admin/reports/summary"),
        get("/admin/reports/monthly"),
        get("/admin/reports/stations"),
      ]),
    settings: () => get("/admin/settings"),
    saveSettings: (body) => put("/admin/settings", body),
    maintenance: (params = {}) => {
      const { query: search, ...filters } = params;
      return get(
        `/admin/maintenance?${query({ ...filters, q: search })}`,
      );
    },
    createMaintenance: (body) =>
      post("/admin/maintenance", body),
    updateMaintenance: (id, body) =>
      put(`/admin/maintenance/${id}`, body),
  },
};

api.hasToken = () => Boolean(token());
api.setToken = setToken;
api.auth.resendVerification = api.auth.resend;
api.auth.forgotPassword = api.auth.forgot;
api.auth.resetPassword = api.auth.reset;
api.auth.requestAdmin = (body) =>
  post("/auth/admin-request", body);
api.admin.addPowerBanks = api.admin.addBanks;
api.admin.accountRequests = api.admin.requests;
api.admin.createAccountRequest = api.admin.submitRequest;
api.admin.approve = (id, notes) =>
  api.admin.review(id, "approve", notes);
api.admin.reject = (id, notes) =>
  api.admin.review(id, "reject", notes);
api.admin.manualReview = (id, notes) =>
  api.admin.review(id, "manual-review", notes);
api.admin.approveAccountRequest = (id, notes) =>
  api.admin.decideRequest(id, "approve", notes);
api.admin.rejectAccountRequest = (id, notes) =>
  api.admin.decideRequest(id, "reject", notes);
api.returns.uploadImages = api.returns.upload;

if (typeof window !== "undefined") {
  window.PB = window.PB || {};
  window.PB.api = api;
}
