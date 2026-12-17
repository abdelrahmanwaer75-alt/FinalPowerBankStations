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
