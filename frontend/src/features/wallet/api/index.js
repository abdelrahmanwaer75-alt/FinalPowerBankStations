import { fetchBlob, get, post, request } from "../../../shared/http/client.js";

export const walletApi = {
  /** Balance, gift balance, the numbers in force and the last movements. */
  wallet: (opts) => get("/wallet", opts),
  walletEntries: (opts) => get("/wallet/entries", opts),
  walletTopUps: (opts) => get("/wallet/topups", opts),
  requestTopUp: (body) => post("/wallet/topups", body),
  cancelTopUp: (id) => post(`/wallet/topups/${id}/cancel`),
  topUpReceipt: {
    upload: (id, file) => {
      const form = new FormData();
      form.append("file", file);
      return request(`/wallet/topups/${id}/receipt`, { method: "POST", form });
    },
    blob: (id, opts) => fetchBlob(`/wallet/topups/${id}/receipt`, opts),
  },
};
