/** The language the page is currently rendered in. */
export function currentLang() {
  try {
    const saved = localStorage.getItem("pb_lang");
    if (saved === "ar" || saved === "en") return saved;
  } catch {
    /* ignore storage errors */
  }
  return "en";
}

/** Locale for money: Arabic keeps Latin digits but prints the Arabic pound. */
export function currencyLocale() {
  return currentLang() === "ar" ? "ar-EG-u-nu-latn" : "en-EG";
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
