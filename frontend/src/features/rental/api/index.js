import { get, post } from "../../../shared/http/client.js";

export const rentalApi = {
  start: (reservationId, hours) =>
    post("/rentals/start", { reservationId, hours }),
  active: (opts) => get("/rentals/active", opts),
  history: (opts) => get("/rentals", opts),
  get: (id, opts) => get(`/rentals/${id}`, opts),
};
