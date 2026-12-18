import { useEffect, useRef, useState } from "react";
import {
  Link,
  useNavigate,
  useSearchParams,
} from "react-router-dom";
import "../styles/auth.css";
import "../styles/auth-flow.css";
import { api } from "../../shared/services/api.js";
import { useI18n } from "../../shared/i18n/index.jsx";
import { useApp } from "../../shared/context/AppContext.jsx";
import {
  CheckIcon,
  LockIcon,
  ReturnIcon,
} from "../../shared/components/Icons.jsx";

const validIdentifier = (value) =>
  /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/.test(value) ||
  /^(?=(?:\D*\d){7,20}$)\+?[0-9 ()-]{7,20}$/.test(value);

const cooldownKey = (identifier) =>
  `pb_verify_resend_until:${identifier.trim().toLowerCase()}`;

function maskedIdentifier(value, fallback) {
  const at = value.indexOf("@");
  if (at > 1) {
    return `${value.slice(0, 2)}${"•".repeat(Math.min(6, at - 2))}${value.slice(at)}`;
  }
  return value
    ? value.replace(/.(?=.{3})/g, "•")
    : fallback;
}

export function VerifyPage() {
  const { t } = useI18n();
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();
  const { refreshSession } = useApp();

  const paramIdentifier =
    searchParams.get("identifier") || "";
  const [identifier, setIdentifier] =
    useState(paramIdentifier);
  const [digits, setDigits] = useState(Array(6).fill(""));
  const [message, setMessage] = useState("");
  const [success, setSuccess] = useState(false);
  const [busy, setBusy] = useState(false);
  const [resendUntil, setResendUntil] = useState(0);
  const [now, setNow] = useState(Date.now());
  const inputRefs = useRef([]);

  useEffect(() => {
    if (paramIdentifier) setIdentifier(paramIdentifier);
  }, [paramIdentifier]);

  const remaining = Math.max(
    0,
    Math.ceil((resendUntil - now) / 1000),
  );

  useEffect(() => {
    if (!identifier.trim()) return undefined;
    let stored = 0;
    try {
      stored =
        Number(
          localStorage.getItem(cooldownKey(identifier)),
        ) || 0;
    } catch {
      // Ignore storage errors.
    }
    const until =
      stored > Date.now() ? stored : Date.now() + 60000;
    if (stored <= Date.now()) {
      try {
        localStorage.setItem(
          cooldownKey(identifier),
          String(until),
        );
      } catch {
        // Ignore storage errors.
      }
    }
    setResendUntil(until);
    const timer = window.setInterval(
      () => setNow(Date.now()),
      1000,
    );
    return () => window.clearInterval(timer);
  }, [identifier]);

  function setNotice(value, isSuccess = false) {
    setMessage(value);
    setSuccess(isSuccess);
  }

  function editDigit(index, value) {
    const digit = value.replace(/\D/g, "").slice(-1);
    setDigits((current) =>
      current.map((item, itemIndex) =>
        itemIndex === index ? digit : item,
      ),
    );
    if (digit && index < 5)
      inputRefs.current[index + 1]?.focus();
  }

  function pasteCode(event) {
    const code = (
      event.clipboardData.getData("text").match(/\d/g) || []
    ).slice(0, 6);
    if (!code.length) return;
    event.preventDefault();
    setDigits(
      Array.from(
        { length: 6 },
        (_, index) => code[index] || "",
      ),
    );
    inputRefs.current[
      Math.min(code.length, 6) - 1
    ]?.focus();
  }

  async function submit(event) {
    event.preventDefault();
    const code = digits.join("");
    if (
      !validIdentifier(identifier.trim()) ||
      code.length !== 6
    ) {
      return setNotice(
        t("Enter your email or phone number and all six digits."),
      );
    }
    setBusy(true);
    setNotice("");
    try {
      const result = await api.auth.verify({
        identifier: identifier.trim(),
        code,
      });
      api.setToken(result.token, true);
      await refreshSession();
      navigate("/pages/customer/dashboard.html");
    } catch (error) {
      setNotice(error.message);
      setBusy(false);
    }
  }

  async function resend() {
    if (
      busy ||
      remaining ||
      !validIdentifier(identifier.trim())
    )
      return;
    setBusy(true);
    setNotice("");
    try {
      const result = await api.auth.resend(
        identifier.trim(),
      );
      setNotice(
        result?.message ||
          t("A new verification code was sent."),
        true,
      );
      const until = Date.now() + 60000;
      setResendUntil(until);
      try {
        localStorage.setItem(
          cooldownKey(identifier),
          String(until),
        );
      } catch {
        // Ignore storage errors.
      }
    } catch (error) {
      setNotice(error.message);
      if (error.status === 429) {
        const seconds = Number(
          error.message.match(/wait (\d+) seconds/i)?.[1] ||
            60,
        );
        const until = Date.now() + seconds * 1000;
        setResendUntil(until);
        try {
          localStorage.setItem(
            cooldownKey(identifier),
            String(until),
          );
        } catch {
          // Ignore storage errors.
        }
      }
    } finally {
      setBusy(false);
    }
  }

  return (
    <>
      <a className="skip-link" href="#main-content">{t("Skip to main content")}</a>

      <main id="main-content" className="auth-main">
        <section
          className="auth-card flow-card"
          aria-labelledby="verify-title"
        >
          <div className="auth-head">
            <div className="auth-icon" aria-hidden="true">
              <CheckIcon size={24} />
            </div>
            <h1 id="verify-title">{t("Verify your account")}</h1>
            <p>{t("Enter the six-digit code sent to:")}</p>
            <p
              className="verify-destination"
              id="verify-destination"
              aria-live="polite"
            >
              {maskedIdentifier(
                identifier,
                t("Enter your email or phone number below to verify."),
              )}
            </p>
          </div>

          <form
            id="verify-form"
            className="flow-form"
            noValidate
            onSubmit={submit}
          >
            {!paramIdentifier && (
              <label className="field">
                <span>{t("Email or phone number")}</span>
                <div className="input-wrap">
                  <input
                    id="identifier"
                    name="identifier"
                    autoComplete="username"
                    spellCheck={false}
                    maxLength={190}
                    required
                    value={identifier}
                    onChange={(event) =>
                      setIdentifier(event.target.value)
                    }
                  />
                </div>
              </label>
            )}

            <div>
              <span className="field">{t("Verification code")}</span>
              <div
                className="code-row"
                id="code-row"
                aria-label={t("Six-digit verification code")}
              >
                {digits.map((digit, index) => (
                  <input
                    key={index}
                    ref={(element) => {
                      inputRefs.current[index] = element;
                    }}
                    type="text"
                    inputMode="numeric"
                    autoComplete={
                      index === 0 ? "one-time-code" : "off"
                    }
                    maxLength={1}
                    pattern="[0-9]"
                    aria-label={`Digit ${index + 1}`}
                    value={digit}
                    onChange={(event) =>
                      editDigit(index, event.target.value)
                    }
                    onPaste={pasteCode}
                    onKeyDown={(event) => {
                      if (
                        event.key === "Backspace" &&
                        !digit &&
                        index > 0
                      ) {
                        inputRefs.current[
                          index - 1
                        ]?.focus();
                      }
                    }}
                  />
                ))}
              </div>
            </div>

            <p
              id="verify-message"
              className={`form-message${message ? (success ? " success" : " error") : ""}`}
              role="status"
              aria-live="polite"
            >
              {message}
            </p>

            <button
              id="verify-submit"
              className="btn-primary-auth"
              type="submit"
              disabled={busy}
            >
              {busy ? t("Verifying…") : t("Verify account")}
            </button>

            <div className="flow-actions">
              <button
                id="resend"
                className="flow-link"
                type="button"
                disabled={
                  busy ||
                  !identifier.trim() ||
                  remaining > 0
                }
                onClick={resend}
              >
                {!identifier.trim()
                  ? t("Enter your email first")
                  : remaining
                    ? t("Resend code in {seconds}s", {
                        seconds: remaining,
                      })
                    : t("Resend code")}
              </button>
              <Link
                className="flow-link"
                to="/pages/customer/register.html"
              >{t("Back to registration")}</Link>
            </div>
          </form>

          <div className="auth-trust">
            <span>{t("Verification code")}</span>
            <span className="sep" aria-hidden="true">
              •
            </span>
            <span>{t("Codes expire after 10 minutes")}</span>
          </div>
        </section>
      </main>

      <footer className="auth-footer">
        <span>© 2026 PowerBank Stations Network</span>
        <span>
          <Link to="/pages/customer/index.html">{t("Home")}</Link>
        </span>
      </footer>
    </>
  );
}

