import { useEffect, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import "../styles/details.css";
import "../styles/dashboard.css";
import "../styles/profile.css";
import { api } from "../../shared/services/api.js";
import { useApp } from "../../shared/context/AppContext.jsx";
import {
  LockIcon,
  MoonIcon,
  SunIcon,
} from "../../shared/components/Icons.jsx";

const money = (value) =>
  `EGP ${Number(value || 0).toFixed(2)}`;
const dateTime = (value) =>
  value ? new Date(value).toLocaleString() : "—";
const initials = (name) =>
  String(name || "--")
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((word) => word[0].toUpperCase())
    .join("") || "--";

function SignedOutCard({ title, description, nextPath }) {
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
          <h1>{title}</h1>
          <p>{description}</p>
          <Link
            className="login-required-button"
            to={`/pages/customer/login.html?next=${encodeURIComponent(nextPath)}`}
          >
            Sign in
          </Link>
        </section>
      </main>
    </>
  );
}

async function stationSummary() {
  const stations = await api.stations.list();
  const [pricing, availability] = await Promise.all([
    api.pricing.active().catch(() => null),
    Promise.all(
      stations.map((station) =>
        api.stations
          .availability(station.id)
          .catch(() => null),
      ),
    ),
  ]);
  return stations.map((station, index) => ({
    id: station.id,
    name: station.name,
    address: station.address,
    available: Number(station.availableCount || 0),
    returnSlots: Number(
      availability[index]?.returnSlotsLeft || 0,
    ),
    price: pricing?.pricePerMinute ?? null,
  }));
}

