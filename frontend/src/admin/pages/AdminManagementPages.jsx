import {
  lazy,
  Suspense,
  useCallback,
  useEffect,
  useMemo,
  useRef,
  useState,
} from "react";
import QRCode from "qrcode";
import { Link, useNavigate } from "react-router-dom";
import "../styles/admin-shell.css";
import "../styles/admin-management.css";
import { api } from "../../shared/services/api.js";
import { stationLanguages, stationText } from "../../shared/utils/station.js";
import { topUpMethodLabel } from "../../shared/utils/topUpMethod.js";
import { useI18n } from "../../shared/i18n/index.jsx";
import {
  actionLabel,
  detailsLabel,
  entityLabel,
  resultLabel,
} from "../auditLabels.js";
import TargetPicker from "../components/TargetPicker.jsx";
import { useApp } from "../../shared/context/AppContext.jsx";
import Modal from "../../shared/components/Modal.jsx";
import ConfirmDialog from "../../shared/components/ConfirmDialog.jsx";
import {
  BoltIcon,
  CloseIcon,
  ImageIcon,
  LockIcon,
  LogOutIcon,
  MenuIcon,
  MoonIcon,
  SunIcon,
} from "../../shared/components/Icons.jsx";
import { currencyLocale, currentLang, formatDateTime } from "../../shared/utils/locale.js";

const adminHref = (slug) =>
  slug === "admin"
    ? "/admin"
    : `/admin/${slug.replace(/^admin-/, "")}`;

const StationPickerMap = lazy(
  () => import("../components/StationPickerMap.jsx"),
);
const AdminNetworkMap = lazy(
  () => import("../components/AdminNetworkMap.jsx"),
);

const navLinks = (t) => [
  { slug: "admin-dashboard", label: t("Dashboard") },
  { group: t("Operations") },
  { slug: "admin", label: t("Stations") },
  { slug: "admin-map", label: t("Stations map") },
  { slug: "admin-inventory", label: t("Inventory") },
  { slug: "admin-qr", label: t("QR labels") },
  { slug: "admin-maintenance", label: t("Maintenance") },
  { group: t("Bookings") },
  { slug: "admin-returns", label: t("Returns") },
  { group: t("Business") },
  { slug: "admin-pricing", label: t("Pricing") },
  { slug: "admin-users", label: t("Users & access") },
  { slug: "admin-wallet", label: t("Wallet") },
  { slug: "admin-customers", label: t("Customers") },
  { group: t("System") },
  { slug: "admin-audit", label: t("Audit log") },
  { slug: "admin-reports", label: t("Reports") },
  { slug: "admin-settings", label: t("Settings") },
];

const money = (value) =>
  new Intl.NumberFormat(currencyLocale(), {
    style: "currency",
    currency: "EGP",
    maximumFractionDigits: 2,
  }).format(Number(value || 0));

/** The day without the clock, for columns that only need the date. */
const dayOnly = (value) =>
  new Intl.DateTimeFormat(currencyLocale(), {
    year: "numeric",
    month: "short",
    day: "numeric",
  }).format(new Date(value));

/** Account states in words rather than database values. */
const statusLabel = (value, t) => {
  switch (value) {
    case "ACTIVE":
      return t("Active");
    case "PENDING_VERIFICATION":
      return t("Waiting for the code");
    case "SUSPENDED":
      return t("Suspended");
    case "DISABLED":
      return t("Disabled");
    default:
      return value || "—";
  }
};

const date = (value) =>
  value ? formatDateTime(value) : "—";

/** Full-screen view for a protected photo; click anywhere to close. */
function PhotoLightbox({ item, onClose }) {
  if (!item) return null;
  return (
    <div
      className="photo-lightbox"
      role="dialog"
      aria-modal="true"
      aria-label={item.name}
      onClick={onClose}
    >
      <img src={item.url} alt={item.name} />
      <button
        type="button"
        className="photo-lightbox-close"
        onClick={onClose}
        aria-label="Close"
      >
        ×
      </button>
    </div>
  );
}

const rowsOf = (value) =>
  Array.isArray(value)
    ? value
    : value?.content || value?.items || [];

function Shell({ kind, children }) {
  const { t, lang, toggleLang } = useI18n();
  const links = navLinks(t);
  const navigate = useNavigate();
  const { signedIn, logout } = useApp();
  const [mobileNavOpen, setMobileNavOpen] = useState(false);

  // Lock the page behind the drawer: it should not scroll, and without the
  // scrollbar strip the panel sits flush against the screen edge.
  useEffect(() => {
    if (!mobileNavOpen) return undefined;
    const previous = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    return () => {
      document.body.style.overflow = previous;
    };
  }, [mobileNavOpen]);

  async function handleLogout() {
    await logout();
    navigate("/admin/login");
  }

  if (!signedIn) {
    return (
      <main id="main-content" className="admin-content">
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
          <h1>{t("Staff sign in required")}</h1>
          <p>{t("Sign in with an assigned staff account to access the PowerBank Stations operations console.")}</p>
          <Link
            className="login-required-button"
            to={`/admin/login?next=${encodeURIComponent(window.location.pathname + window.location.search)}`}
          >{t("Sign in as staff")}</Link>
        </section>
      </main>
    );
  }

  return (
    <div className="admin-layout">
      <a className="skip-link" href="#main-content">{t("Skip to main content")}</a>

      <header className="admin-topbar">
        <Link
          className="admin-brand admin-brand-topbar"
          to="/admin/dashboard"
        >
          <span className="bolt" aria-hidden="true">
            <BoltIcon size={18} />
          </span>
          <span>
            {t("PowerBank Stations")}
            <small>NETWORK OS</small>
          </span>
        </Link>

        <nav className="admin-topnav" aria-label={t("Administration")}>
          {links
            .filter((item) => !item.group)
            .map((item) => (
              <Link
                key={item.slug}
                className={item.slug === kind ? "active" : ""}
                to={adminHref(item.slug)}
                aria-current={item.slug === kind ? "page" : undefined}
              >
                {item.label}
              </Link>
            ))}
        </nav>

        <div className="admin-topbar-actions">
          <button
            type="button"
            className="admin-topbar-action"
            aria-label={
              lang === "ar"
                ? t("Switch to English")
                : t("Switch to Arabic")
            }
            lang={lang === "ar" ? "en" : "ar"}
            onClick={toggleLang}
          >
            {lang === "ar" ? "EN" : "ع"}
          </button>
          <Link
            className="admin-topbar-action"
            to="/admin/profile"
          >
            {t("My profile")}
          </Link>
          <button
            type="button"
            className="admin-topbar-action"
            onClick={handleLogout}
          >
            {t("Sign out")}
          </button>
        </div>

        <button
          type="button"
          className="admin-menu-toggle"
          aria-label={
            mobileNavOpen
              ? t("Close administration menu")
              : t("Open administration menu")
          }
          aria-expanded={mobileNavOpen}
          aria-controls="admin-navigation"
          onClick={() => setMobileNavOpen((open) => !open)}
        >
          <MenuIcon size={20} />
        </button>
      </header>

      <aside className={`admin-sidebar${mobileNavOpen ? " is-open" : ""}`}>
        <Link
          className="admin-brand"
          to="/admin/dashboard"
        >
          <span className="bolt" aria-hidden="true">
            <BoltIcon size={18} />
          </span>
          <span>{t("PowerBank Stations")}<small>NETWORK OS</small>
          </span>
        </Link>

        <nav id="admin-navigation" className={mobileNavOpen ? "is-open" : ""} aria-label={t("Administration")}>
          <div className="admin-drawer-head">
            <span>{t("Administration")}</span>
            <button
              type="button"
              className="admin-drawer-close"
              aria-label={t("Close administration menu")}
              onClick={() => setMobileNavOpen(false)}
            >
              <CloseIcon size={18} />
            </button>
          </div>
          {links.map((item) =>
            item.group ? (
              <span className="nav-group" key={item.group}>
                {item.group}
              </span>
            ) : (
              <Link
                className={
                  item.slug === kind ? "active" : ""
                }
                to={adminHref(item.slug)}
                aria-current={
                  item.slug === kind ? "page" : undefined
                }
                onClick={() => setMobileNavOpen(false)}
                key={item.slug}
              >
                {item.label}
              </Link>
            ),
          )}
          {/* On a phone the nav itself is the drawer, so the same three actions
              live inside it, designed like the customer drawer footer. */}
          <div className="admin-drawer-footer">
            <button
              type="button"
              className="admin-drawer-action"
              aria-label={
                lang === "ar"
                  ? t("Switch to English")
                  : t("Switch to Arabic")
              }
              lang={lang === "ar" ? "en" : "ar"}
              onClick={toggleLang}
            >
              <span aria-hidden="true">{lang === "ar" ? "EN" : "ع"}</span>
              <span>{lang === "ar" ? "English" : "العربية"}</span>
            </button>
            <Link
              className="admin-drawer-action"
              to="/admin/profile"
              onClick={() => setMobileNavOpen(false)}
            >
              <span>{t("My profile")}</span>
            </Link>
            <button
              type="button"
              className="admin-drawer-action"
              onClick={handleLogout}
            >
              <span>{t("Sign out")}</span>
            </button>
          </div>
        </nav>

        <div className="admin-sidebar-footer">
          <button
            type="button"
            className="admin-sidebar-action"
            aria-label={
              lang === "ar"
                ? t("Switch to English")
                : t("Switch to Arabic")
            }
            lang={lang === "ar" ? "en" : "ar"}
            onClick={toggleLang}
          >
            <span aria-hidden="true">{lang === "ar" ? "EN" : "ع"}</span>
            <span>{lang === "ar" ? "English" : "العربية"}</span>
          </button>
          <Link
            className="admin-sidebar-action"
            to="/admin/profile"
          >{t("My profile")}</Link>
          <button
            type="button"
            className="admin-sidebar-action"
            onClick={handleLogout}
          >{t("Sign out")}</button>
        </div>
      </aside>

      {mobileNavOpen && (
        <button
          type="button"
          className="admin-nav-backdrop"
          aria-label={t("Close administration menu")}
          onClick={() => setMobileNavOpen(false)}
        />
      )}

      <div className="admin-main">{children}</div>
    </div>
  );
}

function PageTitle({
  eyebrow,
  title,
  description,
  actions,
}) {
  return (
    <section className="admin-title">
      <div>
        <span className="admin-kicker">{eyebrow}</span>
        <h1>{title}</h1>
        {description && <p>{description}</p>}
      </div>
      {actions}
    </section>
  );
}

function Card({ title, children, className = "" }) {
  return (
    <section className={`admin-card ${className}`.trim()}>
      <h2>{title}</h2>
      {children}
    </section>
  );
}

function Notice({
  children,
  type = "info",
  error = false,
}) {
  const tone = error ? "error" : type;
  return (
    <p
      className={`admin-notice ${tone === "error" ? "error" : tone === "success" ? "success" : ""}`}
      role={tone === "error" ? "alert" : "status"}
    >
      {children}
    </p>
  );
}

