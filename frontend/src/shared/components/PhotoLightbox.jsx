import { useCallback, useEffect, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { useI18n } from "../i18n/index.jsx";

const MIN_SCALE = 1;
const MAX_SCALE = 6;
const DOUBLE_CLICK_SCALE = 2.5;
const WHEEL_STEP = 0.0015;

const clamp = (value, low, high) => Math.min(high, Math.max(low, value));

/**
 * Full-screen photo viewer for staff: the photo always fits the screen first,
 * and can be zoomed with the wheel, a pinch, the buttons or a double click,
 * then dragged to look at a corner. Escape closes it.
 *
 * The transform lives on the image only, so the page behind never scrolls and
 * the photo is never cropped when it is at its natural size.
 */
export default function PhotoLightbox({ item, onClose }) {
  const { t } = useI18n();
  const [scale, setScale] = useState(1);
  const [offset, setOffset] = useState({ x: 0, y: 0 });
  const dragRef = useRef(null);
  const pinchRef = useRef(null);
  const stageRef = useRef(null);

  const reset = useCallback(() => {
    setScale(1);
    setOffset({ x: 0, y: 0 });
  }, []);

  const zoomTo = useCallback((next) => {
    const bounded = clamp(next, MIN_SCALE, MAX_SCALE);
    setScale(bounded);
    if (bounded === 1) setOffset({ x: 0, y: 0 });
  }, []);

  const zoomBy = useCallback(
    (factor) => {
      setScale((current) => {
        const bounded = clamp(current * factor, MIN_SCALE, MAX_SCALE);
        if (bounded === 1) setOffset({ x: 0, y: 0 });
        return bounded;
      });
    },
    [],
  );

  // A new photo starts fitted, whatever the last one was left at.
  useEffect(() => {
    reset();
  }, [item?.url, reset]);

  useEffect(() => {
    if (!item) return undefined;
    const onKey = (event) => {
      if (event.key === "Escape") {
        event.preventDefault();
        onClose?.();
      } else if (event.key === "+" || event.key === "=") {
        event.preventDefault();
        zoomBy(1.3);
      } else if (event.key === "-" || event.key === "_") {
        event.preventDefault();
        zoomBy(1 / 1.3);
      } else if (event.key === "0") {
        event.preventDefault();
        reset();
      }
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [item, onClose, reset, zoomBy]);

  if (!item) return null;

  function onWheel(event) {
    // The photo, not the page, follows the wheel while the viewer is open.
    event.preventDefault();
    zoomTo(scale * Math.exp(-event.deltaY * WHEEL_STEP));
  }

  function onPointerDown(event) {
    if (event.pointerType === "touch") return; // handled by the touch handlers
    if (scale <= 1) return;
    dragRef.current = {
      startX: event.clientX,
      startY: event.clientY,
      originX: offset.x,
      originY: offset.y,
    };
    event.currentTarget.setPointerCapture?.(event.pointerId);
  }

  function onPointerMove(event) {
    const drag = dragRef.current;
    if (!drag) return;
    setOffset({
      x: drag.originX + (event.clientX - drag.startX),
      y: drag.originY + (event.clientY - drag.startY),
    });
  }

  function onPointerUp(event) {
    dragRef.current = null;
    event.currentTarget.releasePointerCapture?.(event.pointerId);
  }

  function onTouchStart(event) {
    if (event.touches.length === 2) {
      const [a, b] = event.touches;
      pinchRef.current = {
        distance: Math.hypot(a.clientX - b.clientX, a.clientY - b.clientY),
        scale,
      };
      dragRef.current = null;
    } else if (event.touches.length === 1 && scale > 1) {
      dragRef.current = {
        startX: event.touches[0].clientX,
        startY: event.touches[0].clientY,
        originX: offset.x,
        originY: offset.y,
      };
    }
  }

  function onTouchMove(event) {
    if (event.touches.length === 2 && pinchRef.current) {
      const [a, b] = event.touches;
      const distance = Math.hypot(a.clientX - b.clientX, a.clientY - b.clientY);
      if (pinchRef.current.distance > 0) {
        zoomTo(pinchRef.current.scale * (distance / pinchRef.current.distance));
      }
      event.preventDefault();
      return;
    }
    const drag = dragRef.current;
    if (drag && event.touches.length === 1) {
      setOffset({
        x: drag.originX + (event.touches[0].clientX - drag.startX),
        y: drag.originY + (event.touches[0].clientY - drag.startY),
      });
      event.preventDefault();
    }
  }

  function onTouchEnd() {
    pinchRef.current = null;
    dragRef.current = null;
  }

  const zoomed = scale > 1.001;
  if (!item || typeof document === "undefined") return null;

  // Rendered on the body, not where the grid lives: a modal that holds the photos has its
  // own backdrop and stacking context, and a viewer inside it can end up painted underneath
  // whatever opened it. On the body it is always the top layer.
  return createPortal(
    <div
      className="photo-lightbox"
      role="dialog"
      aria-modal="true"
      aria-label={item.name}
    >
      <div
        ref={stageRef}
        className={`photo-lightbox-stage${zoomed ? " is-zoomed" : ""}`}
        onWheel={onWheel}
        onPointerDown={onPointerDown}
        onPointerMove={onPointerMove}
        onPointerUp={onPointerUp}
        onPointerCancel={onPointerUp}
        onDoubleClick={() =>
          zoomed ? reset() : zoomTo(DOUBLE_CLICK_SCALE)
        }
        onTouchStart={onTouchStart}
        onTouchMove={onTouchMove}
        onTouchEnd={onTouchEnd}
      >
        <img
          src={item.url}
          alt={item.name}
          draggable={false}
          style={{
            transform: `translate(${offset.x}px, ${offset.y}px) scale(${scale})`,
          }}
        />
      </div>

      <div className="photo-lightbox-tools">
        <button
          type="button"
          onClick={() => zoomBy(1 / 1.3)}
          disabled={scale <= MIN_SCALE}
          aria-label={t("Zoom out")}
        >
          −
        </button>
        <span className="photo-lightbox-scale" aria-live="polite">
          {Math.round(scale * 100)}%
        </span>
        <button
          type="button"
          onClick={() => zoomBy(1.3)}
          disabled={scale >= MAX_SCALE}
          aria-label={t("Zoom in")}
        >
          +
        </button>
        <button type="button" onClick={reset} aria-label={t("Reset size")}>
          {t("Reset")}
        </button>
      </div>

      <button
        type="button"
        className="photo-lightbox-close"
        onClick={onClose}
        aria-label={t("Close")}
      >
        ×
      </button>

      <p className="photo-lightbox-hint">
        {t("Wheel or pinch to zoom, drag to move, Esc to close")}
      </p>
    </div>,
    document.body,
  );
}