export function DashboardPage() {
  const { signedIn, profile } = useApp();
  const [data, setData] = useState(null);
  const [error, setError] = useState("");
  const [now, setNow] = useState(Date.now());
  const [serverCost, setServerCost] = useState(null);

  useEffect(() => {
    let active = true;
    if (!signedIn)
      return () => {
        active = false;
      };
    Promise.all([
      api.reservations.active(),
      api.rentals.active(),
      api.rentals.history(),
      stationSummary().catch(() => []),
    ])
      .then(([holds, rentals, history, stations]) => {
        if (active) {
          setData({ holds, rentals, history, stations });
          setError("");
        }
      })
      .catch((cause) => active && setError(cause.message));
    return () => {
      active = false;
    };
  }, [signedIn]);

  const activeRental = data?.rentals?.[0] || null;
  useEffect(() => {
    if (!activeRental) return undefined;
    const clock = window.setInterval(
      () => setNow(Date.now()),
      1000,
    );
    const refresh = window.setInterval(async () => {
      try {
        const current = await api.rentals.active();
        if (current[0]) setServerCost(current[0]);
      } catch {
        // Keep last saved cost while server is unavailable.
      }
    }, 30000);
    return () => {
      window.clearInterval(clock);
      window.clearInterval(refresh);
    };
  }, [activeRental?.id]);

  if (!signedIn) {
    return (
      <SignedOutCard
        title="Sign in to see your dashboard"
        description="Your account summary, reservations, and recent rentals appear here after you sign in."
        nextPath="/pages/customer/dashboard.html"
      />
    );
  }

  const holds = data?.holds || [];
  const rentals = data?.rentals || [];
  const history = data?.history || [];
  const stations = data?.stations || [];
  const completed = history.filter(
    (rental) => rental.status === "COMPLETED",
  );
  const active = rentals[0] || null;
  const hold = holds[0] || null;
  const spent = completed.reduce(
    (sum, rental) => sum + Number(rental.cost || 0),
    0,
  );
  const elapsed = active
    ? Math.max(
        0,
        Math.floor(
          (now - new Date(active.startTime)) / 1000,
        ),
      )
    : 0;
  const best = [...stations]
    .filter((station) => station.returnSlots > 0)
    .sort((a, b) => b.returnSlots - a.returnSlots)[0];

  const elapsedFormatted = `${String(Math.floor(elapsed / 3600)).padStart(2, "0")}:${String(Math.floor((elapsed % 3600) / 60)).padStart(2, "0")}:${String(elapsed % 60).padStart(2, "0")}`;
  const holdSeconds = hold?.expiresAt
    ? Math.max(
        0,
        Math.floor((new Date(hold.expiresAt) - now) / 1000),
      )
    : 0;
  const holdFormatted = `${String(Math.floor(holdSeconds / 60)).padStart(2, "0")}:${String(holdSeconds % 60).padStart(2, "0")}`;
  const firstName = profile?.fullName
    ? profile.fullName.split(/\s+/)[0]
    : "";

  return (
    <>
      <a className="skip-link" href="#main-content">
        Skip to main content
      </a>

      <main id="main-content" className="details-main">
        <section className="card greet">
          <div>
            <h1>
              {firstName
                ? `Welcome back, ${firstName}`
                : "Welcome back"}
            </h1>
            <p className="muted-lg" id="summary">
              {!data
                ? "Loading your account…"
                : active
                  ? "You have a PowerBank out right now."
                  : hold
                    ? `You have a PowerBank on hold (${holdFormatted} left).`
                    : "Ready when you are."}
            </p>
          </div>
          <div
            style={{
              display: "flex",
              gap: "10px",
              flexWrap: "wrap",
            }}
          >
            <Link
              className="btn-ghost"
              to="/pages/customer/notifications.html"
            >
              Notifications
            </Link>
            <Link
              className="btn-primary"
              to="/pages/customer/map.html"
            >
              Find a station
            </Link>
          </div>
        </section>

        {error && (
          <div
            id="banner"
            className="data-banner is-error"
            role="alert"
          >
            {error}
          </div>
        )}

        <div className="stats" id="stats">
          <div className="stat">
            <span>Active rentals</span>
            <strong id="s-active">
              {data ? rentals.length : "—"}
            </strong>
          </div>
          <div className="stat">
            <span>Holds</span>
            <strong id="s-holds">
              {data ? holds.length : "—"}
            </strong>
          </div>
          <div className="stat">
            <span>Completed rentals</span>
            <strong id="s-done">
              {data ? completed.length : "—"}
            </strong>
          </div>
          <div className="stat">
            <span>Total spent</span>
            <strong id="s-spent">
              {data ? money(spent) : "—"}
            </strong>
          </div>
        </div>

        <div className="grid-main">
          <div className="col-left">
            {active && (
              <section className="card" id="active-card">
                <div className="hdr">
                  <span className="pill-blue">
                    Active rental
                  </span>
                  <span
                    className="muted-sm"
                    id="active-ref"
                  >
                    {active.reference}
                  </span>
                </div>
                <h2 id="active-unit">
                  {active.powerBankSerial}
                </h2>
                <p className="muted-lg" id="active-station">
                  Picked up at {active.pickupStationName}
                </p>
                <div className="times">
                  <div>
                    <span className="label">Elapsed</span>
                    <strong id="active-elapsed">
                      {elapsedFormatted}
                    </strong>
                  </div>
                  <div>
                    <span className="label">
                      Cost so far
                    </span>
                    <strong id="active-cost">
                      {money(
                        serverCost?.cost ?? active.cost,
                      )}
                    </strong>
                  </div>
                </div>
                <Link
                  className="btn-primary"
                  to="/pages/customer/active-rental.html"
                >
                  Open active rental
                </Link>
              </section>
            )}

            {!active && hold && (
              <section className="card" id="hold-card">
                <div className="hdr">
                  <span className="pill-green">
                    Reserved
                  </span>
                  <span
                    className="muted-sm"
                    id="hold-until"
                  >
                    Until {dateTime(hold.expiresAt)}
                  </span>
                </div>
                <h2 id="hold-unit">
                  {hold.powerBankSerial}
                </h2>
                <p className="muted-lg" id="hold-station">
                  {hold.stationName}
                </p>
                <Link
                  className="btn-primary"
                  to="/pages/customer/active-rental.html"
                >
                  Manage reservation
                </Link>
              </section>
            )}

            {!active && !hold && data && (
              <section className="card" id="none-card">
                <h2>Nothing in progress</h2>
                <p className="muted-lg">
                  You have no active rental or reservation.
                  Find a station to rent a PowerBank.
                </p>
                <div style={{ marginTop: "14px" }}>
                  <Link
                    className="btn-primary"
                    to="/pages/customer/map.html"
                  >
                    Find a station
                  </Link>
                </div>
              </section>
            )}

            <section className="card">
              <div className="hdr">
                <h2>Recent rentals</h2>
                <Link
                  className="text-link"
                  to="/pages/customer/rentals.html"
                >
                  View all →
                </Link>
              </div>
              <ul className="list" id="recent">
                {history.length ? (
                  history.slice(0, 3).map((rental) => (
                    <li key={rental.id}>
                      <div>
                        <strong>
                          {rental.pickupStationName || "—"}
                        </strong>
                        <small>
                          {dateTime(rental.startTime)} ·{" "}
                          {rental.elapsedMinutes ?? 0} min
                        </small>
                      </div>
                      <div style={{ textAlign: "right" }}>
                        <span
                          className={
                            rental.status === "COMPLETED"
                              ? "badge-done"
                              : "badge-live"
                          }
                        >
                          {rental.status === "COMPLETED"
                            ? "Completed"
                            : "Active"}
                        </span>
                        <small>{money(rental.cost)}</small>
                      </div>
                    </li>
                  ))
                ) : (
                  <li className="empty-line">
                    No rentals yet.
                  </li>
                )}
              </ul>
            </section>
          </div>

          <aside className="col-right">
            <section className="card">
              <h2>Quick actions</h2>
              <div className="actions-col">
                <Link
                  to="/pages/customer/map.html"
                  className="action"
                >
                  Find a station
                </Link>
                <Link
                  to="/pages/customer/active-rental.html"
                  className="action"
                >
                  View active rental
                </Link>
                <Link
                  to="/pages/customer/rentals.html"
                  className="action"
                >
                  Rental history
                </Link>
              </div>
            </section>

            <section className="card">
              <h2>Best return point</h2>
              <p className="muted-lg" id="return-point">
                {best
                  ? `${best.name} · ${best.address} (${best.returnSlots} free slots)`
                  : data
                    ? "No station has a free return slot right now."
                    : "Loading stations…"}
              </p>
            </section>
          </aside>
        </div>
      </main>
    </>
  );
}