export function ForgotPasswordPage() {
  const { t } = useI18n();
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();

  const adminReturn =
    searchParams.get("return") === "admin";
  const paramIdentifier =
    searchParams.get("identifier") || "";
  const [identifier, setIdentifier] =
    useState(paramIdentifier);
  const [message, setMessage] = useState("");
  const [success, setSuccess] = useState(false);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (paramIdentifier) setIdentifier(paramIdentifier);
  }, [paramIdentifier]);

  async function submit(event) {
    event.preventDefault();
    const value = identifier.trim();
    if (!validIdentifier(value)) {
      setMessage(
        t("Enter a valid email address or phone number."),
      );
      setSuccess(false);
      return;
    }
    setBusy(true);
    setMessage("");
    try {
      const result = await api.auth.forgot(value);
      setMessage(
        result?.message ||
          t("If the account exists, a recovery code has been sent."),
      );
      setSuccess(true);
      window.setTimeout(
        () =>
          navigate(
            `/pages/customer/reset-password.html?identifier=${encodeURIComponent(value)}${adminReturn ? "&return=admin" : ""}`,
          ),
        700,
      );
    } catch (error) {
      setMessage(error.message);
      setSuccess(false);
      setBusy(false);
    }
  }

  return (
    <>
      <a className="skip-link" href="#main-content">{t("Skip to main content")}</a>

      <main id="main-content" className="auth-main">
        <section
          className="auth-card flow-card"
          aria-labelledby="recover-title"
        >
          <div className="auth-head">
            <div className="auth-icon" aria-hidden="true">
              <ReturnIcon size={24} />
            </div>
            <h1 id="recover-title">{t("Reset your password")}</h1>
            <p>{t("We’ll issue a recovery code for your registered email or phone number.")}</p>
          </div>

          <form
            id="forgot-form"
            className="flow-form"
            noValidate
            onSubmit={submit}
          >
            <label className="field">
              <span>{t("Email or phone number")}</span>
              <div className="input-wrap">
                <input
                  id="identifier"
                  name="identifier"
                  autoComplete="username"
                  spellCheck={false}
                  maxLength={190}
                  required
                  value={identifier}
                  onChange={(event) =>
                    setIdentifier(event.target.value)
                  }
                />
              </div>
            </label>

            <p className="flow-note">{t("We’ll send a six-digit recovery code to the email address on your account.")}</p>

            <p
              id="forgot-message"
              className={`form-message${message ? (success ? " success" : " error") : ""}`}
              role="status"
              aria-live="polite"
            >
              {message}
            </p>

            <button
              className="btn-primary-auth"
              type="submit"
              disabled={busy}
            >
              {busy ? t("Sending…") : t("Send recovery code")}
            </button>

            <div className="flow-actions">
              <Link
                className="flow-link"
                to={
                  adminReturn
                    ? "/pages/customer/login.html?mode=admin"
                    : "/pages/customer/login.html"
                }
              >{t("Back to sign in")}</Link>
            </div>
          </form>

          <div className="auth-trust">
            <span>{t("Secure recovery")}</span>
            <span className="sep" aria-hidden="true">
              •
            </span>
            <span>{t("Code expires after 10 minutes")}</span>
          </div>
        </section>
      </main>

      <footer className="auth-footer">
        <span>© 2026 PowerBank Stations Network</span>
        <span>
          <Link to="/pages/customer/index.html">{t("Home")}</Link>
        </span>
      </footer>
    </>
  );
}

