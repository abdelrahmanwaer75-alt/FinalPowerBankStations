import { useEffect, useRef, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { useApp } from "../../shared/context/AppContext.jsx";
import { useI18n } from "../../shared/i18n/index.jsx";
import {
  BellIcon,
  BoltIcon,
  CloseIcon,
  LogOutIcon,
  MenuIcon,
  UserIcon,
} from "../../shared/components/Icons.jsx";

const links = [
  ["Home", "/pages/customer/index.html", ["index.html"]],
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
];

/**
 * Site navigation. A fixed side rail on desktop and a drawer on phones; the
 * header itself only carries the brand and the menu button. Sign out, the
 * language switch, the profile and the staff console live at the bottom of
 * the rail.
 */
export default function CustomerHeader({ pathname }) {
  const [open, setOpen] = useState(false);
  const navigate = useNavigate();
  const toggleRef = useRef(null);
  const {
    signedIn,
    profile,
    unreadCount,
    logout,
  } = useApp();
  const { lang, toggleLang, t } = useI18n();

  useEffect(() => {
    setOpen(false);
  }, [pathname]);

  useEffect(() => {
    if (!open) return undefined;
    const previousOverflow = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    const closeOnEscape = (event) => {
      if (event.key === "Escape") {
        setOpen(false);
        toggleRef.current?.focus();
      }
    };
    window.addEventListener("keydown", closeOnEscape);
    return () => {
      document.body.style.overflow = previousOverflow;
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
    <>
      <header className="customer-topbar">
        <Link
          className="customer-brand customer-topbar-brand"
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
        <div className="customer-topbar-actions">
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

          {signedIn ? (
            <button
              type="button"
              className="customer-topbar-btn"
              onClick={handleLogout}
            >
              <LogOutIcon size={16} />
              <span>{t("Sign out")}</span>
            </button>
          ) : (
            <Link
              to="/pages/customer/login.html"
              className="customer-topbar-btn"
            >
              <UserIcon size={16} />
              <span>{t("Sign in")}</span>
            </Link>
          )}

          <Link
            to="/pages/admin/admin-login.html"
            target="_blank"
            rel="noopener noreferrer"
            className="customer-topbar-btn customer-topbar-admin"
            aria-label={t("Admin sign in")}
            title={t("Admin sign in")}
          >
            <BoltIcon size={16} />
            <span>{t("Admin sign in")}</span>
          </Link>
        </div>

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
      </header>

      <aside
        className={`customer-sidebar${open ? " is-open" : ""}`}
      >
        <div className="customer-sidebar-head">
          <Link
            className="customer-brand"
            to="/pages/customer/index.html"
            aria-label={t("PowerBank Stations home")}
            onClick={() => setOpen(false)}
          >
            <span
              className="customer-brand-mark"
              aria-hidden="true"
            >
              <BoltIcon size={18} />
            </span>
            <span translate="no">PowerBank Stations</span>
          </Link>
          <button
            type="button"
            className="customer-drawer-close"
            aria-label={t("Close navigation menu")}
            onClick={() => {
              setOpen(false);
              toggleRef.current?.focus();
            }}
          >
            <CloseIcon size={18} />
          </button>
        </div>

        <nav
          id="customer-navigation"
          className="customer-sidebar-nav"
          aria-label={t("Main navigation")}
        >
          {links.map(([label, href, pages]) => {
            const active = pages.includes(current);
            return (
              <Link
                key={href}
                to={href}
                className={`customer-sidebar-link${active ? " is-active" : ""}`}
                aria-current={active ? "page" : undefined}
                onClick={() => setOpen(false)}
              >
                {t(label)}
              </Link>
            );
          })}
          {signedIn && (
            <Link
              to="/pages/customer/notifications.html"
              className={`customer-sidebar-link${isNotifications ? " is-active" : ""}`}
              aria-current={isNotifications ? "page" : undefined}
              onClick={() => setOpen(false)}
            >
              <BellIcon size={16} />
              <span>{t("Notifications")}</span>
              {unreadCount > 0 && (
                <span className="customer-badge" aria-hidden="true">
                  {unreadCount > 99 ? "99+" : unreadCount}
                </span>
              )}
            </Link>
          )}
        </nav>

        {signedIn && (
          <div className="customer-sidebar-footer">
            <Link
              to="/pages/customer/profile.html"
              className="customer-sidebar-action"
              onClick={() => setOpen(false)}
              title={profile?.email || t("Account profile")}
            >
              <UserIcon size={16} />
              <span>
                {profile?.fullName?.split(" ")[0] || t("My profile")}
              </span>
            </Link>
          </div>
        )}
      </aside>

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
    </>
  );
}
