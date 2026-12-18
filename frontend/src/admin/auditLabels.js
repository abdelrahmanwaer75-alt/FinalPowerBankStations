/**
 * Readable labels for the audit log.
 *
 * The API stores short machine codes ("MAINTENANCE_CREATED", "maintenance_request"). Staff read
 * this page, so every known code gets a sentence, and any code we do not know yet is turned into
 * normal words instead of being shown raw.
 */

const ACTIONS = {
  SETTINGS_UPDATED: "Settings updated",
  MAINTENANCE_CREATED: "Maintenance request created",
  MAINTENANCE_UPDATED: "Maintenance status updated",
  STAFF_ACCOUNT_REQUESTED: "Staff access requested",
  STAFF_ACCOUNT_APPROVED: "Staff access approved",
  STAFF_ACCOUNT_REJECTED: "Staff access rejected",
  STAFF_ACCOUNT_REMOVED: "Staff access removed",
  RETURN_APPROVED: "Return approved",
  RETURN_REJECTED: "Return rejected",
  RETURN_MANUAL_REVIEW: "Return sent to manual review",
  STATION_CREATED: "Station created",
  STATION_UPDATED: "Station updated",
  POWERBANKS_ADDED: "PowerBanks added to a station",
  PRICING_CREATED: "Pricing plan created",
  PRICING_ACTIVATED: "Pricing plan activated",
};

const ENTITIES = {
  system_settings: "Settings",
  maintenance_request: "Maintenance request",
  admin_account_request: "Staff request",
  return: "Return",
  station: "Station",
  pricing_plan: "Pricing plan",
  users: "Staff account",
  powerbank: "PowerBank",
  rental: "Rental",
  reservation: "Reservation",
};

const DETAIL_KEYS = {
  stationId: "Station",
  powerBankId: "PowerBank",
  rentalId: "Rental",
  returnId: "Return",
  userId: "Account",
  count: "Number added",
  status: "New status",
  reason: "Reason",
  note: "Note",
  amount: "Amount",
  name: "Name",
};

/** "PRICING_CREATED" or "pricing_plan" -> "Pricing created" / "Pricing plan". */
export function humanizeCode(value) {
  const text = String(value ?? "").trim();
  if (!text) return "—";
  const words = text
    .replace(/[_.-]+/g, " ")
    .replace(/([a-z0-9])([A-Z])/g, "$1 $2")
    .replace(/\s+/g, " ")
    .trim()
    .toLowerCase();
  if (!words) return text;
  return words.charAt(0).toUpperCase() + words.slice(1);
}

export function actionLabel(action) {
  const key = String(action ?? "").trim().toUpperCase();
  return ACTIONS[key] || humanizeCode(action);
}

export function entityLabel(type) {
  const key = String(type ?? "").trim().toLowerCase();
  return ENTITIES[key] || humanizeCode(type);
}

export function resultLabel(result) {
  const key = String(result ?? "").trim().toUpperCase();
  if (key === "SUCCESS") return "Success";
  if (key === "FAILURE" || key === "FAILED") return "Failed";
  return humanizeCode(result);
}

function detailKey(key) {
  if (DETAIL_KEYS[key]) return DETAIL_KEYS[key];
  const spaced = String(key).replace(/([a-z0-9])([A-Z])/g, "$1 $2").replace(/[_-]+/g, " ");
  const words = spaced.trim().toLowerCase();
  return words.charAt(0).toUpperCase() + words.slice(1);
}

function detailValue(value, t) {
  if (value === null || value === undefined || value === "") return "—";
  if (Array.isArray(value)) return value.map((item) => detailValue(item, t)).join(", ");
  if (typeof value === "object") {
    return Object.entries(value)
      .map(([k, v]) => `${t(detailKey(k))}: ${detailValue(v, t)}`)
      .join(", ");
  }
  if (typeof value === "string" && /^[A-Z][A-Z0-9_]+$/.test(value)) {
    // Known status codes have a translation of their own; anything else is humanized.
    const translated = t(value);
    return translated && translated !== value ? translated : humanizeCode(value);
  }
  return String(value);
}

/**
 * Details arrive as a JSON string; anything else is shown as the plain text it already is.
 * The translator is passed in so keys and status codes follow the page language.
 */
export function detailsLabel(details, t = (value) => value) {
  if (!details) return "—";
  let parsed = null;
  try {
    parsed = JSON.parse(details);
  } catch {
    return String(details);
  }
  if (!parsed || typeof parsed !== "object") return detailValue(parsed, t);
  const entries = Object.entries(parsed);
  if (!entries.length) return "—";
  return entries
    .map(([k, v]) => `${t(detailKey(k))}: ${detailValue(v, t)}`)
    .join(" · ");
}
