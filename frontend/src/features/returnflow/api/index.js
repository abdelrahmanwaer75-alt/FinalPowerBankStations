import { get, post, request } from "../../../shared/http/client.js";

export const returnApi = {
  create: (rentalId, returnStationId) =>
    post("/returns", { rentalId, returnStationId }),
  get: (id, opts) => get(`/returns/${id}`, opts),
  status: (id, opts) =>
    get(`/returns/${id}/status`, opts),
  /**
   * @param measurement what the browser measured on the worst photo
   *   ({percent, regions}); omitted when the check could not run
   */
  upload: (id, files, measurement) => {
    const form = new FormData();
    [...files].forEach((file) =>
      form.append("files", file),
    );
    if (measurement && Number.isFinite(Number(measurement.percent))) {
      form.append("crackPercent", Number(measurement.percent).toFixed(2));
      form.append("crackRegions", String(measurement.regions ?? 0));
    }
    return request(`/returns/${id}/images`, {
      method: "POST",
      form,
    });
  },
};

returnApi.uploadImages = returnApi.upload;
