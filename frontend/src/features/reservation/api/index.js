import { del, get, post } from "../../../shared/http/client.js";

export const reservationApi = {
  create: (stationId, durationMinutes = 15) =>
    post("/reservations", { stationId, durationMinutes }),
  active: (opts) => get("/reservations/active", opts),
  get: (id, opts) => get(`/reservations/${id}`, opts),
  cancel: (id) => del(`/reservations/${id}`),
};

export const waitlistApi = {
  mine: (opts) => get("/waitlist", opts),
  join: (stationId) => post("/waitlist", { stationId }),
  leave: (id) => del(`/waitlist/${id}`),
};
