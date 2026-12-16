import {
  useCallback,
  useEffect,
  useRef,
  useState,
} from "react";
import { Link, useNavigate } from "react-router-dom";
import L from "leaflet";
import "leaflet/dist/leaflet.css";
import "../styles/admin-shell.css";
import "../styles/admin-management.css";
import { api } from "../../shared/services/api.js";
import { useApp } from "../../shared/context/AppContext.jsx";
import Modal from "../../shared/components/Modal.jsx";
import ConfirmDialog from "../../shared/components/ConfirmDialog.jsx";
import {
  BoltIcon,
  ImageIcon,
  LockIcon,
  LogOutIcon,
  MoonIcon,
  SunIcon,
} from "../../shared/components/Icons.jsx";

const links = [
  { slug: "admin-dashboard", label: "Dashboard" },
  { group: "Operations" },
  { slug: "admin", label: "Stations" },
  { slug: "admin-map", label: "Stations map" },
  { slug: "admin-inventory", label: "Inventory" },
  { slug: "admin-maintenance", label: "Maintenance" },
  { group: "Bookings" },
  { slug: "admin-returns", label: "Returns" },
  { group: "Business" },
  { slug: "admin-pricing", label: "Pricing" },
  { slug: "admin-users", label: "Users & access" },
  { group: "System" },
  { slug: "admin-audit", label: "Audit log" },
  { slug: "admin-reports", label: "Reports" },
  { slug: "admin-settings", label: "Settings" },
];

const money = (value) =>
  new Intl.NumberFormat("en-EG", {
    style: "currency",
    currency: "EGP",
    maximumFractionDigits: 2,
  }).format(Number(value || 0));

const date = (value) =>
  value ? new Date(value).toLocaleString("en-EG") : "—";

const rowsOf = (value) =>
  Array.isArray(value)
    ? value
    : value?.content || value?.items || [];

function Shell({ kind, children }) {
  const navigate = useNavigate();
  const { signedIn, theme, toggleTheme, logout } = useApp();

  async function handleLogout() {
    await logout();
    navigate("/pages/admin/admin-login.html");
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
          <h1>Staff sign in required</h1>
          <p>
            Sign in with an assigned staff account to access
            the PowerBank Stations operations console.
          </p>
          <Link
            className="login-required-button"
            to={`/pages/admin/admin-login.html?next=${encodeURIComponent(window.location.pathname + window.location.search)}`}
          >
            Sign in as staff
          </Link>
        </section>
      </main>
    );
  }

  return (
    <div className="admin-layout">
      <a className="skip-link" href="#main-content">
        Skip to main content
      </a>

      <aside className="admin-sidebar">
        <Link
          className="admin-brand"
          to="/pages/admin/admin-dashboard.html"
        >
          <span className="bolt" aria-hidden="true">
            <BoltIcon size={18} />
          </span>
          <span>
            PowerBank Stations<small>NETWORK OS</small>
          </span>
        </Link>

        <nav aria-label="Administration">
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
                to={`/pages/admin/${item.slug}.html`}
                aria-current={
                  item.slug === kind ? "page" : undefined
                }
                key={item.slug}
              >
                {item.label}
              </Link>
            ),
          )}
        </nav>
      </aside>

      <div className="admin-main">
        <header className="admin-topbar">
          <span className="admin-kicker">
            Staff console
          </span>
          <div className="admin-topbar-actions">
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
                theme === "dark"
                  ? "Light mode"
                  : "Dark mode"
              }
              onClick={toggleTheme}
            >
              {theme === "dark" ? (
                <SunIcon size={17} />
              ) : (
                <MoonIcon size={17} />
              )}
            </button>
            <Link
              className="admin-user"
              to="/pages/admin/admin-profile.html"
            >
              My profile
            </Link>
            <button
              type="button"
              className="customer-signout-btn"
              aria-label="Sign out"
              title="Sign out"
              onClick={handleLogout}
            >
              <LogOutIcon size={16} />
            </button>
          </div>
        </header>
        {children}
      </div>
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
  if (!rows.length)
    return <Notice>No records found.</Notice>;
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
                  {c.render
                    ? c.render(row, i)
                    : String(row[c.key] ?? "—")}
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
  return (
    <Card title="Staff access required">
      <Notice error>
        Your signed-in account does not have staff
        permissions for this page.
      </Notice>
      <div className="admin-row-actions">
        <Link
          className="admin-btn"
          to="/pages/admin/admin-login.html"
        >
          Switch to staff account
        </Link>
      </div>
    </Card>
  );
}

