import { get, post } from "../../../shared/http/client.js";

export const notificationApi = {
  list: (opts) => get("/notifications", opts),
  count: (opts) =>
    get("/notifications/unread-count", opts),
  read: (id) => post(`/notifications/${id}/read`),
  readAll: () => post("/notifications/read-all"),
};
