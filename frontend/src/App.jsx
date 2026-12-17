import {
  Component,
  lazy,
  Suspense,
  useEffect,
  useLayoutEffect,
  useState,
} from "react";
import {
  Link,
  Navigate,
  useLocation,
  useNavigate,
} from "react-router-dom";
import { api } from "./shared/services/api.js";
import { useApp } from "./shared/context/AppContext.jsx";
import CustomerHeader from "./customer/components/CustomerHeader.jsx";
import { LockIcon } from "./shared/components/Icons.jsx";
import HomePage from "./customer/pages/HomePage.jsx";
const MapPage = lazy(
  () => import("./customer/pages/MapPage.jsx"),
);
const ActiveRentalPage = lazy(
  () => import("./customer/pages/ActiveRentalPage.jsx"),
);
const RoutePage = lazy(
  () => import("./customer/pages/RoutePage.jsx"),
);
const StationDetailsPage = lazy(
  () => import("./customer/pages/StationDetailsPage.jsx"),
);
const AuthPage = lazy(() =>
  import("./customer/pages/AuthPages.jsx").then((module) => ({
    default: module.AuthPage,
  })),
);
const RentalsPage = lazy(() =>
  import("./customer/pages/AuthPages.jsx").then((module) => ({
    default: module.RentalsPage,
  })),
);
const ForgotPasswordPage = lazy(() =>
  import("./customer/pages/AuthFlowPages.jsx").then((module) => ({
    default: module.ForgotPasswordPage,
  })),
);
const ResetPasswordPage = lazy(() =>
  import("./customer/pages/AuthFlowPages.jsx").then((module) => ({
    default: module.ResetPasswordPage,
  })),
);
const VerifyPage = lazy(() =>
  import("./customer/pages/AuthFlowPages.jsx").then((module) => ({
    default: module.VerifyPage,
  })),
);
const DashboardPage = lazy(() =>
  import("./customer/pages/CustomerAccountPages.jsx").then((module) => ({
    default: module.DashboardPage,
  })),
);
const ProfilePage = lazy(() =>
  import("./customer/pages/CustomerAccountPages.jsx").then((module) => ({
    default: module.ProfilePage,
  })),
);
const ReturnPage = lazy(() =>
  import("./customer/pages/ReturnActionPages.jsx").then((module) => ({
    default: module.ReturnPage,
  })),
);
const ReturnPhotosPage = lazy(() =>
  import("./customer/pages/ReturnActionPages.jsx").then((module) => ({
    default: module.ReturnPhotosPage,
  })),
);
const ReturnConfirmationPage = lazy(() =>
  import("./customer/pages/ReturnPages.jsx").then((module) => ({
    default: module.ReturnConfirmationPage,
  })),
);
const ReturnInspectionPage = lazy(() =>
  import("./customer/pages/ReturnPages.jsx").then((module) => ({
    default: module.ReturnInspectionPage,
  })),
);
import "./customer/styles/details.css";

const AdminManagementPage = lazy(
  () => import("./admin/pages/AdminManagementPages.jsx"),
);

