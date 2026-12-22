import { useEffect, useMemo, useRef, useState } from "react";
import { useSearchParams } from "react-router-dom";
import "../../../../shared/styles/details.css";
import "../../../../shared/styles/auth.css";
import { api } from "../../../api.js";
import { useI18n } from "../../../../shared/i18n/index.jsx";
import { stationText } from "../../../station/domain/station.js";
import {
  analyzePixels,
  getEngine,
  loadEngine,
  paintNumberedOverlay,
} from "../../domain/crackDetection.js";

/** Longest side the browser measures. A phone photo is far bigger than needed. */
const MAX_SIDE = 1400;
/**
 * The method the report pins. It is not the strongest of the five: Baseline 1 is
 * a fixed inverse threshold at 127, and the project's evaluation gave it the best
 * IoU of the set (0.1322 against 0.0467 for Pipeline C), which is why the app
 * matches the report. A global threshold reacts more to phone-camera light and
 * shadow than Pipeline C does, so the copy must not call it the best method.
 * The customer never picks a method.
 */
const PINNED_METHOD = "Baseline 1";
const MAX_PHOTOS = 6;
/** Above this share of dark pixels the photo is probably the background, not a crack. */
const DARK_PHOTO_SHARE = 0.5;

function readPicked(file) {
  return new Promise((resolve, reject) => {
    const url = URL.createObjectURL(file);
    const image = new Image();
    image.onload = () => {
      const width = image.naturalWidth || image.width;
      const height = image.naturalHeight || image.height;
      if (!width || !height) {
        URL.revokeObjectURL(url);
        reject(new Error("decode"));
        return;
      }
      const scale = Math.min(1, MAX_SIDE / Math.max(width, height));
      const canvas = document.createElement("canvas");
      canvas.width = Math.max(1, Math.round(width * scale));
      canvas.height = Math.max(1, Math.round(height * scale));
      const context = canvas.getContext("2d", { willReadFrequently: true });
      context.drawImage(image, 0, 0, canvas.width, canvas.height);
      const imageData = context.getImageData(0, 0, canvas.width, canvas.height);
      canvas.toBlob(
        (blob) => {
          URL.revokeObjectURL(url);
          if (!blob) {
            reject(new Error("encode"));
            return;
          }
          resolve({ imageData, blob, previewUrl: URL.createObjectURL(blob) });
        },
        "image/jpeg",
        0.85,
      );
    };
    image.onerror = () => {
      URL.revokeObjectURL(url);
      reject(new Error("decode"));
    };
    image.src = url;
  });
}

function canvasToBlob(canvas) {
  return new Promise((resolve) => {
    canvas.toBlob((blob) => resolve(blob), "image/jpeg", 0.85);
  });
}

/** Percent of the analysed photo covered by its single largest region. */
function largestRegionPercent(measured) {
  if (!measured || !measured.total || !measured.objects.length) return 0;
  return (measured.objects[0].area / measured.total) * 100;
}

/**
 * Crack complaint for any customer, signed in or not. The measurement runs in
 * this browser tab with the method the project's report pins (Baseline 1); the
 * server only stores the photos and opens a maintenance ticket.
 *
 * The customer sees what the check found before sending, and the same marked
 * picture comes back with the reference number, so the numbers are never a
 * black box on either side.
 */
