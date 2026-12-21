import { setToken, token, warmUp } from "../shared/http/client.js";
import { adminApi } from "./admin/api/index.js";
import { authApi } from "./auth/api/index.js";
import { complaintApi } from "./complaint/api/index.js";
import { customerApi } from "./customer/api/index.js";
import { notificationApi } from "./notification/api/index.js";
import { pricingApi } from "./pricing/api/index.js";
import { rentalApi } from "./rental/api/index.js";
import { reservationApi, waitlistApi } from "./reservation/api/index.js";
import { returnApi } from "./returnflow/api/index.js";
import { settingsApi } from "./settings/api/index.js";
import { stationApi } from "./station/api/index.js";
import { walletApi } from "./wallet/api/index.js";

/**
 * One entry point, built from each feature's own api module. The shape is the
 * one the pages already call (api.stations.list(), api.admin.wallet(), ...),
 * so a page never reaches for fetch itself and never knows the URL.
 */
export const api = {
  warmUp,
  auth: authApi,
  customer: {
    ...customerApi,
    wallet: walletApi.wallet,
    walletEntries: walletApi.walletEntries,
    walletTopUps: walletApi.walletTopUps,
    requestTopUp: walletApi.requestTopUp,
    cancelTopUp: walletApi.cancelTopUp,
    topUpReceipt: walletApi.topUpReceipt,
  },
  settings: settingsApi,
  complaints: complaintApi,
  stations: stationApi,
  pricing: pricingApi,
  reservations: reservationApi,
  waitlist: waitlistApi,
  rentals: rentalApi,
  returns: returnApi,
  notifications: notificationApi,
  admin: adminApi,
};

api.hasToken = () => Boolean(token());
api.setToken = setToken;