const ROUTE_META = {
  "/pages/customer/index.html": {
    title: "PowerBank Stations | More Power, More Freedom",
    bodyClass: "home-page customer-shell-active",
    render: () => <HomePage />,
  },
  "/pages/customer/map.html": {
    title: "Stations Map | PowerBank Stations",
    bodyClass: "map-page customer-shell-active",
    render: () => <MapPage />,
  },
  "/pages/customer/login.html": {
    title: "Sign in | PowerBank Stations",
    bodyClass: "auth-page customer-shell-active",
    render: () => <AuthPage register={false} />,
  },
  "/pages/customer/register.html": {
    title: "Create account | PowerBank Stations",
    bodyClass: "auth-page customer-shell-active",
    render: () => <AuthPage register />,
  },
  "/pages/customer/verify.html": {
    title: "Verify account | PowerBank Stations",
    bodyClass: "auth-page customer-shell-active",
    render: () => <VerifyPage />,
  },
  "/pages/customer/forgot-password.html": {
    title: "Reset your password | PowerBank Stations",
    bodyClass: "auth-page customer-shell-active",
    render: () => <ForgotPasswordPage />,
  },
  "/pages/customer/reset-password.html": {
    title: "Choose a new password | PowerBank Stations",
    bodyClass: "auth-page customer-shell-active",
    render: () => <ResetPasswordPage />,
  },
  "/pages/customer/profile.html": {
    title: "Profile and settings | PowerBank Stations",
    bodyClass: "details-page customer-shell-active",
    render: () => <ProfilePage />,
  },
  "/pages/customer/rentals.html": {
    title: "Rental history | PowerBank Stations",
    bodyClass:
      "details-page history-page customer-shell-active",
    render: () => <RentalsPage />,
  },
  "/pages/customer/active-rental.html": {
    title: "Active rental | PowerBank Stations",
    bodyClass: "details-page customer-shell-active",
    render: () => <ActiveRentalPage />,
  },
  "/pages/customer/station-details.html": {
    title: "Station details | PowerBank Stations",
    bodyClass: "details-page customer-shell-active",
    render: () => <StationDetailsPage />,
  },
  "/pages/customer/route.html": {
    title: "Route to station | PowerBank Stations",
    bodyClass: "details-page customer-shell-active",
    render: () => <RoutePage />,
  },
  "/pages/customer/return.html": {
    title: "Return PowerBank | PowerBank Stations",
    bodyClass: "details-page customer-shell-active",
    render: () => <ReturnPage />,
  },
  "/pages/customer/return-photos.html": {
    title: "Return photos | PowerBank Stations",
    bodyClass: "details-page customer-shell-active",
    render: () => <ReturnPhotosPage />,
  },
  "/pages/customer/return-inspection.html": {
    title: "Return inspection | PowerBank Stations",
    bodyClass: "details-page customer-shell-active",
    render: () => <ReturnInspectionPage />,
  },
  "/pages/customer/return-confirmation.html": {
    title: "Return complete | PowerBank Stations",
    bodyClass: "details-page customer-shell-active",
    render: () => <ReturnConfirmationPage />,
  },
  "/pages/customer/notifications.html": {
    title: "Notifications | PowerBank Stations",
    bodyClass: "details-page customer-shell-active",
    render: () => <NotificationsPage />,
  },
};

const ADMIN_KINDS = {
  "/pages/admin/admin.html": [
    "admin",
    "Station management | PowerBank Stations",
  ],
  "/pages/admin/admin-dashboard.html": [
    "admin-dashboard",
    "Staff dashboard | PowerBank Stations",
  ],
  "/pages/admin/admin-inventory.html": [
    "admin-inventory",
    "Inventory | PowerBank Stations",
  ],
  "/pages/admin/admin-pricing.html": [
    "admin-pricing",
    "Pricing plans | PowerBank Stations",
  ],
  "/pages/admin/admin-returns.html": [
    "admin-returns",
    "Returns review | PowerBank Stations",
  ],
  "/pages/admin/admin-users.html": [
    "admin-users",
    "Users & access | PowerBank Stations",
  ],
  "/pages/admin/admin-audit.html": [
    "admin-audit",
    "Audit log | PowerBank Stations",
  ],
  "/pages/admin/admin-maintenance.html": [
    "admin-maintenance",
    "Maintenance | PowerBank Stations",
  ],
  "/pages/admin/admin-reports.html": [
    "admin-reports",
    "Reports | PowerBank Stations",
  ],
  "/pages/admin/admin-settings.html": [
    "admin-settings",
    "Settings | PowerBank Stations",
  ],
  "/pages/admin/admin-map.html": [
    "admin-map",
    "Stations Map | PowerBank Stations",
  ],
  "/pages/admin/admin-profile.html": [
    "admin-profile",
    "Admin Profile | PowerBank Stations",
  ],
};

