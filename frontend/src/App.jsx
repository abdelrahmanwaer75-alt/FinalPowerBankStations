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
import { api } from "./features/api.js";
import {
  enableBrowserNotifications,
  notificationPermission,
  notifyNewItems,
  registerWorker,
} from "./features/notification/domain/browserNotifications.js";
import { useApp } from "./shared/context/AppContext.jsx";
import { useI18n } from "./shared/i18n/index.jsx";
import {
  notificationBody,
  notificationTitle,
} from "./features/notification/domain/notificationCopy.js";
import CustomerHeader from "./features/customer/presentation/components/CustomerHeader.jsx";
import { formatDateTime } from "./shared/utils/locale.js";
import { LockIcon } from "./shared/components/Icons.jsx";
import HomePage from "./features/station/presentation/pages/HomePage.jsx";
const MapPage = lazy(
  () => import("./features/station/presentation/pages/MapPage.jsx"),
);
const ActiveRentalPage = lazy(
  () => import("./features/rental/presentation/pages/ActiveRentalPage.jsx"),
);
const RoutePage = lazy(
  () => import("./features/station/presentation/pages/RoutePage.jsx"),
);
const StationDetailsPage = lazy(
  () => import("./features/station/presentation/pages/StationDetailsPage.jsx"),
);
const AuthPage = lazy(() =>
  import("./features/auth/presentation/pages/AuthPages.jsx").then((module) => ({
    default: module.AuthPage,
  })),
);
const RentalsPage = lazy(() =>
  import("./features/auth/presentation/pages/AuthPages.jsx").then((module) => ({
    default: module.RentalsPage,
  })),
);
const ForgotPasswordPage = lazy(() =>
  import("./features/auth/presentation/pages/AuthFlowPages.jsx").then((module) => ({
    default: module.ForgotPasswordPage,
  })),
);
const ResetPasswordPage = lazy(() =>
  import("./features/auth/presentation/pages/AuthFlowPages.jsx").then((module) => ({
    default: module.ResetPasswordPage,
  })),
);
const VerifyPage = lazy(() =>
  import("./features/auth/presentation/pages/AuthFlowPages.jsx").then((module) => ({
    default: module.VerifyPage,
  })),
);
const DashboardPage = lazy(() =>
  import("./features/customer/presentation/pages/CustomerAccountPages.jsx").then((module) => ({
    default: module.DashboardPage,
  })),
);
const ProfilePage = lazy(() =>
  import("./features/customer/presentation/pages/CustomerAccountPages.jsx").then((module) => ({
    default: module.ProfilePage,
  })),
);
const ReturnPage = lazy(() =>
  import("./features/returnflow/presentation/pages/ReturnActionPages.jsx").then((module) => ({
    default: module.ReturnPage,
  })),
);
const ReturnPhotosPage = lazy(() =>
  import("./features/returnflow/presentation/pages/ReturnActionPages.jsx").then((module) => ({
    default: module.ReturnPhotosPage,
  })),
);
const ReturnConfirmationPage = lazy(() =>
  import("./features/returnflow/presentation/pages/ReturnPages.jsx").then((module) => ({
    default: module.ReturnConfirmationPage,
  })),
);
const ReturnInspectionPage = lazy(() =>
  import("./features/returnflow/presentation/pages/ReturnPages.jsx").then((module) => ({
    default: module.ReturnInspectionPage,
  })),
);
import "./shared/styles/details.css";

const ReceiptPage = lazy(() =>
  import("./features/rental/presentation/pages/ReceiptPage.jsx"),
);


const ScanPage = lazy(() =>
  import("./features/station/presentation/pages/ScanPage.jsx"),
);

const ReportCrackPage = lazy(() =>
  import("./features/returnflow/presentation/pages/ReportCrackPage.jsx"),
);

const CrackDemoPage = lazy(() =>
  import("./features/returnflow/presentation/pages/CrackDemoPage.jsx"),
);

const AdminManagementPage = lazy(
  () => import("./features/admin/presentation/pages/AdminManagementPages.jsx"),
);

