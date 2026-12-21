import { get, query } from "../../../shared/http/client.js";

export const stationApi = {
  list: (opts) => get("/stations", opts),
  get: (id, opts) => get(`/stations/${id}`, opts),
  nearby: (lat, lng, radiusKm = 10) =>
    get(`/stations/nearby?${query({ lat, lng, radiusKm })}`),
  availability: (id, opts) =>
    get(`/stations/${id}/availability`, opts),
};
