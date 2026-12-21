import { get, post, request } from "../../../shared/http/client.js";

export const returnApi = {
  create: (rentalId, returnStationId) =>
    post("/returns", { rentalId, returnStationId }),
  get: (id, opts) => get(`/returns/${id}`, opts),
  status: (id, opts) =>
    get(`/returns/${id}/status`, opts),
  upload: (id, files) => {
    const form = new FormData();
    [...files].forEach((file) =>
      form.append("files", file),
    );
    return request(`/returns/${id}/images`, {
      method: "POST",
      form,
    });
  },
};

returnApi.uploadImages = returnApi.upload;