const ROUTE_META = {
  "/": {
    title: "PowerBank Stations | More Power, More Freedom",
    bodyClass: "home-page customer-shell-active",
    render: () => <HomePage />,
  },
  "/map": {
    title: "Stations Map | PowerBank Stations",
    bodyClass: "map-page customer-shell-active",
    render: () => <MapPage />,
  },
  "/login": {
    title: "Sign in | PowerBank Stations",
    bodyClass: "auth-page customer-shell-active",
    render: () => <AuthPage register={false} />,
  },
  "/register": {
    title: "Create account | PowerBank Stations",
    bodyClass: "auth-page customer-shell-active",
    render: () => <AuthPage register />,
  },
  "/verify": {
    title: "Verify account | PowerBank Stations",
    bodyClass: "auth-page customer-shell-active",
    render: () => <VerifyPage />,
  },
  "/forgot-password": {
    title: "Reset your password | PowerBank Stations",
    bodyClass: "auth-page customer-shell-active",
    render: () => <ForgotPasswordPage />,
  },
  "/reset-password": {
    title: "Choose a new password | PowerBank Stations",
    bodyClass: "auth-page customer-shell-active",
    render: () => <ResetPasswordPage />,
  },
  "/dashboard": {
    title: "Your dashboard | PowerBank Stations",
    bodyClass: "details-page customer-shell-active",
    render: () => <DashboardPage />,
  },
  "/profile": {
    title: "Profile and settings | PowerBank Stations",
    bodyClass: "details-page customer-shell-active",
    render: () => <ProfilePage />,
  },
  "/rentals": {
    title: "Rental history | PowerBank Stations",
    bodyClass:
      "details-page history-page customer-shell-active",
    render: () => <RentalsPage />,
  },
  "/active-rental": {
    title: "Active rental | PowerBank Stations",
    bodyClass: "details-page customer-shell-active",
    render: () => <ActiveRentalPage />,
  },
  "/station": {
    title: "Station details | PowerBank Stations",
    bodyClass: "details-page customer-shell-active",
    render: () => <StationDetailsPage />,
  },
  "/route": {
    title: "Route to station | PowerBank Stations",
    bodyClass: "details-page customer-shell-active",
    render: () => <RoutePage />,
  },
  "/return": {
    title: "Return PowerBank | PowerBank Stations",
    bodyClass: "details-page customer-shell-active",
    render: () => <ReturnPage />,
  },
  "/return-photos": {
    title: "Return photos | PowerBank Stations",
    bodyClass: "details-page customer-shell-active",
    render: () => <ReturnPhotosPage />,
  },
  "/return-inspection": {
    title: "Return inspection | PowerBank Stations",
    bodyClass: "details-page customer-shell-active",
    render: () => <ReturnInspectionPage />,
  },
  "/return-confirmation": {
    title: "Return complete | PowerBank Stations",
    bodyClass: "details-page customer-shell-active",
    render: () => <ReturnConfirmationPage />,
  },
  "/notifications": {
    title: "Notifications | PowerBank Stations",
    bodyClass: "details-page customer-shell-active",
    render: () => <NotificationsPage />,
  },
  "/receipt": {
    title: "Rental receipt | PowerBank Stations",
    bodyClass: "details-page customer-shell-active",
    render: () => <ReceiptPage />,
  },
  "/report-crack": {
    title: "Report a damaged PowerBank | PowerBank Stations",
    bodyClass: "details-page customer-shell-active",
    render: () => <ReportCrackPage />,
  },
  "/scan": {
    title: "Scan a PowerBank | PowerBank Stations",
    bodyClass: "details-page customer-shell-active",
    render: () => <ScanPage />,
  },
  "/crack-demo": {
    title: "PowerBank image inspection demo | PowerBank Stations",
    bodyClass: "details-page customer-shell-active",
    render: () => <CrackDemoPage />,
  },
};

const ADMIN_KINDS = {
  "/admin": [
    "admin",
    "Station management | PowerBank Stations",
  ],
  "/admin/dashboard": [
    "admin-dashboard",
    "Staff dashboard | PowerBank Stations",
  ],
  "/admin/returns": [
    "admin-returns",
    "Returns review | PowerBank Stations",
  ],
  "/admin/customers": [
    "admin-customers",
    "Customers | PowerBank Stations",
  ],
  "/admin/wallet": [
    "admin-wallet",
    "Wallet | PowerBank Stations",
  ],
  "/admin/users": [
    "admin-users",
    "Users & access | PowerBank Stations",
  ],
  "/admin/audit": [
    "admin-audit",
    "Audit log | PowerBank Stations",
  ],
  "/admin/maintenance": [
    "admin-maintenance",
    "Maintenance | PowerBank Stations",
  ],
  "/admin/qr": [
    "admin-qr",
    "QR labels | PowerBank Stations",
  ],
  "/admin/reports": [
    "admin-reports",
    "Reports | PowerBank Stations",
  ],
  "/admin/settings": [
    "admin-settings",
    "Settings | PowerBank Stations",
  ],
  "/admin/map": [
    "admin-map",
    "Stations Map | PowerBank Stations",
  ],
  "/admin/profile": [
    "admin-profile",
    "Admin Profile | PowerBank Stations",
  ],
};

