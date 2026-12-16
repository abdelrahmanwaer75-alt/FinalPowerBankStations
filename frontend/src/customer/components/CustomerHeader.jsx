import { useEffect, useRef, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { useApp } from "../../shared/context/AppContext.jsx";
import {
  BellIcon,
  BoltIcon,
  CloseIcon,
  LogOutIcon,
  MenuIcon,
  MoonIcon,
  SunIcon,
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

export default function CustomerHeader({ pathname }) {
  const [open, setOpen] = useState(false);
  const navigate = useNavigate();
  const toggleRef = useRef(null);
  const closeBtnRef = useRef(null);
  const {
    signedIn,
    profile,
    unreadCount,
    theme,
    toggleTheme,
    logout,
  } = useApp();

  useEffect(() => {
    setOpen(false);
  }, [pathname]);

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
        aria-label="PowerBank Stations home"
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
        aria-label="Main navigation"
      >
        <div className="customer-drawer-heading">
          <strong translate="no">PowerBank Stations</strong>
          <button
            ref={closeBtnRef}
            type="button"
            aria-label="Close navigation menu"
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
              {label}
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
                <span>Sign out</span>
              </button>
              <Link
                to="/pages/admin/admin-login.html"
                className="customer-admin-signin-link"
                onClick={() => setOpen(false)}
              >
                Admin sign in
              </Link>
            </div>
          ) : (
            <div className="customer-drawer-auth-links">
              <Link
                to="/pages/customer/login.html"
                className="customer-drawer-auth is-primary"
                onClick={() => setOpen(false)}
              >
                <UserIcon size={16} />
                <span>Sign in</span>
              </Link>
              <Link
                to="/pages/admin/admin-login.html"
                className="customer-admin-signin-link"
                onClick={() => setOpen(false)}
              >
                Admin sign in
              </Link>
            </div>
          )}
        </div>
      </nav>

      <div className="customer-toolbar-actions">
        <button
          type="button"
          className="customer-icon-btn"
          aria-label={
            theme === "dark"
              ? "Switch to light mode"
              : "Switch to dark mode"
          }
          aria-pressed={theme === "dark"}
          title={
            theme === "dark" ? "Light mode" : "Dark mode"
          }
          onClick={toggleTheme}
        >
          {theme === "dark" ? (
            <SunIcon size={18} />
          ) : (
            <MoonIcon size={18} />
          )}
        </button>

        {signedIn && (
          <Link
            to="/pages/customer/notifications.html"
            className={`customer-icon-btn${isNotifications ? " is-active" : ""}`}
            aria-label={
              unreadCount > 0
                ? `Notifications (${unreadCount} unread)`
                : "Notifications"
            }
            aria-current={
              isNotifications ? "page" : undefined
            }
            title="Notifications"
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
          <div className="customer-auth-links customer-auth-links-signed-in">
            <div className="customer-account-group">
              <Link
                to="/pages/customer/profile.html"
                className="customer-account-chip"
                title={profile?.email || "Account profile"}
              >
                <span
                  className="customer-account-avatar"
                  aria-hidden="true"
                >
                  <UserIcon size={15} />
                </span>
                <span className="customer-account-name">
                  {profile?.fullName?.split(" ")[0] ||
                    "Account"}
                </span>
              </Link>
              <button
                type="button"
                className="customer-signout-btn"
                onClick={handleLogout}
                aria-label="Sign out"
                title="Sign out"
              >
                <LogOutIcon size={16} />
              </button>
            </div>
            <Link
              to="/pages/admin/admin-login.html"
              className="customer-admin-signin-link"
            >
              Admin sign in
            </Link>
          </div>
        ) : (
          <div className="customer-auth-links">
            <Link
              to="/pages/customer/login.html"
              className="customer-signin-btn"
            >
              Sign in
            </Link>
            <Link
              to="/pages/admin/admin-login.html"
              className="customer-admin-signin-link"
            >
              Admin sign in
            </Link>
          </div>
        )}

        <button
          ref={toggleRef}
          type="button"
          className="customer-menu-toggle"
          aria-label={
            open
              ? "Close navigation menu"
              : "Open navigation menu"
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
          aria-label="Close navigation menu"
          onClick={() => {
            setOpen(false);
            toggleRef.current?.focus();
          }}
        />
      )}
    </header>
  );
}
