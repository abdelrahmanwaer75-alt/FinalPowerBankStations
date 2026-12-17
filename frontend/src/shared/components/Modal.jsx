import { useEffect, useId, useRef } from "react";
import { CloseIcon } from "./Icons.jsx";
import { useI18n } from "../i18n/index.jsx";

export default function Modal({
  open,
  title,
  onClose,
  children,
  maxWidth = "520px",
}) {
  const { t } = useI18n();
  const titleId = useId();
  const panelRef = useRef(null);
  const openerRef = useRef(null);
  const onCloseRef = useRef(onClose);
  onCloseRef.current = onClose;

  useEffect(() => {
    if (!open) return undefined;
    openerRef.current = document.activeElement;
    const prevOverflow = document.body.style.overflow;
    document.body.style.overflow = "hidden";

    const panel = panelRef.current;
    const focusableSelector =
      'button:not([disabled]), [href], input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])';
    const focusInitial = () => {
      if (!panel) return;
      const first = panel.querySelector(focusableSelector);
      if (first) first.focus();
      else panel.focus();
    };
    const raf = window.requestAnimationFrame(focusInitial);

    const onKeyDown = (event) => {
      if (event.key === "Escape") {
        event.preventDefault();
        onCloseRef.current?.();
        return;
      }
      if (event.key === "Tab" && panel) {
        const items = [
          ...panel.querySelectorAll(focusableSelector),
        ];
        if (!items.length) return;
        const first = items[0];
        const last = items[items.length - 1];
        if (
          event.shiftKey &&
          document.activeElement === first
        ) {
          event.preventDefault();
          last.focus();
        } else if (
          !event.shiftKey &&
          document.activeElement === last
        ) {
          event.preventDefault();
          first.focus();
        }
      }
    };
    window.addEventListener("keydown", onKeyDown);
    return () => {
      window.cancelAnimationFrame(raf);
      window.removeEventListener("keydown", onKeyDown);
      document.body.style.overflow = prevOverflow;
      if (
        openerRef.current &&
        typeof openerRef.current.focus === "function"
      ) {
        openerRef.current.focus();
      }
    };
  }, [open]);

  if (!open) return null;

  return (
    <div
      className="pb-modal-backdrop"
      role="presentation"
      onMouseDown={(event) => {
        if (event.target === event.currentTarget)
          onClose?.();
      }}
    >
      <section
        ref={panelRef}
        className="pb-modal-panel"
        style={{ maxWidth }}
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
        tabIndex={-1}
      >
        <div className="pb-modal-header">
          <h2 id={titleId}>{title}</h2>
          <button
            type="button"
            className="pb-modal-close"
            onClick={onClose}
            aria-label={t("Close dialog")}
          >
            <CloseIcon size={18} />
          </button>
        </div>
        <div className="pb-modal-body">{children}</div>
      </section>
    </div>
  );
}