export default function ReportCrackPage() {
  const { t, lang } = useI18n();
  const [searchParams] = useSearchParams();
  /** A station QR or a station page can open this form with the station already chosen. */
  const presetStation = (searchParams.get("station") || searchParams.get("s") || "").trim();
  const [stations, setStations] = useState([]);
  const [values, setValues] = useState({
    stationId: "",
    reporterName: "",
    reporterPhone: "",
    note: "",
  });
  const [photos, setPhotos] = useState([]);
  const [busy, setBusy] = useState("");
  const [error, setError] = useState("");
  const [done, setDone] = useState(null);
  const [doneMarkedUrl, setDoneMarkedUrl] = useState("");
  const fileRef = useRef(null);
  const liveUrls = useRef(new Set());

  useEffect(() => {
    let cancelled = false;
    api.stations
      .list()
      .then((data) => {
        if (cancelled) return;
        const rows = Array.isArray(data) ? data : data?.content || [];
        setStations(rows);
        if (presetStation) {
          const match = rows.find(
            (station) => String(station.id) === String(presetStation),
          );
          if (match) {
            setValues((prev) =>
              prev.stationId ? prev : { ...prev, stationId: String(match.id) },
            );
          }
        }
      })
      .catch(() => {});
    return () => {
      cancelled = true;
    };
  }, [presetStation]);

  // Every object URL this page makes is released when the page goes away, so a
  // long session of adding and removing photos does not pile up memory.
  useEffect(
    () => () => {
      liveUrls.current.forEach((url) => URL.revokeObjectURL(url));
      liveUrls.current.clear();
    },
    [],
  );

  function trackUrl(url) {
    if (url) liveUrls.current.add(url);
    return url;
  }

  function releaseUrl(url) {
    if (!url) return;
    URL.revokeObjectURL(url);
    liveUrls.current.delete(url);
  }

  async function measureOne(picked) {
    // loadEngine() resolves with nothing on purpose (the OpenCV module is a
    // thenable), so the module itself comes from getEngine().
    await loadEngine();
    const measured = analyzePixels(getEngine(), picked.imageData, PINNED_METHOD);
    // The marked picture is what staff sees and what a note can point at.
    const markedCanvas = paintNumberedOverlay(measured, picked.imageData);
    const overlayBlob = await canvasToBlob(markedCanvas);
    const markedUrl = overlayBlob ? trackUrl(URL.createObjectURL(overlayBlob)) : "";
    return { ...picked, measured, overlayBlob, markedUrl };
  }

  async function pickPhotos(files) {
    const chosen = Array.from(files || []).slice(0, MAX_PHOTOS - photos.length);
    if (!chosen.length) return;
    setDone(null);
    setBusy("load");
    setError("");
    const added = [];
    try {
      for (const file of chosen) {
        const picked = await readPicked(file);
        trackUrl(picked.previewUrl);
        setBusy("measure");
        added.push(await measureOne(picked));
      }
      setPhotos((prev) => [...prev, ...added]);
    } catch {
      added.forEach((item) => releaseUrl(item.previewUrl));
      setError(t("The photo could not be analysed. Try a closer, well-lit picture."));
    } finally {
      setBusy("");
      if (fileRef.current) fileRef.current.value = "";
    }
  }

  function removePhoto(url) {
    const going = photos.find((item) => item.previewUrl === url);
    if (going) {
      releaseUrl(going.previewUrl);
      releaseUrl(going.markedUrl);
    }
    setPhotos((prev) => prev.filter((item) => item.previewUrl !== url));
  }

  const worst = photos.reduce(
    (best, item) =>
      item.measured && (!best || item.measured.fraction > best.fraction)
        ? item.measured
        : best,
    null,
  );
  const worstPhoto = useMemo(
    () => (worst ? photos.find((item) => item.measured === worst) : null),
    [photos, worst],
  );
  const regions = worst ? worst.objects.length : 0;
  const percent = worst ? worst.fraction * 100 : 0;

  /**
   * Two photos make the measurement meaningless, and it is better to say so
   * before the customer sends: a photo with no dark pixel at all, and a photo
   * that is mostly dark (the PowerBank on a dark table reads as one big crack).
   */
  const qualityWarning = !worst
    ? ""
    : worst.fraction === 0
      ? t("No dark areas were found in this photo. Move closer to the crack and keep the light even.")
      : worst.fraction > DARK_PHOTO_SHARE
        ? t("Most of this photo reads as dark. Put the PowerBank on a light background and take it again.")
        : "";

  async function submit(event) {
    event.preventDefault();
    if (!photos.length) {
      setError(t("Add a photo of the device first."));
      return;
    }
    if (!values.stationId) {
      setError(t("Type the station number or choose the station."));
      return;
    }
    setBusy("send");
    setError("");
    const form = new FormData();
    photos.forEach((item, index) => {
      form.append("photo", item.blob, `photo-${index + 1}.jpg`);
    });
    if (worstPhoto?.overlayBlob) {
      form.append("overlay", worstPhoto.overlayBlob, "crack-overlay.jpg");
    }
    form.append("stationId", values.stationId);
    if (values.reporterName.trim()) form.append("reporterName", values.reporterName.trim());
    if (values.reporterPhone.trim()) form.append("reporterPhone", values.reporterPhone.trim());
    if (values.note.trim()) form.append("note", values.note.trim());
    form.append("method", PINNED_METHOD);
    if (worst) {
      // Every number below describes the same photo: the worst one. Mixing the
      // percentage of one photo with the region count of all of them made the
      // stored figures impossible to compare.
      form.append("crackPercent", (worst.fraction * 100).toFixed(2));
      form.append("objectCount", String(worst.objects.length));
      form.append("largestRegionPercent", largestRegionPercent(worst).toFixed(2));
      form.append("pixels", String(worst.width));
    }
    try {
      const saved = await api.complaints.create(form);
      setDoneMarkedUrl(worstPhoto?.markedUrl || "");
      setDone(saved);
      photos.forEach((item) => {
        releaseUrl(item.previewUrl);
        if (item.markedUrl !== worstPhoto?.markedUrl) releaseUrl(item.markedUrl);
      });
      setPhotos([]);
      setValues((prev) => ({ ...prev, note: "" }));
    } catch (cause) {
      setError(cause.message || t("The complaint could not be sent."));
    } finally {
      setBusy("");
    }
  }

  if (done) {
    return (
      <main id="main-content" className="details-main">
        <section className="card">
          <h1>{t("Complaint received")}</h1>
          <p className="muted-lg">
            {t("Your reference number: {reference}", { reference: done.reference })}
          </p>
          <p className="muted">
            {t(
              "The maintenance team reviews the photos and the measurement. Keep this number if you need to follow up.",
            )}
          </p>
          {doneMarkedUrl ? (
            <figure className="crack-photo-card">
              <img src={doneMarkedUrl} alt={t("What the check marked")} />
              <figcaption>{t("What the check marked")}</figcaption>
            </figure>
          ) : null}
          <div className="home-actions">
            <button
              type="button"
              className="home-button home-button-primary"
              onClick={() => {
                releaseUrl(doneMarkedUrl);
                setDoneMarkedUrl("");
                setDone(null);
              }}
            >
              <span>{t("Send another complaint")}</span>
            </button>
          </div>
        </section>
      </main>
    );
  }

  return (
    <main id="main-content" className="details-main">
      <section className="card">
        <h1>{t("Report a damaged PowerBank")}</h1>
        <p className="muted-lg">
          {t(
            "Photograph the crack from a close distance. Up to six photos, and the check runs inside your browser.",
          )}
        </p>
        <p className="muted">
          {t(
            "The check marks dark pixels with a fixed threshold. Strong light or deep shadow can change the result, so it is a demonstration and a staff member reviews the photos.",
          )}
        </p>

        {error ? (
          <div className="data-banner is-error" role="alert">
            {error}
          </div>
        ) : null}

        <div className="field">
          <span className="field-label">
            {t("Photos of the crack")} ({photos.length}/{MAX_PHOTOS})
          </span>
          <input
            ref={fileRef}
            id="crack-photo"
            type="file"
            accept="image/*"
            capture="environment"
            multiple
            hidden
            onChange={(event) => pickPhotos(event.target.files)}
          />
          <div className="home-actions">
            <button
              type="button"
              className="home-button home-button-secondary"
              disabled={photos.length >= MAX_PHOTOS}
              onClick={() => fileRef.current?.click()}
            >
              <span>{photos.length ? t("Add another photo") : t("Choose a photo")}</span>
            </button>
          </div>
        </div>

        {busy === "load" ? <p className="muted">{t("Reading the photo…")}</p> : null}
        {busy === "measure" ? <p className="muted">{t("Checking the photos…")}</p> : null}

        {photos.length ? (
          <div className="crack-photo-grid">
            {photos.map((item) => (
              <figure className="crack-photo-card" key={item.previewUrl}>
                <img src={item.previewUrl} alt={t("Your photo")} />
                <figcaption>
                  {item.measured
                    ? `${t("Marked regions")}: ${item.measured.objects.length} · ${(item.measured.fraction * 100).toFixed(2)}%`
                    : ""}
                  <button
                    type="button"
                    className="link-button"
                    onClick={() => removePhoto(item.previewUrl)}
                  >
                    {t("Remove")}
                  </button>
                </figcaption>
              </figure>
            ))}
          </div>
        ) : null}

        {qualityWarning ? (
          <div className="data-banner is-error" role="status">
            {qualityWarning}
          </div>
        ) : null}

        {worst && worstPhoto ? (
          <section className="crack-result">
            <h2>{t("What the check found")}</h2>
            <p className="muted-lg">{t("On the photo with the most damage:")}</p>
            <ul className="crack-result-metrics">
              <li>
                <span>{t("Marked regions")}</span>
                <strong>{regions}</strong>
              </li>
              <li>
                <span>{t("Dark area")}</span>
                <strong>{percent.toFixed(2)}%</strong>
              </li>
            </ul>
            <figure className="crack-photo-card">
              <img src={worstPhoto.markedUrl} alt={t("What the check marked")} />
              <figcaption>{t("What the check marked")}</figcaption>
            </figure>
            <p className="muted small">
              {t(
                "These numbers come from your photos and are kept with the complaint. A staff member still reviews them.",
              )}
            </p>
          </section>
        ) : null}

        <form className="complaint-form" onSubmit={submit}>
          <div className="field">
            <label htmlFor="crack-station">{t("Station number")}</label>
            <select
              id="crack-station"
              value={values.stationId}
              onChange={(event) =>
                setValues((prev) => ({ ...prev, stationId: event.target.value }))
              }
            >
              <option value="">{t("Choose the station")}</option>
              {stations.map((station) => (
                <option key={station.id} value={station.id}>
                  {`${station.id} · ${stationText(station, lang).name}`}
                </option>
              ))}
            </select>
          </div>
          <div className="field">
            <label htmlFor="crack-name">{t("Your name")}</label>
            <input
              id="crack-name"
              value={values.reporterName}
              onChange={(event) =>
                setValues((prev) => ({ ...prev, reporterName: event.target.value }))
              }
            />
          </div>
          <div className="field">
            <label htmlFor="crack-phone">{t("Your phone number")}</label>
            <input
              id="crack-phone"
              inputMode="tel"
              value={values.reporterPhone}
              onChange={(event) =>
                setValues((prev) => ({ ...prev, reporterPhone: event.target.value }))
              }
            />
          </div>
          <div className="field">
            <label htmlFor="crack-note">{t("What happened?")}</label>
            <textarea
              id="crack-note"
              rows={3}
              value={values.note}
              onChange={(event) =>
                setValues((prev) => ({ ...prev, note: event.target.value }))
              }
            />
          </div>
          <div className="home-actions">
            <button
              type="submit"
              className="home-button home-button-primary"
              disabled={busy === "send"}
            >
              <span>{busy === "send" ? t("Sending…") : t("Send the complaint")}</span>
            </button>
          </div>
        </form>
      </section>
    </main>
  );
}
