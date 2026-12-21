import { get } from "../../../shared/http/client.js";

/** The public numbers and switches the site shows before anyone signs in. */
export const settingsApi = {
  public: () => get("/settings/public"),
};