function NotificationsPage() {
  const { signedIn, setUnreadCount } = useApp();
  const [items, setItems] = useState([]);
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(true);
  const [markingAll, setMarkingAll] = useState(false);
  const [pendingReadId, setPendingReadId] = useState(null);

  useEffect(() => {
    let active = true;
    if (!signedIn) {
      setLoading(false);
      return () => {
        active = false;
      };
    }
    setLoading(true);
    api.notifications
      .list()
      .then((data) => {
        if (!active) return;
        const rows = Array.isArray(data)
          ? data
          : data?.content || [];
        setItems(rows);
        setUnreadCount(
          rows.filter((item) => !(item.read || item.isRead))
            .length,
        );
        setError("");
      })
      .catch((e) => active && setError(e.message))
      .finally(() => active && setLoading(false));
    return () => {
      active = false;
    };
  }, [signedIn, setUnreadCount]);

  async function readAll() {
    if (markingAll) return;
    setMarkingAll(true);
    setError("");
    try {
      await api.notifications.readAll();
      setItems((rows) =>
        rows.map((row) => ({
          ...row,
          read: true,
          isRead: true,
        })),
      );
      setUnreadCount(0);
    } catch (e) {
      setError(e.message);
    } finally {
      setMarkingAll(false);
    }
  }

  async function markRead(id) {
    if (pendingReadId === id) return;
    setPendingReadId(id);
    setError("");
    try {
      await api.notifications.read(id);
      setItems((rows) => {
        const next = rows.map((row) =>
          row.id === id
            ? { ...row, read: true, isRead: true }
            : row,
        );
        setUnreadCount(
          next.filter((item) => !(item.read || item.isRead))
            .length,
        );
        return next;
      });
    } catch (e) {
      setError(e.message);
    } finally {
      setPendingReadId(null);
    }
  }

  if (!signedIn) {
    return (
      <>
        <a className="skip-link" href="#main-content">
          Skip to main content
        </a>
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
            <h1>Sign in to view notifications</h1>
            <p>
              Reservation updates, waitlist alerts, and
              return notices appear here after you sign in.
            </p>
            <Link
              className="login-required-button"
              to="/pages/customer/login.html?next=%2Fpages%2Fcustomer%2Fnotifications.html"
            >
              Sign in
            </Link>
          </section>
        </main>
      </>
    );
  }

  const hasUnread = items.some(
    (item) => !(item.read || item.isRead),
  );

  return (
    <>
      <a className="skip-link" href="#main-content">
        Skip to main content
      </a>

      <main id="main-content" className="details-main">
        <section className="card notifications-head">
          <div>
            <h1>Notifications</h1>
            <p className="muted-lg">
              Updates about your reservations, rentals, and
              returns.
            </p>
          </div>
          <button
            type="button"
            className="btn-secondary"
            onClick={readAll}
            disabled={markingAll || !hasUnread}
          >
            {markingAll ? "Marking…" : "Mark all as read"}
          </button>
        </section>

        {error && (
          <div
            className="data-banner is-error"
            role="alert"
          >
            {error}
          </div>
        )}

        <div
          className="notification-list"
          aria-live="polite"
        >
          {loading ? (
            <div
              className="notifications-empty"
              role="status"
            >
              Loading notifications…
            </div>
          ) : items.length ? (
            items.map((item) => {
              const isRead = Boolean(
                item.read || item.isRead,
              );
              return (
                <article
                  className={`notification-card ${isRead ? "is-read" : "is-unread"}`}
                  key={item.id}
                >
                  <div>
                    {!isRead && (
                      <span className="notification-state">
                        Unread
                      </span>
                    )}
                    <h2>
                      {item.title || item.type || "Update"}
                    </h2>
                    <p>{item.message || item.body}</p>
                    <time>
                      {item.createdAt
                        ? new Date(
                            item.createdAt,
                          ).toLocaleString("en-EG")
                        : ""}
                    </time>
                  </div>
                  {!isRead && (
                    <button
                      type="button"
                      className="btn-secondary"
                      disabled={pendingReadId === item.id}
                      onClick={() => markRead(item.id)}
                    >
                      {pendingReadId === item.id
                        ? "Marking…"
                        : "Mark read"}
                    </button>
                  )}
                </article>
              );
            })
          ) : (
            !error && (
              <div className="notifications-empty">
                You’re all caught up.
              </div>
            )
          )}
        </div>
      </main>
    </>
  );
}

class PageErrorBoundary extends Component {
  constructor(props) {
    super(props);
    this.state = { error: null };
  }
  static getDerivedStateFromError(error) {
    return { error };
  }
  render() {
    if (this.state.error) {
      return (
        <main className="details-main" role="alert">
          <section className="card">
            <h1>Something went wrong</h1>
            <p className="muted">
              {this.state.error.message ||
                "Unexpected rendering error."}
            </p>
            <button
              type="button"
              className="btn-primary"
              onClick={() => window.location.reload()}
            >
              Reload page
            </button>
          </section>
        </main>
      );
    }
    return this.props.children;
  }
}

