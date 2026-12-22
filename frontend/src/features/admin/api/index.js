import { del, fetchBlob, get, post, put, query, request } from "../../../shared/http/client.js";

/** Everything behind the staff sign-in: stations, the customer book, the wallet, returns, reports. */
export const adminApi = {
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
  /** The wallet: the numbers in force, the switch, the requests, and putting balance on an account. */
  wallet: () => get("/admin/wallet"),
  walletEnabled: () => get("/admin/wallet/enabled"),
  setWalletEnabled: (enabled) => put("/admin/wallet/enabled", { enabled }),
  saveWalletSettings: (body) => put("/admin/wallet/settings", body),
  approveTopUp: (id, note) => post(`/admin/wallet/topups/${id}/approve`, { note }),
  rejectTopUp: (id, note) => post(`/admin/wallet/topups/${id}/reject`, { note }),
  adjustWallet: (userId, amount, note) =>
    post(`/admin/wallet/accounts/${userId}/adjust`, { amount, note }),
  walletAccount: (userId) => get(`/admin/wallet/accounts/${userId}`),
  /** Every account's points as CSV, kept before the owner clears them. */
  pointsSnapshot: () => fetchBlob("/admin/wallet/points/snapshot"),
  /** Puts every account's points back to zero; the wallet is not touched. */
  resetPoints: () => post("/admin/wallet/points/reset", {}),
  reverseWalletEntry: (entryId, note) =>
    post(`/admin/wallet/entries/${entryId}/reverse`, { note }),
  topUpReceipt: (id, opts) =>
    fetchBlob(`/admin/wallet/topups/${id}/receipt`, opts),
  /** The 500-station demo network: what it would create, what exists now, and one action each way. */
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
  returnImageBlob: (returnId, imageId, opts) =>
    fetchBlob(
      `/admin/returns/${returnId}/images/${imageId}`,
      opts,
    ),
  review: (id, action, notes, amount) =>
    post(`/admin/returns/${id}/${action}`, { notes, amount }),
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
      // Damage complaints per station, from the numbers the browser measured.
      get("/admin/reports/crack-stations"),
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
  maintenanceImages: (id, opts) =>
    get(`/admin/maintenance/${id}/images`, opts),
  maintenanceImageBlob: (id, imageId, opts) =>
    fetchBlob(`/admin/maintenance/${id}/images/${imageId}`, opts),
};

adminApi.addPowerBanks = adminApi.addBanks;
adminApi.accountRequests = adminApi.requests;
adminApi.createAccountRequest = adminApi.submitRequest;
adminApi.approve = (id, notes) =>
  adminApi.review(id, "approve", notes);
adminApi.reject = (id, notes) =>
  adminApi.review(id, "reject", notes);
adminApi.manualReview = (id, notes) =>
  adminApi.review(id, "manual-review", notes);
adminApi.approveAccountRequest = (id, notes) =>
  adminApi.decideRequest(id, "approve", notes);
adminApi.rejectAccountRequest = (id, notes) =>
  adminApi.decideRequest(id, "reject", notes);
