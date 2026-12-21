import { get } from "../../../shared/http/client.js";

export const pricingApi = {
  active: (opts) => get("/pricing/active", opts),
};
