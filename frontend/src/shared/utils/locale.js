/**
 * The language the page is currently rendered in. The console keeps its own language in
 * its own key, so an Arabic console prints Arabic money even while the site is in English.
 */
export function currentLang() {
  const admin = typeof window !== "undefined"
    && window.location
    && window.location.pathname.startsWith("/admin");
  const keys = admin ? ["pb_lang_admin", "pb_lang"] : ["pb_lang"];
  try {
    for (const key of keys) {
      const saved = localStorage.getItem(key);
      if (saved === "ar" || saved === "en") return saved;
    }
  } catch {
    /* ignore storage errors */
  }
  return "en";
}

/** Locale for money: Arabic keeps Latin digits but prints the Arabic pound. */
export function currencyLocale() {
  return currentLang() === "ar" ? "ar-EG-u-nu-latn" : "en-EG";
}

/**
 * An amount as one piece of text: the number first, then the currency word, in either
 * language. The isolate around it stops an Arabic sentence from moving the currency to the
 * other side of the number, so every screen reads "12.50 ج.م" the same way.
 */
export function formatMoney(value) {
  const amount = new Intl.NumberFormat(currencyLocale(), {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  }).format(Number(value || 0));
  return `\u2066${amount} ${currencyLabel()}\u2069`;
}

/** Currency word used where a number is printed by hand. */
export function currencyLabel() {
  return currentLang() === "ar" ? "ج.م" : "EGP";
}

const DATE_TIME_OPTIONS = {
  day: "2-digit",
  month: "2-digit",
  year: "numeric",
  hour: "2-digit",
  minute: "2-digit",
  hour12: false,
};

// Arabic text reorders "17/12/2026" segment by segment; a first-strong
// isolate keeps the date and time reading left to right inside RTL copy.
const isolate = (value) => `\u2066${value}\u2069`;

// ar-EG's own date pattern inserts right-to-left marks between the parts, which
// makes an RTL page reorder "17/12/2026" into "2026/12/17". Build the pattern
// ourselves so the numbers stay one left-to-right run in both languages.
const stampLocale = () => "en-GB";

/** Date and time in the page language: day first, 24-hour clock, Latin digits. */
export function formatDateTime(value) {
  if (value == null || value === "") return "—";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return "—";
  return isolate(
    new Intl.DateTimeFormat(stampLocale(), DATE_TIME_OPTIONS).format(date),
  );
}

/** Date only, day first, in the page language. */
export function formatDate(value) {
  if (value == null || value === "") return "—";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return "—";
  return isolate(
    new Intl.DateTimeFormat(stampLocale(), {
      day: "2-digit",
      month: "2-digit",
      year: "numeric",
    }).format(date),
  );
}

/** Clock time only, 24-hour, in the page language. */
export function formatTime(value) {
  const date = value == null ? new Date() : new Date(value);
  if (Number.isNaN(date.getTime())) return "—";
  return isolate(
    new Intl.DateTimeFormat(stampLocale(), {
      hour: "2-digit",
      minute: "2-digit",
      second: "2-digit",
      hour12: false,
    }).format(date),
  );
}


/**
 * Opening hours are typed by staff as free text, so the common shorthands are
 * mapped to the page language and anything else is shown as written.
 */
export function formatOpeningHours(value) {
  const text = String(value ?? "").trim();
  if (!text) return "—";
  const around = text.replace(/\s+/g, "").toLowerCase();
  if (["24", "24/7", "24h", "24hours", "24hour", "24ساعة", "24ساعه", "طوالاليوم"].includes(around)) {
    return currentLang() === "ar" ? "24 ساعة" : "24 hours";
  }
  return text;
}

/**
 * Arabic counts change shape with the number: one, two, a few (3-10) and many
 * (11+). English only needs singular and plural.
 */
export function countText(count, forms) {
  const number = Number(count) || 0;
  if (currentLang() !== "ar") {
    return number === 1 ? forms.enOne : forms.enMany.replace("{count}", String(number));
  }
  if (number === 0) return forms.arZero;
  if (number === 1) return forms.arOne;
  if (number === 2) return forms.arTwo;
  if (number >= 3 && number <= 10) return forms.arFew.replace("{count}", String(number));
  return forms.arMany.replace("{count}", String(number));
}

/** "3 minutes free" in the shape the language expects. */
export function freeMinutesText(minutes) {
  return countText(minutes, {
    arZero: "لا دقائق مجانية",
    arOne: "دقيقة واحدة مجانية",
    arTwo: "دقيقتان مجانيتان",
    arFew: "{count} دقائق مجانية",
    arMany: "{count} دقيقة مجانية",
    enOne: "1 minute free",
    enMany: "{count} minutes free",
  });
}