function AuditPage() {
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
          eyebrow="System history"
          title="Audit log"
          description="Review administrative changes and service activity."
        />
        {forbidden ? (
          <ForbiddenNotice />
        ) : (
          <>
            <Card title="Filter activity">
              <form
                className="admin-filter"
                onSubmit={(e) => {
                  e.preventDefault();
                  setQuery({ ...filters, page: 0 });
                }}
              >
                {[
                  { key: "actor", label: "Actor name" },
                  { key: "action", label: "Action" },
                  {
                    key: "entityType",
                    label: "Record type",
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
                <button type="submit">Apply filters</button>
              </form>
            </Card>
            <Card title="Recent activity">
              {loading ? (
                <Notice>Loading audit entries…</Notice>
              ) : error ? (
                <Notice error>{error}</Notice>
              ) : (
                <Table
                  rows={rows}
                  columns={[
                    {
                      key: "createdAt",
                      label: "Date",
                      render: (r) => date(r.createdAt),
                    },
                    {
                      key: "actorName",
                      label: "Staff member",
                    },
                    { key: "action", label: "Action" },
                    { key: "entityType", label: "Record" },
                    { key: "entityId", label: "Reference" },
                    { key: "result", label: "Result" },
                    {
                      key: "details",
                      label: "Details",
                      render: (r) => {
                        if (!r.details) return "—";
                        try {
                          const parsed = JSON.parse(
                            r.details,
                          );
                          if (
                            parsed &&
                            typeof parsed === "object"
                          ) {
                            return Object.entries(parsed)
                              .map(([k, v]) => `${k}: ${v}`)
                              .join(" · ");
                          }
                        } catch {
                          /* fall through */
                        }
                        return String(r.details);
                      },
                    },
                  ]}
                />
              )}
              <div className="admin-pagination">
                <p className="admin-muted">
                  {data?.totalElements ?? rows.length}{" "}
                  entries · Page {currentPage + 1} of{" "}
                  {Math.max(1, totalPages)}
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
                  >
                    Previous
                  </button>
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
                  >
                    Next
                  </button>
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
    const target = String(fd.get("target") || "");
    if (!target) {
      setNotice({
        type: "error",
        text: "Select a station or PowerBank.",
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
      setNotice({
        type: "success",
        text: "Maintenance request created.",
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
        text: "Maintenance status updated.",
      });
      refresh();
    } catch (err) {
      setNotice({ type: "error", text: err.message });
    } finally {
      setSaving(false);
    }
  }

  const rows = rowsOf(data);

  return (
    <Shell kind="admin-maintenance">
      <main id="main-content" className="admin-content">
        <PageTitle
          eyebrow="Operations"
          title="Maintenance"
          description="Track station and PowerBank repair work."
        />
        {forbidden ? (
          <ForbiddenNotice />
        ) : (
          <>
            <Card title="Create maintenance request">
              <form
                className="admin-form-grid"
                onSubmit={create}
              >
                <label>
                  Station or PowerBank
                  <select
                    name="target"
                    required
                    defaultValue=""
                  >
                    <option value="" disabled>
                      Select a target
                    </option>
                    <optgroup label="Stations">
                      {assets.stations.map((s) => (
                        <option
                          key={`s${s.id}`}
                          value={`station:${s.id}`}
                        >
                          {s.name} · {s.city}
                        </option>
                      ))}
                    </optgroup>
                    <optgroup label="PowerBanks">
                      {assets.banks.map((b) => (
                        <option
                          key={`b${b.id}`}
                          value={`bank:${b.id}`}
                        >
                          {b.serialNumber || b.serial} ·{" "}
                          {b.status}
                        </option>
                      ))}
                    </optgroup>
                  </select>
                </label>
                <label>
                  Priority
                  <select
                    name="priority"
                    defaultValue="MEDIUM"
                  >
                    <option>LOW</option>
                    <option>MEDIUM</option>
                    <option>HIGH</option>
                  </select>
                </label>
                <label className="wide">
                  Issue description
                  <textarea
                    name="issueDescription"
                    maxLength={4000}
                    required
                    rows={3}
                  />
                </label>
                <label className="wide">
                  Initial note
                  <textarea
                    name="note"
                    maxLength={2000}
                    rows={2}
                  />
                </label>
                <button type="submit" disabled={saving}>
                  {saving ? "Saving…" : "Create request"}
                </button>
              </form>
            </Card>

            <Card title="Maintenance queue">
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
                <label>
                  Status
                  <select name="status" defaultValue="">
                    <option value="">All statuses</option>
                    {[
                      "OPEN",
                      "ASSIGNED",
                      "IN_PROGRESS",
                      "COMPLETED",
                      "CANCELLED",
                    ].map((v) => (
                      <option key={v}>{v}</option>
                    ))}
                  </select>
                </label>
                <label>
                  Search
                  <input
                    name="query"
                    placeholder="Reference, issue or asset…"
                  />
                </label>
                <button type="submit">Filter</button>
              </form>

              {notice && (
                <Notice type={notice.type}>
                  {notice.text}
                </Notice>
              )}

              {loading ? (
                <Notice>Loading requests…</Notice>
              ) : error ? (
                <Notice error>{error}</Notice>
              ) : (
                <Table
                  rows={rows}
                  columns={[
                    {
                      key: "reference",
                      label: "Reference",
                    },
                    {
                      key: "target",
                      label: "Target",
                      render: (r) =>
                        r.stationName ||
                        r.powerBankSerial ||
                        "—",
                    },
                    {
                      key: "issueDescription",
                      label: "Issue",
                    },
                    { key: "priority", label: "Priority" },
                    { key: "status", label: "Status" },
                    {
                      key: "assigneeName",
                      label: "Assigned to",
                    },
                    {
                      key: "createdAt",
                      label: "Created",
                      render: (r) => date(r.createdAt),
                    },
                    {
                      key: "actions",
                      label: "Update",
                      render: (r) => (
                        <span className="admin-row-actions">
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
                                {status.replaceAll(
                                  "_",
                                  " ",
                                )}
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
          title={`Update ${promptTarget?.row?.reference || "request"}`}
          message={`Change status to ${promptTarget?.status?.replaceAll("_", " ") || ""}?`}
          promptLabel="Optional note"
          promptPlaceholder="Add a maintenance note…"
          confirmLabel="Update status"
          busy={saving}
          onConfirm={submitTransition}
          onCancel={() => !saving && setPromptTarget(null)}
        />
      </main>
    </Shell>
  );
}

function ReportsPage() {
  const { data, loading, error, forbidden } = useAdminData(
    () => api.admin.reports(),
    [],
  );
  const summary = data?.[0] || {};
  const monthly = rowsOf(data?.[1]);
  const stations = rowsOf(data?.[2]);

  const metrics = [
    ["Stations", summary.station_count],
    ["Active stations", summary.active_stations],
    ["PowerBanks available", summary.available_powerbanks],
    ["Active rentals", summary.active_rentals],
    ["Completed rentals", summary.completed_rentals],
    ["Pending returns", summary.pending_returns],
    ["Open maintenance", summary.open_maintenance],
    ["Total revenue", money(summary.revenue_total)],
  ];

  return (
    <Shell kind="admin-reports">
      <main id="main-content" className="admin-content">
        <PageTitle
          eyebrow="Operations report"
          title="Reports"
          description="Rental activity, revenue, and station usage."
          actions={
            <button
              type="button"
              className="admin-btn"
              onClick={() => window.print()}
            >
              Print report
            </button>
          }
        />
        {forbidden ? (
          <ForbiddenNotice />
        ) : loading ? (
          <Notice>Loading reports…</Notice>
        ) : error ? (
          <Notice error>{error}</Notice>
        ) : (
          <>
            <div className="report-metrics">
              {metrics.map(([label, value]) => (
                <article
                  className="admin-card report-metric"
                  key={label}
                >
                  <span>{label}</span>
                  <strong>{value ?? "—"}</strong>
                </article>
              ))}
            </div>
            <Card title="Monthly rentals and revenue">
              <Table
                rows={monthly}
                columns={[
                  { key: "month", label: "Month" },
                  { key: "rentals", label: "Rentals" },
                  { key: "completed", label: "Completed" },
                  {
                    key: "revenue",
                    label: "Revenue",
                    render: (r) => money(r.revenue),
                  },
                ]}
              />
            </Card>
            <Card title="Station usage">
              <Table
                rows={stations}
                columns={[
                  { key: "name", label: "Station" },
                  { key: "city", label: "City" },
                  { key: "rental_count", label: "Rentals" },
                  {
                    key: "revenue",
                    label: "Revenue",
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

const settingFields = [
  ["support_email", "Support email", "email"],
  ["support_phone", "Support phone", "tel"],
  ["default_city", "Default city", "text"],
  ["map_center_latitude", "Map center latitude", "number"],
  [
    "map_center_longitude",
    "Map center longitude",
    "number",
  ],
  [
    "default_search_radius_km",
    "Default radius (km)",
    "number",
  ],
];

function SettingsPage() {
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
        text: "Settings saved.",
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
          eyebrow="Network preferences"
          title="Settings"
          description="Configure account, map, and service preferences."
        />
        {forbidden ? (
          <ForbiddenNotice />
        ) : loading ? (
          <Notice>Loading settings…</Notice>
        ) : error ? (
          <Notice error>{error}</Notice>
        ) : (
          <Card title="Network settings">
            <form
              className="admin-form-grid"
              onSubmit={save}
            >
              {settingFields.map(([key, label, type]) => (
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
                  {saving ? "Saving…" : "Save settings"}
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
  const { data, loading, error, forbidden } =
    useAdminData(async () => {
      const [stations, returns] = await Promise.all([
        api.admin.stations(),
        api.admin.returns("PENDING_REVIEW"),
      ]);
      const availability = await Promise.all(
        stations.map((station) =>
          api.stations
            .availability(station.id)
            .catch(() => null),
        ),
      );
      return { stations, returns, availability };
    }, []);

  const stations = data?.stations || [];
  const availability = data?.availability || [];
  const active = stations.filter(
    (station) => station.status === "ACTIVE",
  ).length;
  const available = stations.reduce(
    (sum, station) =>
      sum + Number(station.availableCount || 0),
    0,
  );
  const freeSlots = availability.reduce(
    (sum, item) => sum + Number(item?.returnSlotsLeft || 0),
    0,
  );

  return (
    <Shell kind="admin-dashboard">
      <main id="main-content" className="admin-content">
        <PageTitle
          eyebrow="Service overview"
          title="Network operations"
          description="Live counts built from station and return records."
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
                to="/pages/admin/admin-returns.html"
              >
                Pending returns
              </Link>
              <Link
                className="admin-btn admin-btn--secondary"
                to="/pages/admin/admin-maintenance.html"
              >
                Maintenance
              </Link>
              <Link
                className="admin-btn"
                to="/pages/admin/admin.html"
              >
                Manage stations →
              </Link>
            </div>
          }
        />
        {forbidden ? (
          <ForbiddenNotice />
        ) : (
          <>
            {error && <Notice error>{error}</Notice>}
            <div className="report-metrics">
              {[
                [
                  "Stations",
                  loading ? "…" : stations.length,
                  `${active} active · ${stations.length - active} inactive`,
                ],
                [
                  "Available PowerBanks",
                  loading ? "…" : available,
                  "Ready for a customer",
                ],
                [
                  "Return capacity",
                  loading ? "…" : freeSlots,
                  "Free docking slots",
                ],
                [
                  "Pending returns",
                  loading
                    ? "…"
                    : rowsOf(data?.returns).length,
                  "Awaiting staff review",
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
            <Card title="Station health">
              <p className="admin-muted">
                Availability and docking capacity for each
                station.
              </p>
              {loading ? (
                <Notice>Loading stations…</Notice>
              ) : (
                !error && (
                  <Table
                    rows={stations}
                    columns={[
                      {
                        key: "name",
                        label: "Station",
                        render: (row) => (
                          <>
                            <strong>{row.name}</strong>
                            <small>{row.city}</small>
                          </>
                        ),
                      },
                      {
                        key: "availableCount",
                        label: "Available",
                        render: (row) =>
                          `${row.availableCount ?? 0} / ${row.totalCapacity ?? 0}`,
                      },
                      {
                        key: "returnSlotsLeft",
                        label: "Return capacity",
                        render: (_, index) =>
                          availability[index]
                            ?.returnSlotsLeft ?? "—",
                      },
                      { key: "status", label: "Status" },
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

function InventoryPage() {
  const { data, loading, error, forbidden, refresh } =
    useAdminData(async () => {
      const stations = await api.admin.stations();
      const availability = await Promise.all(
        stations.map((station) =>
          api.stations
            .availability(station.id)
            .catch(() => null),
        ),
      );
      return { stations, availability };
    }, []);
  const [search, setSearch] = useState("");
  const [addBanksTarget, setAddBanksTarget] =
    useState(null);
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
        text: "Enter a whole number between 1 and 50.",
        error: true,
      });
      return;
    }
    setSaving(true);
    setNotice(null);
    try {
      await api.admin.addBanks(addBanksTarget.id, count);
      setNotice({
        text: `Added ${count} PowerBank(s) to ${addBanksTarget.name}.`,
        error: false,
      });
      setAddBanksTarget(null);
      refresh();
    } catch (err) {
      setNotice({
        text: err.message || "Could not add PowerBanks.",
        error: true,
      });
    } finally {
      setSaving(false);
    }
  };

  const stations = data?.stations || [];
  const availability = data?.availability || [];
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
  const free = availability.reduce(
    (sum, item) => sum + Number(item?.returnSlotsLeft || 0),
    0,
  );
  const rows = stations
    .map((station, index) => ({
      station,
      slots: availability[index]?.returnSlotsLeft,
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
          eyebrow="Operations"
          title="Inventory"
          description="Track PowerBank availability and return capacity at every station."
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
                ["Available", available],
                ["Capacity", capacity],
                ["Free return slots", free],
                [
                  "Low stock stations",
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
            <Card title="Station inventory">
              <div
                className="admin-filter"
                style={{ marginBottom: "14px" }}
              >
                <label>
                  Search stations
                  <input
                    value={search}
                    onChange={(event) =>
                      setSearch(event.target.value)
                    }
                    placeholder="Name, city, or address…"
                  />
                </label>
              </div>
              {loading ? (
                <Notice>Loading inventory…</Notice>
              ) : (
                !error && (
                  <Table
                    rows={rows}
                    columns={[
                      {
                        key: "name",
                        label: "Station",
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
                        label: "Available",
                        render: ({ station }) =>
                          station.availableCount ?? 0,
                      },
                      {
                        key: "capacity",
                        label: "Capacity",
                        render: ({ station }) =>
                          station.totalCapacity ?? 0,
                      },
                      {
                        key: "slots",
                        label: "Return slots",
                        render: ({ slots }) => slots ?? "—",
                      },
                      {
                        key: "status",
                        label: "Status",
                        render: ({ station }) =>
                          station.status,
                      },
                      {
                        key: "actions",
                        label: "Actions",
                        render: ({ station }) => (
                          <button
                            type="button"
                            className="admin-btn admin-btn--secondary"
                            disabled={saving}
                            onClick={() =>
                              setAddBanksTarget(station)
                            }
                          >
                            + Add PowerBanks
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
          title={`Add PowerBanks to ${addBanksTarget?.name || ""}`}
          message="Enter how many new PowerBank units to add to this station (1–50)."
          promptLabel="Number of PowerBanks"
          defaultValue="4"
          promptRequired
          confirmLabel="Add units"
          busy={saving}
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
  const { data, loading, error, forbidden, refresh } =
    useAdminData(() => api.admin.pricing(), []);
  const [showForm, setShowForm] = useState(false);
  const [saving, setSaving] = useState(false);
  const [notice, setNotice] = useState(null);
  const [activateId, setActivateId] = useState(null);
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
        text: "Daily maximum cannot be lower than the price per minute.",
      });
      return;
    }
    setSaving(true);
    setNotice(null);
    try {
      await api.admin.createPricing(payload);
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
        text: "Pricing plan saved. Activate it when ready.",
      });
      await refresh();
    } catch (cause) {
      setNotice({ type: "error", text: cause.message });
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
        text: "Pricing plan activated.",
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
          eyebrow="Business"
          title="Pricing plans"
          description="Create rental price policies and select which one applies to new rentals."
          actions={
            !forbidden && (
              <button
                type="button"
                onClick={() => setShowForm((open) => !open)}
              >
                {showForm ? "Close form" : "Create plan"}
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
              <Card title="New pricing plan">
                <form
                  className="admin-form-grid"
                  onSubmit={create}
                >
                  {[
                    ["name", "Plan name", "text"],
                    ["baseFee", "Base fee", "number"],
                    [
                      "pricePerMinute",
                      "Price per minute",
                      "number",
                    ],
                    [
                      "dailyMaxFee",
                      "Daily maximum (optional)",
                      "number",
                    ],
                    [
                      "freeMinutes",
                      "Free minutes",
                      "number",
                    ],
                    ["lateFee", "Late fee", "number"],
                    [
                      "reservationFee",
                      "Reservation fee",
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
                    {saving ? "Saving…" : "Save plan"}
                  </button>
                </form>
              </Card>
            )}
            <Card title="Saved plans">
              {loading ? (
                <Notice>Loading pricing plans…</Notice>
              ) : error ? (
                <Notice error>{error}</Notice>
              ) : (
                <Table
                  rows={plans}
                  columns={[
                    {
                      key: "name",
                      label: "Plan",
                      render: (row) => (
                        <>
                          <strong>{row.name}</strong>
                          <small>#{row.id}</small>
                        </>
                      ),
                    },
                    {
                      key: "baseFee",
                      label: "Base fee",
                      render: (row) => money(row.baseFee),
                    },
                    {
                      key: "pricePerMinute",
                      label: "Rate",
                      render: (row) =>
                        `${money(row.pricePerMinute)} / min`,
                    },
                    {
                      key: "dailyMaxFee",
                      label: "Daily cap",
                      render: (row) =>
                        row.dailyMaxFee == null
                          ? "No cap"
                          : money(row.dailyMaxFee),
                    },
                    {
                      key: "freeMinutes",
                      label: "Free minutes",
                    },
                    {
                      key: "active",
                      label: "State",
                      render: (row) =>
                        row.active ? "Active" : "Inactive",
                    },
                    {
                      key: "actions",
                      label: "Action",
                      render: (row) => (
                        <div className="admin-row-actions">
                          <button
                            type="button"
                            disabled={saving}
                            onClick={() => {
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
                          >
                            Edit
                          </button>
                          {!row.active && (
                            <button
                              type="button"
                              disabled={saving}
                              onClick={() =>
                                setActivateId(row.id)
                              }
                            >
                              Activate
                            </button>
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
          open={Boolean(activateId)}
          title="Activate pricing plan"
          message="Activate this plan for new rentals? Existing active rentals keep their saved rate."
          confirmLabel="Activate plan"
          busy={saving}
          onConfirm={confirmActivate}
          onCancel={() => !saving && setActivateId(null)}
        />
      </main>
    </Shell>
  );
}

function ReturnsPage() {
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
        text: "Return review updated.",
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
          eyebrow="Returns verification"
          title="Manual return review"
          description="Inspect uploaded photos and update the PowerBank state through the server workflow."
          actions={
            !forbidden && (
              <label className="admin-inline-label">
                Return status
                <select
                  value={status}
                  onChange={(event) =>
                    setStatus(event.target.value)
                  }
                >
                  <option value="PENDING_REVIEW">
                    Pending review
                  </option>
                  <option value="REQUIRES_MANUAL_REVIEW">
                    Manual review
                  </option>
                  <option value="APPROVED">Approved</option>
                  <option value="REJECTED">Rejected</option>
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
              title={`${returns.length} return${returns.length === 1 ? "" : "s"} in queue`}
            >
              {loading ? (
                <Notice>Loading returns…</Notice>
              ) : error ? (
                <Notice error>{error}</Notice>
              ) : (
                <Table
                  rows={returns}
                  columns={[
                    {
                      key: "reference",
                      label: "Return",
                      render: (row) => (
                        <>
                          <strong>{row.reference}</strong>
                          <small>#{row.id}</small>
                        </>
                      ),
                    },
                    {
                      key: "powerBankSerial",
                      label: "PowerBank",
                    },
                    {
                      key: "returnStation",
                      label: "Station",
                    },
                    {
                      key: "photoCount",
                      label: "Photos",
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
                            <span>View ({count})</span>
                          </button>
                        ) : (
                          "0"
                        );
                      },
                    },
                    {
                      key: "durationMinutes",
                      label: "Duration / cost",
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
                      label: "Review",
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
                            >
                              Approve
                            </button>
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
                            >
                              Manual
                            </button>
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
                            >
                              Reject
                            </button>
                          </div>
                        ) : (
                          "Decided"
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
              ? "Approve return"
              : reviewTarget?.action === "reject"
                ? "Reject return"
                : "Send to manual review"
          }
          message={`Update return ${reviewTarget?.item?.reference || ""}?`}
          promptLabel={
            reviewTarget?.action === "reject"
              ? "Reason for rejection"
              : reviewTarget?.action === "manual-review"
                ? "Optional note for manual review"
                : ""
          }
          promptRequired={reviewTarget?.action === "reject"}
          danger={reviewTarget?.action === "reject"}
          confirmLabel={
            reviewTarget?.action === "approve"
              ? "Approve"
              : reviewTarget?.action === "reject"
                ? "Reject"
                : "Send"
          }
          busy={Boolean(pendingId)}
          onConfirm={submitReview}
          onCancel={() =>
            !pendingId && setReviewTarget(null)
          }
        />

        <Modal
          open={photoModal.open}
          title={`Return photos · ${photoModal.row?.reference || ""}`}
          onClose={closePhotos}
          maxWidth="720px"
        >
          {photoModal.loading ? (
            <Notice>Loading protected photos…</Notice>
          ) : photoModal.error ? (
            <Notice error>{photoModal.error}</Notice>
          ) : photoModal.items.length ? (
            <div className="admin-photo-grid">
              {photoModal.items.map((img) => (
                <figure
                  className="admin-photo-card"
                  key={img.id}
                >
                  <img src={img.url} alt={img.name} />
                  <figcaption>{img.name}</figcaption>
                </figure>
              ))}
            </div>
          ) : (
            <Notice>
              No photos attached to this return.
            </Notice>
          )}
        </Modal>
      </main>
    </Shell>
  );
}

function UsersPage() {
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
        text: "Request sent for Super Admin approval.",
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
            ? "Approved. A password setup code was sent to the requested email."
            : "Request rejected.",
      });
      await refresh();
    } catch (cause) {
      setNotice({ type: "error", text: cause.message });
      setDecisionTarget(null);
    } finally {
      setSaving(false);
    }
  }

  return (
    <Shell kind="admin-users">
      <main id="main-content" className="admin-content">
        <PageTitle
          eyebrow="People & permissions"
          title="Staff access"
          description="Staff accounts are activated only after the Super Admin approves the request."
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
              <Card title="Request a staff account">
                <p className="admin-muted">
                  Submit an ADMIN or STATION_MANAGER account
                  for Super Admin review. No account is
                  created before approval.
                </p>
                <form
                  className="admin-form-grid"
                  onSubmit={submit}
                >
                  <label>
                    Full name
                    <input
                      name="fullName"
                      autoComplete="name"
                      maxLength={120}
                      required
                      value={values.fullName}
                      onChange={change}
                    />
                  </label>
                  <label>
                    Email address
                    <input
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
                    Phone (optional)
                    <input
                      name="phone"
                      type="tel"
                      autoComplete="tel"
                      maxLength={20}
                      value={values.phone}
                      onChange={change}
                    />
                  </label>
                  <label>
                    Requested role
                    <select
                      name="role"
                      value={values.role}
                      onChange={change}
                    >
                      <option value="ADMIN">Admin</option>
                      <option value="STATION_MANAGER">
                        Station manager
                      </option>
                    </select>
                  </label>
                  <button type="submit" disabled={saving}>
                    {saving
                      ? "Sending…"
                      : "Send for approval"}
                  </button>
                </form>
              </Card>
            )}
            <Card title="Staff account requests">
              <p className="admin-muted">
                {loading
                  ? "Loading requests…"
                  : canApprove
                    ? "All requests are shown. You can approve or reject pending requests."
                    : "Showing requests submitted from your account. The Super Admin makes the final decision."}
              </p>
              {loading ? (
                <Notice>Loading requests…</Notice>
              ) : error ? (
                <Notice error>{error}</Notice>
              ) : (
                <Table
                  rows={requests}
                  columns={[
                    {
                      key: "fullName",
                      label: "Requested account",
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
                            Requested{" "}
                            {date(row.requestedAt)}
                          </small>
                        </>
                      ),
                    },
                    {
                      key: "requestedRole",
                      label: "Role",
                      render: (row) =>
                        row.requestedRole ===
                        "STATION_MANAGER"
                          ? "Station manager"
                          : row.requestedRole === "ADMIN"
                            ? "Admin"
                            : row.requestedRole,
                    },
                    {
                      key: "requestedBy",
                      label: "Requested by",
                    },
                    {
                      key: "status",
                      label: "Status",
                      render: (row) => (
                        <>
                          {row.status}
                          {row.reviewNotes && (
                            <small>{row.reviewNotes}</small>
                          )}
                        </>
                      ),
                    },
                    {
                      key: "actions",
                      label: "Review",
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
                            >
                              Approve
                            </button>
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
                            >
                              Reject
                            </button>
                          </div>
                        ) : row.createdUserId ? (
                          "Account created"
                        ) : (
                          "—"
                        ),
                    },
                  ]}
                />
              )}
            </Card>
            <Card title="Current staff">
              {loading ? (
                <Notice>Loading staff…</Notice>
              ) : (
                <Table
                  rows={staff}
                  empty="No staff accounts found."
                  columns={[
                    {
                      key: "fullName",
                      label: "Staff member",
                      render: (row) => (
                        <>
                          <strong>{row.fullName}</strong>
                          <small>{row.email}</small>
                        </>
                      ),
                    },
                    { key: "role", label: "Role" },
                    { key: "phone", label: "Phone" },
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
              ? "Approve staff account"
              : "Reject staff request"
          }
          message={
            decisionTarget?.action === "approve"
              ? `Approve ${decisionTarget?.row?.fullName || "this request"} and create the staff account? A password setup code will be sent to their email.`
              : `Reject the staff request for ${decisionTarget?.row?.fullName || ""}?`
          }
          promptLabel={
            decisionTarget?.action === "reject"
              ? "Optional reason for rejection"
              : ""
          }
          danger={decisionTarget?.action === "reject"}
          confirmLabel={
            decisionTarget?.action === "approve"
              ? "Approve"
              : "Reject"
          }
          busy={saving}
          onConfirm={confirmDecide}
          onCancel={() =>
            !saving && setDecisionTarget(null)
          }
        />
      </main>
    </Shell>
  );
}

function StationManagementPage() {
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
    `${station.name} ${station.address} ${station.city}`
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
        text: "Station saved.",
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
        text: "Enter a whole number from 1 to 50.",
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
          eyebrow="Control center"
          title="Station management"
          description="Manage station details and docking capacity across the network."
          actions={
            !forbidden && (
              <button type="button" onClick={() => open()}>
                + Add station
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
                ["Total stations", stations.length],
                ["Available power banks", available],
                ["Pending returns", returns.length],
                ["Low availability", low],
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
            <Card title="Station inventory">
              <div
                className="admin-filter"
                style={{ marginBottom: "14px" }}
              >
                <label>
                  Search stations
                  <input
                    type="search"
                    value={search}
                    onChange={(event) =>
                      setSearch(event.target.value)
                    }
                    placeholder="Search stations…"
                  />
                </label>
              </div>
              {loading ? (
                <Notice>Loading station records…</Notice>
              ) : (
                !error && (
                  <Table
                    rows={filtered}
                    columns={[
                      {
                        key: "name",
                        label: "Station",
                        render: (station) => (
                          <>
                            <strong>{station.name}</strong>
                            <small>{station.city}</small>
                          </>
                        ),
                      },
                      { key: "address", label: "Area" },
                      {
                        key: "availableCount",
                        label: "Available / Total",
                        render: (station) =>
                          `${station.availableCount ?? 0} / ${station.totalCapacity ?? 0}`,
                      },
                      {
                        key: "status",
                        label: "Status",
                        render: (station) =>
                          station.status === "ACTIVE"
                            ? "Open"
                            : "Closed",
                      },
                      {
                        key: "actions",
                        label: "Actions",
                        render: (station) => (
                          <div className="admin-row-actions">
                            <button
                              type="button"
                              className="secondary"
                              onClick={() => open(station)}
                            >
                              Edit
                            </button>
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
          title={dialog ? "Edit station" : "Add station"}
          onClose={() => {
            setDialogOpen(false);
            setDialog(null);
          }}
          maxWidth="680px"
        >
          <form className="admin-form-grid" onSubmit={save}>
            {[
              ["name", "Station name", "text"],
              ["address", "Address", "text"],
              ["city", "City", "text"],
              ["latitude", "Latitude", "number"],
              ["longitude", "Longitude", "number"],
              [
                "totalCapacity",
                "Capacity (docking slots)",
                "number",
              ],
              ["openingHours", "Opening hours", "text"],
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
            <label>
              Contact phone
              <input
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
            <label className="wide">
              Description
              <input
                name="description"
                type="text"
                value={form.description || ""}
                onChange={(event) =>
                  setForm((current) => ({
                    ...current,
                    description: event.target.value,
                  }))
                }
                placeholder="Optional notes about access or landmarks"
              />
            </label>
            <label>
              Status
              <select
                name="status"
                value={form.status}
                onChange={(event) =>
                  setForm((current) => ({
                    ...current,
                    status: event.target.value,
                  }))
                }
              >
                <option value="ACTIVE">Open</option>
                <option value="INACTIVE">Closed</option>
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
              >
                Cancel
              </button>
              <button type="submit" disabled={saving}>
                {saving ? "Saving…" : "Save station"}
              </button>
            </div>
          </form>
        </Modal>

        <ConfirmDialog
          open={Boolean(addBanksStation)}
          title={`Add PowerBanks to ${addBanksStation?.name || ""}`}
          message="Enter how many new PowerBank units to add to this station (1–50)."
          promptLabel="Number of PowerBanks"
          defaultValue="4"
          promptRequired
          confirmLabel="Add units"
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

function StationPickerMap({ latitude, longitude, onPick }) {
  const containerRef = useRef(null);
  const mapRef = useRef(null);
  const markerRef = useRef(null);

  useEffect(() => {
    if (!containerRef.current || mapRef.current) return;
    const lat = Number(latitude) || 30.0444;
    const lng = Number(longitude) || 31.2357;
    const map = L.map(containerRef.current).setView(
      [lat, lng],
      13,
    );
    L.tileLayer(
      "https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png",
      {
        attribution: "&copy; OpenStreetMap",
      },
    ).addTo(map);
    const marker = L.circleMarker([lat, lng], {
      radius: 8,
      color: "#2563eb",
      fillColor: "#3b82f6",
      fillOpacity: 0.9,
    }).addTo(map);
    map.on("click", (e) => {
      const nextLat = Number(e.latlng.lat.toFixed(6));
      const nextLng = Number(e.latlng.lng.toFixed(6));
      marker.setLatLng([nextLat, nextLng]);
      onPick(nextLat, nextLng);
    });
    mapRef.current = map;
    markerRef.current = marker;
    setTimeout(() => map.invalidateSize(), 150);
    return () => {
      map.remove();
      mapRef.current = null;
      markerRef.current = null;
    };
  }, []);

  useEffect(() => {
    if (!mapRef.current || !markerRef.current) return;
    const lat = Number(latitude);
    const lng = Number(longitude);
    if (
      Number.isFinite(lat) &&
      Number.isFinite(lng) &&
      lat !== 0 &&
      lng !== 0
    ) {
      markerRef.current.setLatLng([lat, lng]);
    }
  }, [latitude, longitude]);

  return (
    <div className="wide">
      <span
        className="admin-muted"
        style={{ display: "block", marginBottom: "6px" }}
      >
        Click on the map to set station location
        automatically
      </span>
      <div
        ref={containerRef}
        style={{
          height: "220px",
          borderRadius: "10px",
          overflow: "hidden",
          border: "1px solid var(--border)",
        }}
      />
    </div>
  );
}

function AdminMapPage() {
  const { data, loading, error, forbidden } = useAdminData(
    () => api.admin.stations(),
    [],
  );
  const containerRef = useRef(null);
  const mapRef = useRef(null);

  useEffect(() => {
    if (!containerRef.current || mapRef.current || !data)
      return;
    const stations = rowsOf(data);
    const first = stations[0];
    const center = first
      ? [first.latitude, first.longitude]
      : [30.0444, 31.2357];
    const map = L.map(containerRef.current).setView(
      center,
      12,
    );
    L.tileLayer(
      "https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png",
      {
        attribution: "&copy; OpenStreetMap",
      },
    ).addTo(map);

    stations.forEach((s) => {
      const color =
        s.status === "ACTIVE" ? "#16a34a" : "#dc2626";
      const marker = L.circleMarker(
        [s.latitude, s.longitude],
        {
          radius: 9,
          color,
          fillColor: color,
          fillOpacity: 0.85,
        },
      ).addTo(map);
      marker.bindPopup(
        `<div style="min-width:210px;line-height:1.45">` +
          `<strong style="font-size:14px">${s.name}</strong><br/>` +
          `<span style="opacity:.8">${s.address || "—"}, ${s.city || "—"}</span><hr style="margin:6px 0;opacity:.2"/>` +
          `<b>Status:</b> ${s.status === "ACTIVE" ? "Open" : "Closed"}<br/>` +
          `<b>PowerBanks:</b> ${s.availableCount ?? 0} available / ${s.totalCapacity ?? 0} total<br/>` +
          `<b>Free slots:</b> ${Math.max(0, Number(s.totalCapacity || 0) - Number(s.availableCount || 0))}<br/>` +
          `<b>Hours:</b> ${s.openingHours || "24/7"}<br/>` +
          (s.contactPhone
            ? `<b>Phone:</b> ${s.contactPhone}<br/>`
            : "") +
          (s.description
            ? `<b>Notes:</b> ${s.description}<br/>`
            : "") +
          `<small style="opacity:.7">(${Number(s.latitude).toFixed(4)}, ${Number(s.longitude).toFixed(4)})</small>` +
          `</div>`,
      );
    });

    mapRef.current = map;
    setTimeout(() => map.invalidateSize(), 150);
    return () => {
      map.remove();
      mapRef.current = null;
    };
  }, [data]);

  return (
    <Shell kind="admin-map">
      <main id="main-content" className="admin-content">
        <PageTitle
          eyebrow="Operations"
          title="Stations map"
          description="Live map of all stations, their exact locations, and PowerBank availability."
          actions={
            <Link
              className="admin-btn"
              to="/pages/admin/admin.html"
            >
              Manage stations →
            </Link>
          }
        />
        {forbidden ? (
          <ForbiddenNotice />
        ) : (
          <Card title="Network map">
            {error && <Notice error>{error}</Notice>}
            {loading ? (
              <Notice>Loading stations map…</Notice>
            ) : (
              <div
                ref={containerRef}
                style={{
                  height: "520px",
                  borderRadius: "12px",
                  overflow: "hidden",
                  border: "1px solid var(--border)",
                }}
              />
            )}
          </Card>
        )}
      </main>
    </Shell>
  );
}

function AdminProfilePage() {
  const { profile, theme, toggleTheme, logout } = useApp();
  const navigate = useNavigate();
  const fullName = profile?.fullName || "Staff member";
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
          eyebrow="Account"
          title="Admin profile"
          description="Your staff account details, permissions, and console preferences."
        />
        <Card title="Staff identity">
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
                <strong>{profile?.role || "STAFF"}</strong>
              </p>
            </div>
          </div>
          <div className="admin-form-grid">
            <label>
              Full name
              <input
                value={profile?.fullName || "—"}
                readOnly
              />
            </label>
            <label>
              Email
              <input
                value={profile?.email || "—"}
                readOnly
              />
            </label>
            <label>
              Role
              <input
                value={profile?.role || "STAFF"}
                readOnly
              />
            </label>
            <label>
              Phone
              <input
                value={profile?.phone || "—"}
                readOnly
              />
            </label>
          </div>
          <div
            className="admin-row-actions"
            style={{ marginTop: "20px", flexWrap: "wrap" }}
          >
            <button
              type="button"
              className="admin-btn admin-btn--secondary"
              onClick={toggleTheme}
            >
              Switch to{" "}
              {theme === "dark" ? "light" : "dark"} mode
            </button>
            <Link
              className="admin-btn admin-btn--secondary"
              to="/pages/admin/admin-users.html"
            >
              Users &amp; access
            </Link>
            <Link
              className="admin-btn admin-btn--secondary"
              to="/pages/admin/admin-settings.html"
            >
              Settings
            </Link>
            <button
              type="button"
              className="admin-btn danger"
              onClick={async () => {
                await logout();
                navigate("/pages/admin/admin-login.html");
              }}
            >
              Sign out
            </button>
          </div>
        </Card>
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
  if (kind === "admin-pricing") return <PricingPage />;
  if (kind === "admin-returns") return <ReturnsPage />;
  if (kind === "admin-users") return <UsersPage />;
  if (kind === "admin-audit") return <AuditPage />;
  if (kind === "admin-maintenance")
    return <MaintenancePage />;
  if (kind === "admin-reports") return <ReportsPage />;
  return <SettingsPage />;
}
