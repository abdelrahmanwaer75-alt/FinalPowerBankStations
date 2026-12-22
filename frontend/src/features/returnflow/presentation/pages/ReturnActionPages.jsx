import { useEffect, useMemo, useRef, useState } from "react";
import L from "leaflet";
import "leaflet/dist/leaflet.css";
import { observeLeafletSize } from "../../../../shared/utils/observeLeafletSize.js";
import {
  Link,
  useNavigate,
  useSearchParams,
} from "react-router-dom";
import "../../../../shared/styles/details.css";
import "../../../../shared/styles/rental.css";
import "../../../../shared/styles/return.css";
import "../../../../shared/styles/workflow.css";
import { api } from "../../../api.js";
import { useApp } from "../../../../shared/context/AppContext.jsx";
import { useI18n } from "../../../../shared/i18n/index.jsx";
import { returnStationName, stationText } from "../../../station/domain/station.js";
import ReviewBanner from "../../../../shared/components/ReviewBanner.jsx";
import ConfirmDialog from "../../../../shared/components/ConfirmDialog.jsx";
import {
  CloseIcon,
  LockIcon,
  UploadIcon,
} from "../../../../shared/components/Icons.jsx";
import { currencyLabel, formatDateTime } from "../../../../shared/utils/locale.js";
import {
  analyzePixels,
  getEngine,
  loadEngine,
} from "../../domain/crackDetection.js";

/** The same measurement the damage report uses: Baseline 1, the method the project's report pins. */
const RETURN_CHECK_METHOD = "Baseline 1";
/** Longest side the browser measures; a phone photo is far bigger than needed. */
const RETURN_CHECK_MAX_SIDE = 1400;

/** Decode one picked file into pixels at the analysis size. */
function returnPhotoPixels(file) {
  return new Promise((resolve, reject) => {
    const url = URL.createObjectURL(file);
    const image = new Image();
    image.onload = () => {
      try {
        const width = image.naturalWidth || image.width;
        const height = image.naturalHeight || image.height;
        if (!width || !height) {
          reject(new Error("decode"));
          return;
        }
        const scale = Math.min(1, RETURN_CHECK_MAX_SIDE / Math.max(width, height));
        const canvas = document.createElement("canvas");
        canvas.width = Math.max(1, Math.round(width * scale));
        canvas.height = Math.max(1, Math.round(height * scale));
        const context = canvas.getContext("2d", { willReadFrequently: true });
        context.drawImage(image, 0, 0, canvas.width, canvas.height);
        resolve(context.getImageData(0, 0, canvas.width, canvas.height));
      } finally {
        URL.revokeObjectURL(url);
      }
    };
    image.onerror = () => {
      URL.revokeObjectURL(url);
      reject(new Error("decode"));
    };
    image.src = url;
  });
}

const text = (value) =>
  value == null || value === "" ? "—" : String(value);
const cash = (value) =>
  Number.isFinite(Number(value))
    ? `${currencyLabel()} ${Number(value).toFixed(2)}`
    : "—";
const rate = (value) =>
  Number.isFinite(Number(value))
    ? `${currencyLabel()} ${Number(value).toFixed(6).replace(/0+$/, "").replace(/\.$/, "")}`
    : "—";
const dateTime = (value) => formatDateTime(value);
const statusText = (value) =>
  String(value || "PENDING_REVIEW")
    .replaceAll("_", " ")
    .toLowerCase();

function LoginGate({ title, message, nextPath }) {
  const { t } = useI18n();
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
          <h1>{title}</h1>
          <p>{message}</p>
          <Link
            className="login-required-button"
            to={`/login?next=${encodeURIComponent(nextPath)}`}
          >{t("Sign in")}</Link>
        </section>
      </main>
    </>
  );
}

/** Straight-line distance in km; used only to order the return list. */
function distanceKm(from, station) {
  const lat = Number(station.lat);
  const lng = Number(station.lng);
  if (!Number.isFinite(lat) || !Number.isFinite(lng)) return null;
  const rad = (value) => (value * Math.PI) / 180;
  const dLat = rad(lat - from.lat);
  const dLng = rad(lng - from.lng);
  const a =
    Math.sin(dLat / 2) ** 2 +
    Math.cos(rad(from.lat)) * Math.cos(rad(lat)) * Math.sin(dLng / 2) ** 2;
  return 2 * 6371 * Math.asin(Math.min(1, Math.sqrt(a)));
}

async function getStations(lang) {
  const [rows, pricing] = await Promise.all([
    api.stations.list(),
    api.pricing.active().catch(() => null),
  ]);
  return rows.map((station) => ({
    id: station.id,
    // The name and address follow the language the page is in, not the raw record.
    name: stationText(station, lang).name,
    address: stationText(station, lang).address,
    returnSlots: Number(station.returnSlotsLeft ?? station.returnSlots ?? 0),
    lat: Number(station.latitude ?? station.lat),
    lng: Number(station.longitude ?? station.lng),
    price: pricing?.hourlyPrice ?? null,
  }));
}

