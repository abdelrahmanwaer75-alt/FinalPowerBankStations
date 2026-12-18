import { useI18n } from "../i18n/index.jsx";
import {
  CheckIcon,
  ClockIcon,
  ShieldIcon,
} from "./Icons.jsx";

const COPY = {
  AWAITING_PHOTOS: {
    label: "Waiting for your photos",
    note: "This return reaches our team as soon as you add at least one photo of the device.",
    icon: "clock",
  },
  PENDING_REVIEW: {
    label: "Pending review",
    note: "Your photos are with our team. We check them and tell you the result as soon as it is done.",
    icon: "clock",
  },
  REQUIRES_MANUAL_REVIEW: {
    label: "Manual review",
    note: "A staff member is checking the device by hand. This usually takes a short while.",
    icon: "shield",
  },
  APPROVED: {
    label: "Approved",
    note: "The return was accepted and the rental is closed.",
    icon: "check",
  },
  REJECTED: {
    label: "Rejected",
    note: "The return was not accepted. Contact support if you think this is wrong.",
    icon: "shield",
  },
};

/** The return status as a banner: state, colour and what happens next. */
export default function ReviewBanner({ status }) {
  const { t } = useI18n();
  const key = String(status || "PENDING_REVIEW").toUpperCase();
  const copy = COPY[key] || COPY.PENDING_REVIEW;
  const Icon =
    copy.icon === "check"
      ? CheckIcon
      : copy.icon === "shield"
        ? ShieldIcon
        : ClockIcon;
  return (
    <div className={`review-banner ${key.toLowerCase()}`} role="status">
      <span className="review-banner-icon" aria-hidden="true">
        <Icon size={18} />
      </span>
      <span className="review-banner-text">
        <strong>{t(copy.label)}</strong>
        <small>{t(copy.note)}</small>
      </span>
    </div>
  );
}
