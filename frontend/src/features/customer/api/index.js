import { fetchBlob, get, post, put, request } from "../../../shared/http/client.js";

export const customerApi = {
  me: (opts) => get("/customers/me", opts),
  /** Profile and unread badge in one request: one round trip instead of two on every page. */
  bootstrap: (opts) => get("/customers/me/bootstrap", opts),
  points: (opts) => get("/customers/me/points", opts),
  /** Turns points into wallet balance; the server takes the points and adds the money together. */
  redeemPoints: (points) => post("/customers/me/points/redeem", { points }),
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
  changePassword: (currentPassword, newPassword) =>
    post(
      "/customers/me/password",
      typeof currentPassword === "object"
        ? currentPassword
        : { currentPassword, newPassword },
    ),
};