export function ReturnPage() {
  const { t, lang } = useI18n();
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const { signedIn } = useApp();

  const [rental, setRental] = useState(null);
  const [terms, setTerms] = useState(null);
  const [stations, setStations] = useState([]);
  const [stationId, setStationId] = useState(null);
  const [seconds, setSeconds] = useState(0);
  const [error, setError] = useState("");
  const [empty, setEmpty] = useState(false);
  const [saving, setSaving] = useState(false);
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [coords, setCoords] = useState(null);

  const paramRentalId = Number(searchParams.get("rental"));

  // Ordered by how close the customer is, so a station 200 km away is not offered first.
  useEffect(() => {
    if (!navigator.geolocation) return undefined;
    let active = true;
    navigator.geolocation.getCurrentPosition(
      (position) => {
        if (active) {
          setCoords({
            lat: position.coords.latitude,
            lng: position.coords.longitude,
          });
        }
      },
      () => {},
      { enableHighAccuracy: false, timeout: 8000, maximumAge: 300000 },
    );
    return () => {
      active = false;
    };
  }, []);

  // Only stations that can take the PowerBank back, nearest first, and only five of
  // them: a list of every station in the country is not a choice, it is a wall.
  const orderedStations = useMemo(() => {
    const open = stations.filter(
      (station) => Number(station.returnSlots) > 0,
    );
    if (!coords) return open.slice(0, 5);
    const measured = open
      .map((station) => ({ ...station, distance: distanceKm(coords, station) }))
      .filter((station) => station.distance != null)
      .sort((a, b) => a.distance - b.distance);
    return (measured.length ? measured : open).slice(0, 5);
  }, [stations, coords]);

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
        const availableStations = await getStations(lang);
        const terms = await api.pricing.active().catch(() => null);
        if (active) setTerms(terms);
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
        `/return-photos?return=${returned.id}`,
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
        title={t("Sign in to return your PowerBank")}
        message={t("Sign in to choose a return station and complete your return.")}
        nextPath={`/return${window.location.search}`}
      />
    );
  }

  const elapsed = `${String(Math.floor(seconds / 3600)).padStart(2, "0")}:${String(Math.floor((seconds % 3600) / 60)).padStart(2, "0")}:${String(seconds % 60).padStart(2, "0")}`;

  // What comes back if they return now: the hours they paid for and did not use, less
  // the share the owner keeps. Nothing is promised when the hours are already used up.
  const earlyReturn = (() => {
    const plannedMinutes = Number(rental?.plannedMinutes || 0);
    const hourly = Number(terms?.hourlyPrice || 0);
    const percent = Number(terms?.earlyReturnFeePercent || 0);
    if (!plannedMinutes || hourly <= 0) return null;
    const usedHours = Math.max(0, Math.ceil(Number(rental?.elapsedMinutes || 0) / 60));
    const plannedHours = Math.round(plannedMinutes / 60);
    const unusedHours = plannedHours - usedHours;
    if (unusedHours <= 0) return null;
    const unused = unusedHours * hourly;
    const refund = Math.round(unused * (1 - percent / 100) * 100) / 100;
    if (refund <= 0) return null;
    return { unusedHours, refund, percent };
  })();

  return (
    <>
      <a className="skip-link" href="#main-content">{t("Skip to main content")}</a>

      <main id="main-content" className="details-main">
        <div className="status-bar">
          <div>
            <span className="label">{t("Docking and return")}</span>
            <h1>{t("Return your PowerBank")}</h1>
            <p className="muted-lg">{t("Choose a station with a free slot. Then insert the PowerBank into an empty bay.")}</p>
          </div>
          <div className="unit-pill">
            <span>{t("Unit")}</span>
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
              <h2>{t("Select return station")}</h2>
              <ul
                className="station-pick"
                id="stations"
                role="radiogroup"
                aria-label={t("Select return station")}
              >
                {orderedStations.length ? (
                  <>
                  {orderedStations.map((station) => {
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
                            {station.distance != null
                              ? ` · ${t("{distance} km away", {
                                  distance: station.distance.toFixed(1),
                                })}`
                              : ""}
                          </small>
                        </div>
                        <span
                          className={free ? "free" : "full"}
                        >
                          {free
                            ? t("{count} free slots", {
                                count: station.returnSlots,
                              })
                            : t("No free slots")}
                        </span>
                      </li>
                    );
                  })}
                  </>
                ) : (
                  <li className="disabled">
                    <small>{t("No stations are available.")}</small>
                  </li>
                )}
              </ul>
              <ReturnMiniMap
                stations={orderedStations}
                selectedId={stationId}
                onPick={setStationId}
                t={t}
              />
            </div>

            <aside className="col-right">
              <section className="card">
                <h2>{t("Rental summary")}</h2>
                <div className="line">
                  <span>{t("Reference")}</span>
                  <strong id="ref">
                    {text(rental.reference)}
                  </strong>
                </div>
                <div className="line">
                  <span>{t("Started")}</span>
                  <strong id="started">
                    {dateTime(rental.startTime)}
                  </strong>
                </div>
                <div className="line">
                  <span>{t("Duration so far")}</span>
                  <strong id="duration">{elapsed}</strong>
                </div>
                <div className="line">
                  <span>{t("Rate")}</span>
                  <strong id="rate">
                    {rate(rental.hourlyPrice ?? rental.pricePerMinute * 60)} / hour
                  </strong>
                </div>
                <div className="total">
                  <span className="label">{t("Estimated total")}</span>
                  <strong id="total">
                    {cash(rental.cost)}
                  </strong>
                </div>
                <p className="note">{t("The final total is calculated when you confirm. Your rental stays in your history.")}</p>
                {earlyReturn ? (
                  <p className="note" id="early-refund">
                    {t(
                      "Returning now gives back {refund} once staff approve your photos: {unused} hour(s) unused, less the {percent}% kept for an early return.",
                      {
                        refund: cash(earlyReturn.refund),
                        unused: earlyReturn.unusedHours,
                        percent: earlyReturn.percent,
                      },
                    )}
                  </p>
                ) : null}
              </section>

              <button
                className="btn-danger"
                type="button"
                id="confirm"
                disabled={!stationId || saving}
                onClick={() => setConfirmOpen(true)}
              >
                {saving ? t("Submitting…") : t("Confirm return")}
              </button>
              <Link
                className="btn-secondary"
                to="/active-rental"
              >{t("Back to active rental")}</Link>
            </aside>
          </div>
        )}

        {empty && (
          <section className="card empty" id="empty">
            <h2>{t("No rental to return")}</h2>
            <p>{t("Open your active rental to return a PowerBank.")}</p>
            <Link
              className="btn-primary"
              to="/active-rental"
            >{t("Go to active rental")}</Link>
          </section>
        )}

        <ConfirmDialog
          open={confirmOpen}
          title={t("Confirm PowerBank return")}
          message={
            selectedStation
              ? t(
                  "Return your PowerBank to {station}? Your rental will be closed and you will proceed to photo upload.",
                  { station: selectedStation.name },
                )
              : ""
          }
          confirmLabel={t("Confirm return")}
          busy={saving}
          onConfirm={confirmReturn}
          onCancel={() => !saving && setConfirmOpen(false)}
        />
      </main>
    </>
  );
}

