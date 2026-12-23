import { currentLang } from "../utils/locale.js";

/**
 * Sentences the server writes in English: in-app notifications, wallet ledger notes and the
 * odd error the money code sends back. The site is Arabic-first, so the words are translated
 * here, in the browser, and the server keeps writing what it always wrote.
 *
 * Each rule keeps the numbers and names it finds, so "About 12 minutes left" stays 12.
 * A sentence with no rule comes back unchanged, which is what the leftover list is for.
 */
const RULES = [
  // The points reset failing: it changes nothing, so the screen says that plainly.
  [
    /^Points were not cleared\. Nothing changed\. Try again\.$/i,
    "التصفير محصلش، والنقط زي ما هي. جرّب تاني.",
  ],
  // Money movements in the wallet.
  [/^Damage charge for (.+)$/i, "غرامة تلف للإيجار $1"],
  [/^Late charge for (.+)$/i, "غرامة تأخير للإيجار $1"],
  [/^Cancellation fee for (.+)$/i, "غرامة إلغاء الحجز $1"],
  // Notifications.
  [/^Your balance is running low$/i, "رصيدك قرّب يخلص"],
  [
    /^You have (.+?) left, less than an hour costs\. Top up before your next rental\.$/i,
    "فاضل معاك $1، وده أقل من سعر ساعة. اشحن المحفظة قبل الإيجار الجاي.",
  ],
  [/^Your rental is nearly over$/i, "وقت الإيجار قرّب يخلص"],
  [
    /^About (\d+) minutes? left on your PowerBank\. Return it before the time runs out to avoid the late fee\.$/i,
    "فاضل حوالي $1 دقيقة على الباور بانك. رجّعه قبل ما الوقت يخلص عشان تتجنب غرامة التأخير.",
  ],
  [
    /^Your rental time is up\. Return the PowerBank now to stop the late fee\.$/i,
    "وقت الإيجار خلص. رجّع الباور بانك دلوقتي عشان توقف غرامة التأخير.",
  ],
  [/^Top-up approved$/i, "تمت الموافقة على الشحن"],
  [/^Top-up rejected$/i, "تم رفض الشحن"],
  [
    /^(.+?) EGP was added to your balance\.$/i,
    "تمت إضافة $1 ج.م لرصيدك.",
  ],
  [
    /^(.+?) EGP was not added to your balance\.(?: Reason: (.+))?$/i,
    "ماتضافش $1 ج.م لرصيدك.$2",
  ],
  [/^Your profile change was approved$/i, "تمت الموافقة على تغيير بياناتك"],
  [/^Your profile change was rejected$/i, "تم رفض تغيير بياناتك"],
  [/^Your new details are in place\.$/i, "بياناتك الجديدة اتفعّلت."],
  [
    /^The Super Admin rejected the change:?\s*(.*)$/i,
    "المسؤول رفض التغيير: $1",
  ],
  // Wallet ledger notes.
  [/^Cancelled by the customer$/i, "اتلغى بطلب العميل"],
  [/^Cancelled by the office$/i, "اتلغى من المكتب"],
  [/^Paid from gift balance$/i, "اتدفع من رصيد الهدايا"],
  [/^Reservation fee for (.+)$/i, "رسوم حجز $1"],
  [/Never collected the hold (.+)/i, "الحجز $1 ماتستلمش"],
  [/Settle(?:d|ment) on a rejected return/i, "اتخصم على إرجاع مرفوض"],
  [/\(from gift balance\)/i, "(من رصيد الهدايا)"],
  [/^Rental paid up front for (.+)$/i, "إيجار مدفوع مقدمًا $1"],
  [/extra hour\(s\) ?(\d+)?/i, "ساعات إضافية $1"],
  [/^Late hour (\d+)$/i, "ساعة تأخير $1"],
  [/hours? paid up front ?(\d+)?/i, "ساعات مدفوعة مقدمًا $1"],
  [/^(.*) \(from gift balance\)$/i, "$1 (من رصيد الهدايا)"],
  [/^Damage charge for (.+)$/i, "غرامة تلف للإيجار $1"],
  [/^Refund to gift balance$/i, "استرداد على رصيد الهدايا"],
  [/^Reservation cancelled$/i, "الحجز اتلغى"],
  [/^Reservation fee$/i, "رسوم الحجز"],
  [/^Extra time charged$/i, "وقت إضافي اتخصم"],
  [/^Late fee$/i, "غرامة تأخير"],
  [/^Damage fee$/i, "غرامة تلف"],
  [/^Rejection fee$/i, "غرامة رفض الإرجاع"],
  [
    /^(\d+) points from (.+?) became gift balance$/i,
    "$1 نقطة من $2 اتحوّلت لرصيد هدايا",
  ],
  [/(\d+) points redeemed into gift balance/i, "$1 نقطة استرداد اتحوّلت لرصيد هدايا"],
];

/** True when the text is still Latin script after translation, for the leftover list. */
export function isStillEnglish(text) {
  return /[A-Za-z]{3,}/.test(String(text || ""));
}

export function translateServerText(text) {
  const value = String(text == null ? "" : text).trim();
  if (!value) return value;
  if (currentLang() !== "ar") return value;
  for (const [pattern, arabic] of RULES) {
    if (pattern.test(value)) {
      // One rule explains the sentence; a trailing tag like "(from gift balance)" is still
      // English after it, so it is swapped here rather than left half-translated.
      return value
        .replace(pattern, arabic)
        .replace(/\(from gift balance\)/gi, "(من رصيد الهدايا)");
    }
  }
  return value;
}
