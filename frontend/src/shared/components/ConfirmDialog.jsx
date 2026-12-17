import { useEffect, useState } from "react";
import Modal from "./Modal.jsx";

export default function ConfirmDialog({
  open,
  title,
  message,
  confirmLabel = "Confirm",
  cancelLabel = "Cancel",
  danger = false,
  promptLabel = "",
  promptPlaceholder = "",
  promptRequired = false,
  defaultValue = "",
  busy = false,
  onConfirm,
  onCancel,
}) {
  const [input, setInput] = useState(defaultValue);
  const [validationError, setValidationError] =
    useState("");

  useEffect(() => {
    if (open) {
      setInput(defaultValue);
      setValidationError("");
    }
  }, [open, defaultValue]);

  function handleSubmit(event) {
    event.preventDefault();
    if (promptLabel && promptRequired && !input.trim()) {
      setValidationError(
        "Please enter a value to continue.",
      );
      return;
    }
    onConfirm?.(promptLabel ? input : true);
  }

  return (
    <Modal
      open={open}
      title={title}
      onClose={onCancel}
      maxWidth="460px"
    >
      <form
        className="pb-confirm-form"
        onSubmit={handleSubmit}
      >
        {message && (
          <p className="pb-confirm-message">{message}</p>
        )}
        {promptLabel && (
          <label className="pb-confirm-field">
            <span>{promptLabel}</span>
            <input
              type="text"
              value={input}
              placeholder={promptPlaceholder}
              onChange={(event) => {
                setInput(event.target.value);
                setValidationError("");
              }}
            />
            {validationError && (
              <span
                className="pb-confirm-error"
                role="alert"
              >
                {validationError}
              </span>
            )}
          </label>
        )}
        <div className="pb-confirm-actions">
          <button
            type="button"
            className="pb-btn pb-btn-secondary"
            onClick={onCancel}
            disabled={busy}
          >
            {cancelLabel}
          </button>
          <button
            type="submit"
            className={`pb-btn ${danger ? "pb-btn-danger" : "pb-btn-primary"}`}
            disabled={busy}
          >
            {busy ? "Please wait…" : confirmLabel}
          </button>
        </div>
      </form>
    </Modal>
  );
}