function NotificationsPage() {
  const { t, lang } = useI18n();
  const { signedIn, setUnreadCount } = useApp();
  const [permission, setPermission] = useState(
    notificationPermission(),
  );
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
        notifyNewItems(rows);
      })
      .catch((e) => active && setError(e.message))
      .finally(() => active && setLoading(false));

    // Rental reminders arrive while the page is open; refresh them quietly.
    const timer = window.setInterval(() => {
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
          notifyNewItems(rows);
        })
        .catch(() => {});
    }, 60000);

    return () => {
      active = false;
      window.clearInterval(timer);
    };
  }, [signedIn, setUnreadCount]);

  useEffect(() => {
    if (signedIn) registerWorker();
  }, [signedIn]);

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
            <h1>{t("Sign in to view notifications")}</h1>
            <p>{t("Reservation updates, waitlist alerts, and return notices appear here after you sign in.")}</p>
            <Link
              className="login-required-button"
              to="/login?next=%2Fpages%2Fcustomer%2Fnotifications.html"
            >{t("Sign in")}</Link>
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
      <a className="skip-link" href="#main-content">{t("Skip to main content")}</a>

      <main id="main-content" className="details-main">
        <section className="card notifications-head">
          <div>
            <h1>{t("Notifications")}</h1>
            <p className="muted-lg">{t("Updates about your reservations, rentals, and returns.")}</p>
          </div>
          <button
            type="button"
            className="btn-secondary"
            onClick={readAll}
            disabled={markingAll || !hasUnread}
          >
            {markingAll ? t("Marking…") : t("Mark all as read")}
          </button>
        </section>

        <section className="card notification-permission">
          <div>
            <h2>{t("Phone notifications")}</h2>
            <p className="muted">
              {permission === "granted"
                ? t("This device shows a notification when a rental is about to end or a return is reviewed.")
                : permission === "denied"
                  ? t("Notifications are blocked for this site. Allow them in your browser settings to get rental alerts.")
                  : permission === "unsupported"
                    ? t("This browser cannot show notifications. Open the site in Safari on iPhone or Chrome on Android.")
                    : t("Turn on notifications to get an alert before your rental time ends and when a return is reviewed.")}
            </p>
          </div>
          {permission === "default" ? (
            <button
              type="button"
              className="btn-primary"
              onClick={async () => {
                const result = await enableBrowserNotifications();
                setPermission(result);
              }}
            >
              {t("Enable notifications")}
            </button>
          ) : null}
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
            >{t("Loading notifications…")}</div>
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
                      <span className="notification-state">{t("Unread")}</span>
                    )}
                    <h2>
                      {notificationTitle(
                        item.title || item.type || t("Update"),
                        lang,
                      )}
                    </h2>
                    <p>
                      {notificationBody(
                        item.message || item.body,
                        lang,
                      )}
                    </p>
                    <time>
                      {item.createdAt ? formatDateTime(item.createdAt) : ""}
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
                        ? t("Marking…")
                        : t("Mark read")}
                    </button>
                  )}
                </article>
              );
            })
          ) : (
            !error && (
              <div className="notifications-empty">{t("You’re all caught up.")}</div>
            )
          )}
        </div>
      </main>
    </>
  );
}

function ErrorPanel({ error }) {
  const { t } = useI18n();
  return (
    <main className="details-main" role="alert">
      <section className="card">
        <h1>{t("Something went wrong")}</h1>
        <p className="muted">
          {error.message || t("Unexpected rendering error.")}
        </p>
        <button
          type="button"
          className="btn-primary"
          onClick={() => window.location.reload()}
        >
          {t("Reload page")}
        </button>
      </section>
    </main>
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
      return <ErrorPanel error={this.state.error} />;
    }
    return this.props.children;
  }
}

