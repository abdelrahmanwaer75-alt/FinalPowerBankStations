import { useEffect, useState } from "react";
import {
  Link,
  useNavigate,
  useSearchParams,
} from "react-router-dom";
import "../../../../shared/styles/auth.css";
import "../../../../shared/styles/details.css";
import "../../../../shared/styles/history.css";
import { api } from "../../../api.js";
import { useI18n } from "../../../../shared/i18n/index.jsx";
import { rentalStationName } from "../../../station/domain/station.js";
import { useApp } from "../../../../shared/context/AppContext.jsx";
import ConfirmDialog from "../../../../shared/components/ConfirmDialog.jsx";
import {
  ArrowRightIcon,
  BoltIcon,
  CheckIcon,
  EyeIcon,
  EyeOffIcon,
  LockIcon,
  UserIcon,
} from "../../../../shared/components/Icons.jsx";
import {
  currencyLabel,
  currencyLocale,
  formatDateTime,
} from "../../../../shared/utils/locale.js";

const money = (value) =>
  new Intl.NumberFormat(currencyLocale(), {
    style: "currency",
    currency: "EGP",
    maximumFractionDigits: 2,
  }).format(Number(value || 0));

const dateTime = (value) =>
  value ? formatDateTime(value) : "—";

const emailPattern = /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/;
const phonePattern =
  /^(?=(?:\D*\d){7,20}$)\+?[0-9 ()-]{7,20}$/;

const rulesFor = (password) => ({
  length: password.length >= 8 && password.length <= 72,
  lowercase: /[a-z]/.test(password),
  uppercase: /[A-Z]/.test(password),
  number: /\d/.test(password),
  special: /[^A-Za-z0-9\s]/.test(password),
});

const safeNext = (value, fallback, denyAdmin = false) => {
  if (!value || value.startsWith("//")) return fallback;
  try {
    const target = new URL(value, window.location.href);
    if (
      target.origin !== window.location.origin ||
      (denyAdmin &&
        target.pathname
          .toLowerCase()
          .includes("/admin"))
    ) {
      return fallback;
    }
    return `${target.pathname}${target.search}${target.hash}`;
  } catch {
    return fallback;
  }
};