export function ProfilePage() {
  const navigate = useNavigate();
  const {
    signedIn,
    profile,
    setProfile,
    theme,
    setTheme,
    logout,
  } = useApp();

  const [error, setError] = useState("");
  const [profileMessage, setProfileMessage] = useState("");
  const [passwordMessage, setPasswordMessage] =
    useState("");
  const [profileBusy, setProfileBusy] = useState(false);
  const [passwordBusy, setPasswordBusy] = useState(false);
  const [name, setName] = useState(profile?.fullName || "");
  const [phone, setPhone] = useState(profile?.phone || "");
  const [passwords, setPasswords] = useState({
    current: "",
    next: "",
    confirm: "",
  });

  useEffect(() => {
    let active = true;
    if (!signedIn)
      return () => {
        active = false;
      };
    api.customer
      .me()
      .then((result) => {
        if (!active) return;
        setProfile(result);
        setName(result.fullName || "");
        setPhone(result.phone || "");
        if (result.themePreference) {
          setTheme(
            String(result.themePreference).toLowerCase(),
            {
              persistToServer: false,
            },
          );
        }
        setError("");
      })
      .catch((cause) => {
        if (!active) return;
        if (cause.status !== 401) setError(cause.message);
      });
    return () => {
      active = false;
    };
  }, [signedIn, setProfile, setTheme]);

  async function saveProfile(event) {
    event.preventDefault();
    if (!name.trim()) {
      setProfileMessage("Please enter your full name.");
      return;
    }
    if (
      phone.trim() &&
      !/^\+?[0-9 ()-]{7,20}$/.test(phone.trim())
    ) {
      setProfileMessage("Enter a valid mobile number.");
      return;
    }
    setProfileBusy(true);
    setProfileMessage("");
    try {
      const updated = await api.customer.update({
        fullName: name.trim(),
        phone: phone.trim() || null,
        languagePreference:
          profile?.languagePreference || "EN",
        themePreference: theme.toUpperCase(),
      });
      setProfile(updated);
      setName(updated.fullName || "");
      setPhone(updated.phone || "");
      setProfileMessage("Saved.");
    } catch (cause) {
      setProfileMessage(cause.message);
    } finally {
      setProfileBusy(false);
    }
  }

  async function changePassword(event) {
    event.preventDefault();
    if (!passwords.current) {
      setPasswordMessage("Enter your current password.");
      return;
    }
    if (
      passwords.next.length < 8 ||
      passwords.next.length > 72 ||
      !/(?=.*[a-z])(?=.*[A-Z])(?=.*\d)(?=.*[^A-Za-z0-9\s])/.test(
        passwords.next,
      )
    ) {
      setPasswordMessage(
        "Use 8 to 72 characters with upper and lower case letters, a number, and a special character.",
      );
      return;
    }
    if (passwords.next !== passwords.confirm) {
      setPasswordMessage("The new passwords do not match.");
      return;
    }
    setPasswordBusy(true);
    setPasswordMessage("");
    try {
      const result = await api.customer.changePassword(
        passwords.current,
        passwords.next,
      );
      setPasswords({ current: "", next: "", confirm: "" });
      setPasswordMessage(
        result?.message || "Password updated.",
      );
    } catch (cause) {
      setPasswordMessage(cause.message);
    } finally {
      setPasswordBusy(false);
    }
  }

  async function handleLogout() {
    await logout();
    navigate("/pages/customer/index.html");
  }

  if (!signedIn) {
    return (
      <SignedOutCard
        title="Sign in to see your profile"
        description="Your name, contact details, theme preference, and password are kept on your account."
        nextPath="/pages/customer/profile.html"
      />
    );
  }

  return (
    <>
      <a className="skip-link" href="#main-content">
        Skip to main content
      </a>

      <main id="main-content" className="details-main">
        {error && (
          <div
            id="banner"
            className="data-banner is-error"
            role="alert"
          >
            {error}
          </div>
        )}

        <section className="card head" id="head">
          <div className="avatar" id="avatar">
            {initials(profile?.fullName)}
          </div>
          <div>
            <h1 id="name">
              {profile?.fullName || "Loading profile…"}
            </h1>
            <p className="muted-lg" id="meta">
              {profile?.email || "—"}
            </p>
          </div>
        </section>

        <div className="profile-grid" id="content">
          <div className="col-left">
            <section className="card">
              <h2>Personal information</h2>
              <p className="muted-lg">
                Your name and phone are used for reservation
                and return notices.
              </p>
              <form
                id="profile-form"
                noValidate
                onSubmit={saveProfile}
              >
                <label className="profile-field">
                  <span>Full name</span>
                  <input
                    id="full-name"
                    name="full-name"
                    autoComplete="name"
                    maxLength={120}
                    required
                    value={name}
                    onChange={(event) =>
                      setName(event.target.value)
                    }
                  />
                </label>

                <label className="profile-field">
                  <span>Email</span>
                  <input
                    id="email"
                    name="email"
                    value={profile?.email || ""}
                    disabled
                    readOnly
                  />
                </label>

                <label className="profile-field">
                  <span>Mobile number</span>
                  <input
                    id="phone"
                    name="phone"
                    type="tel"
                    autoComplete="tel"
                    inputMode="tel"
                    maxLength={20}
                    placeholder="+20 1xx xxx xxxx…"
                    value={phone}
                    onChange={(event) =>
                      setPhone(event.target.value)
                    }
                  />
                </label>

                <p
                  className={`profile-feedback${profileMessage === "Saved." ? " ok" : ""}`}
                  id="profile-error"
                  role="status"
                  aria-live="polite"
                >
                  {profileMessage}
                </p>

                <div style={{ marginTop: "14px" }}>
                  <button
                    className="btn-primary"
                    type="submit"
                    id="save-profile"
                    disabled={profileBusy || !profile}
                  >
                    {profileBusy
                      ? "Saving…"
                      : "Save changes"}
                  </button>
                </div>
              </form>
            </section>

            <section className="card">
              <h2>Appearance</h2>
              <p className="muted-lg">
                Choose your preferred theme across the
                entire website.
              </p>
              <div
                className="seg"
                role="group"
                aria-label="Theme"
              >
                <button
                  type="button"
                  data-theme="LIGHT"
                  className={theme === "light" ? "on" : ""}
                  onClick={() => setTheme("light")}
                >
                  <SunIcon size={16} />
                  <span>Light</span>
                </button>
                <button
                  type="button"
                  data-theme="DARK"
                  className={theme === "dark" ? "on" : ""}
                  onClick={() => setTheme("dark")}
                >
                  <MoonIcon size={16} />
                  <span>Dark</span>
                </button>
              </div>
            </section>
          </div>

          <aside className="col-right">
            <section className="card">
              <h2>Change password</h2>
              <p className="muted-lg">
                Use at least 8 characters. Your current
                password is required.
              </p>
              <form
                id="password-form"
                noValidate
                onSubmit={changePassword}
              >
                <label className="profile-field">
                  <span>Current password</span>
                  <input
                    id="current-password"
                    name="current-password"
                    type="password"
                    autoComplete="current-password"
                    required
                    value={passwords.current}
                    onChange={(event) =>
                      setPasswords((p) => ({
                        ...p,
                        current: event.target.value,
                      }))
                    }
                  />
                </label>

                <label className="profile-field">
                  <span>New password</span>
                  <input
                    id="new-password"
                    name="new-password"
                    type="password"
                    autoComplete="new-password"
                    minLength={8}
                    maxLength={72}
                    required
                    value={passwords.next}
                    onChange={(event) =>
                      setPasswords((p) => ({
                        ...p,
                        next: event.target.value,
                      }))
                    }
                  />
                </label>

                <label className="profile-field">
                  <span>Confirm new password</span>
                  <input
                    id="confirm-password"
                    name="confirm-password"
                    type="password"
                    autoComplete="new-password"
                    minLength={8}
                    maxLength={72}
                    required
                    value={passwords.confirm}
                    onChange={(event) =>
                      setPasswords((p) => ({
                        ...p,
                        confirm: event.target.value,
                      }))
                    }
                  />
                </label>

                <p
                  className={`profile-feedback${passwordMessage === "Password updated." ? " ok" : ""}`}
                  id="password-error"
                  role="status"
                  aria-live="polite"
                >
                  {passwordMessage}
                </p>

                <div style={{ marginTop: "14px" }}>
                  <button
                    className="btn-primary"
                    type="submit"
                    id="save-password"
                    disabled={passwordBusy}
                  >
                    {passwordBusy
                      ? "Updating…"
                      : "Update password"}
                  </button>
                </div>
              </form>
            </section>

            <section className="card">
              <h2>Account</h2>
              <p className="muted-lg">
                Member since{" "}
                <span id="since">
                  {profile?.createdAt
                    ? new Date(
                        profile.createdAt,
                      ).toLocaleDateString()
                    : "—"}
                </span>
                .
              </p>
              <div style={{ marginTop: "14px" }}>
                <button
                  className="btn-secondary"
                  type="button"
                  id="logout"
                  onClick={handleLogout}
                >
                  Sign out
                </button>
              </div>
            </section>
          </aside>
        </div>
      </main>
    </>
  );
}
