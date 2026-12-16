import { useEffect, useState } from "react";
import {
  Link,
  useNavigate,
  useSearchParams,
} from "react-router-dom";
import "../styles/details.css";
import "../styles/rental.css";
import "../styles/return.css";
import "../styles/workflow.css";
import { api } from "../../shared/services/api.js";
import { useApp } from "../../shared/context/AppContext.jsx";
import ConfirmDialog from "../../shared/components/ConfirmDialog.jsx";
import {
  CloseIcon,
  LockIcon,
  UploadIcon,
} from "../../shared/components/Icons.jsx";

const text = (value) =>
  value == null || value === "" ? "—" : String(value);
const cash = (value) =>
  Number.isFinite(Number(value))
    ? `EGP ${Number(value).toFixed(2)}`
    : "—";
const rate = (value) =>
  Number.isFinite(Number(value))
    ? `EGP ${Number(value).toFixed(6).replace(/0+$/, "").replace(/\.$/, "")}`
    : "—";
const dateTime = (value) =>
  value ? new Date(value).toLocaleString() : "—";
const statusText = (value) =>
  String(value || "PENDING_REVIEW")
    .replaceAll("_", " ")
    .toLowerCase();

function LoginGate({ title, message, nextPath }) {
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
          <p>{message}</p>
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

async function getStations() {
  const rows = await api.stations.list();
  const [pricing, slots] = await Promise.all([
    api.pricing.active().catch(() => null),
    Promise.all(
      rows.map((station) =>
        api.stations
          .availability(station.id)
          .catch(() => null),
      ),
    ),
  ]);
  return rows.map((station, index) => ({
    id: station.id,
    name: station.name,
    address: station.address,
    returnSlots: Number(
      slots[index]?.returnSlotsLeft ??
        station.returnSlots ??
        0,
    ),
    price: pricing?.pricePerMinute ?? null,
  }));
}

export function ReturnPage() {
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const { signedIn } = useApp();

  const [rental, setRental] = useState(null);
  const [stations, setStations] = useState([]);
  const [stationId, setStationId] = useState(null);
  const [seconds, setSeconds] = useState(0);
  const [error, setError] = useState("");
  const [empty, setEmpty] = useState(false);
  const [saving, setSaving] = useState(false);
  const [confirmOpen, setConfirmOpen] = useState(false);

  const paramRentalId = Number(searchParams.get("rental"));

  useEffect(() => {
    let active = true;
    if (!signedIn)
      return () => {
        active = false;
      };
    (async () => {
      try {
        const activeRentals = await api.rentals.active();
        const current =
          activeRentals.find(
            (item) => Number(item.id) === paramRentalId,
          ) || activeRentals[0];
        if (!current) {
          if (active) setEmpty(true);
          return;
        }
        const availableStations = await getStations();
        if (active) {
          setRental(current);
          setStations(availableStations);
          setEmpty(false);
        }
      } catch (cause) {
        if (active) {
          setError(cause.message);
          setEmpty(true);
        }
      }
    })();
    return () => {
      active = false;
    };
  }, [signedIn, paramRentalId]);

  useEffect(() => {
    if (!rental) return undefined;
    const updateElapsed = () =>
      setSeconds(
        Math.max(
          0,
          Math.floor(
            (Date.now() - new Date(rental.startTime)) /
              1000,
          ),
        ),
      );
    updateElapsed();
    const timer = window.setInterval(updateElapsed, 1000);
    return () => window.clearInterval(timer);
  }, [rental]);

  const selectedStation = stations.find(
    (station) => String(station.id) === String(stationId),
  );

  async function confirmReturn() {
    if (!rental || !selectedStation || saving) return;
    setSaving(true);
    setError("");
    try {
      const returned = await api.returns.create(
        rental.id,
        selectedStation.id,
      );
      setConfirmOpen(false);
      navigate(
        `/pages/customer/return-photos.html?return=${returned.id}`,
      );
    } catch (cause) {
      setError(cause.message);
      setSaving(false);
      setConfirmOpen(false);
    }
  }

  if (!signedIn) {
    return (
      <LoginGate
        title="Sign in to return your PowerBank"
        message="Sign in to choose a return station and complete your return."
        nextPath={`/pages/customer/return.html${window.location.search}`}
      />
    );
  }

  const elapsed = `${String(Math.floor(seconds / 3600)).padStart(2, "0")}:${String(Math.floor((seconds % 3600) / 60)).padStart(2, "0")}:${String(seconds % 60).padStart(2, "0")}`;

  return (
    <>
      <a className="skip-link" href="#main-content">
        Skip to main content
      </a>

      <main id="main-content" className="details-main">
        <div className="status-bar">
          <div>
            <span className="label">
              Docking and return
            </span>
            <h1>Return your PowerBank</h1>
            <p className="muted-lg">
              Choose a station with a free slot. Then insert
              the PowerBank into an empty bay.
            </p>
          </div>
          <div className="unit-pill">
            <span>Unit</span>
            <strong id="unit">
              {text(rental?.powerBankSerial)}
            </strong>
          </div>
        </div>

        {error && (
          <div
            id="banner"
            className="data-banner is-error"
            role="alert"
          >
            {error}
          </div>
        )}

        {rental && (
          <div className="grid-main" id="content">
            <div className="col-left">
              <h2>Select return station</h2>
              <ul
                className="station-pick"
                id="stations"
                role="radiogroup"
                aria-label="Select return station"
              >
                {stations.length ? (
                  stations.map((station) => {
                    const free = station.returnSlots > 0;
                    const selected =
                      String(station.id) ===
                      String(stationId);
                    return (
                      <li
                        key={station.id}
                        className={`${free ? "" : "disabled"}${selected ? " selected" : ""}`.trim()}
                        role="radio"
                        aria-checked={selected}
                        tabIndex={free ? 0 : -1}
                        onClick={() =>
                          free && setStationId(station.id)
                        }
                        onKeyDown={(event) => {
                          if (
                            free &&
                            (event.key === "Enter" ||
                              event.key === " ")
                          ) {
                            event.preventDefault();
                            setStationId(station.id);
                          }
                        }}
                      >
                        <span
                          className="radio"
                          aria-hidden="true"
                        />
                        <div style={{ flex: 1 }}>
                          <strong>
                            {text(station.name)}
                          </strong>
                          <small>
                            {text(station.address)}
                          </small>
                        </div>
                        <span
                          className={free ? "free" : "full"}
                        >
                          {free
                            ? `${station.returnSlots} free slots`
                            : "No free slots"}
                        </span>
                      </li>
                    );
                  })
                ) : (
                  <li className="disabled">
                    <small>
                      No stations are available.
                    </small>
                  </li>
                )}
              </ul>
            </div>

            <aside className="col-right">
              <section className="card">
                <h2>Rental summary</h2>
                <div className="line">
                  <span>Reference</span>
                  <strong id="ref">
                    {text(rental.reference)}
                  </strong>
                </div>
                <div className="line">
                  <span>Started</span>
                  <strong id="started">
                    {dateTime(rental.startTime)}
                  </strong>
                </div>
                <div className="line">
                  <span>Duration so far</span>
                  <strong id="duration">{elapsed}</strong>
                </div>
                <div className="line">
                  <span>Rate</span>
                  <strong id="rate">
                    {rate(rental.pricePerMinute)} / min
                  </strong>
                </div>
                <div className="total">
                  <span className="label">
                    Estimated total
                  </span>
                  <strong id="total">
                    {cash(rental.cost)}
                  </strong>
                </div>
                <p className="note">
                  The final total is calculated when you
                  confirm. Your rental stays in your
                  history.
                </p>
              </section>

              <button
                className="btn-danger"
                type="button"
                id="confirm"
                disabled={!stationId || saving}
                onClick={() => setConfirmOpen(true)}
              >
                {saving ? "Submitting…" : "Confirm return"}
              </button>
              <Link
                className="btn-secondary"
                to="/pages/customer/active-rental.html"
              >
                Back to active rental
              </Link>
            </aside>
          </div>
        )}

        {empty && (
          <section className="card empty" id="empty">
            <h2>No rental to return</h2>
            <p>
              Open your active rental to return a PowerBank.
            </p>
            <Link
              className="btn-primary"
              to="/pages/customer/active-rental.html"
            >
              Go to active rental
            </Link>
          </section>
        )}

        <ConfirmDialog
          open={confirmOpen}
          title="Confirm PowerBank return"
          message={
            selectedStation
              ? `Return your PowerBank to ${selectedStation.name}? Your rental will be closed and you will proceed to photo upload.`
              : ""
          }
          confirmLabel="Confirm return"
          busy={saving}
          onConfirm={confirmReturn}
          onCancel={() => !saving && setConfirmOpen(false)}
        />
      </main>
    </>
  );
}

export function ReturnPhotosPage() {
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const { signedIn } = useApp();

  const [record, setRecord] = useState(null);
  const [files, setFiles] = useState([]);
  const [previews, setPreviews] = useState([]);
  const [dragOver, setDragOver] = useState(false);
  const [error, setError] = useState("");
  const [saving, setSaving] = useState(false);
  const [empty, setEmpty] = useState(false);

  const returnId = Number(searchParams.get("return"));

  useEffect(() => {
    let active = true;
    if (!signedIn)
      return () => {
        active = false;
      };
    if (!returnId) {
      setEmpty(true);
      return () => {
        active = false;
      };
    }
    setEmpty(false);
    api.returns
      .get(returnId)
      .then((result) => active && setRecord(result))
      .catch((cause) => {
        if (!active) return;
        if (cause.status === 404) setEmpty(true);
        else setError(cause.message);
      });
    return () => {
      active = false;
    };
  }, [signedIn, returnId]);

  useEffect(() => {
    const items = files.map((file) => ({
      file,
      url: URL.createObjectURL(file),
    }));
    setPreviews(items);
    return () =>
      items.forEach(({ url }) => URL.revokeObjectURL(url));
  }, [files]);

  function selectFiles(selection) {
    const incoming = [...selection];
    const invalid = incoming.find(
      (file) =>
        !["image/jpeg", "image/png"].includes(file.type) ||
        file.size > 5 * 1024 * 1024,
    );
    if (invalid) {
      setError(
        `${invalid.name} must be a JPG or PNG and no larger than 5 MB.`,
      );
      return;
    }
    const existingKeys = new Set(
      files.map(
        (f) => `${f.name}-${f.size}-${f.lastModified}`,
      ),
    );
    const merged = [
      ...files,
      ...incoming.filter(
        (f) =>
          !existingKeys.has(
            `${f.name}-${f.size}-${f.lastModified}`,
          ),
      ),
    ];
    if ((record?.images?.length || 0) + merged.length > 6) {
      setError("Only 6 photos are allowed for one return.");
      return;
    }
    setError("");
    setFiles(merged);
  }

  async function upload() {
    if (!record || !files.length || saving) {
      setError(
        "Choose at least one photo before submitting.",
      );
      return;
    }
    setSaving(true);
    setError("");
    try {
      await api.returns.upload(record.id, files);
      navigate(
        `/pages/customer/return-inspection.html?return=${record.id}`,
      );
    } catch (cause) {
      setError(cause.message);
      setSaving(false);
    }
  }

  if (!signedIn) {
    return (
      <LoginGate
        title="Sign in to upload return photos"
        message="Sign in to add photos and follow the return review."
        nextPath={`/pages/customer/return-photos.html${window.location.search}`}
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

        <section className="workflow-head">
          <div>
            <p className="label">Return inspection</p>
            <h1>Document the PowerBank condition</h1>
            <p className="muted-lg" id="return-summary">
              {record
                ? `${text(record.reference)} · ${text(record.returnStationName)}`
                : "Loading return…"}
            </p>
          </div>
          {record && (
            <span
              id="status"
              className={`review-status ${String(record.status).toLowerCase()}`}
            >
              {statusText(record.status)}
            </span>
          )}
        </section>

        {record && (
          <div className="workflow-grid" id="content">
            <section className="card">
              <h2>Photos of the returned PowerBank</h2>
              <p className="muted">
                JPG or PNG, up to 5 MB each, maximum 6
                photos. Images are stored securely and
                reviewed manually.
              </p>

              <label
                className={`upload-zone${dragOver ? " is-dragover" : ""}`}
                htmlFor="files"
                onDragOver={(event) => {
                  event.preventDefault();
                  setDragOver(true);
                }}
                onDragLeave={() => setDragOver(false)}
                onDrop={(event) => {
                  event.preventDefault();
                  setDragOver(false);
                  selectFiles(event.dataTransfer.files);
                }}
              >
                <input
                  id="files"
                  name="files"
                  type="file"
                  accept="image/jpeg,image/png"
                  multiple
                  onChange={(event) => {
                    selectFiles(event.target.files);
                    event.target.value = "";
                  }}
                />
                <UploadIcon size={24} />
                <span>
                  <strong>Choose photos</strong>
                  <br />
                  <small>
                    or drag and drop JPG/PNG files here
                  </small>
                </span>
              </label>

              <div
                id="previews"
                className="preview-grid"
                aria-live="polite"
              >
                {previews.map(({ file, url }, index) => (
                  <article
                    className="preview"
                    key={`${file.name}-${file.lastModified}`}
                  >
                    <img
                      alt={`Preview of ${file.name}`}
                      src={url}
                      width="160"
                      height="120"
                      loading="lazy"
                    />
                    <span className="file-name">
                      {file.name}
                    </span>
                    <button
                      type="button"
                      aria-label={`Remove ${file.name}`}
                      onClick={() =>
                        setFiles((current) =>
                          current.filter(
                            (_, itemIndex) =>
                              itemIndex !== index,
                          ),
                        )
                      }
                    >
                      <CloseIcon size={14} />
                    </button>
                  </article>
                ))}
              </div>

              <div
                className="actions"
                style={{ marginTop: "16px" }}
              >
                <button
                  id="upload"
                  className="btn-primary"
                  type="button"
                  disabled={saving || !files.length}
                  onClick={upload}
                >
                  {saving ? "Uploading…" : "Submit photos"}
                </button>
                <Link
                  id="continue"
                  className="btn-secondary"
                  to={`/pages/customer/return-inspection.html?return=${record.id}`}
                >
                  Continue to inspection status
                </Link>
              </div>
            </section>

            <aside className="card">
              <h2>Return details</h2>
              <ul
                id="return-details"
                className="record-list"
              >
                {[
                  ["Return reference", record.reference],
                  ["Station", record.returnStationName],
                  ["Returned", dateTime(record.returnedAt)],
                  [
                    "Photos already saved",
                    `${record.images?.length || 0} / 6`,
                  ],
                ].map(([label, value]) => (
                  <li key={label}>
                    <span>{label}</span>
                    <strong>{text(value)}</strong>
                  </li>
                ))}
              </ul>
              <p
                className="muted small"
                style={{ marginTop: "12px" }}
              >
                Uploaded photos cannot be changed after
                submission.
              </p>
            </aside>
          </div>
        )}

        {empty && (
          <section id="empty" className="card">
            <h2>Return not found</h2>
            <p className="muted">
              Open this page from a return you own.
            </p>
            <Link
              className="btn-primary"
              to="/pages/customer/rentals.html"
            >
              View rentals
            </Link>
          </section>
        )}
      </main>
    </>
  );
}
