import { request } from "../../../shared/http/client.js";

export const complaintApi = {
  create: (form, opts) => request("/complaints", { method: "POST", form, ...opts }),
};
