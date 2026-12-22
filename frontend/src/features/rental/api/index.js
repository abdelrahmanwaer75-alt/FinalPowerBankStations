import { get, post } from "../../../shared/http/client.js";

export const rentalApi = {
  start: (reservationId, hours) =>
    post("/rentals/start", { reservationId, hours }),
  active: (opts) => get("/rentals/active", opts),
  history: (opts) => get("/rentals", opts),
  get: (id, opts) => get(`/rentals/${id}`, opts),
  /** Buys more hours on a running rental, at the hourly price in force. */
  extend: (id, hours) => post(`/rentals/${id}/extend`, { hours }),
};
