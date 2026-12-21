/** How a payment method code reads to a person, in their language. */
const LABELS = {
  VODAFONE_CASH: "Vodafone Cash",
  INSTAPAY: "InstaPay",
  CASH: "Cash",
  OTHER: "Other",
};

export function topUpMethodLabel(code, t) {
  if (!code) return "—";
  const known = LABELS[code];
  if (known) return t(known);
  return String(code)
    .toLowerCase()
    .split("_")
    .filter(Boolean)
    .map((word) => word.charAt(0).toUpperCase() + word.slice(1))
    .join(" ");
}