function Table({ columns, rows }) {
  const { t } = useI18n();
  if (!rows.length)
    return <Notice>{t("No records found.")}</Notice>;
  return (
    <div className="admin-table-wrap">
      <table className="admin-data-table">
        <thead>
          <tr>
            {columns.map((c) => (
              <th key={c.key}>{c.label}</th>
            ))}
          </tr>
        </thead>
        <tbody>
          {rows.map((row, i) => (
            <tr key={row.id ?? i}>
              {columns.map((c) => (
                <td key={c.key}>
                  <span className="admin-table-label" aria-hidden="true">
                    {c.label}
                  </span>
                  <div className="admin-table-value">
                    {c.render
                      ? c.render(row, i)
                      : c.key === "status"
                        ? t(String(row[c.key] ?? "—"))
                        : String(row[c.key] ?? "—")}
                  </div>
                </td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

function useAdminData(loader, deps = []) {
  const { signedIn } = useApp();
  const requestVersion = useRef(0);
  const [state, setState] = useState({
    data: null,
    loading: true,
    error: "",
    forbidden: false,
  });

  const refresh = useCallback(async () => {
    if (!signedIn) {
      setState({
        data: null,
        loading: false,
        error: "",
        forbidden: false,
      });
      return;
    }
    const requestId = ++requestVersion.current;
    setState((s) => ({
      ...s,
      loading: true,
      error: "",
      forbidden: false,
    }));
    try {
      const data = await loader();
      if (requestId === requestVersion.current) {
        setState({
          data,
          loading: false,
          error: "",
          forbidden: false,
        });
      }
    } catch (e) {
      if (requestId === requestVersion.current) {
        setState({
          data: null,
          loading: false,
          error: e.message,
          forbidden:
            e.status === 403 || e.code === "NOT_AUTHORIZED",
        });
      }
    }
  }, [signedIn, ...deps]);

  useEffect(() => {
    refresh();
    return () => {
      requestVersion.current += 1;
    };
  }, [refresh]);

  return { ...state, refresh };
}

function ForbiddenNotice() {
  const { t } = useI18n();
  return (
    <Card title={t("Staff access required")}>
      <Notice error>{t("Your signed-in account does not have staff permissions for this page.")}</Notice>
      <div className="admin-row-actions">
        <Link
          className="admin-btn"
          to="/admin/login"
        >{t("Switch to staff account")}</Link>
      </div>
    </Card>
  );
}

function AuditPage() {
  const { t } = useI18n();
  const [filters, setFilters] = useState({
    page: 0,
    size: 25,
    actor: "",
    action: "",
    entityType: "",
  });
  const [query, setQuery] = useState(filters);
  const { data, loading, error, forbidden } = useAdminData(
    () => api.admin.audit(query),
    [query],
  );
  const rows = rowsOf(data);
  const totalPages = Number(data?.totalPages || 1);
  const currentPage = Number(query.page || 0);

  return (
    <Shell kind="admin-audit">
      <main id="main-content" className="admin-content">
        <PageTitle
          eyebrow={t("System history")}
          title={t("Audit log")}
          description={t("Review administrative changes and service activity.")}
        />
        {forbidden ? (
          <ForbiddenNotice />
        ) : (
          <>
            <Card title={t("Filter activity")}>
              <form
                className="admin-filter"
                onSubmit={(e) => {
                  e.preventDefault();
                  setQuery({ ...filters, page: 0 });
                }}
              >
                {[
                  { key: "actor", label: t("Actor name") },
                  { key: "action", label: t("Action") },
                  {
                    key: "entityType",
                    label: t("Record type"),
                  },
                ].map((f) => (
                  <label key={f.key}>
                    {f.label}
                    <input
                      value={filters[f.key]}
                      onChange={(e) =>
                        setFilters({
                          ...filters,
                          [f.key]: e.target.value,
                        })
                      }
                    />
                  </label>
                ))}
                <button type="submit">{t("Apply filters")}</button>
              </form>
            </Card>
            <Card title={t("Recent activity")}>
              {loading ? (
                <Notice>{t("Loading audit entries…")}</Notice>
              ) : error ? (
                <Notice error>{error}</Notice>
              ) : (
                <Table
                  rows={rows}
                  columns={[
                    {
                      key: "createdAt",
                      label: t("Date"),
                      render: (r) => date(r.createdAt),
                    },
                    {
                      key: "actorName",
                      label: t("Staff member"),
                    },
                    {
                      key: "action",
                      label: t("Action"),
                      render: (r) => t(actionLabel(r.action)),
                    },
                    {
                      key: "entityType",
                      label: t("Record"),
                      render: (r) => t(entityLabel(r.entityType)),
                    },
                    { key: "entityId", label: t("Reference") },
                    {
                      key: "result",
                      label: t("Result"),
                      render: (r) => t(resultLabel(r.result)),
                    },
                    {
                      key: "details",
                      label: t("Details"),
                      render: (r) => detailsLabel(r.details, t),
                    },
                  ]}
                />
              )}
              <div className="admin-pagination">
                <p className="admin-muted">
                  {t("{count} entries · Page {page} of {pages}", {
                    count: data?.totalElements ?? rows.length,
                    page: currentPage + 1,
                    pages: Math.max(1, totalPages),
                  })}
                </p>
                <div className="admin-row-actions">
                  <button
                    type="button"
                    className="secondary"
                    disabled={loading || currentPage <= 0}
                    onClick={() =>
                      setQuery((q) => ({
                        ...q,
                        page: Math.max(0, q.page - 1),
                      }))
                    }
                  >{t("Previous")}</button>
                  <button
                    type="button"
                    className="secondary"
                    disabled={
                      loading ||
                      currentPage + 1 >= totalPages
                    }
                    onClick={() =>
                      setQuery((q) => ({
                        ...q,
                        page: q.page + 1,
                      }))
                    }
                  >{t("Next")}</button>
                </div>
              </div>
            </Card>
          </>
        )}
      </main>
    </Shell>
  );
}

function MaintenancePage() {
  const { t } = useI18n();
  const { signedIn } = useApp();
  const [filters, setFilters] = useState({
    status: "",
    query: "",
    page: 0,
    size: 50,
  });
  const { data, loading, error, forbidden, refresh } =
    useAdminData(
      () => api.admin.maintenance(filters),
      [filters],
    );
  const [assets, setAssets] = useState({
    stations: [],
    banks: [],
  });
  const [notice, setNotice] = useState(null);
  const [saving, setSaving] = useState(false);
  const [promptTarget, setPromptTarget] = useState(null);
  const [target, setTarget] = useState("");
  const [photoModal, setPhotoModal] = useState({
    open: false,
    row: null,
    items: [],
    loading: false,
    error: "",
  });
  const [zoom, setZoom] = useState(null);

  useEffect(() => {
    if (!signedIn) return;
    Promise.all([
      api.admin.stations(),
      api.admin.powerBanks(),
    ])
      .then(([stations, banks]) =>
        setAssets({
          stations: rowsOf(stations),
          banks: rowsOf(banks),
        }),
      )
      .catch((e) =>
        setNotice({ type: "error", text: e.message }),
      );
  }, [signedIn]);

  async function create(e) {
    e.preventDefault();
    const form = e.currentTarget;
    const fd = new FormData(form);
    if (!target) {
      setNotice({
        type: "error",
        text: t("Select a station or PowerBank."),
      });
      return;
    }
    setSaving(true);
    setNotice(null);
    try {
      await api.admin.createMaintenance({
        stationId: target.startsWith("station:")
          ? Number(target.slice(8))
          : null,
        powerBankId: target.startsWith("bank:")
          ? Number(target.slice(5))
          : null,
        issueDescription: fd.get("issueDescription"),
        priority: fd.get("priority"),
        note: fd.get("note"),
      });
      form.reset();
      setTarget("");
      setNotice({
        type: "success",
        text: t("Maintenance request created."),
      });
      refresh();
    } catch (err) {
      setNotice({ type: "error", text: err.message });
    } finally {
      setSaving(false);
    }
  }

  async function submitTransition(note) {
    if (!promptTarget) return;
    setSaving(true);
    setNotice(null);
    try {
      await api.admin.updateMaintenance(
        promptTarget.row.id,
        {
          status: promptTarget.status,
          note: note || "",
        },
      );
      setPromptTarget(null);
      setNotice({
        type: "success",
        text: t("Maintenance status updated."),
      });
      refresh();
    } catch (err) {
      setNotice({ type: "error", text: err.message });
    } finally {
      setSaving(false);
    }
  }

  useEffect(
    () => () => {
      photoModal.items.forEach((item) => URL.revokeObjectURL(item.url));
    },
    [photoModal.items],
  );

  async function openPhotos(row) {
    setPhotoModal({ open: true, row, items: [], loading: true, error: "" });
    try {
      const list = await api.admin.maintenanceImages(row.id);
      const images = Array.isArray(list) ? list : [];
      const loaded = await Promise.all(
        images.map(async (img) => {
          const blob = await api.admin.maintenanceImageBlob(row.id, img.id);
          return {
            id: img.id,
            name: img.originalName || `Photo #${img.id}`,
            url: URL.createObjectURL(blob),
          };
        }),
      );
      setPhotoModal((prev) => ({ ...prev, items: loaded, loading: false }));
    } catch (err) {
      setPhotoModal((prev) => ({ ...prev, loading: false, error: err.message }));
    }
  }

  function closePhotos() {
    photoModal.items.forEach((item) => URL.revokeObjectURL(item.url));
    setPhotoModal({ open: false, row: null, items: [], loading: false, error: "" });
  }

  const rows = rowsOf(data);

  return (
    <Shell kind="admin-maintenance">
      <main id="main-content" className="admin-content">
        <PageTitle
          eyebrow={t("Operations")}
          title={t("Maintenance")}
          description={t("Track station and PowerBank repair work.")}
        />
        {forbidden ? (
          <ForbiddenNotice />
        ) : (
          <>
            <Card title={t("Create maintenance request")}>
              <form
                className="admin-form-grid"
                onSubmit={create}
              >
                <div className="wide admin-form-field">
                  <span>{t("Station or PowerBank")}</span>
                  <TargetPicker
                    stations={assets.stations}
                    banks={assets.banks}
                    value={target}
                    onChange={setTarget}
                  />
                </div>
                <label>{t("Priority")}<select
                    name="priority"
                    defaultValue="MEDIUM"
                  >
                    <option value="LOW">{t("Low")}</option>
                    <option value="MEDIUM">{t("Medium")}</option>
                    <option value="HIGH">{t("High")}</option>
                  </select>
                </label>
                <label className="wide">{t("Issue description")}<textarea
                    name="issueDescription"
                    maxLength={4000}
                    required
                    rows={3}
                  />
                </label>
                <label className="wide">{t("Initial note")}<textarea
                    name="note"
                    maxLength={2000}
                    rows={2}
                  />
                </label>
                <button type="submit" disabled={saving}>
                  {saving ? t("Saving…") : t("Create request")}
                </button>
              </form>
            </Card>

            <Card title={t("Maintenance queue")}>
              <form
                className="admin-filter"
                style={{ marginBottom: "14px" }}
                onSubmit={(e) => {
                  e.preventDefault();
                  const fd = new FormData(e.currentTarget);
                  setFilters({
                    status: fd.get("status"),
                    query: fd.get("query"),
                    page: 0,
                    size: 50,
                  });
                }}
              >
                <label>{t("Status")}<select name="status" defaultValue="">
                    <option value="">{t("All statuses")}</option>
                    {[
                      "OPEN",
                      "ASSIGNED",
                      "IN_PROGRESS",
                      "COMPLETED",
                      "CANCELLED",
                    ].map((v) => (
                      <option key={v} value={v}>
                        {t(v)}
                      </option>
                    ))}
                  </select>
                </label>
                <label>{t("Search")}<input
                    name="query"
                    placeholder={t("Reference, issue or asset…")}
                  />
                </label>
                <button type="submit">{t("Filter")}</button>
              </form>

              {notice && (
                <Notice type={notice.type}>
                  {notice.text}
                </Notice>
              )}

              {loading ? (
                <Notice>{t("Loading requests…")}</Notice>
              ) : error ? (
                <Notice error>{error}</Notice>
              ) : (
                <Table
                  rows={rows}
                  columns={[
                    {
                      key: "reference",
                      label: t("Reference"),
                    },
                    {
                      key: "target",
                      label: t("Target"),
                      render: (r) =>
                        r.stationName ||
                        r.powerBankSerial ||
                        "—",
                    },
                    {
                      key: "issueDescription",
                      label: t("Issue"),
                    },
                    { key: "priority", label: t("Priority") },
                    { key: "status", label: t("Status") },
                    {
                      key: "assigneeName",
                      label: t("Assigned to"),
                    },
                    {
                      key: "createdAt",
                      label: t("Created"),
                      render: (r) => date(r.createdAt),
                    },
                    {
                      key: "actions",
                      label: t("Update"),
                      render: (r) => (
                        <span className="admin-row-actions">
                          <button
                            type="button"
                            className="secondary"
                            onClick={() => openPhotos(r)}
                          >
                            {t("Complaint photos")}
                          </button>
                          {r.status !== "COMPLETED" &&
                            r.status !== "CANCELLED" &&
                            [
                              "ASSIGNED",
                              "IN_PROGRESS",
                              "COMPLETED",
                              "CANCELLED",
                            ].map((status) => (
                              <button
                                type="button"
                                className="secondary"
                                key={status}
                                onClick={() =>
                                  setPromptTarget({
                                    row: r,
                                    status,
                                  })
                                }
                              >
                                {t(status)}
                              </button>
                            ))}
                        </span>
                      ),
                    },
                  ]}
                />
              )}
            </Card>
          </>
        )}

        <ConfirmDialog
          open={Boolean(promptTarget)}
          title={t("Update {reference}", {
            reference: promptTarget?.row?.reference || t("request"),
          })}
          message={t("Change status to {status}?", {
            status: t(promptTarget?.status || ""),
          })}
          promptLabel={t("Optional note")}
          promptPlaceholder={t("Add a maintenance note…")}
          confirmLabel={t("Update status")}
          busy={saving}
          onConfirm={submitTransition}
          onCancel={() => !saving && setPromptTarget(null)}
        />

        <Modal
          open={photoModal.open}
          title={`${t("Complaint photos")} · ${photoModal.row?.reference || ""}`}
          onClose={closePhotos}
          maxWidth="720px"
        >
          {photoModal.loading ? (
            <Notice>{t("Loading complaint photos…")}</Notice>
          ) : photoModal.error ? (
            <Notice error>{photoModal.error}</Notice>
          ) : photoModal.items.length ? (
            <div className="admin-photo-grid">
              {photoModal.items.map((img) => (
                <figure className="admin-photo-card" key={img.id}>
                  <img
                    src={img.url}
                    alt={img.name}
                    role="button"
                    tabIndex={0}
                    onClick={() => setZoom(img)}
                    onKeyDown={(event) => {
                      if (event.key === "Enter" || event.key === " ")
                        setZoom(img);
                    }}
                  />
                  <figcaption>{img.name}</figcaption>
                </figure>
              ))}
            </div>
          ) : (
            <Notice>{t("No complaint photos on this request.")}</Notice>
          )}
        </Modal>
        <PhotoLightbox item={zoom} onClose={() => setZoom(null)} />
      </main>
    </Shell>
  );
}

function ReportsPage() {
  const { t } = useI18n();
  const { data, loading, error, forbidden } = useAdminData(
    () => api.admin.reports(),
    [],
  );
  const summary = data?.[0] || {};
  const monthly = rowsOf(data?.[1]);
  const stations = rowsOf(data?.[2]);

  // Two groups, because "how many stations" and "how much money" are different questions.
  const networkMetrics = [
    [t("Stations"), summary.station_count],
    [t("Active stations"), summary.active_stations],
    [t("PowerBanks available"), summary.available_powerbanks],
    [t("Open maintenance"), summary.open_maintenance],
  ];
  const moneyMetrics = [
    [t("Active rentals"), summary.active_rentals],
    [t("Completed rentals"), summary.completed_rentals],
    [t("Pending returns"), summary.pending_returns],
  ];
  const printedOn = new Intl.DateTimeFormat(
    currentLang() === "ar" ? "ar-EG" : "en-GB",
    { dateStyle: "long", timeStyle: "short" },
  ).format(new Date());

  return (
    <Shell kind="admin-reports">
      <main id="main-content" className="admin-content">
        <PageTitle
          eyebrow={t("Operations report")}
          title={t("Reports")}
          description={t("Rental activity, revenue, and station usage.")}
          actions={
            <button
              type="button"
              className="admin-btn"
              onClick={() => window.print()}
            >{t("Print report")}</button>
          }
        />
        {forbidden ? (
          <ForbiddenNotice />
        ) : loading ? (
          <Notice>{t("Loading reports…")}</Notice>
        ) : error ? (
          <Notice error>{error}</Notice>
        ) : (
          <>
            <div className="report-print-head">
              <h1>{t("PowerBank Stations report")}</h1>
              <p>{printedOn}</p>
            </div>

            <section className="report-group">
              <h2 className="report-group-title">{t("The network")}</h2>
              <div className="report-metrics">
                {networkMetrics.map(([label, value]) => (
                  <article className="admin-card report-metric" key={label}>
                    <span>{label}</span>
                    <strong>{value ?? "—"}</strong>
                  </article>
                ))}
              </div>
            </section>

            <section className="report-group">
              <h2 className="report-group-title">{t("Rentals and money")}</h2>
              <div className="report-metrics">
                {moneyMetrics.map(([label, value]) => (
                  <article className="admin-card report-metric" key={label}>
                    <span>{label}</span>
                    <strong>{value ?? "—"}</strong>
                  </article>
                ))}
                <article className="admin-card report-metric report-metric--money">
                  <span>{t("Total revenue")}</span>
                  <strong>{money(summary.revenue_total)}</strong>
                </article>
              </div>
            </section>
            <Card title={t("Monthly rentals and revenue")}>
              <Table
                rows={monthly}
                columns={[
                  { key: "month", label: t("Month") },
                  { key: "rentals", label: t("Rentals") },
                  { key: "completed", label: t("Completed") },
                  {
                    key: "revenue",
                    label: t("Revenue"),
                    render: (r) => money(r.revenue),
                  },
                ]}
              />
            </Card>
            <Card title={t("Station usage")}>
              <Table
                rows={stations}
                columns={[
                  { key: "name", label: t("Station") },
                  { key: "city", label: t("City") },
                  { key: "rental_count", label: t("Rentals") },
                  {
                    key: "revenue",
                    label: t("Revenue"),
                    render: (r) => money(r.revenue),
                  },
                ]}
              />
            </Card>
          </>
        )}
      </main>
    </Shell>
  );
}

const settingFields = (t) => [
  ["support_email", t("Support email"), "email"],
  ["support_phone", t("Support phone"), "tel"],
  ["default_city", t("Default city"), "text"],
  ["map_center_latitude", t("Map center latitude"), "number"],
  [
    "map_center_longitude",
    t("Map center longitude"),
    "number",
  ],
  [
    "default_search_radius_km",
    t("Default radius (km)"),
    "number",
  ],
  // Points and referral: changing these changes what customers earn, with no deploy.
  [
    "points_per_completed_rental",
    t("Points for each completed rental"),
    "number",
  ],
  ["referral_inviter_points", t("Points for the person who invites"), "number"],
  ["referral_invitee_points", t("Points for the invited person"), "number"],
  ["low_stock_threshold", t("Low-stock alert threshold (units)"), "number"],
];

function SettingsPage() {
  const { t } = useI18n();
  const { data, loading, error, forbidden } = useAdminData(
    () => api.admin.settings(),
    [],
  );
  const [values, setValues] = useState(null);
  const [notice, setNotice] = useState(null);
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (data) setValues(data);
  }, [data]);

  async function save(e) {
    e.preventDefault();
    setSaving(true);
    setNotice(null);
    try {
      const updated = await api.admin.saveSettings(values);
      setValues(updated);
      setNotice({
        type: "success",
        text: t("Settings saved."),
      });
    } catch (err) {
      setNotice({ type: "error", text: err.message });
    } finally {
      setSaving(false);
    }
  }

  return (
    <Shell kind="admin-settings">
      <main id="main-content" className="admin-content">
        <PageTitle
          eyebrow={t("Network preferences")}
          title={t("Settings")}
          description={t("Configure account, map, and service preferences.")}
        />
        {forbidden ? (
          <ForbiddenNotice />
        ) : loading ? (
          <Notice>{t("Loading settings…")}</Notice>
        ) : error ? (
          <Notice error>{error}</Notice>
        ) : (
          <Card title={t("Network settings")}>
            <form
              className="admin-form-grid"
              onSubmit={save}
            >
              {settingFields(t).map(([key, label, type]) => (
                <label key={key}>
                  {label}
                  <input
                    type={type}
                    step={
                      type === "number" ? "any" : undefined
                    }
                    value={values?.[key] ?? ""}
                    onChange={(e) =>
                      setValues({
                        ...values,
                        [key]: e.target.value,
                      })
                    }
                    required={type === "number"}
                  />
                </label>
              ))}
              {notice && (
                <div className="wide">
                  <Notice type={notice.type}>
                    {notice.text}
                  </Notice>
                </div>
              )}
              <div className="wide">
                <button type="submit" disabled={saving}>
                  {saving ? t("Saving…") : t("Save settings")}
                </button>
              </div>
            </form>
          </Card>
        )}
      </main>
    </Shell>
  );
}

function DashboardPage() {
  const { t } = useI18n();
  const { data, loading, error, forbidden } =
    useAdminData(async () => {
      // One call: the station list and the queue counts arrive together.
      const [overview, settings] = await Promise.all([
        api.admin.overview(),
        api.admin.settings().catch(() => null),
      ]);
      return {
        stations: overview?.stations || [],
        returns: new Array(Number(overview?.summary?.pending_returns || 0)),
        threshold: Number(settings?.low_stock_threshold ?? 5),
      };
    }, []);

  const stations = data?.stations || [];
  const active = stations.filter(
    (station) => station.status === "ACTIVE",
  ).length;
  const available = stations.reduce(
    (sum, station) =>
      sum + Number(station.availableCount || 0),
    0,
  );
  const freeSlots = stations.reduce(
    (sum, station) => sum + Number(station.returnSlotsLeft || 0),
    0,
  );
  // A station at or below the configured threshold needs someone to top it up.
  const threshold = Number(data?.threshold ?? 5);
  const lowStock = stations
    .filter((station) => station.status === "ACTIVE" && Number(station.availableCount || 0) <= threshold)
    .sort((a, b) => Number(a.availableCount || 0) - Number(b.availableCount || 0));

  return (
    <Shell kind="admin-dashboard">
      <main id="main-content" className="admin-content">
        <PageTitle
          eyebrow={t("Service overview")}
          title={t("Network operations")}
          description={t("Live counts built from station and return records.")}
          actions={
            <div
              style={{
                display: "flex",
                gap: "8px",
                flexWrap: "wrap",
              }}
            >
              <Link
                className="admin-btn admin-btn--secondary"
                to="/admin/returns"
              >{t("Pending returns")}</Link>
              <Link
                className="admin-btn admin-btn--secondary"
                to="/admin/maintenance"
              >{t("Maintenance")}</Link>
              <Link
                className="admin-btn"
                to="/admin"
              >
                {t("Manage stations")} →
              </Link>
            </div>
          }
        />
        {forbidden ? (
          <ForbiddenNotice />
        ) : (
          <>
            {error && <Notice error>{error}</Notice>}
            {!loading && lowStock.length ? (
              <div className="data-banner is-info" role="status">
                <strong>{t("Low stock: {n} stations at or below {threshold} units.", { n: lowStock.length, threshold })}</strong>
                {" "}
                {lowStock
                  .slice(0, 4)
                  .map((station) => `${station.name} (${Number(station.availableCount || 0)})`)
                  .join(" · ")}
                {lowStock.length > 4 ? " …" : ""}
              </div>
            ) : null}
            <div className="report-metrics">
              {[
                [
                  t("Stations"),
                  loading ? "…" : stations.length,
                  t("{active} active · {inactive} inactive", {
                    active,
                    inactive: stations.length - active,
                  }),
                ],
                [
                  t("Available PowerBanks"),
                  loading ? "…" : available,
                  t("Ready for a customer"),
                ],
                [
                  t("Return capacity"),
                  loading ? "…" : freeSlots,
                  t("Free docking slots"),
                ],
                [
                  t("Pending returns"),
                  loading
                    ? "…"
                    : rowsOf(data?.returns).length,
                  t("Awaiting staff review"),
                ],
              ].map(([label, value, note]) => (
                <article
                  className="admin-card report-metric"
                  key={label}
                >
                  <span>{label}</span>
                  <strong>{value}</strong>
                  <small>{note}</small>
                </article>
              ))}
            </div>
            <Card title={t("Station health")}>
              <p className="admin-muted">{t("Availability and docking capacity for each station.")}</p>
              {loading ? (
                <Notice>{t("Loading stations…")}</Notice>
              ) : (
                !error && (
                  <Table
                    rows={stations}
                    columns={[
                      {
                        key: "name",
                        label: t("Station"),
                        render: (row) => (
                          <>
                            <strong>{row.name}</strong>
                            <small>{row.city}</small>
                          </>
                        ),
                      },
                      {
                        key: "availableCount",
                        label: t("Available"),
                        render: (row) =>
                          `${row.availableCount ?? 0} / ${row.totalCapacity ?? 0}`,
                      },
                      {
                        key: "returnSlotsLeft",
                        label: t("Return capacity"),
                        render: (row) => row.returnSlotsLeft ?? "—",
                      },
                      { key: "status", label: t("Status") },
                    ]}
                  />
                )
              )}
            </Card>
          </>
        )}
      </main>
    </Shell>
  );
}


/** Super Admin only: cut the demo network down, with the numbers shown before anything is deleted. */
function ThinNetworkCard() {
  const { t } = useI18n();
  const TARGET = 500;
  // Counts read the same way the rest of the console writes them.
  const num = (value) =>
    Number(value || 0).toLocaleString(currentLang() === "ar" ? "ar-EG" : "en-US");
  const [allowed, setAllowed] = useState(null);
  const [preview, setPreview] = useState(null);
  const [result, setResult] = useState(null);
  const [busy, setBusy] = useState(false);
  const [confirming, setConfirming] = useState(false);
  const [error, setError] = useState("");

  useEffect(() => {
    let alive = true;
    api.admin
      .thinPreview(TARGET)
      .then((data) => {
        if (alive) setAllowed(true);
        return data;
      })
      .catch((cause) => {
        if (!alive) return;
        // 403 is the server saying this is not the Super Admin: hide it. Any
        // other failure still shows the card with the reason, so a server
        // problem never looks like a missing feature.
        if (cause?.status === 403) {
          setAllowed(false);
        } else {
          setAllowed(true);
          setError(cause?.message || t("The preview could not be loaded."));
        }
      });
    return () => {
      alive = false;
    };
  }, []);

  async function loadPreview() {
    setBusy(true);
    setError("");
    setResult(null);
    try {
      setPreview(await api.admin.thinPreview(TARGET));
    } catch (cause) {
      setError(cause?.message || t("The preview could not be loaded."));
    } finally {
      setBusy(false);
    }
  }

  async function apply() {
    setBusy(true);
    setError("");
    try {
      const data = await api.admin.thinApply(TARGET);
      setResult(data);
      setPreview(null);
    } catch (cause) {
      setError(cause?.message || t("The cut could not be completed."));
    } finally {
      setBusy(false);
      setConfirming(false);
    }
  }

  if (!allowed) return null;

  const cities = preview
    ? Object.keys(preview.beforeByCity || {}).sort(
        (a, b) =>
          (preview.beforeByCity[b] || 0) - (preview.beforeByCity[a] || 0),
      )
    : [];

  return (
    <Card title={t("Demo network size")}>
      <p className="admin-muted">
        {t(
          "The demo stations are a fixed plan across the country. This cuts them down to {target} stations, keeping every station with live records and every station entered by hand.",
          { target: TARGET }
        )}
      </p>

      {error && <Notice error>{error}</Notice>}

      {!preview && !result && (
        <button type="button" className="admin-btn" onClick={loadPreview} disabled={busy}>
          {busy ? t("Checking…") : t("Preview the cut to {target} stations", { target: TARGET })}
        </button>
      )}

      {preview && (
        <>
          <div className="report-metrics" style={{ marginBottom: "14px" }}>
            {[
              [t("Stations now"), num(preview.stationsBefore)],
              [t("Kept by activity or hand entry"), num(preview.protectedStations)],
              [t("Stations to remove"), num(preview.stationsToRemove)],
              [t("PowerBanks to remove"), num(preview.powerBanksToRemove)],
              [t("Stations after"), num(preview.stationsAfter)],
            ].map(([label, value]) => (
              <article className="admin-card report-metric" key={label}>
                <span>{label}</span>
                <strong>{value}</strong>
              </article>
            ))}
          </div>
          <p className="admin-muted">
            {t("Per governorate: what is there now and what stays.")}
          </p>
          <div className="admin-table-scroll">
            <Table
              rows={cities.map((city) => ({
                city,
                before: preview.beforeByCity[city] || 0,
                after: (preview.afterByCity || {})[city] || 0,
              }))}
              columns={[
                { key: "city", label: t("Governorate") },
                { key: "before", label: t("Now") },
                { key: "after", label: t("After") },
              ]}
            />
          </div>
          <div className="admin-row-actions" style={{ marginTop: "14px" }}>
            <button
              type="button"
              className="admin-btn danger"
              disabled={busy || preview.stationsToRemove === 0}
              onClick={() => setConfirming(true)}
            >
              {t("Delete {count} stations", { count: num(preview.stationsToRemove) })}
            </button>
            <button type="button" className="admin-btn secondary" onClick={() => setPreview(null)} disabled={busy}>
              {t("Cancel")}
            </button>
          </div>
        </>
      )}

      {result && (
        <>
          <Notice>
            {t(
              "Done. {stations} stations removed with {units} PowerBanks. The network now has {left} stations and {banks} PowerBanks.",
              {
                stations: num(result.stationsRemoved),
                units: num(result.powerBanksRemoved),
                left: num(result.stationsAfter),
                banks: num(result.powerBanksAfter),
              }
            )}
          </Notice>
          <div className="admin-row-actions">
            <button type="button" className="admin-btn secondary" onClick={loadPreview} disabled={busy}>
              {t("Check the numbers again")}
            </button>
          </div>
        </>
      )}

      <ConfirmDialog
        open={confirming}
        danger
        busy={busy}
        title={t("Delete {count} stations?", {
          count: num(preview ? preview.stationsToRemove : 0),
        })}
        message={t(
          "This deletes {count} demo stations and their {units} PowerBanks for good. It cannot be undone, and the stations are gone from the map, the customer pages and every admin screen. Stations with live records and stations entered by hand are not touched.",
          {
            count: num(preview ? preview.stationsToRemove : 0),
            units: num(preview ? preview.powerBanksToRemove : 0),
          }
        )}
        confirmLabel={t("Delete them")}
        cancelLabel={t("Keep them")}
        onConfirm={apply}
        onCancel={() => setConfirming(false)}
      />
    </Card>
  );
}

function InventoryPage() {
  const { t } = useI18n();
  const { data, loading, error, forbidden, refresh } =
    useAdminData(async () => {
      const stations = await api.admin.stations();
      return { stations };
    }, []);
  const [search, setSearch] = useState("");
  const [addBanksTarget, setAddBanksTarget] =
    useState(null);
  const [addBanksError, setAddBanksError] = useState("");
  const [saving, setSaving] = useState(false);
  const [notice, setNotice] = useState(null);

  const confirmAddBanks = async (countRaw) => {
    if (!addBanksTarget) return;
    const count = Number(countRaw);
    if (
      !Number.isInteger(count) ||
      count < 1 ||
      count > 50
    ) {
      setNotice({
        text: t("Enter a whole number between 1 and 50."),
        error: true,
      });
      return;
    }
    setSaving(true);
    setNotice(null);
    setAddBanksError("");
    try {
      await api.admin.addBanks(addBanksTarget.id, count);
      setNotice({
        text: `Added ${count} PowerBank(s) to ${addBanksTarget.name}.`,
        error: false,
      });
      setAddBanksTarget(null);
      refresh();
    } catch (err) {
      const text = err?.message || t("Could not add PowerBanks.");
      setAddBanksError(text);
      setNotice({ text, error: true });
    } finally {
      setSaving(false);
    }
  };

  const stations = data?.stations || [];
  const available = stations.reduce(
    (sum, station) =>
      sum + Number(station.availableCount || 0),
    0,
  );
  const capacity = stations.reduce(
    (sum, station) =>
      sum + Number(station.totalCapacity || 0),
    0,
  );
  const free = stations.reduce(
    (sum, station) => sum + Number(station.returnSlotsLeft || 0),
    0,
  );
  const rows = stations
    .map((station) => ({
      station,
      slots: station.returnSlotsLeft,
    }))
    .filter(({ station }) =>
      `${station.name} ${station.city} ${station.address}`
        .toLowerCase()
        .includes(search.trim().toLowerCase()),
    );

  return (
    <Shell kind="admin-inventory">
      <main id="main-content" className="admin-content">
        <PageTitle
          eyebrow={t("Operations")}
          title={t("Inventory")}
          description={t("Track PowerBank availability and return capacity at every station.")}
        />
        {forbidden ? (
          <ForbiddenNotice />
        ) : (
          <>
            {error && <Notice error>{error}</Notice>}
            {notice && (
              <Notice error={notice.error}>
                {notice.text}
              </Notice>
            )}
            <div className="report-metrics">
              {[
                [t("Available"), available],
                [t("Capacity"), capacity],
                [t("Free return slots"), free],
                [
                  t("Low stock stations"),
                  stations.filter(
                    (station) =>
                      station.status === "ACTIVE" &&
                      Number(station.availableCount || 0) <
                        3,
                  ).length,
                ],
              ].map(([label, value]) => (
                <article
                  className="admin-card report-metric"
                  key={label}
                >
                  <span>{label}</span>
                  <strong>{loading ? "…" : value}</strong>
                </article>
              ))}
            </div>
            <ThinNetworkCard />
            <Card title={t("Station inventory")}>
              <div
                className="admin-filter"
                style={{ marginBottom: "14px" }}
              >
                <label>{t("Search stations")}<input
                    value={search}
                    onChange={(event) =>
                      setSearch(event.target.value)
                    }
                    placeholder={t("Name, city, or address…")}
                  />
                </label>
              </div>
              {loading ? (
                <Notice>{t("Loading inventory…")}</Notice>
              ) : (
                !error && (
                  <Table
                    rows={rows}
                    columns={[
                      {
                        key: "name",
                        label: t("Station"),
                        render: ({ station }) => (
                          <>
                            <strong>{station.name}</strong>
                            <small>
                              {station.address},{" "}
                              {station.city}
                            </small>
                          </>
                        ),
                      },
                      {
                        key: "available",
                        label: t("Available"),
                        render: ({ station }) =>
                          station.availableCount ?? 0,
                      },
                      {
                        key: "capacity",
                        label: t("Capacity"),
                        render: ({ station }) =>
                          station.totalCapacity ?? 0,
                      },
                      {
                        key: "slots",
                        label: t("Return slots"),
                        render: ({ slots }) => slots ?? "—",
                      },
                      {
                        key: "status",
                        label: t("Status"),
                        render: ({ station }) =>
                          t(station.status),
                      },
                      {
                        key: "actions",
                        label: t("Actions"),
                        render: ({ station }) => (
                          <button
                            type="button"
                            className="admin-btn admin-btn--secondary"
                            disabled={saving}
                            onClick={() => {
                              setAddBanksError("");
                              setAddBanksTarget(station);
                            }}
                          >
                            {t("+ Add PowerBanks")}
                          </button>
                        ),
                      },
                    ]}
                  />
                )
              )}
            </Card>
          </>
        )}
        <ConfirmDialog
          open={Boolean(addBanksTarget)}
          title={t("Add PowerBanks to {station}", {
            station: addBanksTarget?.name || "",
          })}
          message={t("Enter how many new PowerBank units to add to this station (1–50).")}
          promptLabel={t("Number of PowerBanks")}
          defaultValue="4"
          promptRequired
          confirmLabel={t("Add units")}
          busy={saving}
          error={addBanksError}
          onConfirm={confirmAddBanks}
          onCancel={() =>
            !saving && setAddBanksTarget(null)
          }
        />
      </main>
    </Shell>
  );
}

function PricingPage() {
  const { t } = useI18n();
  const { data, loading, error, forbidden, refresh } =
    useAdminData(() => api.admin.pricing(), []);
  const [showForm, setShowForm] = useState(false);
  const [saving, setSaving] = useState(false);
  const [notice, setNotice] = useState(null);
  const [activateId, setActivateId] = useState(null);
  const [editId, setEditId] = useState(null);
  const [deleteTarget, setDeleteTarget] = useState(null);
  const [values, setValues] = useState({
    name: "",
    baseFee: "0",
    pricePerMinute: "",
    dailyMaxFee: "",
    freeMinutes: "0",
    lateFee: "0",
    reservationFee: "0",
  });

  const plans = rowsOf(data);

  function change(event) {
    setValues((current) => ({
      ...current,
      [event.target.name]: event.target.value,
    }));
  }

  async function create(event) {
    event.preventDefault();
    const payload = {
      ...values,
      baseFee: Number(values.baseFee),
      pricePerMinute: Number(values.pricePerMinute),
      dailyMaxFee:
        values.dailyMaxFee === ""
          ? null
          : Number(values.dailyMaxFee),
      freeMinutes: Number(values.freeMinutes),
      lateFee: Number(values.lateFee),
      reservationFee: Number(values.reservationFee),
    };
    if (
      payload.dailyMaxFee != null &&
      payload.dailyMaxFee < payload.pricePerMinute
    ) {
      setNotice({
        type: "error",
        text: t("Daily maximum cannot be lower than the price per minute."),
      });
      return;
    }
    setSaving(true);
    setNotice(null);
    try {
      if (editId) {
        await api.admin.updatePricing(editId, payload);
      } else {
        await api.admin.createPricing(payload);
      }
      setEditId(null);
      setValues({
        name: "",
        baseFee: "0",
        pricePerMinute: "",
        dailyMaxFee: "",
        freeMinutes: "0",
        lateFee: "0",
        reservationFee: "0",
      });
      setShowForm(false);
      setNotice({
        type: "success",
        text: editId
          ? t("Pricing plan updated.")
          : t("Pricing plan saved. Activate it when ready."),
      });
      await refresh();
    } catch (cause) {
      setNotice({ type: "error", text: cause.message });
    } finally {
      setSaving(false);
    }
  }

  async function confirmDelete() {
    if (!deleteTarget) return;
    setSaving(true);
    setNotice(null);
    try {
      await api.admin.deletePricing(deleteTarget.id);
      setDeleteTarget(null);
      setNotice({
        type: "success",
        text: t("Pricing plan deleted."),
      });
      await refresh();
    } catch (cause) {
      setNotice({ type: "error", text: t(cause.message) });
      setDeleteTarget(null);
    } finally {
      setSaving(false);
    }
  }

  async function confirmActivate() {
    if (!activateId) return;
    setSaving(true);
    setNotice(null);
    try {
      await api.admin.activatePricing(activateId);
      setActivateId(null);
      setNotice({
        type: "success",
        text: t("Pricing plan activated."),
      });
      await refresh();
    } catch (cause) {
      setNotice({ type: "error", text: cause.message });
      setActivateId(null);
    } finally {
      setSaving(false);
    }
  }

  return (
    <Shell kind="admin-pricing">
      <main id="main-content" className="admin-content">
        <PageTitle
          eyebrow={t("Business")}
          title={t("Pricing plans")}
          description={t("Create rental price policies and select which one applies to new rentals.")}
          actions={
            !forbidden && (
              <button
                type="button"
                onClick={() => setShowForm((open) => !open)}
              >
                {showForm ? t("Close form") : t("Create plan")}
              </button>
            )
          }
        />
        {forbidden ? (
          <ForbiddenNotice />
        ) : (
          <>
            {notice && (
              <Notice type={notice.type}>
                {notice.text}
              </Notice>
            )}
            {showForm && (
              <Card title={t("New pricing plan")}>
                <form
                  className="admin-form-grid"
                  onSubmit={create}
                >
                  {[
                    ["name", t("Plan name"), "text"],
                    ["baseFee", t("Base fee"), "number"],
                    [
                      "pricePerMinute",
                      t("Price per minute"),
                      "number",
                    ],
                    [
                      "dailyMaxFee",
                      t("Daily maximum (optional)"),
                      "number",
                    ],
                    [
                      "freeMinutes",
                      t("Free minutes"),
                      "number",
                    ],
                    ["lateFee", t("Late fee"), "number"],
                    [
                      "reservationFee",
                      t("Reservation fee"),
                      "number",
                    ],
                  ].map(([name, label, type]) => (
                    <label key={name}>
                      {label}
                      <input
                        name={name}
                        type={type}
                        min={
                          type === "number"
                            ? "0"
                            : undefined
                        }
                        step={
                          type === "number"
                            ? "any"
                            : undefined
                        }
                        required={name !== "dailyMaxFee"}
                        value={values[name]}
                        onChange={change}
                      />
                    </label>
                  ))}
                  <button type="submit" disabled={saving}>
                    {saving
                      ? t("Saving…")
                      : editId
                        ? t("Save changes")
                        : t("Save plan")}
                  </button>
                </form>
              </Card>
            )}
            <Card title={t("Saved plans")}>
              {loading ? (
                <Notice>{t("Loading pricing plans…")}</Notice>
              ) : error ? (
                <Notice error>{error}</Notice>
              ) : (
                <Table
                  rows={plans}
                  columns={[
                    {
                      key: "name",
                      label: t("Plan"),
                      render: (row) => (
                        <>
                          <strong>{row.name}</strong>
                          <small>#{row.id}</small>
                        </>
                      ),
                    },
                    {
                      key: "baseFee",
                      label: t("Base fee"),
                      render: (row) => money(row.baseFee),
                    },
                    {
                      key: "pricePerMinute",
                      label: t("Rate"),
                      render: (row) =>
                        `${money(Number(row.pricePerMinute) * 60)} ${t("per hour")}`,
                    },
                    {
                      key: "dailyMaxFee",
                      label: t("Daily cap"),
                      render: (row) =>
                        row.dailyMaxFee == null
                          ? t("No cap")
                          : money(row.dailyMaxFee),
                    },
                    {
                      key: "freeMinutes",
                      label: t("Free minutes"),
                    },
                    {
                      key: "active",
                      label: t("State"),
                      render: (row) =>
                        row.active ? t("Active") : t("Inactive"),
                    },
                    {
                      key: "actions",
                      label: t("Action"),
                      render: (row) => (
                        <div className="admin-row-actions">
                          <button
                            type="button"
                            disabled={saving}
                            onClick={() => {
                              setEditId(row.id);
                              setValues({
                                name: row.name || "",
                                baseFee: String(
                                  row.baseFee ?? "0",
                                ),
                                pricePerMinute: String(
                                  row.pricePerMinute ?? "",
                                ),
                                dailyMaxFee:
                                  row.dailyMaxFee == null
                                    ? ""
                                    : String(
                                        row.dailyMaxFee,
                                      ),
                                freeMinutes: String(
                                  row.freeMinutes ?? "0",
                                ),
                                lateFee: String(
                                  row.lateFee ?? "0",
                                ),
                                reservationFee: String(
                                  row.reservationFee ?? "0",
                                ),
                              });
                              setShowForm(true);
                            }}
                          >{t("Edit")}</button>
                          {!row.active && (
                            <button
                              type="button"
                              disabled={saving}
                              onClick={() =>
                                setActivateId(row.id)
                              }
                            >{t("Activate")}</button>
                          )}
                          {!row.active && (
                            <button
                              type="button"
                              className="danger"
                              disabled={saving}
                              onClick={() =>
                                setDeleteTarget(row)
                              }
                            >{t("Delete")}</button>
                          )}
                        </div>
                      ),
                    },
                  ]}
                />
              )}
            </Card>
          </>
        )}

        <ConfirmDialog
          open={Boolean(deleteTarget)}
          title={t("Delete pricing plan")}
          message={t("Delete plan #{id}? This cannot be undone.", {
            id: deleteTarget?.id ?? "",
          })}
          confirmLabel={t("Delete plan")}
          danger
          busy={saving}
          onConfirm={confirmDelete}
          onCancel={() => !saving && setDeleteTarget(null)}
        />

        <ConfirmDialog
          open={Boolean(activateId)}
          title={t("Activate pricing plan")}
          message={t("Activate this plan for new rentals? Existing active rentals keep their saved rate.")}
          confirmLabel={t("Activate plan")}
          busy={saving}
          onConfirm={confirmActivate}
          onCancel={() => !saving && setActivateId(null)}
        />
      </main>
    </Shell>
  );
}

function ReturnsPage() {
  const { t } = useI18n();
  const [zoom, setZoom] = useState(null);
  const [status, setStatus] = useState("PENDING_REVIEW");
  const { data, loading, error, forbidden, refresh } =
    useAdminData(() => api.admin.returns(status), [status]);
  const [pendingId, setPendingId] = useState(null);
  const [notice, setNotice] = useState(null);
  const [reviewTarget, setReviewTarget] = useState(null);
  const [photoModal, setPhotoModal] = useState({
    open: false,
    row: null,
    items: [],
    loading: false,
    error: "",
  });

  const returns = rowsOf(data);

  useEffect(() => {
    return () => {
      photoModal.items.forEach((item) =>
        URL.revokeObjectURL(item.url),
      );
    };
  }, [photoModal.items]);

  async function openPhotos(row) {
    const images = Array.isArray(row.images)
      ? row.images
      : [];
    setPhotoModal({
      open: true,
      row,
      items: [],
      loading: images.length > 0,
      error: "",
    });
    if (!images.length) return;
    try {
      const loaded = await Promise.all(
        images.map(async (img) => {
          const blob = await api.admin.returnImageBlob(
            row.id,
            img.id,
          );
          return {
            id: img.id,
            name: img.originalName || `Photo #${img.id}`,
            url: URL.createObjectURL(blob),
          };
        }),
      );
      setPhotoModal((prev) => ({
        ...prev,
        items: loaded,
        loading: false,
      }));
    } catch (cause) {
      setPhotoModal((prev) => ({
        ...prev,
        loading: false,
        error: cause.message,
      }));
    }
  }

  function closePhotos() {
    photoModal.items.forEach((item) =>
      URL.revokeObjectURL(item.url),
    );
    setPhotoModal({
      open: false,
      row: null,
      items: [],
      loading: false,
      error: "",
    });
  }

  async function submitReview(notesOrBool) {
    if (!reviewTarget) return;
    const { item, action } = reviewTarget;
    const notes =
      typeof notesOrBool === "string"
        ? notesOrBool.trim() || null
        : null;
    setPendingId(item.id);
    setNotice(null);
    try {
      await api.admin.review(item.id, action, notes);
      setReviewTarget(null);
      setNotice({
        type: "success",
        text: t("Return review updated."),
      });
      await refresh();
    } catch (cause) {
      setNotice({ type: "error", text: cause.message });
      setReviewTarget(null);
    } finally {
      setPendingId(null);
    }
  }

  return (
    <Shell kind="admin-returns">
      <main id="main-content" className="admin-content">
        <PageTitle
          eyebrow={t("Returns verification")}
          title={t("Manual return review")}
          description={t("Inspect uploaded photos and update the PowerBank state through the server workflow.")}
          actions={
            !forbidden && (
              <label className="admin-inline-label">{t("Return status")}<select
                  value={status}
                  onChange={(event) =>
                    setStatus(event.target.value)
                  }
                >
                  <option value="PENDING_REVIEW">{t("Pending review")}</option>
                  <option value="AWAITING_PHOTOS">{t("Waiting for photos")}</option>
                  <option value="REQUIRES_MANUAL_REVIEW">{t("Manual review")}</option>
                  <option value="APPROVED">{t("Approved")}</option>
                  <option value="REJECTED">{t("Rejected")}</option>
                </select>
              </label>
            )
          }
        />

        {forbidden ? (
          <ForbiddenNotice />
        ) : (
          <>
            {notice && (
              <Notice type={notice.type}>
                {notice.text}
              </Notice>
            )}
            <Card
              title={t("{count} returns in queue", { count: returns.length })}
            >
              {loading ? (
                <Notice>{t("Loading returns…")}</Notice>
              ) : error ? (
                <Notice error>{error}</Notice>
              ) : (
                <Table
                  rows={returns}
                  columns={[
                    {
                      key: "reference",
                      label: t("Return"),
                      render: (row) => (
                        <>
                          <strong>{row.reference}</strong>
                          <small>#{row.id}</small>
                        </>
                      ),
                    },
                    {
                      key: "powerBankSerial",
                      label: t("PowerBank"),
                    },
                    {
                      key: "returnStation",
                      label: t("Station"),
                    },
                    {
                      key: "photoCount",
                      label: t("Photos"),
                      render: (row) => {
                        const count = Number(
                          row.photoCount ??
                            row.images?.length ??
                            0,
                        );
                        return count > 0 ? (
                          <button
                            type="button"
                            className="secondary"
                            onClick={() => openPhotos(row)}
                          >
                            <ImageIcon size={14} />
                            <span>{t("View")} ({count})</span>
                          </button>
                        ) : (
                          "0"
                        );
                      },
                    },
                    {
                      key: "durationMinutes",
                      label: t("Duration / cost"),
                      render: (row) => (
                        <>
                          {row.durationMinutes ?? "—"} min
                          <small>
                            {money(row.finalCost)}
                          </small>
                        </>
                      ),
                    },
                    {
                      key: "actions",
                      label: t("Review"),
                      render: (row) =>
                        [
                          "PENDING_REVIEW",
                          "REQUIRES_MANUAL_REVIEW",
                        ].includes(row.status) ? (
                          <div className="admin-row-actions">
                            <button
                              type="button"
                              disabled={
                                pendingId === row.id
                              }
                              onClick={() =>
                                setReviewTarget({
                                  item: row,
                                  action: "approve",
                                })
                              }
                            >{t("Approve")}</button>
                            <button
                              type="button"
                              className="secondary"
                              disabled={
                                pendingId === row.id
                              }
                              onClick={() =>
                                setReviewTarget({
                                  item: row,
                                  action: "manual-review",
                                })
                              }
                            >{t("Manual")}</button>
                            <button
                              type="button"
                              className="danger"
                              disabled={
                                pendingId === row.id
                              }
                              onClick={() =>
                                setReviewTarget({
                                  item: row,
                                  action: "reject",
                                })
                              }
                            >{t("Reject")}</button>
                          </div>
                        ) : (
                          t("Decided")
                        ),
                    },
                  ]}
                />
              )}
            </Card>
          </>
        )}

        <ConfirmDialog
          open={Boolean(reviewTarget)}
          title={
            reviewTarget?.action === "approve"
              ? t("Approve return")
              : reviewTarget?.action === "reject"
                ? t("Reject return")
                : t("Send to manual review")
          }
          message={t("Update return {reference}?", {
            reference: reviewTarget?.item?.reference || "",
          })}
          promptLabel={
            reviewTarget?.action === "reject"
              ? t("Reason for rejection")
              : reviewTarget?.action === "manual-review"
                ? t("Optional note for manual review")
                : ""
          }
          promptRequired={reviewTarget?.action === "reject"}
          danger={reviewTarget?.action === "reject"}
          confirmLabel={
            reviewTarget?.action === "approve"
              ? t("Approve")
              : reviewTarget?.action === "reject"
                ? t("Reject")
                : t("Send")
          }
          busy={Boolean(pendingId)}
          onConfirm={submitReview}
          onCancel={() =>
            !pendingId && setReviewTarget(null)
          }
        />

        <Modal
          open={photoModal.open}
          title={`${t("Return photos")} · ${photoModal.row?.reference || ""}`}
          onClose={closePhotos}
          maxWidth="720px"
        >
          {photoModal.loading ? (
            <Notice>{t("Loading protected photos…")}</Notice>
          ) : photoModal.error ? (
            <Notice error>{photoModal.error}</Notice>
          ) : photoModal.items.length ? (
            <div className="admin-photo-grid">
              {photoModal.items.map((img) => (
                <figure
                  className="admin-photo-card"
                  key={img.id}
                >
                  <img
                    src={img.url}
                    alt={img.name}
                    role="button"
                    tabIndex={0}
                    onClick={() => setZoom(img)}
                    onKeyDown={(event) => {
                      if (event.key === "Enter" || event.key === " ")
                        setZoom(img);
                    }}
                  />
                  <figcaption>{img.name}</figcaption>
                </figure>
              ))}
            </div>
          ) : (
            <Notice>{t("No photos attached to this return.")}</Notice>
          )}
        </Modal>
        <PhotoLightbox item={zoom} onClose={() => setZoom(null)} />
      </main>
    </Shell>
  );
}

function UsersPage() {
  const { t } = useI18n();
  const { data, loading, error, forbidden, refresh } =
    useAdminData(async () => {
      const [requestsData, staffList] = await Promise.all([
        api.admin.requests(),
        api.admin.staff().catch(() => []),
      ]);
      return { ...requestsData, staff: staffList };
    }, []);
  const [values, setValues] = useState({
    fullName: "",
    email: "",
    phone: "",
    role: "ADMIN",
  });
  const [saving, setSaving] = useState(false);
  const [notice, setNotice] = useState(null);
  const [decisionTarget, setDecisionTarget] =
    useState(null);
  const [removeTarget, setRemoveTarget] = useState(null);

  const requests = rowsOf(data?.requests);
  const staff = rowsOf(data?.staff);
  const canApprove = Boolean(data?.canApprove);

  function change(event) {
    setValues((current) => ({
      ...current,
      [event.target.name]: event.target.value,
    }));
  }

  async function submit(event) {
    event.preventDefault();
    setSaving(true);
    setNotice(null);
    try {
      await api.admin.submitRequest({
        ...values,
        phone: values.phone.trim() || null,
      });
      setValues({
        fullName: "",
        email: "",
        phone: "",
        role: "ADMIN",
      });
      setNotice({
        type: "success",
        text: t("Request sent for Super Admin approval."),
      });
      await refresh();
    } catch (cause) {
      setNotice({ type: "error", text: cause.message });
    } finally {
      setSaving(false);
    }
  }

  async function confirmDecide(notesOrBool) {
    if (!decisionTarget) return;
    const { row, action } = decisionTarget;
    const notes =
      typeof notesOrBool === "string"
        ? notesOrBool.trim() || null
        : null;
    setSaving(true);
    setNotice(null);
    try {
      await api.admin.decideRequest(row.id, action, notes);
      setDecisionTarget(null);
      setNotice({
        type: "success",
        text:
          action === "approve"
            ? t("Approved. A password setup code was sent to the requested email.")
            : t("Request rejected."),
      });
      await refresh();
    } catch (cause) {
      setNotice({ type: "error", text: cause.message });
      setDecisionTarget(null);
    } finally {
      setSaving(false);
    }
  }

  async function confirmRemoveStaff() {
    if (!removeTarget) return;
    setSaving(true);
    setNotice(null);
    try {
      await api.admin.removeStaff(removeTarget.id);
      setRemoveTarget(null);
      setNotice({
        type: "success",
        text: t("Staff access removed. Personal account details were anonymized; operational history was preserved."),
      });
      await refresh();
    } catch (cause) {
      setNotice({ type: "error", text: cause.message });
      setRemoveTarget(null);
    } finally {
      setSaving(false);
    }
  }

  return (
    <Shell kind="admin-users">
      <main id="main-content" className="admin-content">
        <PageTitle
          eyebrow={t("People & permissions")}
          title={t("Staff access")}
          description={t("Staff accounts are activated only after the Super Admin approves the request.")}
        />
        {forbidden ? (
          <ForbiddenNotice />
        ) : (
          <>
            {notice && (
              <Notice type={notice.type}>
                {notice.text}
              </Notice>
            )}
            {!canApprove && (
              <Card title={t("Request a staff account")}>
                <p className="admin-muted">
                  {t(
                    "Submit an ADMIN or STATION_MANAGER account for Super Admin review. No account is created before approval."
                  )}
                </p>
                <form
                  className="admin-form-grid"
                  onSubmit={submit}
                >
                  <label>{t("Full name")}<input
                      name="fullName"
                      autoComplete="name"
                      maxLength={120}
                      required
                      value={values.fullName}
                      onChange={change}
                    />
                  </label>
                  <label>{t("Email address")}<input
                      name="email"
                      type="email"
                      autoComplete="email"
                      maxLength={190}
                      required
                      value={values.email}
                      onChange={change}
                    />
                  </label>
                  <label>
                    {t("Phone (optional)")}
                    <input
                      name="phone"
                      type="tel"
                      autoComplete="tel"
                      maxLength={20}
                      value={values.phone}
                      onChange={change}
                    />
                  </label>
                  <label>{t("Requested role")}<select
                      name="role"
                      value={values.role}
                      onChange={change}
                    >
                      <option value="ADMIN">{t("Admin")}</option>
                      <option value="STATION_MANAGER">{t("Station manager")}</option>
                    </select>
                  </label>
                  <button type="submit" disabled={saving}>
                    {saving
                      ? t("Sending…")
                      : t("Send for approval")}
                  </button>
                </form>
              </Card>
            )}
            <Card title={t("Staff account requests")}>
              <p className="admin-muted">
                {loading
                  ? t("Loading requests…")
                  : canApprove
                    ? t("All requests are shown. You can approve or reject pending requests.")
                    : t("Showing requests submitted from your account. The Super Admin makes the final decision.")}
              </p>
              {loading ? (
                <Notice>{t("Loading requests…")}</Notice>
              ) : error ? (
                <Notice error>{error}</Notice>
              ) : (
                <Table
                  rows={requests}
                  columns={[
                    {
                      key: "fullName",
                      label: t("Requested account"),
                      render: (row) => (
                        <>
                          <strong>{row.fullName}</strong>
                          <small>
                            {row.email}
                            {row.phone
                              ? ` · ${row.phone}`
                              : ""}
                          </small>
                          <small>
                            {t("Requested {date}", {
                              date: date(row.requestedAt),
                            })}
                          </small>
                        </>
                      ),
                    },
                    {
                      key: "requestedRole",
                      label: t("Role"),
                      render: (row) =>
                        row.requestedRole ===
                        "STATION_MANAGER"
                          ? t("Station manager")
                          : row.requestedRole === "ADMIN"
                            ? t("Admin")
                            : row.requestedRole,
                    },
                    {
                      key: "requestedBy",
                      label: t("Requested by"),
                    },
                    {
                      key: "status",
                      label: t("Status"),
                      render: (row) => (
                        <>
                          {t(row.status)}
                          {row.reviewNotes && (
                            <small>{row.reviewNotes}</small>
                          )}
                        </>
                      ),
                    },
                    {
                      key: "actions",
                      label: t("Review"),
                      render: (row) =>
                        canApprove &&
                        row.status === "PENDING" ? (
                          <div className="admin-row-actions">
                            <button
                              type="button"
                              disabled={saving}
                              onClick={() =>
                                setDecisionTarget({
                                  row,
                                  action: "approve",
                                })
                              }
                            >{t("Approve")}</button>
                            <button
                              type="button"
                              className="danger"
                              disabled={saving}
                              onClick={() =>
                                setDecisionTarget({
                                  row,
                                  action: "reject",
                                })
                              }
                            >{t("Reject")}</button>
                          </div>
                        ) : row.createdUserId ? (
                          t("Account created")
                        ) : (
                          "—"
                        ),
                    },
                  ]}
                />
              )}
            </Card>
            <Card title={t("Current staff")}>
              {loading ? (
                <Notice>{t("Loading staff…")}</Notice>
              ) : (
                <Table
                  rows={staff}
                  empty={t("No staff accounts found.")}
                  columns={[
                    {
                      key: "fullName",
                      label: t("Staff member"),
                      render: (row) => (
                        <>
                          <strong>{row.fullName}</strong>
                          <small>{row.email}</small>
                        </>
                      ),
                    },
                    {
                      key: "role",
                      label: t("Role"),
                      render: (row) => t(row.role),
                    },
                    { key: "phone", label: t("Phone") },
                    {
                      key: "actions",
                      label: t("Actions"),
                      render: (row) =>
                        canApprove && row.role !== "SUPER_ADMIN" ? (
                          <div className="admin-row-actions">
                            <button
                              type="button"
                              className="danger"
                              disabled={saving}
                              onClick={() => setRemoveTarget(row)}
                            >{t("Remove access")}</button>
                          </div>
                        ) : row.role === "SUPER_ADMIN" ? (
                          t("Protected")
                        ) : (
                          "—"
                        ),
                    },
                  ]}
                />
              )}
            </Card>
          </>
        )}

        <ConfirmDialog
          open={Boolean(decisionTarget)}
          title={
            decisionTarget?.action === "approve"
              ? t("Approve staff account")
              : t("Reject staff request")
          }
          message={
            decisionTarget?.action === "approve"
              ? `Approve ${decisionTarget?.row?.fullName || "this request"} and create the staff account? A password setup code will be sent to their email.`
              : `Reject the staff request for ${decisionTarget?.row?.fullName || ""}?`
          }
          promptLabel={
            decisionTarget?.action === "reject"
              ? t("Optional reason for rejection")
              : ""
          }
          danger={decisionTarget?.action === "reject"}
          confirmLabel={
            decisionTarget?.action === "approve"
              ? t("Approve")
              : t("Reject")
          }
          busy={saving}
          onConfirm={confirmDecide}
          onCancel={() =>
            !saving && setDecisionTarget(null)
          }
        />
        <ConfirmDialog
          open={Boolean(removeTarget)}
          title={t("Remove staff account")}
          message={`Remove staff access for ${removeTarget?.fullName || "this account"}? Their account will be suspended, sign-in tokens revoked, and personal details anonymized. Operational history will remain for audit and database integrity.`}
          danger
          confirmLabel={t("Remove access")}
          busy={saving}
          onConfirm={confirmRemoveStaff}
          onCancel={() => !saving && setRemoveTarget(null)}
        />
      </main>
    </Shell>
  );
}

function StationManagementPage() {
  const { t, lang } = useI18n();
  const { data, loading, error, forbidden, refresh } =
    useAdminData(async () => {
      const [stations, returns] = await Promise.all([
        api.admin.stations(),
        api.admin.returns("PENDING_REVIEW"),
      ]);
      return { stations, returns };
    }, []);

  const [search, setSearch] = useState("");
  const [dialog, setDialog] = useState(null);
  const [dialogOpen, setDialogOpen] = useState(false);
  const [addBanksStation, setAddBanksStation] =
    useState(null);
  const [form, setForm] = useState({
    name: "",
    address: "",
    city: "",
    latitude: "",
    longitude: "",
    totalCapacity: "4",
    openingHours: "",
    status: "ACTIVE",
  });
  const [saving, setSaving] = useState(false);
  const [notice, setNotice] = useState(null);



  const stations = data?.stations || [];
  const returns = rowsOf(data?.returns);
  const available = stations.reduce(
    (sum, station) =>
      sum + Number(station.availableCount || 0),
    0,
  );
  const low = stations.filter(
    (station) =>
      station.status === "ACTIVE" &&
      Number(station.availableCount || 0) < 3,
  ).length;
  const filtered = stations.filter((station) =>
    [
      station.name,
      station.address,
      station.city,
      station.nameAr,
      station.nameEn,
      station.addressAr,
      station.addressEn,
    ]
      .filter(Boolean)
      .join(" ")
      .toLowerCase()
      .includes(search.trim().toLowerCase()),
  );

  function open(station = null) {
    setDialog(station);
    setDialogOpen(true);
    setForm(
      station
        ? {
            name: station.name || "",
            address: station.address || "",
            city: station.city || "",
            latitude: String(station.latitude ?? ""),
            longitude: String(station.longitude ?? ""),
            totalCapacity: String(
              station.totalCapacity ?? 4,
            ),
            openingHours: station.openingHours || "",
            status: station.status || "ACTIVE",
            ...stationLanguages(station),
          }
        : {
            name: "",
            address: "",
            city: "",
            latitude: "",
            longitude: "",
            totalCapacity: "4",
            openingHours: "",
            status: "ACTIVE",
            nameAr: "",
            nameEn: "",
            addressAr: "",
            addressEn: "",
            cityAr: "",
            cityEn: "",
            descriptionAr: "",
            descriptionEn: "",
          },
    );
    setNotice(null);
  }

  async function save(event) {
    event.preventDefault();
    setSaving(true);
    setNotice(null);
    const body = {
      ...form,
      name: form.nameEn?.trim() || form.name?.trim() || form.nameAr?.trim() || "",
      address: form.addressEn?.trim() || form.address?.trim() || form.addressAr?.trim() || "",
      city: form.cityEn?.trim() || form.city?.trim() || form.cityAr?.trim() || "",
      latitude: Number(form.latitude),
      longitude: Number(form.longitude),
      totalCapacity: Number(form.totalCapacity),
      openingHours: form.openingHours.trim() || null,
      contactPhone: form.contactPhone?.trim() || null,
      description: form.description?.trim() || null,
    };
    try {
      if (dialog)
        await api.admin.updateStation(dialog.id, body);
      else await api.admin.createStation(body);
      setDialogOpen(false);
      setDialog(null);
      setNotice({
        type: "success",
        text: t("Station saved."),
      });
      await refresh();
    } catch (cause) {
      setNotice({ type: "error", text: cause.message });
    } finally {
      setSaving(false);
    }
  }

  async function confirmAddBanks(rawCount) {
    if (!addBanksStation) return;
    const count = Number(rawCount);
    if (
      !Number.isInteger(count) ||
      count < 1 ||
      count > 50
    ) {
      setNotice({
        type: "error",
        text: t("Enter a whole number from 1 to 50."),
      });
      setAddBanksStation(null);
      return;
    }
    setSaving(true);
    setNotice(null);
    try {
      await api.admin.addBanks(addBanksStation.id, count);
      setNotice({
        type: "success",
        text: `${count} power bank(s) added to ${addBanksStation.name}.`,
      });
      setAddBanksStation(null);
      await refresh();
    } catch (cause) {
      setNotice({ type: "error", text: cause.message });
      setAddBanksStation(null);
    } finally {
      setSaving(false);
    }
  }

  return (
    <Shell kind="admin">
      <main id="main-content" className="admin-content">
        <PageTitle
          eyebrow={t("Control center")}
          title={t("Station management")}
          description={t("Manage station details and docking capacity across the network.")}
          actions={
            !forbidden && (
              <button type="button" onClick={() => open()}>
                {t("+ Add station")}
              </button>
            )
          }
        />

        {forbidden ? (
          <ForbiddenNotice />
        ) : (
          <>
            {notice && (
              <Notice type={notice.type}>
                {notice.text}
              </Notice>
            )}
            {error && <Notice error>{error}</Notice>}
            <div className="report-metrics">
              {[
                [t("Total stations"), stations.length],
                [t("Available power banks"), available],
                [t("Pending returns"), returns.length],
                [t("Low availability"), low],
              ].map(([label, value]) => (
                <article
                  className="admin-card report-metric"
                  key={label}
                >
                  <span>{label}</span>
                  <strong>{loading ? "…" : value}</strong>
                </article>
              ))}
            </div>
            <Card title={t("Station inventory")}>
              <div
                className="admin-filter"
                style={{ marginBottom: "14px" }}
              >
                <label>{t("Search stations")}<input
                    type="search"
                    value={search}
                    onChange={(event) =>
                      setSearch(event.target.value)
                    }
                    placeholder={t("Search stations…")}
                  />
                </label>
              </div>
              {loading ? (
                <Notice>{t("Loading station records…")}</Notice>
              ) : (
                !error && (
                  <Table
                    rows={filtered}
                    columns={[
                      {
                        key: "name",
                        label: t("Station"),
                        render: (station) => (
                          <>
                            <strong>
                              {stationText(station, lang).name}
                            </strong>
                            <small>
                              {stationText(station, lang).city}
                            </small>
                          </>
                        ),
                      },
                      { key: "address", label: t("Area") },
                      {
                        key: "availableCount",
                        label: t("Available / Total"),
                        render: (station) =>
                          `${station.availableCount ?? 0} / ${station.totalCapacity ?? 0}`,
                      },
                      {
                        key: "status",
                        label: t("Status"),
                        render: (station) =>
                          station.status === "ACTIVE"
                            ? t("Open")
                            : t("Closed"),
                      },
                      {
                        key: "actions",
                        label: t("Actions"),
                        render: (station) => (
                          <div className="admin-row-actions">
                            <button
                              type="button"
                              className="secondary"
                              onClick={() => open(station)}
                            >{t("Edit")}</button>
                            <button
                              type="button"
                              onClick={() =>
                                setAddBanksStation(station)
                              }
                            >
                              + Power bank
                            </button>
                          </div>
                        ),
                      },
                    ]}
                  />
                )
              )}
            </Card>
          </>
        )}

        <Modal
          open={dialogOpen}
          title={dialog ? t("Edit station") : t("Add station")}
          onClose={() => {
            setDialogOpen(false);
            setDialog(null);
          }}
          maxWidth="680px"
        >
          <form className="admin-form-grid" onSubmit={save}>
            {[
              ["name", t("Station name"), "text"],
              ["address", t("Address"), "text"],
              ["city", t("City"), "text"],
              ["latitude", t("Latitude"), "number"],
              ["longitude", t("Longitude"), "number"],
              [
                "totalCapacity",
                t("Capacity (docking slots)"),
                "number",
              ],
              ["openingHours", t("Opening hours"), "text"],
            ].map(([key, label, type]) => (
              <label key={key}>
                {label}
                <input
                  name={key}
                  type={type}
                  step={
                    type === "number" &&
                    ["latitude", "longitude"].includes(key)
                      ? "0.0000001"
                      : undefined
                  }
                  min={
                    key === "latitude"
                      ? -90
                      : key === "longitude"
                        ? -180
                        : key === "totalCapacity"
                          ? 1
                          : undefined
                  }
                  max={
                    key === "latitude"
                      ? 90
                      : key === "longitude"
                        ? 180
                        : key === "totalCapacity"
                          ? 500
                          : undefined
                  }
                  required={key !== "openingHours"}
                  value={form[key]}
                  onChange={(event) =>
                    setForm((current) => ({
                      ...current,
                      [key]: event.target.value,
                    }))
                  }
                />
              </label>
            ))}
            {[
              ["nameAr", t("Name (Arabic)")],
              ["nameEn", t("Name (English)")],
              ["addressAr", t("Address (Arabic)")],
              ["addressEn", t("Address (English)")],
              ["cityAr", t("City (Arabic)")],
              ["cityEn", t("City (English)")],
              ["descriptionAr", t("Description (Arabic)")],
              ["descriptionEn", t("Description (English)")],
            ].map(([key, label]) => (
              <label key={key}>
                {label}
                <input
                  name={key}
                  type="text"
                  dir={key.endsWith("Ar") ? "rtl" : "ltr"}
                  value={form[key] || ""}
                  onChange={(event) =>
                    setForm((current) => ({
                      ...current,
                      [key]: event.target.value,
                    }))
                  }
                />
              </label>
            ))}
            <Suspense
              fallback={
                <p className="admin-muted wide" role="status">{t("Loading station map…")}</p>
              }
            >
              <StationPickerMap
                latitude={form.latitude}
                longitude={form.longitude}
                onPick={(lat, lng) =>
                  setForm((current) => ({
                    ...current,
                    latitude: String(lat),
                    longitude: String(lng),
                  }))
                }
              />
            </Suspense>
            <label>{t("Contact phone")}<input
                name="contactPhone"
                type="tel"
                value={form.contactPhone || ""}
                onChange={(event) =>
                  setForm((current) => ({
                    ...current,
                    contactPhone: event.target.value,
                  }))
                }
                placeholder="+20 10 0000 0000"
              />
            </label>
            <label className="wide">{t("Description")}<input
                name="description"
                type="text"
                value={form.description || ""}
                onChange={(event) =>
                  setForm((current) => ({
                    ...current,
                    description: event.target.value,
                  }))
                }
                placeholder={t("Optional notes about access or landmarks")}
              />
            </label>
            <label>{t("Status")}<select
                name="status"
                value={form.status}
                onChange={(event) =>
                  setForm((current) => ({
                    ...current,
                    status: event.target.value,
                  }))
                }
              >
                <option value="ACTIVE">{t("Open")}</option>
                <option value="INACTIVE">{t("Closed")}</option>
              </select>
            </label>
            <div
              className="admin-row-actions wide"
              style={{ justifyContent: "flex-end" }}
            >
              <button
                type="button"
                className="secondary"
                onClick={() => {
                  setDialogOpen(false);
                  setDialog(null);
                }}
              >{t("Cancel")}</button>
              <button type="submit" disabled={saving}>
                {saving ? t("Saving…") : t("Save station")}
              </button>
            </div>
          </form>
        </Modal>

        <ConfirmDialog
          open={Boolean(addBanksStation)}
          title={t("Add PowerBanks to {station}", {
            station: addBanksStation?.name || "",
          })}
          message={t("Enter how many new PowerBank units to add to this station (1–50).")}
          promptLabel={t("Number of PowerBanks")}
          defaultValue="4"
          promptRequired
          confirmLabel={t("Add units")}
          busy={saving}
          onConfirm={confirmAddBanks}
          onCancel={() =>
            !saving && setAddBanksStation(null)
          }
        />

      </main>
    </Shell>
  );
}

function AdminMapPage() {
  const { t } = useI18n();
  const { data, loading, error, forbidden } = useAdminData(
    () => api.admin.stations(),
    [],
  );
  return (
    <Shell kind="admin-map">
      <main id="main-content" className="admin-content">
        <PageTitle
          eyebrow={t("Operations")}
          title={t("Stations map")}
          description={t("Live map of all stations, their exact locations, and PowerBank availability.")}
          actions={
            <Link
              className="admin-btn"
              to="/admin"
            >
              {t("Manage stations")} →
            </Link>
          }
        />
        {forbidden ? (
          <ForbiddenNotice />
        ) : (
          <Card title={t("Network map")}>
            {error && <Notice error>{error}</Notice>}
            {loading ? (
              <Notice>{t("Loading stations map…")}</Notice>
            ) : (
              <Suspense
                fallback={<Notice>{t("Loading station map…")}</Notice>}
              >
                <AdminNetworkMap stations={rowsOf(data)} />
              </Suspense>
            )}
          </Card>
        )}
      </main>
    </Shell>
  );
}


/**
 * A staff member's own name and email.
 *
 * A new email is proven first: the code goes to the address they want to move to.
 * The Super Admin's change lands immediately; anyone else's becomes a request the
 * Super Admin accepts or rejects, so a staff identity stays the owner's to control.
 */
function IdentityEditor() {
  const { t } = useI18n();
  const { profile } = useApp();
  const isOwner = profile?.role === "SUPER_ADMIN";

  const [name, setName] = useState(profile?.fullName || "");
  const [email, setEmail] = useState("");
  const [code, setCode] = useState("");
  const [awaitingCode, setAwaitingCode] = useState(false);
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState(null);
  const [mine, setMine] = useState([]);
  const [pending, setPending] = useState([]);

  const load = useCallback(async () => {
    try {
      setMine(await api.admin.myProfileChanges());
      if (isOwner) setPending(await api.admin.pendingProfileChanges());
    } catch {
      /* the page still works without the history */
    }
  }, [isOwner]);

  useEffect(() => {
    load();
  }, [load]);

  async function saveName(event) {
    event.preventDefault();
    setBusy(true);
    setNotice(null);
    try {
      const result = await api.admin.changeStaffName(name.trim());
      setNotice({ type: "success", text: result.message });
      await load();
    } catch (cause) {
      setNotice({ type: "error", text: cause.message });
    } finally {
      setBusy(false);
    }
  }

  async function sendCode(event) {
    event.preventDefault();
    setBusy(true);
    setNotice(null);
    try {
      const result = await api.admin.startEmailChange(email.trim());
      setAwaitingCode(true);
      setNotice({ type: "success", text: result.message });
      await load();
    } catch (cause) {
      setNotice({ type: "error", text: cause.message });
    } finally {
      setBusy(false);
    }
  }

  async function confirmCode(event) {
    event.preventDefault();
    setBusy(true);
    setNotice(null);
    try {
      const result = await api.admin.verifyEmailChange(code.trim());
      setAwaitingCode(false);
      setCode("");
      setNotice({ type: "success", text: result.message });
      await load();
    } catch (cause) {
      setNotice({ type: "error", text: cause.message });
    } finally {
      setBusy(false);
    }
  }

  async function decide(item, approve) {
    setBusy(true);
    try {
      if (approve) await api.admin.approveProfileChange(item.id, null);
      else await api.admin.rejectProfileChange(item.id, null);
      setNotice({
        type: "success",
        text: approve ? t("Change approved.") : t("Change rejected."),
      });
      await load();
    } catch (cause) {
      setNotice({ type: "error", text: cause.message });
    } finally {
      setBusy(false);
    }
  }

  return (
    <Card title={t("Your name and email")}>
      {notice && <Notice type={notice.type}>{notice.text}</Notice>}

      <form className="admin-form-grid" onSubmit={saveName}>
        <label>
          {t("Full name")}
          <input value={name} onChange={(event) => setName(event.target.value)} required />
        </label>
        <div className="admin-row-actions" style={{ alignItems: "end" }}>
          <button type="submit" disabled={busy}>
            {busy ? t("Saving…") : t("Save name")}
          </button>
        </div>
      </form>
      <p className="admin-muted">
        {isOwner
          ? t("Your name changes immediately.")
          : t("Your name change goes to the Super Admin to approve.")}
      </p>

      <form className="admin-form-grid" onSubmit={sendCode} style={{ marginTop: "18px" }}>
        <label>
          {t("New email")}
          <input
            type="email"
            value={email}
            onChange={(event) => setEmail(event.target.value)}
            placeholder={profile?.email || ""}
            required
          />
        </label>
        <div className="admin-row-actions" style={{ alignItems: "end" }}>
          <button type="submit" disabled={busy || !email}>
            {t("Send a code to the new address")}
          </button>
        </div>
      </form>

      {awaitingCode && (
        <form className="admin-form-grid" onSubmit={confirmCode}>
          <label>
            {t("The 6-digit code we sent")}
            <input
              inputMode="numeric"
              value={code}
              onChange={(event) => setCode(event.target.value)}
              required
            />
          </label>
          <div className="admin-row-actions" style={{ alignItems: "end" }}>
            <button type="submit" disabled={busy || code.length < 6}>
              {busy ? t("Checking…") : t("Confirm the code")}
            </button>
          </div>
        </form>
      )}
      <p className="admin-muted">
        {isOwner
          ? t("A new email takes effect as soon as the code from that address is confirmed.")
          : t("A new email needs the code first, then the Super Admin's approval.")}
      </p>

      {mine.length > 0 && (
        <div style={{ marginTop: "16px" }}>
          <h4>{t("Your recent changes")}</h4>
          <ul className="admin-list">
            {mine.slice(0, 5).map((item) => (
              <li key={item.id}>
                <strong>{item.kind === "EMAIL" ? t("Email") : t("Name")}</strong>{" "}
                {item.newValue} ·{" "}
                <span className="admin-muted">
                  {item.status === "AWAITING_CODE"
                    ? t("waiting for the code")
                    : item.status === "PENDING_APPROVAL"
                      ? t("waiting for the Super Admin")
                      : item.status === "APPROVED"
                        ? t("approved")
                        : t("rejected")}
                </span>
              </li>
            ))}
          </ul>
        </div>
      )}

      {isOwner && pending.length > 0 && (
        <div style={{ marginTop: "20px" }}>
          <h4>{t("Changes waiting for you")}</h4>
          <Table
            rows={pending}
            columns={[
              { key: "who", label: t("Staff member"), render: (item) => `${item.currentName} · ${item.currentEmail}` },
              { key: "kind", label: t("Changing"), render: (item) => (item.kind === "EMAIL" ? t("Email") : t("Name")) },
              { key: "value", label: t("To"), render: (item) => item.newValue },
              {
                key: "actions",
                label: t("Actions"),
                render: (item) => (
                  <div className="admin-row-actions">
                    <button type="button" onClick={() => decide(item, true)} disabled={busy}>
                      {t("Approve")}
                    </button>
                    <button type="button" className="secondary" onClick={() => decide(item, false)} disabled={busy}>
                      {t("Reject")}
                    </button>
                  </div>
                ),
              },
            ]}
          />
        </div>
      )}
    </Card>
  );
}

function AdminProfilePage() {
  const { t } = useI18n();
  const { profile, logout } = useApp();
  const navigate = useNavigate();
  const fullName = profile?.fullName || t("Staff member");
  const initialsText =
    fullName
      .split(/\s+/)
      .filter(Boolean)
      .slice(0, 2)
      .map((w) => w[0].toUpperCase())
      .join("") || "AD";

  return (
    <Shell kind="admin-profile">
      <main id="main-content" className="admin-content">
        <PageTitle
          eyebrow={t("Account")}
          title={t("Admin profile")}
          description={t("Your staff account details, permissions, and console preferences.")}
        />
        <IdentityEditor />

        <SecurityCard />

        <Card title={t("Staff identity")}>
          <div
            style={{
              display: "flex",
              alignItems: "center",
              gap: "16px",
              flexWrap: "wrap",
              marginBottom: "20px",
              paddingBottom: "16px",
              borderBottom: "1px solid var(--color-border)",
            }}
          >
            <div
              style={{
                width: "56px",
                height: "56px",
                borderRadius: "50%",
                display: "grid",
                placeItems: "center",
                fontWeight: 700,
                fontSize: "18px",
                background: "var(--color-accent)",
                color: "#fff",
              }}
              aria-hidden="true"
            >
              {initialsText}
            </div>
            <div>
              <h3 style={{ margin: 0, fontSize: "18px" }}>
                {fullName}
              </h3>
              <p
                className="admin-muted"
                style={{ margin: "4px 0 0" }}
              >
                {profile?.email || "—"} ·{" "}
                <strong>{t(profile?.role || "STAFF")}</strong>
              </p>
            </div>
          </div>
<ContactAndRoleEditor />
          <div
            className="admin-row-actions"
            style={{ marginTop: "20px", flexWrap: "wrap" }}
          >
            <Link
              className="admin-btn admin-btn--secondary"
              to="/admin/users"
            >{t("Users & access")}</Link>
            <Link
              className="admin-btn admin-btn--secondary"
              to="/admin/settings"
            >{t("Settings")}</Link>
            <button
              type="button"
              className="admin-btn danger"
              onClick={async () => {
                await logout();
                navigate("/admin/login");
              }}
            >{t("Sign out")}</button>
          </div>
        </Card>
      </main>
    </Shell>
  );
}


/**
 * The mobile number, and the owner's own role.
 *
 * The owner's changes land at once. Anyone else's number becomes a request the owner
 * approves, so the owner keeps control of who is reachable as staff.
 */
function ContactAndRoleEditor() {
  const { t } = useI18n();
  const { profile, setProfile } = useApp();
  const isOwner = profile?.role === "SUPER_ADMIN";
  const [phone, setPhone] = useState(profile?.phone || "");
  const [role, setRole] = useState(profile?.role || "ADMIN");
  const [busy, setBusy] = useState("");
  const [notice, setNotice] = useState("");
  const [failed, setFailed] = useState("");

  async function savePhone(event) {
    event.preventDefault();
    setBusy("phone");
    setNotice("");
    setFailed("");
    try {
      const result = await api.admin.changeStaffMobile(phone.trim());
      const waiting = result?.status === "PENDING_APPROVAL";
      setNotice(
        waiting
          ? t("Your new number is with the Super Admin for approval.")
          : t("Your mobile number is saved."),
      );
      if (!waiting && profile) setProfile({ ...profile, phone: phone.trim() });
    } catch (error) {
      setFailed(error?.message || t("Could not save the number."));
    } finally {
      setBusy("");
    }
  }

  async function saveRole() {
    setBusy("role");
    setNotice("");
    setFailed("");
    try {
      const result = await api.admin.changeStaffRole(role);
      setNotice(
        role === "SUPER_ADMIN"
          ? t("Your role is now Super Admin.")
          : t("Your role is saved. Sign in again to see the console change."),
      );
      if (profile) setProfile({ ...profile, role: result?.role || role });
    } catch (error) {
      setFailed(error?.message || t("Could not save the role."));
    } finally {
      setBusy("");
    }
  }

  return (
    <form className="admin-form-grid" onSubmit={savePhone}>
      <label>
        {t("Phone")}
        <input
          type="tel"
          inputMode="tel"
          autoComplete="tel"
          maxLength={20}
          value={phone}
          onChange={(event) => setPhone(event.target.value)}
          placeholder="+20 1xx xxx xxxx"
        />
      </label>
      {isOwner ? (
        <label>
          {t("Role")}
          <select
            value={role}
            onChange={(event) => setRole(event.target.value)}
          >
            <option value="SUPER_ADMIN">{t("SUPER_ADMIN")}</option>
            <option value="ADMIN">{t("ADMIN")}</option>
            <option value="STATION_MANAGER">{t("STATION_MANAGER")}</option>
          </select>
        </label>
      ) : null}
      <div className="admin-row-actions" style={{ marginTop: "14px" }}>
        <button
          type="submit"
          className="admin-btn"
          disabled={busy === "phone"}
        >
          {busy === "phone" ? t("Saving…") : t("Save mobile")}
        </button>
        {isOwner ? (
          <button
            type="button"
            className="admin-btn admin-btn--secondary"
            onClick={saveRole}
            disabled={busy === "role"}
          >
            {busy === "role" ? t("Saving…") : t("Save role")}
          </button>
        ) : null}
      </div>
      <p
        role="status"
        aria-live="polite"
        className={failed ? "admin-muted admin-error" : "admin-muted"}
        style={{ margin: "8px 0 0" }}
      >
        {failed || notice}
      </p>
      {!isOwner ? (
        <p className="admin-muted" style={{ margin: "4px 0 0" }}>
          {t("A new number waits for the Super Admin before it takes effect.")}
        </p>
      ) : null}
    </form>
  );
}


function QrLabelsPage() {
  const { t } = useI18n();
  const [stations, setStations] = useState([]);
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(true);
  const [query, setQuery] = useState("");
  const [openStation, setOpenStation] = useState(null);
  const [qr, setQr] = useState("");

  // Stations, not units: a station has one label on it, and a list of sixty thousand
  // PowerBanks is why this page used to crawl.
  useEffect(() => {
    let cancelled = false;
    api.admin
      .stations()
      .then((data) => {
        if (cancelled) return;
        setStations(Array.isArray(data) ? data : data?.content || []);
      })
      .catch((cause) => {
        if (!cancelled) setError(cause.message);
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, []);

  const filtered = useMemo(() => {
    const needle = query.trim().toLowerCase();
    if (!needle) return stations;
    return stations.filter(
      (station) =>
        String(station.name || "").toLowerCase().includes(needle) ||
        String(station.nameAr || "").toLowerCase().includes(needle) ||
        String(station.city || "").toLowerCase().includes(needle),
    );
  }, [stations, query]);

  // Printing a label must not blank the rest of the console when no label is open.
  useEffect(() => {
    if (!openStation) return undefined;
    document.body.classList.add("printing-label");
    return () => document.body.classList.remove("printing-label");
  }, [openStation]);

  const labelUrl = openStation
    ? `${window.location.origin}/scan?s=${encodeURIComponent(openStation.id)}`
    : "";

  useEffect(() => {
    let cancelled = false;
    if (!labelUrl) {
      setQr("");
      return undefined;
    }
    QRCode.toDataURL(labelUrl, { margin: 1, width: 480 })
      .then((url) => !cancelled && setQr(url))
      .catch(() => !cancelled && setQr(""));
    return () => {
      cancelled = true;
    };
  }, [labelUrl]);

  return (
    <Shell kind="admin-qr">
      <PageTitle
        eyebrow={t("Labels")}
        title={t("QR labels")}
        description={t(
          "One label for each station. Open it here, then print it without leaving the page.",
        )}
      />
      {error && (
        <div className="data-banner is-error" role="alert">
          {error}
        </div>
      )}

      <Card title={t("Stations")}>
        <div className="admin-filter" style={{ marginBottom: "14px" }}>
          <label>
            {t("Search stations")}
            <input
              type="search"
              value={query}
              onChange={(event) => setQuery(event.target.value)}
              placeholder={t("Station name or city")}
            />
          </label>
        </div>

        {loading ? (
          <Notice>{t("Loading stations…")}</Notice>
        ) : filtered.length === 0 ? (
          <p className="muted">{t("No station matches that.")}</p>
        ) : (
          <Table
            rows={filtered.slice(0, 200)}
            columns={[
              {
                key: "name",
                label: t("Station"),
                render: (row) => (
                  <strong translate="no">{row.name}</strong>
                ),
              },
              {
                key: "city",
                label: t("City"),
                render: (row) => row.city || "—",
              },
              {
                key: "available",
                label: t("Available"),
                render: (row) =>
                  `${row.availableCount ?? 0} / ${row.totalCapacity ?? 0}`,
              },
              {
                key: "label",
                label: t("Label"),
                render: (row) => (
                  <button
                    type="button"
                    onClick={() => setOpenStation(row)}
                  >
                    {t("Open label")}
                  </button>
                ),
              },
            ]}
          />
        )}
        {filtered.length > 200 ? (
          <p className="muted small">
            {t("Showing the first 200. Search to narrow the list.")}
          </p>
        ) : null}
      </Card>

      {openStation ? (
        <div
          className="qr-modal-backdrop"
          role="dialog"
          aria-modal="true"
          aria-label={t("QR label for {station}", { station: openStation.name })}
          onClick={() => setOpenStation(null)}
        >
          <div className="qr-modal" onClick={(event) => event.stopPropagation()}>
            <div className="qr-label" id="qr-print-area">
              <p className="qr-label-brand">PowerBank Stations</p>
              <h3 translate="no">{openStation.name}</h3>
              {openStation.nameAr ? (
                <p className="qr-label-ar" translate="no">
                  {openStation.nameAr}
                </p>
              ) : null}
              {qr ? (
                <img src={qr} alt={t("QR code for this station")} />
              ) : (
                <p className="muted">{t("Drawing the code…")}</p>
              )}
              <p className="qr-label-hint">
                {t("Scan to rent a PowerBank here")}
              </p>
            </div>
            <div className="qr-modal-actions">
              <button type="button" onClick={() => window.print()}>
                {t("Print this label")}
              </button>
              <button
                type="button"
                className="secondary"
                onClick={() => setOpenStation(null)}
              >
                {t("Close")}
              </button>
            </div>
          </div>
        </div>
      ) : null}
    </Shell>
  );
}


function WalletPage() {
  const { t } = useI18n();
  const { data, loading, error, forbidden, refresh } =
    useAdminData(async () => api.admin.wallet(), []);

  const [form, setForm] = useState(null);
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState(null);
  const [adjust, setAdjust] = useState({ userId: "", amount: "", note: "" });
  const [customerSearch, setCustomerSearch] = useState("");
  const [customerMatches, setCustomerMatches] = useState([]);
  const [chosenCustomer, setChosenCustomer] = useState(null);
  const [receiptView, setReceiptView] = useState(null);

  async function openReceipt(item) {
    try {
      const blob = await api.admin.topUpReceipt(item.id);
      setReceiptView({
        url: URL.createObjectURL(blob),
        name: t("Transfer photo for {name}", {
          name: item.customerName || `#${item.userId}`,
        }),
      });
    } catch (cause) {
      setNotice({ type: "error", text: cause.message });
    }
  }

  useEffect(() => {
    const term = customerSearch.trim();
    if (term.length < 2) {
      setCustomerMatches([]);
      return undefined;
    }
    let live = true;
    const timer = window.setTimeout(() => {
      api.admin
        .customersOverview({ search: term, page: 0, size: 8 })
        .then((value) => live && setCustomerMatches(value?.page?.content || []))
        .catch(() => live && setCustomerMatches([]));
    }, 300);
    return () => {
      live = false;
      window.clearTimeout(timer);
    };
  }, [customerSearch]);

  useEffect(() => {
    if (data?.settings && !form) setForm(data.settings);
  }, [data, form]);

  const settings = form || data?.settings || {};
  const pending = data?.pending || [];

  function setField(key, value) {
    setForm((current) => ({ ...(current || data.settings), [key]: value }));
  }

  async function toggleEnabled() {
    setBusy(true);
    setNotice(null);
    try {
      const next = await api.admin.setWalletEnabled(!data?.settings?.enabled);
      setNotice({
        type: "success",
        text: next.enabled
          ? t("The wallet is on. Rentals now charge the balance.")
          : t("The wallet is off. Nothing is charged."),
      });
      await refresh();
    } catch (cause) {
      setNotice({ type: "error", text: cause.message });
    } finally {
      setBusy(false);
    }
  }

  async function saveSettings(event) {
    event.preventDefault();
    setBusy(true);
    setNotice(null);
    try {
      const saved = await api.admin.saveWalletSettings({
        hourlyPrice: Number(settings.hourlyPrice),
        reserveFee: Number(settings.reserveFee),
        lateFeePerHour: Number(settings.lateFeePerHour),
        warnMinutesBefore: Number(settings.warnMinutesBefore),
        minHours: Number(settings.minHours),
        maxHours: Number(settings.maxHours),
        minTopUp: Number(settings.minTopUp),
        maxTopUp: Number(settings.maxTopUp),
        minBalanceToRent: Number(settings.minBalanceToRent),
        giftPerPoint: Number(settings.giftPerPoint),
      });
      setForm(saved);
      setNotice({ type: "success", text: t("The wallet numbers are saved.") });
      await refresh();
    } catch (cause) {
      setNotice({ type: "error", text: cause.message });
    } finally {
      setBusy(false);
    }
  }

  async function decide(item, approve) {
    setBusy(true);
    setNotice(null);
    try {
      if (approve) await api.admin.approveTopUp(item.id, null);
      else await api.admin.rejectTopUp(item.id, null);
      setNotice({
        type: "success",
        text: approve
          ? t("Top-up approved and added to the balance.")
          : t("Top-up request rejected."),
      });
      await refresh();
    } catch (cause) {
      setNotice({ type: "error", text: cause.message });
    } finally {
      setBusy(false);
    }
  }

  async function submitAdjust(event) {
    event.preventDefault();
    setBusy(true);
    setNotice(null);
    try {
      const result = await api.admin.adjustWallet(
        Number(chosenCustomer?.id || adjust.userId),
        Number(adjust.amount),
        adjust.note.trim() || null,
      );
      setNotice({ type: "success", text: result?.message || t("Balance adjusted.") });
      setAdjust({ userId: "", amount: "", note: "" });
      setChosenCustomer(null);
      setCustomerSearch("");
      await refresh();
    } catch (cause) {
      setNotice({ type: "error", text: cause.message });
    } finally {
      setBusy(false);
    }
  }

  const fields = [
    ["hourlyPrice", t("Price per hour")],
    ["reserveFee", t("Reservation fee")],
    ["lateFeePerHour", t("Late fee per hour")],
    ["warnMinutesBefore", t("Warn this many minutes before the time runs out")],
    ["minHours", t("Fewest hours a customer can buy")],
    ["maxHours", t("Most hours a customer can buy")],
    ["minTopUp", t("Smallest top-up")],
    ["maxTopUp", t("Largest top-up")],
    ["minBalanceToRent", t("Balance needed before reserving")],
    ["giftPerPoint", t("Gift balance for each point")],
  ];

  return (
    <Shell kind="admin-wallet">
      <main id="main-content" className="admin-content">
        <PageTitle
          eyebrow={t("Business")}
          title={t("Wallet")}
          description={t("The numbers customers pay, the top-ups waiting for you, and balance you add by hand.")}
        />

        {forbidden ? (
          <ForbiddenNotice />
        ) : loading ? (
          <Notice>{t("Loading the wallet…")}</Notice>
        ) : error ? (
          <Notice error>{error}</Notice>
        ) : (
          <>
            {notice && <Notice type={notice.type}>{notice.text}</Notice>}

            <Card title={t("Prices and limits")}>
              <form className="admin-form-grid" onSubmit={saveSettings}>
                {fields.map(([key, label]) => (
                  <label key={key}>
                    {label}
                    <input
                      type="number"
                      step={key === "giftPerPoint" ? "0.0001" : "0.01"}
                      min="0"
                      value={settings[key] ?? ""}
                      onChange={(event) => setField(key, event.target.value)}
                    />
                  </label>
                ))}
                <div className="admin-row-actions wide" style={{ justifyContent: "flex-end" }}>
                  <button type="submit" disabled={busy}>
                    {busy ? t("Saving…") : t("Save the numbers")}
                  </button>
                </div>
              </form>
            </Card>

            <Card title={t("Top-up requests waiting")}>
              {pending.length === 0 ? (
                <p className="muted">{t("Nothing is waiting right now.")}</p>
              ) : (
                <Table
                  rows={pending}
                  columns={[
                    { key: "user", label: t("Customer"), render: (item) => `#${item.userId}` },
                    { key: "amount", label: t("Amount"), render: (item) => money(item.amount) },
                    {
                      key: "method",
                      label: t("How they paid"),
                      render: (item) => topUpMethodLabel(item.method, t),
                    },
                    { key: "note", label: t("Note"), render: (item) => item.note || "—" },
                    {
                      key: "actions",
                      label: t("Actions"),
                      render: (item) => (
                        <div className="admin-row-actions">
                          <button type="button" onClick={() => decide(item, true)} disabled={busy}>
                            {t("Approve")}
                          </button>
                          <button
                            type="button"
                            className="secondary"
                            onClick={() => decide(item, false)}
                            disabled={busy}
                          >
                            {t("Reject")}
                          </button>
                        </div>
                      ),
                    },
                  ]}
                />
              )}
            </Card>

            <Card title={t("Top-up log")}>
              {(data?.recent || []).length === 0 ? (
                <p className="muted">{t("No top-up has been asked for yet.")}</p>
              ) : (
                <Table
                  rows={data.recent}
                  columns={[
                    {
                      key: "customer",
                      label: t("Customer"),
                      render: (item) =>
                        item.customerName
                          ? `${item.customerName} · ${item.customerEmail || item.customerPhone || ""}`
                          : `#${item.userId}`,
                    },
                    { key: "amount", label: t("Amount"), render: (item) => money(item.amount) },
                    {
                      key: "method",
                      label: t("How they paid"),
                      render: (item) => topUpMethodLabel(item.method, t),
                    },
                    {
                      key: "status",
                      label: t("Status"),
                      render: (item) => (
                        <span className={`admin-status admin-status--${String(item.status).toLowerCase()}`}>
                          {t(item.status)}
                        </span>
                      ),
                    },
                    {
                      key: "createdAt",
                      label: t("Asked"),
                      render: (item) => date(item.createdAt),
                    },
                    {
                      key: "decidedAt",
                      label: t("Decided"),
                      render: (item) => (item.decidedAt ? date(item.decidedAt) : "—"),
                    },
                    {
                      key: "receipt",
                      label: t("Transfer photo"),
                      render: (item) =>
                        item.hasReceipt ? (
                          <button
                            type="button"
                            className="secondary"
                            onClick={() => openReceipt(item)}
                          >
                            {t("View")}
                          </button>
                        ) : (
                          "—"
                        ),
                    },
                  ]}
                />
              )}
            </Card>

            <Card title={t("Put balance on an account")}>
              <form className="admin-form-grid" onSubmit={submitAdjust}>
                <label className="wide">
                  {t("Find the customer")}
                  <input
                    type="search"
                    value={customerSearch}
                    onChange={(event) => setCustomerSearch(event.target.value)}
                    placeholder={t("Name, email or phone")}
                  />
                </label>
                {chosenCustomer ? (
                  <p className="admin-muted wide" style={{ margin: 0 }}>
                    {t("Chosen")}:{" "}
                    <strong>
                      {chosenCustomer.fullName || `#${chosenCustomer.id}`}
                    </strong>
                    {chosenCustomer.email ? ` · ${chosenCustomer.email}` : ""}
                    {chosenCustomer.phone ? ` · ${chosenCustomer.phone}` : ""}{" "}
                    <button
                      type="button"
                      className="secondary"
                      onClick={() => setChosenCustomer(null)}
                    >
                      {t("Change")}
                    </button>
                  </p>
                ) : customerMatches.length ? (
                  <ul className="admin-pick-list wide">
                    {customerMatches.map((row) => (
                      <li key={row.id}>
                        <button
                          type="button"
                          className="admin-pick"
                          onClick={() => setChosenCustomer(row)}
                        >
                          <strong>{row.fullName || `#${row.id}`}</strong>
                          <span>
                            {row.email || "—"}
                            {row.phone ? ` · ${row.phone}` : ""}
                          </span>
                        </button>
                      </li>
                    ))}
                  </ul>
                ) : customerSearch.trim().length >= 2 ? (
                  <p className="admin-muted wide" style={{ margin: 0 }}>
                    {t("No customer matches that.")}
                  </p>
                ) : null}
                <label>
                  {t("Amount (a minus takes money out)")}
                  <input
                    type="number"
                    step="0.01"
                    value={adjust.amount}
                    onChange={(event) => setAdjust((c) => ({ ...c, amount: event.target.value }))}
                    required
                  />
                </label>
                <label className="wide">
                  {t("Reason")}
                  <input
                    type="text"
                    value={adjust.note}
                    onChange={(event) => setAdjust((c) => ({ ...c, note: event.target.value }))}
                    placeholder={t("Why the balance is changing")}
                  />
                </label>
                <div className="admin-row-actions wide" style={{ justifyContent: "flex-end" }}>
                  <button
                    type="submit"
                    disabled={busy || !(chosenCustomer?.id || adjust.userId)}
                  >
                    {busy ? t("Saving…") : t("Adjust the balance")}
                  </button>
                </div>
              </form>
            </Card>
          </>
        )}
        <PhotoLightbox
          item={receiptView}
          onClose={() => {
            if (receiptView?.url) URL.revokeObjectURL(receiptView.url);
            setReceiptView(null);
          }}
        />
      </main>
    </Shell>
  );
}


/**
 * The customer book: everyone registered on the site, with what they spent, what they
 * hold now and their points. The numbers come from the wallet and point rows the
 * customer's own pages read, so the two can never disagree.
 */
function CustomersPage() {
  const { t } = useI18n();
  const [search, setSearch] = useState("");
  const [page, setPage] = useState(0);
  const [term, setTerm] = useState("");
  const [toDelete, setToDelete] = useState(null);
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState(null);

  const { data, loading, error, forbidden, refresh } = useAdminData(
    async () => api.admin.customersOverview({ search: term, page, size: 25 }),
    [term, page],
  );

  async function confirmDelete() {
    if (!toDelete) return;
    setBusy(true);
    setNotice(null);
    try {
      await api.admin.deleteCustomer(toDelete.id);
      setNotice({
        type: "success",
        text: t("The account is deleted. Its history is kept, and the same email brings it back."),
      });
      setToDelete(null);
      await refresh();
    } catch (cause) {
      setNotice({ type: "error", text: cause.message });
      setToDelete(null);
    } finally {
      setBusy(false);
    }
  }

  const rows = data?.page?.content || [];
  const summary = data?.summary || {};
  const totalPages = data?.page?.totalPages || 0;

  return (
    <Shell kind="admin-customers">
      <main id="main-content" className="admin-content">
        <PageTitle
          eyebrow={t("Business")}
          title={t("Customers")}
          description={t("Everyone registered on the site: what they spent, what they hold, and their points.")}
        />

        {forbidden ? (
          <ForbiddenNotice />
        ) : (
          <>
            {error && <Notice error>{error}</Notice>}

            <div className="report-metrics">
              {[
                [t("Customers"), summary.customers ?? "—"],
                [t("Active accounts"), summary.active ?? "—"],
                [t("Spent in total"), money(summary.spent)],
                [t("Held in wallets"), money(summary.balance)],
                [t("Gift balance held"), money(summary.giftBalance)],
                [t("Points outstanding"), summary.points ?? "—"],
              ].map(([label, value]) => (
                <article className="admin-card report-metric" key={label}>
                  <span>{label}</span>
                  <strong>{loading ? "…" : value}</strong>
                </article>
              ))}
            </div>

            {notice && <Notice type={notice.type}>{notice.text}</Notice>}

            <Card title={t("Registered customers")}>
              <form
                className="admin-filter"
                style={{ marginBottom: "14px" }}
                onSubmit={(event) => {
                  event.preventDefault();
                  setPage(0);
                  setTerm(search.trim());
                }}
              >
                <label>
                  {t("Search customers")}
                  <input
                    type="search"
                    value={search}
                    onChange={(event) => setSearch(event.target.value)}
                    placeholder={t("Name, email or phone")}
                  />
                </label>
                <button type="submit">{t("Search")}</button>
              </form>

              {loading ? (
                <Notice>{t("Loading customers…")}</Notice>
              ) : (
                <Table
                  rows={rows}
                  columns={[
                    {
                      key: "name",
                      label: t("Customer"),
                      render: (row) => (
                        <>
                          <strong>{row.fullName}</strong>
                          <small>{row.email}</small>
                        </>
                      ),
                    },
                    { key: "phone", label: t("Phone"), render: (row) => row.phone || "—" },
                    {
                      key: "status",
                      label: t("Status"),
                      render: (row) => statusLabel(row.status, t),
                    },
                    {
                      key: "spent",
                      label: t("Spent"),
                      render: (row) => money(row.spent),
                    },
                    {
                      key: "balance",
                      label: t("Balance"),
                      render: (row) => (
                        <>
                          <strong>{money(Number(row.balance) + Number(row.giftBalance))}</strong>
                          <small>
                            {money(row.balance)} + {money(row.giftBalance)} {t("gift")}
                          </small>
                        </>
                      ),
                    },
                    { key: "points", label: t("Points"), render: (row) => row.points },
                    { key: "rentals", label: t("Rentals"), render: (row) => row.rentals },
                    {
                      key: "joined",
                      label: t("Joined"),
                      render: (row) => (row.joinedAt ? dayOnly(row.joinedAt) : "—"),
                    },
                    {
                      key: "last",
                      label: t("Last seen"),
                      render: (row) =>
                        row.lastLoginAt
                          ? dayOnly(row.lastLoginAt)
                          : row.lastRentalAt
                            ? `${t("Last rental")} ${dayOnly(row.lastRentalAt)}`
                            : "—",
                    },
                    {
                      key: "actions",
                      label: t("Actions"),
                      render: (row) => (
                        <button
                          type="button"
                          className="danger"
                          onClick={() => setToDelete(row)}
                        >
                          {t("Delete")}
                        </button>
                      ),
                    },
                  ]}
                />
              )}

              {totalPages > 1 && (
                <div className="admin-row-actions" style={{ justifyContent: "flex-end", marginTop: "14px" }}>
                  <button
                    type="button"
                    className="secondary"
                    disabled={page === 0}
                    onClick={() => setPage((current) => Math.max(0, current - 1))}
                  >
                    {t("Previous")}
                  </button>
                  <span className="admin-muted">
                    {page + 1} / {totalPages}
                  </span>
                  <button
                    type="button"
                    className="secondary"
                    disabled={page + 1 >= totalPages}
                    onClick={() => setPage((current) => current + 1)}
                  >
                    {t("Next")}
                  </button>
                </div>
              )}
            </Card>
          </>
        )}
        <ConfirmDialog
          open={Boolean(toDelete)}
          title={t("Delete this customer account?")}
          message={t(
            "The account is removed: it disappears from this list and cannot sign in. Its rentals, wallet, points and history stay in the database, so if the same person registers again with the same email they continue on their own data.",
          )}
          confirmLabel={t("Delete the account")}
          danger
          busy={busy}
          onConfirm={confirmDelete}
          onCancel={() => !busy && setToDelete(null)}
        />
      </main>
    </Shell>
  );
}

export default function AdminManagementPage({ kind }) {
  if (kind === "admin") return <StationManagementPage />;
  if (kind === "admin-map") return <AdminMapPage />;
  if (kind === "admin-profile") return <AdminProfilePage />;
  if (kind === "admin-dashboard") return <DashboardPage />;
  if (kind === "admin-inventory") return <InventoryPage />;
  if (kind === "admin-qr") return <QrLabelsPage />;
  if (kind === "admin-pricing") return <PricingPage />;
  if (kind === "admin-returns") return <ReturnsPage />;
  if (kind === "admin-users") return <UsersPage />;
  if (kind === "admin-wallet") return <WalletPage />;
  if (kind === "admin-customers") return <CustomersPage />;
  if (kind === "admin-audit") return <AuditPage />;
  if (kind === "admin-maintenance")
    return <MaintenancePage />;
  if (kind === "admin-reports") return <ReportsPage />;
  return <SettingsPage />;
}

/**
 * Two-factor sign-in and the devices signed in to this account.
 * Turning it on shows the recovery codes once; turning it off or replacing the codes
 * always needs a current code, so a borrowed session cannot change them.
 */
function SecurityCard() {
  const { t } = useI18n();
  const [state, setState] = useState({ enabled: false, left: 0, loading: true });
  const [setup, setSetup] = useState(null);
  const [codes, setCodes] = useState(null);
  const [code, setCode] = useState("");
  const [busy, setBusy] = useState("");
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [sessions, setSessions] = useState([]);

  const refresh = useCallback(async () => {
    try {
      const [status, list] = await Promise.all([
        api.customer.twoFactor.status(),
        api.customer.sessions.list().catch(() => []),
      ]);
      setState({ enabled: Boolean(status?.enabled), left: Number(status?.recoveryCodesLeft || 0), loading: false });
      setSessions(Array.isArray(list) ? list : []);
    } catch (cause) {
      setError(cause.message);
      setState((previous) => ({ ...previous, loading: false }));
    }
  }, []);

  useEffect(() => {
    refresh();
  }, [refresh]);

  async function run(label, action) {
    setBusy(label);
    setError("");
    setNotice("");
    try {
      return await action();
    } catch (cause) {
      setError(cause.message);
      return null;
    } finally {
      setBusy("");
    }
  }

  return (
    <>
      <Card title={t("Two-factor sign-in")}>
        {error ? <Notice error>{error}</Notice> : null}
        {notice ? <Notice>{notice}</Notice> : null}
        <p className="muted small">
          {state.enabled
            ? t("Two-factor is on. Signing in asks for a code from your authenticator app.")
            : t("Two-factor is off. Turning it on asks for a code at every sign-in.")}
          {state.enabled ? ` ${t("Recovery codes left: {n}.", { n: state.left })}` : ""}
        </p>

        {setup ? (
          <div className="security-setup">
            <p className="muted small">{t("Add this key to your authenticator app, then enter the code it shows.")}</p>
            <code className="security-secret">{setup.secret}</code>
            <p className="muted small">{t("Or open this link on the phone that has the app:")}</p>
            <code className="security-uri">{setup.otpauthUri}</code>
            <label className="profile-field">
              <span>{t("Code from the app")}</span>
              <input value={code} onChange={(event) => setCode(event.target.value)} inputMode="numeric" maxLength={8} placeholder="123456" />
            </label>
            <div className="security-actions">
              <button
                type="button"
                className="admin-btn"
                disabled={Boolean(busy) || code.trim().length < 6}
                onClick={() =>
                  run("enable", async () => {
                    const result = await api.customer.twoFactor.enable(code.trim());
                    setSetup(null);
                    setCode("");
                    setCodes(result?.recoveryCodes || []);
                    setNotice(t("Two-factor is on. Keep the recovery codes below somewhere safe."));
                    await refresh();
                  })
                }
              >{busy === "enable" ? t("Turning on…") : t("Confirm and turn on")}</button>
              <button type="button" className="admin-btn admin-btn--secondary" onClick={() => { setSetup(null); setCode(""); }}>
                {t("Cancel")}
              </button>
            </div>
          </div>
        ) : null}

        {codes && codes.length ? (
          <div className="security-codes">
            <p><strong>{t("Recovery codes")}</strong> {t("Each one works once. This is the only time they are shown.")}</p>
            <ul>
              {codes.map((value) => <li key={value}><code>{value}</code></li>)}
            </ul>
            <button type="button" className="admin-btn admin-btn--secondary" onClick={() => setCodes(null)}>
              {t("I saved them")}
            </button>
          </div>
        ) : null}

        {!setup && !codes ? (
          <div className="security-actions">
            {state.enabled ? (
              <>
                <label className="profile-field">
                  <span>{t("Current code")}</span>
                  <input value={code} onChange={(event) => setCode(event.target.value)} inputMode="numeric" maxLength={20} placeholder="123456" />
                </label>
                <button
                  type="button"
                  className="admin-btn admin-btn--secondary"
                  disabled={Boolean(busy) || code.trim().length < 6}
                  onClick={() =>
                    run("recover", async () => {
                      const result = await api.customer.twoFactor.newRecoveryCodes(code.trim());
                      setCode("");
                      setCodes(result?.recoveryCodes || []);
                      setNotice(t("New recovery codes created. The old ones no longer work."));
                      await refresh();
                    })
                  }
                >{t("New recovery codes")}</button>
                <button
                  type="button"
                  className="admin-btn admin-btn--secondary"
                  disabled={Boolean(busy) || code.trim().length < 6}
                  onClick={() =>
                    run("disable", async () => {
                      await api.customer.twoFactor.disable(code.trim());
                      setCode("");
                      setNotice(t("Two-factor is off for this account."));
                      await refresh();
                    })
                  }
                >{t("Turn off")}</button>
              </>
            ) : (
              <button
                type="button"
                className="admin-btn"
                disabled={Boolean(busy) || state.loading}
                onClick={() =>
                  run("setup", async () => {
                    const result = await api.customer.twoFactor.setup();
                    setSetup(result);
                    setCode("");
                  })
                }
              >{busy === "setup" ? t("Preparing…") : t("Turn on two-factor")}</button>
            )}
          </div>
        ) : null}
      </Card>

      <Card title={t("Signed-in devices")}>
        <p className="muted small">{t("Signing a device out ends its session straight away.")}</p>
        <ul className="session-list">
          {sessions.map((session) => (
            <li key={session.id} className="session-row">
              <div>
                <strong>{session.device || t("Unknown device")}</strong>
                <span className="muted small">
                  {session.current ? ` · ${t("This device")}` : ""}
                  {session.ip ? ` · ${session.ip}` : ""}
                  {session.lastSeenAt ? ` · ${new Date(session.lastSeenAt).toLocaleString()}` : ""}
                </span>
              </div>
              {session.current ? null : (
                <button
                  type="button"
                  className="admin-btn admin-btn--secondary"
                  disabled={Boolean(busy)}
                  onClick={() =>
                    run(`revoke-${session.id}`, async () => {
                      await api.customer.sessions.revoke(session.id);
                      setNotice(t("That device is signed out."));
                      await refresh();
                    })
                  }
                >{t("Sign out")}</button>
              )}
            </li>
          ))}
        </ul>
        {sessions.filter((session) => !session.current).length ? (
          <button
            type="button"
            className="admin-btn admin-btn--secondary"
            disabled={Boolean(busy)}
            onClick={() =>
              run("revoke-others", async () => {
                await api.customer.sessions.revokeOthers();
                setNotice(t("Every other device is signed out."));
                await refresh();
              })
            }
          >{t("Sign out other devices")}</button>
        ) : null}
      </Card>
    </>
  );
}