export function ResetPasswordPage() {
  const { t } = useI18n();
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();

  const adminReturn =
    searchParams.get("return") === "admin";
  const paramIdentifier =
    searchParams.get("identifier") || "";
  const [identifier, setIdentifier] =
    useState(paramIdentifier);
  const [digits, setDigits] = useState(Array(6).fill(""));
  const [password, setPassword] = useState("");
  const [confirm, setConfirm] = useState("");
  const [message, setMessage] = useState("");
  const [success, setSuccess] = useState(false);
  const [busy, setBusy] = useState(false);
  const inputRefs = useRef([]);

  useEffect(() => {
    if (paramIdentifier) setIdentifier(paramIdentifier);
  }, [paramIdentifier]);

  function editDigit(index, value) {
    const digit = value.replace(/\D/g, "").slice(-1);
    setDigits((current) =>
      current.map((item, itemIndex) =>
        itemIndex === index ? digit : item,
      ),
    );
    if (digit && index < 5)
      inputRefs.current[index + 1]?.focus();
  }

  function pasteCode(event) {
    const code = (
      event.clipboardData.getData("text").match(/\d/g) || []
    ).slice(0, 6);
    if (!code.length) return;
    event.preventDefault();
    setDigits(
      Array.from(
        { length: 6 },
        (_, index) => code[index] || "",
      ),
    );
    inputRefs.current[
      Math.min(code.length, 6) - 1
    ]?.focus();
  }

  async function submit(event) {
    event.preventDefault();
    if (
      !validIdentifier(identifier.trim()) ||
      digits.join("").length !== 6
    ) {
      setMessage(
        t("Enter your email or phone number and all six digits."),
      );
      setSuccess(false);
      return;
    }
    if (password !== confirm) {
      setMessage(t("The new passwords do not match."));
      setSuccess(false);
      return;
    }
    if (
      password.length < 8 ||
      password.length > 72 ||
      !/(?=.*[a-z])(?=.*[A-Z])(?=.*\d)(?=.*[^A-Za-z0-9\s])/.test(
        password,
      )
    ) {
      setMessage(
        t("Use 8 to 72 characters with upper and lower case letters, a number, and a special character."),
      );
      setSuccess(false);
      return;
    }
    setBusy(true);
    setMessage("");
    try {
      const result = await api.auth.reset({
        identifier: identifier.trim(),
        code: digits.join(""),
        newPassword: password,
      });
      setMessage(result?.message || t("Password updated."));
      setSuccess(true);
      window.setTimeout(
        () =>
          navigate(
            adminReturn
              ? "/pages/customer/login.html?mode=admin"
              : "/pages/customer/login.html",
          ),
        800,
      );
    } catch (error) {
      setMessage(error.message);
      setSuccess(false);
      setBusy(false);
    }
  }

  return (
    <>
      <a className="skip-link" href="#main-content">{t("Skip to main content")}</a>

      <main id="main-content" className="auth-main">
        <section
          className="auth-card flow-card"
          aria-labelledby="reset-title"
        >
          <div className="auth-head">
            <div className="auth-icon" aria-hidden="true">
              <LockIcon size={24} />
            </div>
            <h1 id="reset-title">{t("Choose a new password")}</h1>
            <p>{t("Enter your recovery code and a strong new password.")}</p>
          </div>

          <form
            id="reset-form"
            className="flow-form"
            noValidate
            onSubmit={submit}
          >
            <label className="field">
              <span>{t("Email or phone number")}</span>
              <div className="input-wrap">
                <input
                  id="identifier"
                  name="identifier"
                  autoComplete="username"
                  spellCheck={false}
                  maxLength={190}
                  required
                  value={identifier}
                  onChange={(event) =>
                    setIdentifier(event.target.value)
                  }
                />
              </div>
            </label>

            <div>
              <span className="field">{t("Recovery code")}</span>
              <div
                className="code-row"
                id="code-row"
                aria-label={t("Six-digit recovery code")}
              >
                {digits.map((digit, index) => (
                  <input
                    key={index}
                    ref={(element) => {
                      inputRefs.current[index] = element;
                    }}
                    type="text"
                    inputMode="numeric"
                    autoComplete={
                      index === 0 ? "one-time-code" : "off"
                    }
                    maxLength={1}
                    pattern="[0-9]"
                    aria-label={`Digit ${index + 1}`}
                    value={digit}
                    onChange={(event) =>
                      editDigit(index, event.target.value)
                    }
                    onPaste={pasteCode}
                    onKeyDown={(event) => {
                      if (
                        event.key === "Backspace" &&
                        !digit &&
                        index > 0
                      ) {
                        inputRefs.current[
                          index - 1
                        ]?.focus();
                      }
                    }}
                  />
                ))}
              </div>
            </div>

            <label className="field">
              <span>{t("New password")}</span>
              <div className="input-wrap">
                <input
                  id="new-password"
                  name="new-password"
                  type="password"
                  autoComplete="new-password"
                  minLength={8}
                  maxLength={72}
                  required
                  value={password}
                  onChange={(event) =>
                    setPassword(event.target.value)
                  }
                />
              </div>
            </label>

            <label className="field">
              <span>{t("Confirm new password")}</span>
              <div className="input-wrap">
                <input
                  id="confirm-password"
                  name="confirm-password"
                  type="password"
                  autoComplete="new-password"
                  minLength={8}
                  maxLength={72}
                  required
                  value={confirm}
                  onChange={(event) =>
                    setConfirm(event.target.value)
                  }
                />
              </div>
            </label>

            <p
              id="reset-message"
              className={`form-message${message ? (success ? " success" : " error") : ""}`}
              role="status"
              aria-live="polite"
            >
              {message}
            </p>

            <button
              className="btn-primary-auth"
              type="submit"
              disabled={busy}
            >
              {busy ? t("Saving…") : t("Save new password")}
            </button>

            <div className="flow-actions">
              <Link
                className="flow-link"
                to={
                  adminReturn
                    ? "/pages/customer/forgot-password.html?return=admin"
                    : "/pages/customer/forgot-password.html"
                }
              >{t("Request another code")}</Link>
              <Link
                className="flow-link"
                to={
                  adminReturn
                    ? "/pages/customer/login.html?mode=admin"
                    : "/pages/customer/login.html"
                }
              >{t("Back to sign in")}</Link>
            </div>
          </form>

          <div className="auth-trust">
            <span>{t("Passwords are hashed")}</span>
            <span className="sep" aria-hidden="true">
              •
            </span>
            <span>{t("Never stored in plain text")}</span>
          </div>
        </section>
      </main>

      <footer className="auth-footer">
        <span>© 2026 PowerBank Stations Network</span>
        <span>
          <Link to="/pages/customer/index.html">{t("Home")}</Link>
        </span>
      </footer>
    </>
  );
}