export function AuthPage({ register = false }) {
  const { t, lang, toggleLang } = useI18n();
  const [searchParams, setSearchParams] = useSearchParams();
  const navigate = useNavigate();
  const isAdminHost =
    import.meta.env.VITE_APP_MODE === "admin" ||
    (typeof window !== "undefined" &&
      (window.location.port === "3001" ||
        window.location.pathname ===
          "/admin/login"));
  const urlMode = isAdminHost ? "admin" : "customer";
  const [role, setRole] = useState(urlMode);
  const [email, setEmail] = useState("");
  const [name, setName] = useState("");
  const [phone, setPhone] = useState("");
  const [password, setPassword] = useState("");
  const [confirm, setConfirm] = useState("");
  const [remember, setRemember] = useState(false);
  const [terms, setTerms] = useState(false);
  const [showPassword, setShowPassword] = useState(false);
  const [busy, setBusy] = useState(false);
  const [challengeToken, setChallengeToken] = useState(null);
  const [referralCode, setReferralCode] = useState(
    new URLSearchParams(window.location.search).get("ref") || "",
  );
  const [code, setCode] = useState("");
  const [message, setMessage] = useState("");
  const [errors, setErrors] = useState({});
  const [adminRequestMode, setAdminRequestMode] =
    useState(false);
  const [adminRequestRole, setAdminRequestRole] =
    useState("ADMIN");
  const [requestSuccess, setRequestSuccess] = useState("");

  useEffect(() => {
    setRole(urlMode);
  }, [urlMode]);

  useEffect(() => {
    setMessage("");
    setErrors({});
  }, [register]);

  const rules = rulesFor(password);
  const score = Object.values(rules).filter(Boolean).length;
  const strengthScore =
    score === 0 ? 0 : score <= 2 ? 1 : score < 5 ? 2 : 3;
  const strength = !password
    ? t("Enter a password")
    : score === 5
      ? t("Strong")
      : score >= 3
        ? t("Fair")
        : t("Weak");

  const modeIsAdmin = !register && role === "admin";

  function setFieldError(key, value = true) {
    setErrors((current) => ({ ...current, [key]: value }));
  }

  function switchRole(nextRole) {
    setRole(nextRole);
    const nextParams = new URLSearchParams(searchParams);
    if (nextRole === "admin")
      nextParams.set("mode", "admin");
    else nextParams.delete("mode");
    setSearchParams(nextParams, { replace: true });
  }

  async function submit(event) {
    event.preventDefault();
    setMessage("");
    const nextErrors = {};
    if (
      register
        ? !emailPattern.test(email.trim())
        : !(
            emailPattern.test(email.trim()) ||
            phonePattern.test(email.trim())
          )
    ) {
      nextErrors.email = true;
    }
    if (
      register
        ? !Object.values(rules).every(Boolean)
        : !password
    ) {
      nextErrors.password = true;
    }
    if (register) {
      if (!name.trim() || name.trim().length > 120)
        nextErrors.name = true;
      if (!phonePattern.test(phone.trim()))
        nextErrors.phone = true;
      if (confirm !== password) nextErrors.confirm = true;
      if (!terms) nextErrors.terms = true;
    }
    setErrors(nextErrors);
    if (Object.keys(nextErrors).length) return;

    setBusy(true);
    try {
      if (register) {
        // The account is not created yet: the API emails a code and the verify page
        // creates it once the code is confirmed.
        await api.auth.register({
          fullName: name.trim(),
          email: email.trim(),
          phone: phone.trim(),
          referralCode: referralCode.trim() || null,
          password,
        });
        navigate(
          `/verify?identifier=${encodeURIComponent(
            email.trim(),
          )}`,
        );
        return;
      }

      const result = challengeToken
        ? await api.auth.loginWithTwoFactor(challengeToken, code.trim())
        : await api.auth.login({
            email: email.trim(),
            password,
            // The console signs staff in; the site signs customers in. One login is one of the two.
            space: window.location.pathname.startsWith("/admin")
              ? "STAFF"
              : "CUSTOMER",
          });
      if (result.twoFactorRequired) {
        // Password accepted; the account needs its authenticator or a recovery code next.
        setChallengeToken(result.challengeToken);
        setCode("");
        setBusy("");
        return;
      }
      api.setToken(result.token, remember);

      if (role === "admin") {
        try {
          await api.admin.stations();
        } catch (cause) {
          api.setToken(null);
          if (
            cause.status === 403 ||
            cause.code === "NOT_AUTHORIZED"
          ) {
            cause.message =
              t("Signed in, but this account does not have staff access. Use an assigned staff account or contact your administrator.");
          }
          throw cause;
        }
        navigate(
          safeNext(
            searchParams.get("next"),
            "/admin/dashboard",
          ),
        );
      } else {
        try {
          const pendingReservation = JSON.parse(
            sessionStorage.getItem(
              "pb_pending_reservation",
            ) || "null",
          );
          if (
            pendingReservation &&
            Date.now() -
              Number(pendingReservation.createdAt || 0) <
              30 * 60 * 1000
          ) {
            await api.reservations.create(
              pendingReservation.stationId,
              Number(pendingReservation.durationMinutes) ||
                15,
            );
            sessionStorage.removeItem(
              "pb_pending_reservation",
            );
            navigate("/active-rental");
            return;
          }
          if (pendingReservation) {
            sessionStorage.removeItem(
              "pb_pending_reservation",
            );
          }

          const pendingWaitlist = JSON.parse(
            sessionStorage.getItem("pb_pending_waitlist") ||
              "null",
          );
          if (
            pendingWaitlist &&
            Date.now() -
              Number(pendingWaitlist.createdAt || 0) <
              30 * 60 * 1000
          ) {
            await api.waitlist.join(
              pendingWaitlist.stationId,
            );
            sessionStorage.removeItem(
              "pb_pending_waitlist",
            );
            navigate("/map");
            return;
          }
          if (pendingWaitlist)
            sessionStorage.removeItem(
              "pb_pending_waitlist",
            );
        } catch (pendingError) {
          setMessage(pendingError.message);
          setBusy(false);
          return;
        }
        navigate(
          safeNext(
            searchParams.get("next"),
            "/map",
            true,
          ),
        );
      }
    } catch (cause) {
      if (cause.code === "ACCOUNT_NOT_VERIFIED") {
        setBusy(false);
        navigate(
          `/verify?identifier=${encodeURIComponent(
            email.trim(),
          )}`,
        );
        return;
      }
      setMessage(
        cause.code === "STAFF_ACCOUNT"
          ? t("This is a staff account. Staff sign in at the admin console; to rent, create a customer account with the same email.")
          : cause.code === "CUSTOMER_ACCOUNT"
            ? t("This is a customer account. Sign in on the site, not the admin console.")
            : cause.code === "BAD_CREDENTIALS"
          ? t("Incorrect email or phone number, or password.")
          : cause.code === "EMAIL_TAKEN"
            ? t("This email is already registered. Try logging in.")
            : cause.message,
      );
      setBusy(false);
    }
  }

  return (
    <>
      <a className="skip-link" href="#main-content">{t("Skip to main content")}</a>

      <main id="main-content" className="auth-main">
        <section
          className="auth-card"
          aria-labelledby="auth-heading"
        >
          <div className="auth-lang-row">
            <button
              type="button"
              className="auth-lang"
              onClick={toggleLang}
              aria-label={t("Switch language")}
            >
              {lang === "ar" ? "English" : "العربية"}
            </button>
          </div>
          <div className="auth-head">
            <div className="auth-icon" aria-hidden="true">
              <BoltIcon size={24} />
            </div>
            <h1 id="auth-heading">
              {register
                ? t("Create your account")
                : modeIsAdmin && adminRequestMode
                  ? t("Request admin account")
                  : modeIsAdmin
                    ? t("Admin sign in")
                    : t("Welcome back")}
            </h1>
            <p id="auth-subtitle">
              {register
                ? t("Create an account to reserve, rent, and return PowerBanks across Egypt.")
                : modeIsAdmin && adminRequestMode
                  ? t("Create your staff request. A Super Admin must approve it before you can sign in.")
                  : modeIsAdmin
                    ? t("Sign in with an account that has an assigned staff role to open the admin console.")
                    : t("Log in to manage your rentals and access stations across Egypt.")}
            </p>
          </div>

          {modeIsAdmin && adminRequestMode ? (
            <form
              className="auth-form"
              onSubmit={async (e) => {
                e.preventDefault();
                setMessage("");
                setRequestSuccess("");
                if (password.length < 8) {
                  setMessage(
                    t("Password must be at least 8 characters."),
                  );
                  return;
                }
                if (password !== confirm) {
                  setMessage(t("Passwords do not match."));
                  return;
                }
                setBusy(true);
                try {
                  await api.auth.requestAdmin({
                    fullName: name.trim(),
                    email: email.trim(),
                    phone: phone.trim() || null,
                    role: adminRequestRole,
                    password,
                  });
                  setRequestSuccess(
                    t("Request submitted! A Super Admin must approve it in Users & Access before your account is activated."),
                  );
                  setName("");
                  setEmail("");
                  setPhone("");
                  setPassword("");
                  setConfirm("");
                } catch (err) {
                  setMessage(
                    err.message ||
                      t("Could not submit admin request."),
                  );
                } finally {
                  setBusy(false);
                }
              }}
            >
              <div className="field">
                <label htmlFor="req-name">{t("Full name")}</label>
                <div className="input-wrap">
                  <input
                    id="req-name"
                    type="text"
                    required
                    value={name}
                    onChange={(e) =>
                      setName(e.target.value)
                    }
                    placeholder={t("Ahmed Mohamed")}
                  />
                </div>
              </div>
              <div className="field">
                <label htmlFor="req-email">{t("Work email")}</label>
                <div className="input-wrap">
                  <input
                    id="req-email"
                    type="email"
                    required
                    value={email}
                    onChange={(e) =>
                      setEmail(e.target.value)
                    }
                    placeholder="staff@powerbank.local"
                  />
                </div>
              </div>
              <div className="field">
                <label htmlFor="req-phone">
                  {t("Phone (optional)")}
                </label>
                <div className="input-wrap">
                  <input
                    id="req-phone"
                    type="tel"
                    value={phone}
                    onChange={(e) =>
                      setPhone(e.target.value)
                    }
                    placeholder="+20 10 0000 0000"
                  />
                </div>
              </div>
              <div className="field">
                <label htmlFor="req-role">{t("Requested role")}</label>
                <div className="input-wrap">
                  <select
                    id="req-role"
                    value={adminRequestRole}
                    onChange={(e) =>
                      setAdminRequestRole(e.target.value)
                    }
                  >
                    <option value="ADMIN">{t("Admin")}</option>
                    <option value="STATION_MANAGER">{t("Station Manager")}</option>
                  </select>
                </div>
              </div>
              <div className="field">
                <label htmlFor="req-password">
                  {t("Password")}
                </label>
                <div className="input-wrap">
                  <input
                    id="req-password"
                    type={
                      showPassword ? "text" : "password"
                    }
                    required
                    value={password}
                    onChange={(e) =>
                      setPassword(e.target.value)
                    }
                    placeholder={t("Create a strong password")}
                  />
                  <button
                    type="button"
                    className="toggle"
                    aria-label={
                      showPassword
                        ? t("Hide password")
                        : t("Show password")
                    }
                    onClick={() =>
                      setShowPassword((v) => !v)
                    }
                  >
                    {showPassword ? (
                      <EyeOffIcon size={18} />
                    ) : (
                      <EyeIcon size={18} />
                    )}
                  </button>
                </div>
                <div
                  className="password-strength"
                  id="password-strength"
                  data-score={strengthScore}
                  aria-live="polite"
                >
                  <div className="strength-heading">
                    <span>{t("Password strength")}</span>
                    <strong id="strength-label">
                      {strength}
                    </strong>
                  </div>
                  <div
                    className="strength-meter"
                    aria-hidden="true"
                  >
                    <i />
                    <i />
                    <i />
                  </div>
                  <ul>
                    <li className={rules.len ? "ok" : ""}>{t("At least 8 characters")}</li>
                    <li className={rules.lower ? "ok" : ""}>{t("One lowercase letter")}</li>
                    <li className={rules.upper ? "ok" : ""}>{t("One uppercase letter")}</li>
                    <li className={rules.num ? "ok" : ""}>{t("One number")}</li>
                    <li
                      className={rules.special ? "ok" : ""}
                    >{t("One special character")}</li>
                  </ul>
                </div>
              </div>
              <div className="field">
                <label htmlFor="req-confirm">{t("Confirm password")}</label>
                <div className="input-wrap">
                  <input
                    id="req-confirm"
                    type={
                      showPassword ? "text" : "password"
                    }
                    required
                    value={confirm}
                    onChange={(e) =>
                      setConfirm(e.target.value)
                    }
                    placeholder={t("Re-enter your password")}
                  />
                </div>
              </div>
              <label className="check-row">
                <input
                  id="req-terms"
                  type="checkbox"
                  checked={terms}
                  onChange={(e) =>
                    setTerms(e.target.checked)
                  }
                  required
                />
                <span>{t("I agree to the terms and conditions")}</span>
              </label>
              <button
                className="btn-primary-auth"
                type="submit"
                disabled={busy}
              >
                <span>
                  {busy
                    ? t("Submitting…")
                    : t("Create admin request")}
                </span>
                {!busy && <ArrowRightIcon size={16} />}
              </button>
              {message && (
                <p
                  className="form-message error"
                  role="alert"
                >
                  {message}
                </p>
              )}
              {requestSuccess && (
                <p
                  className="form-message"
                  role="status"
                  style={{ color: "var(--color-accent)" }}
                >
                  {requestSuccess}
                </p>
              )}
            </form>
          ) : (
            <form
              id="auth-form"
              className="auth-form"
              noValidate
              onSubmit={submit}
            >
              {register && (
                <div className="field">
                  <label htmlFor="full-name">{t("Full name")}</label>
                  <div className="input-wrap">
                    <input
                      id="full-name"
                      name="fullName"
                      type="text"
                      autoComplete="name"
                      maxLength={120}
                      required
                      className={
                        errors.name ? "is-invalid" : ""
                      }
                      value={name}
                      onChange={(event) => {
                        setName(event.target.value);
                        setFieldError("name", false);
                      }}
                    />
                  </div>
                  <span
                    className={`field-error${errors.name ? " show" : ""}`}
                    id="name-error"
                  >
                    {errors.name ? t("Enter your name.") : ""}
                  </span>
                </div>
              )}

              <div className="field">
                <label htmlFor="email">
                  {register
                    ? t("Email address")
                    : t("Email or phone number")}
                </label>
                <div className="input-wrap">
                  <input
                    id="email"
                    name="email"
                    type={register ? "email" : "text"}
                    autoComplete={
                      register ? "email" : "username"
                    }
                    spellCheck={false}
                    maxLength={190}
                    required
                    className={
                      errors.email ? "is-invalid" : ""
                    }
                    value={email}
                    onChange={(event) => {
                      setEmail(event.target.value);
                      setFieldError("email", false);
                    }}
                  />
                </div>
                <span
                  className={`field-error${errors.email ? " show" : ""}`}
                  id="email-error"
                >
                  {errors.email
                    ? register
                      ? t("Enter a valid email address.")
                      : t("Enter a valid email address or phone number.")
                    : ""}
                </span>
              </div>

              {register && (
                <div className="field">
                  <label htmlFor="phone">{t("Phone number")}</label>
                  <div className="input-wrap">
                    <input
                      id="phone"
                      name="phone"
                      type="tel"
                      autoComplete="tel"
                      inputMode="tel"
                      maxLength={20}
                      required
                      placeholder="+20 1xx xxx xxxx…"
                      className={
                        errors.phone ? "is-invalid" : ""
                      }
                      value={phone}
                      onChange={(event) => {
                        setPhone(event.target.value);
                        setFieldError("phone", false);
                      }}
                    />
                  </div>
                  <span
                    className={`field-error${errors.phone ? " show" : ""}`}
                    id="phone-error"
                  >
                    {errors.phone
                      ? t("Enter a valid mobile number.")
                      : ""}
                  </span>
                </div>
              )}

              {register && (
                <div className="field">
                  <label htmlFor="referral-code">{t("Referral code (optional)")}</label>
                  <div className="input-wrap">
                    <input
                      id="referral-code"
                      name="referral-code"
                      type="text"
                      maxLength={12}
                      placeholder="ABCD1234"
                      value={referralCode}
                      onChange={(event) => setReferralCode(event.target.value.toUpperCase())}
                    />
                  </div>
                  <small className="muted small">
                    {t("If a friend gave you a code, both of you get points after your first completed rental.")}
                  </small>
                </div>
              )}

              <div className="field">
                <div className="field-row">
                  <label htmlFor="password">{t("Password")}</label>
                  {!register && !isAdminHost && (
                    <Link
                      to={
                        modeIsAdmin
                          ? "/forgot-password?return=admin"
                          : "/forgot-password"
                      }
                      className="link"
                      id="forgot-link"
                    >{t("Forgot password?")}</Link>
                  )}
                </div>
                {challengeToken ? (
                  <label className="profile-field">
                    <span>{t("Authenticator or recovery code")}</span>
                    <input
                      id="two-factor-code"
                      name="two-factor-code"
                      inputMode="text"
                      autoComplete="one-time-code"
                      autoFocus
                      maxLength={20}
                      value={code}
                      onChange={(event) => setCode(event.target.value)}
                      placeholder="123 456"
                    />
                    <small className="muted small">
                      {t("Enter the six digits from your authenticator app, or one of your recovery codes.")}
                    </small>
                  </label>
                ) : null}

                <div className="input-wrap">
                  <input
                    id="password"
                    name="password"
                    type={
                      showPassword ? "text" : "password"
                    }
                    autoComplete={
                      register
                        ? "new-password"
                        : "current-password"
                    }
                    minLength={8}
                    maxLength={72}
                    required
                    className={
                      errors.password ? "is-invalid" : ""
                    }
                    value={password}
                    onChange={(event) => {
                      setPassword(event.target.value);
                      setFieldError("password", false);
                    }}
                  />
                  <button
                    type="button"
                    className="toggle"
                    id="toggle-password"
                    aria-label={
                      showPassword
                        ? t("Hide password")
                        : t("Show password")
                    }
                    onClick={() =>
                      setShowPassword((visible) => !visible)
                    }
                  >
                    {showPassword ? (
                      <EyeOffIcon size={17} />
                    ) : (
                      <EyeIcon size={17} />
                    )}
                  </button>
                </div>

                {register && (
                  <div
                    className="password-strength"
                    id="password-strength"
                    data-score={String(strengthScore)}
                    aria-live="polite"
                  >
                    <div className="strength-heading">
                      <span>{t("Password strength")}</span>
                      <strong id="strength-label">
                        {strength}
                      </strong>
                    </div>
                    <div
                      className="strength-meter"
                      aria-hidden="true"
                    >
                      <i />
                      <i />
                      <i />
                    </div>
                    <ul>
                      <li
                        className={
                          rules.length ? "met" : ""
                        }
                      >{t("At least 8 characters")}</li>
                      <li
                        className={
                          rules.lowercase ? "met" : ""
                        }
                      >{t("One lowercase letter")}</li>
                      <li
                        className={
                          rules.uppercase ? "met" : ""
                        }
                      >{t("One uppercase letter")}</li>
                      <li
                        className={
                          rules.number ? "met" : ""
                        }
                      >{t("One number")}</li>
                      <li
                        className={
                          rules.special ? "met" : ""
                        }
                      >{t("One special character")}</li>
                    </ul>
                  </div>
                )}

                <span
                  className={`field-error${errors.password ? " show" : ""}`}
                  id="password-error"
                >
                  {errors.password
                    ? register
                      ? t("Use a strong password that meets all requirements.")
                      : t("Enter your password.")
                    : ""}
                </span>
              </div>

              {register && (
                <div className="field">
                  <label htmlFor="confirm-password">{t("Confirm password")}</label>
                  <div className="input-wrap">
                    <input
                      id="confirm-password"
                      name="confirm"
                      type={
                        showPassword ? "text" : "password"
                      }
                      autoComplete="new-password"
                      minLength={8}
                      maxLength={72}
                      required
                      className={
                        errors.confirm ? "is-invalid" : ""
                      }
                      value={confirm}
                      onChange={(event) => {
                        setConfirm(event.target.value);
                        setFieldError("confirm", false);
                      }}
                    />
                  </div>
                  <span
                    className={`field-error${errors.confirm ? " show" : ""}`}
                    id="confirm-error"
                  >
                    {errors.confirm
                      ? t("The passwords do not match.")
                      : ""}
                  </span>
                </div>
              )}

              {register ? (
                <>
                  <label className="check-row">
                    <input
                      type="checkbox"
                      id="terms"
                      name="terms"
                      checked={terms}
                      onChange={(event) => {
                        setTerms(event.target.checked);
                        setFieldError("terms", false);
                      }}
                    />
                    <span>{t("I agree to the terms and conditions")}</span>
                  </label>
                  <span
                    className={`field-error${errors.terms ? " show" : ""}`}
                    id="terms-error"
                  >
                    {errors.terms
                      ? t("Accept the terms to create an account.")
                      : ""}
                  </span>
                </>
              ) : (
                <>
                  <label
                    className="check-row"
                    id="remember-row"
                  >
                    <input
                      type="checkbox"
                      id="remember"
                      name="remember"
                      checked={remember}
                      onChange={(event) =>
                        setRemember(event.target.checked)
                      }
                    />
                    <span>{t("Keep me signed in on this device")}</span>
                  </label>
                  <small className="remember-note">{t("Leave it unchecked to sign in for this browser session only.")}</small>
                </>
              )}

              <button
                className="btn-primary-auth"
                type="submit"
                id="auth-submit"
                disabled={busy}
              >
                <span>
                  {busy
                    ? t("Please wait…")
                    : register
                      ? t("Create account")
                      : modeIsAdmin
                        ? t("Sign in as admin")
                        : t("Log in")}
                </span>
                {!busy && <ArrowRightIcon size={16} />}
              </button>

              <p
                className={`form-message${message ? " error" : ""}`}
                id="auth-message"
                role="status"
                aria-live="polite"
              >
                {message}
              </p>
            </form>
          )}

          {modeIsAdmin && (
            <p className="auth-switch">
              {adminRequestMode
                ? t("Already approved?")
                : t("Need an admin account?")}
              <button
                type="button"
                className="text-link-btn"
                style={{
                  background: "none",
                  border: "none",
                  color: "var(--color-accent)",
                  fontWeight: 600,
                  cursor: "pointer",
                  marginLeft: "6px",
                  padding: 0,
                }}
                onClick={() => {
                  setMessage("");
                  setRequestSuccess("");
                  setAdminRequestMode((v) => !v);
                }}
              >
                {adminRequestMode
                  ? t("Back to Admin sign in")
                  : t("Request admin access")}
              </button>
            </p>
          )}

          {!modeIsAdmin && (
            <p className="auth-switch" id="auth-switch">
              {register
                ? t("Already registered?")
                : t("Don’t have an account?")}
              <Link
                to={
                  register
                    ? "/login"
                    : "/register"
                }
              >
                {register ? t("Log in") : t("Register")}
              </Link>
            </p>
          )}

          <div className="auth-trust">
            <span>{t("Encrypted JWT session")}</span>
            <span className="sep" aria-hidden="true">
              •
            </span>
            <span>{t("Cairo, Giza & Alexandria network")}</span>
          </div>
        </section>
      </main>

      <footer className="auth-footer">
        <span>© 2026 PowerBank Stations Network</span>
        {!modeIsAdmin && (
          <span>
            <Link to="/">
              {t("Home")}
            </Link>
            <Link to="/map">{t("Stations map")}</Link>
          </span>
        )}
      </footer>
    </>
  );
}