export function ReturnPhotosPage() {
  const { t, lang } = useI18n();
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
  /** What the browser measured on the worst of these photos, sent with them. */
  const [check, setCheck] = useState(null);
  const [checking, setChecking] = useState(false);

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

  /**
   * The photos a customer sends back get the same browser check as a damage
   * report, so staff see the device condition even when nobody complained. The
   * numbers only describe the photos; nothing is uploaded until the customer
   * presses the button.
   */
  useEffect(() => {
    let cancelled = false;
    if (!files.length) {
      setCheck(null);
      setChecking(false);
      return () => {
        cancelled = true;
      };
    }
    setChecking(true);
    (async () => {
      try {
        await loadEngine();
        const cv = getEngine();
        let worst = null;
        for (const file of files) {
          const pixels = await returnPhotoPixels(file);
          const measured = analyzePixels(cv, pixels, RETURN_CHECK_METHOD);
          if (!worst || measured.fraction > worst.fraction) worst = measured;
        }
        if (!cancelled && worst) {
          setCheck({
            percent: Number((worst.fraction * 100).toFixed(2)),
            regions: worst.objects.length,
            width: worst.width,
          });
        }
      } catch {
        // A browser that cannot run the check still uploads the photos.
        if (!cancelled) setCheck(null);
      } finally {
        if (!cancelled) setChecking(false);
      }
    })();
    return () => {
      cancelled = true;
    };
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
      setError(t("Only 6 photos are allowed for one return."));
      return;
    }
    setError("");
    setFiles(merged);
  }

  async function upload() {
    if (!record || !files.length || saving) {
      setError(
        t("Choose at least one photo before submitting."),
      );
      return;
    }
    setSaving(true);
    setError("");
    try {
      await api.returns.upload(record.id, files, check);
      navigate(
        `/return-inspection?return=${record.id}`,
      );
    } catch (cause) {
      setError(cause.message);
      setSaving(false);
    }
  }

  if (!signedIn) {
    return (
      <LoginGate
        title={t("Sign in to upload return photos")}
        message={t("Sign in to add photos and follow the return review.")}
        nextPath={`/return-photos${window.location.search}`}
      />
    );
  }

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
            {error}
          </div>
        )}

        <section className="workflow-head">
          <div>
            <p className="label">{t("Return inspection")}</p>
            <h1>{t("Document the PowerBank condition")}</h1>
            <p className="muted-lg" id="return-summary">
              {record
                ? `${text(record.reference)} · ${returnStationName(record, lang)}`
                : t("Loading return…")}
            </p>
          </div>
          {record && <ReviewBanner status={record.status} />}
        </section>

        {record && (
          <div className="workflow-grid" id="content">
            <section className="card">
              <h2>{t("Photos of the returned PowerBank")}</h2>
              <p className="muted">{t("JPG or PNG, up to 5 MB each, maximum 6 photos. Images are stored securely and reviewed manually.")}</p>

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
                  <strong>{t("Choose photos")}</strong>
                  <br />
                  <small>
                    {t("or drag and drop JPG/PNG files here")}
                  </small>
                </span>
              </label>

              {checking ? (
                <p className="muted small">{t("Checking the photos in your browser…")}</p>
              ) : null}
              {check ? (
                <p className="muted small" id="return-crack-check">
                  {`${t("Browser check on the darkest photo:")} ${t("Marked regions")}: ${check.regions} · ${t("Dark area")}: ${check.percent.toFixed(2)}%`}
                </p>
              ) : null}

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
                  {saving ? t("Uploading…") : t("Submit photos")}
                </button>
                <Link
                  id="continue"
                  className="btn-secondary"
                  to={`/return-inspection?return=${record.id}`}
                >{t("Continue to inspection status")}</Link>
              </div>
            </section>

            <aside className="card">
              <h2>{t("Return details")}</h2>
              <ul
                id="return-details"
                className="record-list"
              >
                {[
                  [t("Return reference"), record.reference],
                  [t("Station"), returnStationName(record, lang)],
                  [t("Returned"), dateTime(record.returnedAt)],
                  [
                    t("Photos already saved"),
                    `\u2066${record.images?.length || 0} / 6\u2069`,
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
              >{t("Uploaded photos cannot be changed after submission.")}</p>
            </aside>
          </div>
        )}

        {empty && (
          <section id="empty" className="card">
            <h2>{t("Return not found")}</h2>
            <p className="muted">{t("Open this page from a return you own.")}</p>
            <Link
              className="btn-primary"
              to="/rentals"
            >{t("View rentals")}</Link>
          </section>
        )}
      </main>
    </>
  );
}


/**
 * The five stations on a small map, so the choice is a place and not only a name.
 * Clicking a pin picks that station, the same as tapping its row in the list.
 */
function ReturnMiniMap({ stations, selectedId, onPick, t }) {
  const boxRef = useRef(null);
  const mapRef = useRef(null);
  const layerRef = useRef(null);

  useEffect(() => {
    const box = boxRef.current;
    if (!box || mapRef.current) return undefined;
    const map = L.map(box, { zoomControl: true, scrollWheelZoom: false });
    L.tileLayer("https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png", {
      maxZoom: 19,
      attribution: `&copy; <a href="https://www.openstreetmap.org/copyright">${t("OpenStreetMap")}</a>`,
    }).addTo(map);
    mapRef.current = map;
    layerRef.current = L.layerGroup().addTo(map);
    const stop = observeLeafletSize(map, box);
    return () => {
      stop();
      map.remove();
      mapRef.current = null;
      layerRef.current = null;
    };
    // The map is built once; the pins are redrawn below.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    const map = mapRef.current;
    const layer = layerRef.current;
    if (!map || !layer) return;
    layer.clearLayers();
    const points = [];
    stations.forEach((station) => {
      if (!Number.isFinite(station.lat) || !Number.isFinite(station.lng)) return;
      const marker = L.circleMarker([station.lat, station.lng], {
        radius: String(station.id) === String(selectedId) ? 10 : 7,
        weight: 2,
        color: "#ffffff",
        fillColor: String(station.id) === String(selectedId) ? "#1b6cf0" : "#3f8bff",
        fillOpacity: 1,
      });
      marker.bindTooltip(station.name || "", { direction: "top" });
      marker.on("click", () => onPick(station.id));
      marker.addTo(layer);
      points.push([station.lat, station.lng]);
    });
    if (points.length === 1) {
      map.setView(points[0], 13);
    } else if (points.length > 1) {
      map.fitBounds(points, { padding: [24, 24] });
    }
  }, [stations, selectedId, onPick]);

  if (!stations.length) return null;

  return (
    <div className="return-mini-map">
      <div
        ref={boxRef}
        className="return-mini-map-canvas"
        role="img"
        aria-label={t("Map of the nearest stations that can take the PowerBank back")}
      />
    </div>
  );
}