export default function App() {
  const { t } = useI18n();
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
      ? "/admin/dashboard"
      : "/admin/login"
    : "/";

  // Every address the site has published before, and where it lands now.
  // Old links, bookmarks, QR labels and emails keep working through this table.
  const LEGACY_PATHS = {
    "/index.html": rootTarget,
    "/pages/index.html": rootTarget,
    "/pages/customer/index.html": "/",
    "/pages/customer/home.html": "/",
    "/pages/customer/map.html": "/map",
    "/pages/customer/stations.html": "/map",
    "/pages/customer/login.html": "/login",
    "/pages/customer/register.html": "/register",
    "/pages/customer/verify.html": "/verify",
    "/pages/customer/forgot-password.html": "/forgot-password",
    "/pages/customer/reset-password.html": "/reset-password",
    "/pages/customer/dashboard.html": "/dashboard",
    "/pages/customer/profile.html": "/profile",
    "/pages/customer/rentals.html": "/rentals",
    "/pages/customer/active-rental.html": "/active-rental",
    "/pages/customer/reserve.html": "/active-rental",
    "/pages/customer/station-details.html": "/station",
    "/pages/customer/route.html": "/route",
    "/pages/customer/return.html": "/return",
    "/pages/customer/return-photos.html": "/return-photos",
    "/pages/customer/return-inspection.html":
      "/return-inspection",
    "/pages/customer/return-confirmation.html":
      "/return-confirmation",
    "/pages/customer/notifications.html": "/notifications",
    "/pages/customer/receipt.html": "/receipt",
    "/pages/customer/report-crack.html": "/report-crack",
    "/pages/customer/scan.html": "/scan",
    "/pages/admin/admin-login.html": "/admin/login",
    "/pages/admin/admin.html": "/admin",
    "/pages/admin/admin-dashboard.html": "/admin/dashboard",
    "/pages/admin/admin-map.html": "/admin/map",
    "/pages/admin/admin-qr.html": "/admin/qr",
    "/pages/admin/admin-maintenance.html":
      "/admin/maintenance",
    "/pages/admin/admin-returns.html": "/admin/returns",
    "/pages/admin/admin-users.html": "/admin/users",
    "/pages/admin/admin-wallet.html": "/admin/wallet",
    "/pages/admin/admin-customers.html": "/admin/customers",
    "/pages/admin/admin-audit.html": "/admin/audit",
    "/pages/admin/admin-reports.html": "/admin/reports",
    "/pages/admin/admin-settings.html": "/admin/settings",
    "/pages/admin/admin-profile.html": "/admin/profile",
  };

  const redirects = Object.fromEntries(
    Object.entries(LEGACY_PATHS).map(([from, to]) => [
      from,
      `${to}${location.search}${location.hash}`,
    ]),
  );
  // The admin build has no home page of its own: its root belongs to the console.
  if (isAdminApp) {
    redirects["/"] = `${rootTarget}${location.search}${location.hash}`;
  }

  const isAdminLoginRoute =
    pathname === "/admin/login";
  const customerMeta = ROUTE_META[pathname];
  const adminMeta = ADMIN_KINDS[pathname];
  const isCustomer = Boolean(customerMeta);
  const title = t(
    isAdminLoginRoute
      ? "Admin Sign In | PowerBank Stations"
      : customerMeta?.title ||
        adminMeta?.[1] ||
        "PowerBank Stations",
  );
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
      "/login",
      "/register",
      "/verify",
      "/forgot-password",
      "/reset-password",
      "/admin/login",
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
      target.pathname !== "/admin/login"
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
                <div className="card">{t("Loading sign in…")}</div>
              </main>
            }
          >
            <AuthPage />
          </Suspense>
        </PageErrorBoundary>
      ) : customerMeta ? (
        <PageErrorBoundary>
          <Suspense
            fallback={
              <main className="details-main" role="status">
                <div className="card">{t("Loading page…")}</div>
              </main>
            }
          >
            {customerMeta.render()}
          </Suspense>
        </PageErrorBoundary>
      ) : adminMeta ? (
        <PageErrorBoundary>
          <Suspense
            fallback={
              <main className="details-main" role="status">
                <div className="card">{t("Loading console…")}</div>
              </main>
            }
          >
            <AdminManagementPage kind={adminMeta[0]} />
          </Suspense>
        </PageErrorBoundary>
      ) : (
        <main className="details-main">
          <section className="card">
            <h1>{t("Page not found")}</h1>
            <p className="muted">{t("The page you requested does not exist or has moved.")}</p>
            <Link
              className="btn-primary"
              to="/"
            >{t("Go to Home")}</Link>
          </section>
        </main>
      )}
    </div>
  );
}