export function RentalsPage() {
  const { t, lang } = useI18n();
  const { signedIn } = useApp();
  const [data, setData] = useState(null);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const [confirmAction, setConfirmAction] = useState(null);

  async function load() {
    try {
      const [holds, active, history] = await Promise.all([
        api.reservations.active(),
        api.rentals.active(),
        api.rentals.history(),
      ]);
      setData({ holds, active, history });
      setError("");
    } catch (cause) {
      setError(cause.message);
    }
  }

  useEffect(() => {
    if (!signedIn) return undefined;
    load();
    const timer = window.setInterval(load, 30000);
    return () => window.clearInterval(timer);
  }, [signedIn]);

  async function runHoldAction() {
    const hold = data?.holds?.[0];
    if (!hold || !confirmAction || busy) return;
    setBusy(true);
    try {
      if (confirmAction === "start")
        await api.rentals.start(hold.id);
      else await api.reservations.cancel(hold.id);
      setConfirmAction(null);
      await load();
    } catch (cause) {
      setError(cause.message);
      setConfirmAction(null);
    } finally {
      setBusy(false);
    }
  }

  if (!signedIn) {
    return (
      <>
        <a className="skip-link" href="#main-content">{t("Skip to main content")}</a>
        <main id="main-content" className="details-main">
          <section
            className="login-required-card"
            role="status"
          >
            <span
              className="login-required-icon"
              aria-hidden="true"
            >
              <LockIcon size={22} />
            </span>
            <h1>{t("Sign in to see your rental history")}</h1>
            <p>{t("Sign in to view your active rentals, past returns, and account totals.")}</p>
            <Link
              className="login-required-button"
              to="/login?next=%2Fpages%2Fcustomer%2Frentals.html"
            >{t("Sign in")}</Link>
          </section>
        </main>
      </>
    );
  }

  const holds = data?.holds || [];
  const active = data?.active || [];
  const history = data?.history || [];
  const completed = history.filter(
    (rental) => rental.status === "COMPLETED",
  );
  const hold = holds[0];

  return (
    <>
      <a className="skip-link" href="#main-content">{t("Skip to main content")}</a>

      <main id="main-content" className="details-main">
        {error && (
          <div
            id="banner"
            className="data-banner is-error"
            role="alert"
          >
            Unable to load rentals. {error}
          </div>
        )}

        <section className="card history-intro">
          <div>
            <h1>{t("Rental history")}</h1>
            <p className="muted-lg">{t("Review active rentals, completed returns, and your recorded spending.")}</p>
          </div>
          <Link
            className="btn-primary"
            to="/map"
          >
            <span>{t("Find a station")}</span>
            <ArrowRightIcon size={16} />
          </Link>
        </section>

        {hold && (
          <section className="card history-hold-card">
            <span className="history-badge history-badge--active">
              {t("Reserved")}
            </span>
            <h2>{hold.stationName}</h2>
            <p className="muted">
              PowerBank {hold.powerBankSerial} is held until{" "}
              {dateTime(hold.expiresAt)}.
            </p>
            <div className="history-hold-actions">
              <button
                className="btn-primary"
                type="button"
                disabled={busy}
                onClick={() => setConfirmAction("start")}
              >{t("Start rental")}</button>
              <button
                className="btn-secondary"
                type="button"
                disabled={busy}
                onClick={() => setConfirmAction("cancel")}
              >{t("Cancel reservation")}</button>
            </div>
          </section>
        )}

        <section
          className="history-metrics"
          aria-label={t("Rental summary")}
        >
          <article className="card metric-card">
            <span
              className="history-metric-icon"
              aria-hidden="true"
            >
              <BoltIcon size={16} />
            </span>
            <span className="label">{t("Active rentals")}</span>
            <strong id="rental-active-count">
              {data ? active.length : "…"}
            </strong>
            <small>{t("Currently in progress")}</small>
          </article>

          <article className="card metric-card">
            <span
              className="history-metric-icon history-metric-icon--green"
              aria-hidden="true"
            >
              <CheckIcon size={16} />
            </span>
            <span className="label">{t("Completed rentals")}</span>
            <strong id="rental-completed-count">
              {data ? completed.length : "…"}
            </strong>
            <small>{t("Finished transactions")}</small>
          </article>

          <article className="card metric-card">
            <span
              className="history-metric-icon"
              aria-hidden="true"
            >
              {currencyLabel()}
            </span>
            <span className="label">{t("Total spending")}</span>
            <strong id="rental-total-spending">
              {data
                ? money(
                    completed.reduce(
                      (sum, rental) =>
                        sum + Number(rental.cost || 0),
                      0,
                    ),
                  )
                : "…"}
            </strong>
            <small>{t("Based on recorded costs")}</small>
          </article>

          <article className="card metric-card">
            <span
              className="history-metric-icon history-metric-icon--green"
              aria-hidden="true"
            >
              <UserIcon size={16} />
            </span>
            <span className="label">{t("Account status")}</span>
            <strong id="rental-account-status">{t("Signed in")}</strong>
            <small>{t("Live account sync")}</small>
          </article>
        </section>

        <section
          className="card history-table-card"
          aria-labelledby="rental-table-heading"
        >
          <div className="history-table-heading">
            <div>
              <h2 id="rental-table-heading">
                {t("{count} rentals", { count: history.length })}
              </h2>
              <p className="muted">{t("Duration and final cost are recorded when a return is completed.")}</p>
            </div>
            <Link
              className="btn-secondary"
              to="/active-rental"
            >{t("View active rental")}</Link>
          </div>

          <div
            id="rentals-content"
            className="table-scroll"
            aria-live="polite"
          >
            {history.length ? (
              <table>
                <thead>
                  <tr>
                    {[
                      t("Rental"),
                      t("Station"),
                      t("Started"),
                      t("Returned"),
                      t("Duration"),
                      t("Cost"),
                      t("Status / Action"),
                    ].map((label) => (
                      <th key={label}>{label}</th>
                    ))}
                  </tr>
                </thead>
                <tbody>
                  {history.map((rental) => {
                    const isActive =
                      rental.status === "ACTIVE";
                    return (
                      <tr key={rental.id}>
                        <td data-label={t("Rental")}>
                          {rental.reference || "—"}
                        </td>
                        <td data-label={t("Station")}>
                          {rentalStationName(rental, lang) || "—"}
                        </td>
                        <td data-label={t("Started")}>
                          {dateTime(rental.startTime)}
                        </td>
                        <td data-label={t("Returned")}>
                          {rental.endTime
                            ? dateTime(rental.endTime)
                            : "—"}
                        </td>
                        <td data-label={t("Duration")}>
                          {t("{count} min", {
                            count: rental.elapsedMinutes ?? 0,
                          })}
                        </td>
                        <td data-label={t("Cost")}>
                          {money(rental.cost)}
                          {isActive && (
                            <span className="muted">
                              {" "}
                              {t("(est.)")}
                            </span>
                          )}
                        </td>
                        <td data-label={t("Status / Action")}>
                          {isActive ? (
                            <div className="history-state-cell">
                              <span className="history-badge history-badge--active">
                                {t("Active")}
                              </span>
                              <div className="history-row-action">
                                <Link
                                  className="btn-secondary"
                                  to={`/return?rental=${encodeURIComponent(rental.id)}`}
                                >{t("Return PowerBank")}</Link>
                              </div>
                            </div>
                          ) : (
                            <div className="history-state-cell">
                              <span className="history-badge history-badge--complete">
                                {t("Completed")}
                              </span>
                              <div className="history-row-action">
                                <Link
                                  className="btn-secondary"
                                  to={`/receipt?rental=${encodeURIComponent(rental.id)}`}
                                >{t("Receipt")}</Link>
                                {rental.returnId ? (
                                  <Link
                                    className="btn-secondary"
                                    to={`/return-inspection?return=${encodeURIComponent(rental.returnId)}`}
                                  >
                                    {rental.returnStatus === "APPROVED" ||
                                    rental.returnStatus === "COMPLETED"
                                      ? t("Return accepted")
                                      : t("Return status")}
                                  </Link>
                                ) : null}
                              </div>
                            </div>
                          )}
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            ) : (
              <div className="empty-state">
                {data
                  ? t("You have no rentals yet. Find a station to reserve your first PowerBank.")
                  : t("Loading rental history…")}
              </div>
            )}
          </div>
        </section>

        <ConfirmDialog
          open={Boolean(confirmAction)}
          title={
            confirmAction === "start"
              ? t("Start reserved rental")
              : t("Cancel reservation")
          }
          message={
            confirmAction === "start"
              ? t("Start your PowerBank rental now? The clock starts the moment you take the PowerBank.")
              : t("Cancel this reservation and release the PowerBank back to the station?")
          }
          confirmLabel={
            confirmAction === "start"
              ? t("Start rental")
              : t("Cancel reservation")
          }
          danger={confirmAction === "cancel"}
          busy={busy}
          onConfirm={runHoldAction}
          onCancel={() => !busy && setConfirmAction(null)}
        />
      </main>
    </>
  );
}
