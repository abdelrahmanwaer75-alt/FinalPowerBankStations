/**
 * Arabic copy for the notification rows the API stores in English.
 *
 * The backend writes a fixed set of titles and sentences with values filled in
 * (station name, return reference). Each known shape is matched here and
 * rebuilt in Arabic; anything else keeps the text the API sent.
 */

import { translateServerText } from "../../../shared/i18n/serverText.js";

const TITLES = {
  "A PowerBank is available": "باور بانك متاح",
  "Return approved": "تمت الموافقة على الإرجاع",
  "Return needs attention": "الإرجاع محتاج مراجعة",
};

const PATTERNS = [
  [
    /^A PowerBank is now available at (.+?)\. Sign in and reserve it from the stations page\.$/,
    (m) =>
      `باور بانك متاح الآن في ${m[1]}. سجّل الدخول واحجزه من صفحة المحطات.`,
  ],
  [
    /^Your PowerBank return (.+?) was approved\.$/,
    (m) => `تمت الموافقة على إرجاع الباور بانك ${m[1]}.`,
  ],
  [
    /^Your PowerBank return (.+?) was rejected\. Please contact support\.$/,
    (m) => `تم رفض إرجاع الباور بانك ${m[1]}. تواصل مع الدعم.`,
  ],
];

export function notificationTitle(title, lang) {
  if (lang !== "ar" || !title) return title;
  return TITLES[title] || translateServerText(title);
}

export function notificationBody(message, lang) {
  if (lang !== "ar" || !message) return message;
  for (const [pattern, build] of PATTERNS) {
    const match = String(message).match(pattern);
    if (match) return build(match);
  }
  // Everything else the server writes: the wallet, the countdown, the top-up answers.
  return translateServerText(message);
}