export default function App() {
  const { signedIn } = useApp();
  const location = useLocation();
  const navigate = useNavigate();
  const pathname = location.pathname;
  const isAdminApp =
    import.meta.env.VITE_APP_MODE === "admin" ||
    (typeof window !== "undefined" &&
      window.location.port === "3001");
  const rootTarget = isAdminApp
    ? signedIn
      ? "/pages/admin/admin-dashboard.html"
      : "/pages/admin/admin-login.html"
    : "/pages/customer/index.html";

  const redirects = {
    "/": `${rootTarget}${location.search}${location.hash}`,
    "/index.html": `${rootTarget}${location.search}${location.hash}`,
    "/pages/index.html": `${rootTarget}${location.search}${location.hash}`,
    "/pages/customer/reserve.html": `/pages/customer/active-rental.html${location.search}${location.hash}`,
    "/pages/customer/stations.html": `/pages/customer/map.html${location.search}${location.hash}`,
  };

  const isAdminLoginRoute =
    pathname === "/pages/admin/admin-login.html";
  const customerMeta = ROUTE_META[pathname];
  const adminMeta = ADMIN_KINDS[pathname];
  const isCustomer = Boolean(customerMeta);
  const title = isAdminLoginRoute
    ? "Admin Sign In | PowerBank Stations"
    : customerMeta?.title ||
      adminMeta?.[1] ||
      "PowerBank Stations";
  const bodyClass = isAdminLoginRoute
    ? "auth-page"
    : customerMeta?.bodyClass ||
      (adminMeta ? "admin-page" : "details-page");

  useLayoutEffect(() => {
    if (redirects[pathname]) return;
    document.title = title;
    document.body.className = bodyClass;
  }, [pathname, title, bodyClass]);

  useEffect(() => {
    const backendFirstRoutes = new Set([
      "/pages/customer/login.html",
      "/pages/customer/register.html",
      "/pages/customer/verify.html",
      "/pages/customer/forgot-password.html",
      "/pages/customer/reset-password.html",
      "/pages/admin/admin-login.html",
    ]);
    if (backendFirstRoutes.has(pathname)) api.warmUp();
  }, [pathname]);

  function navigateInternally(event) {
    if (
      event.defaultPrevented ||
      event.button !== 0 ||
      event.metaKey ||
      event.ctrlKey ||
      event.shiftKey ||
      event.altKey
    ) {
      return;
    }
    const anchor = event.target.closest?.("a[href]");
    if (
      !anchor ||
      anchor.target === "_blank" ||
      anchor.hasAttribute("download")
    ) {
      return;
    }
    const target = new URL(
      anchor.href,
      window.location.href,
    );
    if (target.origin !== window.location.origin) return;
    if (
      !ROUTE_META[target.pathname] &&
      !ADMIN_KINDS[target.pathname] &&
      !redirects[target.pathname] &&
      target.pathname !== "/pages/admin/admin-login.html"
    ) {
      return;
    }
    if (
      target.pathname === location.pathname &&
      target.search === location.search
    ) {
      return;
    }
    event.preventDefault();
    navigate(
      `${target.pathname}${target.search}${target.hash}`,
    );
  }

  if (redirects[pathname]) {
    return <Navigate to={redirects[pathname]} replace />;
  }

  return (
    <div
      className="app-frame"
      onClickCapture={navigateInternally}
    >
      {isCustomer &&
        !isAdminApp &&
        !location.search.includes("mode=admin") && (
          <CustomerHeader pathname={pathname} />
        )}

      {isAdminLoginRoute ? (
        <PageErrorBoundary>
          <Suspense
            fallback={
              <main className="details-main" role="status">
                <div className="card">Loading sign in…</div>
              </main>
            }
          >
            <AuthPage />
          </Suspense>
        </PageErrorBoundary>
      ) : customerMeta ? (
        <Suspense
          fallback={
            <main className="details-main" role="status">
              <div className="card">Loading page…</div>
            </main>
          }
        >
          {customerMeta.render()}
        </Suspense>
      ) : adminMeta ? (
        <PageErrorBoundary>
          <Suspense
            fallback={
              <main className="details-main" role="status">
                <div className="card">Loading console…</div>
              </main>
            }
          >
            <AdminManagementPage kind={adminMeta[0]} />
          </Suspense>
        </PageErrorBoundary>
      ) : (
        <main className="details-main">
          <section className="card">
            <h1>Page not found</h1>
            <p className="muted">
              The page you requested does not exist or has
              moved.
            </p>
            <Link
              className="btn-primary"
              to="/pages/customer/index.html"
            >
              Go to Home
            </Link>
          </section>
        </main>
      )}
    </div>
  );
}
