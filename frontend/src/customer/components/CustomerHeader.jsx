import { useEffect, useRef, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { useApp } from "../../shared/context/AppContext.jsx";
import { useI18n } from "../../shared/i18n/index.jsx";
import {
  BellIcon,
  BoltIcon,
  ChevronDownIcon,
  CloseIcon,
  LogOutIcon,
  MenuIcon,
  ReceiptIcon,
  UserIcon,
} from "../../shared/components/Icons.jsx";
import Avatar from "../../shared/components/Avatar.jsx";

const links = [
  ["Home", "/pages/customer/index.html", ["index.html"]],
  ["My account", "/pages/customer/dashboard.html", ["dashboard.html"]],
  [
    "Map",
    "/pages/customer/map.html",
    ["map.html", "stations.html"],
  ],
  [
    "Active rental",
    "/pages/customer/active-rental.html",
    [
      "active-rental.html",
      "reserve.html",
      "return.html",
      "return-photos.html",
      "return-inspection.html",
      "return-confirmation.html",
    ],
  ],
  [
    "History",
    "/pages/customer/rentals.html",
    ["rentals.html"],
  ],
  [
    "Report damage",
    "/pages/customer/report-crack.html",
    ["report-crack.html"],
  ],
];

export default function CustomerHeader({ pathname }) {
  const [open, setOpen] = useState(false);
  const [accountOpen, setAccountOpen] = useState(false);
  const navigate = useNavigate();
  const toggleRef = useRef(null);
  const closeBtnRef = useRef(null);
  const accountRef = useRef(null);
  const {
    signedIn,
    profile,
    unreadCount,
    logout,
  } = useApp();
  const { lang, toggleLang, t } = useI18n();

  useEffect(() => {
    setOpen(false);
    setAccountOpen(false);
  }, [pathname]);

  // The account menu closes on a click outside it and on Escape, like any other menu.
  useEffect(() => {
    if (!accountOpen) return undefined;
    const onPointerDown = (event) => {
      if (
        accountRef.current &&
        !accountRef.current.contains(event.target)
      ) {
        setAccountOpen(false);
      }
    };
    const onKeyDown = (event) => {
      if (event.key === "Escape") setAccountOpen(false);
    };
    document.addEventListener("pointerdown", onPointerDown);
    document.addEventListener("keydown", onKeyDown);
    return () => {
      document.removeEventListener("pointerdown", onPointerDown);
      document.removeEventListener("keydown", onKeyDown);
    };
  }, [accountOpen]);

  useEffect(() => {
    if (!open) return undefined;
    const previousOverflow = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    return () => {
      document.body.style.overflow = previousOverflow;
    };
  }, [open]);

  useEffect(() => {
    if (!open) return undefined;
    const raf = window.requestAnimationFrame(() =>
      closeBtnRef.current?.focus(),
    );
    const closeOnEscape = (event) => {
      if (event.key === "Escape") {
        setOpen(false);
        toggleRef.current?.focus();
      }
    };
    window.addEventListener("keydown", closeOnEscape);
    return () => {
      window.cancelAnimationFrame(raf);
      window.removeEventListener("keydown", closeOnEscape);
    };
  }, [open]);

  const current = pathname.split("/").pop() || "index.html";
  const isNotifications = current === "notifications.html";

  async function handleLogout() {
    setOpen(false);
    await logout();
    navigate("/pages/customer/index.html");
  }

  return (
    <header className="customer-toolbar">
      <Link
        className="customer-brand"
        to="/pages/customer/index.html"
        aria-label={t("PowerBank Stations home")}
      >
        <span
          className="customer-brand-mark"
          aria-hidden="true"
        >
          <BoltIcon size={18} />
        </span>
        <span translate="no">PowerBank Stations</span>
      </Link>

      <nav
        id="customer-navigation"
        className={`customer-navigation${open ? " is-open" : ""}`}
        aria-label={t("Main navigation")}
      >
        <div className="customer-drawer-heading">
          <strong translate="no">PowerBank Stations</strong>
          <button
            ref={closeBtnRef}
            type="button"
            aria-label={t("Close navigation menu")}
            onClick={() => {
              setOpen(false);
              toggleRef.current?.focus();
            }}
          >
            <CloseIcon size={18} />
          </button>
        </div>
        {links.map(([label, href, pages]) => {
          const active = pages.includes(current);
          return (
            <Link
              key={href}
              to={href}
              className={active ? "is-active" : ""}
              aria-current={active ? "page" : undefined}
              onClick={() => setOpen(false)}
            >
              {t(label)}
            </Link>
          );
        })}

        <div className="customer-drawer-footer">
          {signedIn ? (
            <div className="customer-drawer-auth-links">
              <button
                type="button"
                className="customer-drawer-auth"
                onClick={handleLogout}
              >
                <LogOutIcon size={16} />
                <span>{t("Sign out")}</span>
              </button>
            </div>
          ) : (
            <div className="customer-drawer-auth-links">
              <Link
                to="/pages/customer/login.html"
                className="customer-drawer-auth is-primary"
                onClick={() => setOpen(false)}
              >
                <UserIcon size={16} />
                <span>{t("Sign in")}</span>
              </Link>
            </div>
          )}

          <Link
            to="/pages/customer/dashboard.html"
            className="customer-drawer-auth"
            onClick={() => setOpen(false)}
          >
            <ReceiptIcon size={16} />
            <span>{t("My account")}</span>
          </Link>

          <Link
            to="/pages/customer/profile.html"
            className="customer-drawer-auth"
            onClick={() => setOpen(false)}
          >
            <UserIcon size={16} />
            <span>{t("My profile")}</span>
          </Link>

          <button
            type="button"
            className="customer-drawer-auth"
            aria-label={
              lang === "ar"
                ? t("Switch to English")
                : t("Switch to Arabic")
            }
            lang={lang === "ar" ? "en" : "ar"}
            onClick={toggleLang}
          >
            <span aria-hidden="true">
              {lang === "ar" ? "EN" : "AR"}
            </span>
            <span>
              {lang === "ar" ? "English" : "العربية"}
            </span>
          </button>

          <Link
            to="/pages/admin/admin-login.html"
            target="_blank"
            rel="noopener noreferrer"
            className="customer-drawer-auth"
            onClick={() => setOpen(false)}
          >
            <BoltIcon size={16} />
            <span>{t("Admin sign in")}</span>
          </Link>
        </div>
      </nav>

      <div className="customer-toolbar-actions">
        <button
          type="button"
          className="customer-icon-btn customer-lang-btn"
          aria-label={
            lang === "ar"
              ? t("Switch to English")
              : t("Switch to Arabic")
          }
          title={
            lang === "ar"
              ? t("Switch to English")
              : t("Switch to Arabic")
          }
          lang={lang === "ar" ? "en" : "ar"}
          onClick={toggleLang}
        >
          <span aria-hidden="true">
            {lang === "ar" ? "EN" : "ع"}
          </span>
        </button>

        {signedIn && (
          <Link
            to="/pages/customer/notifications.html"
            className={`customer-icon-btn${isNotifications ? " is-active" : ""}`}
            aria-label={
              unreadCount > 0
                ? t("Notifications ({count} unread)", {
                    count: unreadCount,
                  })
                : t("Notifications")
            }
            aria-current={
              isNotifications ? "page" : undefined
            }
            title={t("Notifications")}
          >
            <BellIcon size={18} />
            {unreadCount > 0 && (
              <span
                className="customer-badge"
                aria-hidden="true"
              >
                {unreadCount > 99 ? "99+" : unreadCount}
              </span>
            )}
          </Link>
        )}

        {signedIn ? (
          <div
            className={`customer-account-group${
              accountOpen ? " is-open" : ""
            }`}
            ref={accountRef}
          >
            <button
              type="button"
              className="customer-account-chip"
              aria-haspopup="menu"
              aria-expanded={accountOpen}
              aria-controls="customer-account-menu"
              onClick={() => setAccountOpen((value) => !value)}
            >
              <Avatar
                name={profile?.fullName}
                version={profile?.avatarVersion}
                size={28}
              />
              <span className="customer-account-name">
                {profile?.fullName?.split(/\s+/)[0] || t("My account")}
              </span>
              <ChevronDownIcon size={15} />
            </button>

            {accountOpen && (
              <div
                id="customer-account-menu"
                className="customer-account-menu"
                role="menu"
                aria-label={t("Account menu")}
              >
                <div className="customer-account-menu-head">
                  <strong>
                    {profile?.fullName || t("Your account")}
                  </strong>
                  {profile?.email && <small>{profile.email}</small>}
                </div>
                <Link
                  role="menuitem"
                  to="/pages/customer/dashboard.html"
                  onClick={() => setAccountOpen(false)}
                >
                  <ReceiptIcon size={16} />
                  <span>{t("My account")}</span>
                </Link>
                <Link
                  role="menuitem"
                  to="/pages/customer/profile.html"
                  onClick={() => setAccountOpen(false)}
                >
                  <UserIcon size={16} />
                  <span>{t("Profile and settings")}</span>
                </Link>
                <button
                  type="button"
                  role="menuitem"
                  className="is-danger"
                  onClick={handleLogout}
                >
                  <LogOutIcon size={16} />
                  <span>{t("Sign out")}</span>
                </button>
              </div>
            )}
          </div>
        ) : (
          <div className="customer-auth-links">
            <Link
              to="/pages/customer/login.html"
              className="customer-signin-btn"
            >
              {t("Sign in")}
            </Link>
          </div>
        )}

        <Link
          to="/pages/admin/admin-login.html"
          target="_blank"
          rel="noopener noreferrer"
          className="customer-admin-signin-link"
          aria-label={t("Admin sign in")}
          title={t("Admin sign in")}
        >
          <span className="customer-admin-signin-full">
            {t("Admin sign in")}
          </span>
          <span
            className="customer-admin-signin-short"
            aria-hidden="true"
          >
            {t("Admin")}
          </span>
        </Link>

        <button
          ref={toggleRef}
          type="button"
          className="customer-menu-toggle"
          aria-label={
            open
              ? t("Close navigation menu")
              : t("Open navigation menu")
          }
          aria-expanded={open}
          aria-controls="customer-navigation"
          onClick={() => setOpen((value) => !value)}
        >
          <MenuIcon size={20} />
        </button>
      </div>

      {open && (
        <button
          className="customer-drawer-backdrop"
          type="button"
          aria-label={t("Close navigation menu")}
          onClick={() => {
            setOpen(false);
            toggleRef.current?.focus();
          }}
        />
      )}
    </header>
  );
}
