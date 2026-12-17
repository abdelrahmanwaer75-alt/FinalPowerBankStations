import { useEffect, useRef, useState } from "react";
import "../styles/details.css";
import "../styles/auth.css";
import { api } from "../../shared/services/api.js";
import { useI18n } from "../../shared/i18n/index.jsx";
import {
  DEFAULT_METHOD,
  METHODS,
  analyzePixels,
  canvasToObjectUrl,
  getEngine,
  loadEngine,
  paintOverlay,
} from "../services/crackDetection.js";

/** Longest side the browser measures. A phone photo is far bigger than needed. */
const MAX_SIDE = 1400;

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

function imageDataToBlob(imageData) {
  const canvas = document.createElement("canvas");
  canvas.width = imageData.width;
  canvas.height = imageData.height;
  canvas.getContext("2d").putImageData(imageData, 0, 0);
  return new Promise((resolve) => {
    canvas.toBlob((blob) => resolve(blob), "image/jpeg", 0.85);
  });
}

/**
 * Crack complaint for any customer, signed in or not. The measurement runs in
 * this browser tab with the same five methods as the image project; the server
 * only stores the two photos and opens a maintenance ticket.
 */
export default function ReportCrackPage() {
  const { t } = useI18n();
  const [stations, setStations] = useState([]);
  const [values, setValues] = useState({
    stationId: "",
    serial: "",
    reporterName: "",
    reporterPhone: "",
    note: "",
  });
  const [method, setMethod] = useState(DEFAULT_METHOD);
  const [photo, setPhoto] = useState(null);
  const [result, setResult] = useState(null);
  const [overlay, setOverlay] = useState({ url: "", blob: null });
  const [busy, setBusy] = useState("");
  const [error, setError] = useState("");
  const [done, setDone] = useState(null);
  const fileRef = useRef(null);

  useEffect(() => {
    let cancelled = false;
    api.stations
      .list()
      .then((data) => {
        if (cancelled) return;
        const rows = Array.isArray(data) ? data : data?.content || [];
        setStations(rows);
      })
      .catch(() => {});
    return () => {
      cancelled = true;
    };
  }, []);

  useEffect(
    () => () => {
      if (photo?.previewUrl) URL.revokeObjectURL(photo.previewUrl);
      if (overlay.url) URL.revokeObjectURL(overlay.url);
    },
    // Only the URLs matter here; the objects themselves are replaced wholesale.
    [photo?.previewUrl, overlay.url],
  );

  async function measure(imageData, methodKey) {
    setBusy("measure");
    setError("");
    try {
      // loadEngine() resolves with nothing on purpose (the OpenCV module is a
      // thenable), so the module itself comes from getEngine().
      await loadEngine();
      const measured = analyzePixels(getEngine(), imageData, methodKey);
      const overlayData = paintOverlay(measured, imageData);
      const url = await canvasToObjectUrl(overlayData);
      const blob = await imageDataToBlob(overlayData);
      setResult(measured);
      setOverlay({ url, blob });
    } catch {
      setError(t("The photo could not be analysed. Try a closer, well-lit picture."));
      setResult(null);
    } finally {
      setBusy("");
    }
  }

  async function pickPhoto(file) {
    if (!file) return;
    setDone(null);
    setResult(null);
    setBusy("load");
    setError("");
    try {
      const picked = await readPicked(file);
      setPhoto(picked);
      setBusy("");
      await measure(picked.imageData, method);
    } catch {
      setBusy("");
      setError(t("This file is not a readable photo."));
    }
  }

  async function changeMethod(next) {
    setMethod(next);
    if (photo) await measure(photo.imageData, next);
  }

  async function submit(event) {
    event.preventDefault();
    if (!photo) {
      setError(t("Add a photo of the device first."));
      return;
    }
    if (!values.serial.trim() && !values.stationId) {
      setError(t("Type the PowerBank serial number or choose the station."));
      return;
    }
    setBusy("send");
    setError("");
    const form = new FormData();
    form.append("photo", photo.blob, "photo.jpg");
    if (overlay.blob) form.append("overlay", overlay.blob, "crack-overlay.jpg");
    if (values.stationId) form.append("stationId", values.stationId);
    if (values.serial.trim()) form.append("serial", values.serial.trim());
    if (values.reporterName.trim()) form.append("reporterName", values.reporterName.trim());
    if (values.reporterPhone.trim()) form.append("reporterPhone", values.reporterPhone.trim());
    if (values.note.trim()) form.append("note", values.note.trim());
    form.append("method", result?.method || method);
    if (result) {
      form.append("crackPercent", (result.fraction * 100).toFixed(2));
      form.append("objectCount", String(result.objects.length));
      form.append("pixels", String(result.width));
    }
    try {
      const saved = await api.complaints.create(form);
      setDone(saved);
      setPhoto(null);
      setResult(null);
      setOverlay({ url: "", blob: null });
      setValues((prev) => ({ ...prev, note: "", serial: "" }));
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
          <div className="home-actions">
            <button
              type="button"
              className="home-button home-button-primary"
              onClick={() => setDone(null)}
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
            "Take a photo of the cracked case. The check runs in your browser and the maintenance team gets the photo with the measurement.",
          )}
        </p>

        {error ? (
          <div className="data-banner is-error" role="alert">
            {error}
          </div>
        ) : null}

        <div className="field">
          <span className="field-label">{t("Photo of the device")}</span>
          {/* A hidden input keeps the picker's own English chrome off the page. */}
          <input
            ref={fileRef}
            id="crack-photo"
            type="file"
            accept="image/*"
            capture="environment"
            hidden
            onChange={(event) => pickPhoto(event.target.files?.[0])}
          />
          <div className="home-actions">
            <button
              type="button"
              className="home-button home-button-secondary"
              onClick={() => fileRef.current?.click()}
            >
              <span>{photo ? t("Choose another photo") : t("Choose a photo")}</span>
            </button>
          </div>
        </div>

        {busy === "load" ? <p className="muted">{t("Reading the photo…")}</p> : null}
        {busy === "measure" ? <p className="muted">{t("Measuring the cracks…")}</p> : null}

        {photo ? (
          <div className="admin-photo-grid">
            <figure className="admin-photo-card">
              <img src={photo.previewUrl} alt={t("Your photo")} />
              <figcaption>{t("Your photo")}</figcaption>
            </figure>
            {overlay.url ? (
              <figure className="admin-photo-card">
                <img src={overlay.url} alt={t("Detected cracks")} />
                <figcaption>{t("Detected cracks")}</figcaption>
              </figure>
            ) : null}
          </div>
        ) : null}

        {result ? (
          <>
            <p className="muted">
              {t("Cracks cover {percent}% of the photo · {objects} regions", {
                percent: (result.fraction * 100).toFixed(2),
                objects: result.objects.length,
              })}
            </p>
            <div className="field">
              <label htmlFor="crack-method">{t("Detection method")}</label>
              <select
                id="crack-method"
                value={method}
                onChange={(event) => changeMethod(event.target.value)}
              >
                {METHODS.map((entry) => (
                  <option key={entry.key} value={entry.key}>
                    {entry.key}
                  </option>
                ))}
              </select>
            </div>
          </>
        ) : null}

        <form className="complaint-form" onSubmit={submit}>
          <div className="field">
            <label htmlFor="crack-serial">{t("PowerBank serial number")}</label>
            <input
              id="crack-serial"
              value={values.serial}
              placeholder="PB-001-04"
              onChange={(event) =>
                setValues((prev) => ({ ...prev, serial: event.target.value }))
              }
            />
          </div>
          <div className="field">
            <label htmlFor="crack-station">{t("Or choose the station")}</label>
            <select
              id="crack-station"
              value={values.stationId}
              onChange={(event) =>
                setValues((prev) => ({ ...prev, stationId: event.target.value }))
              }
            >
              <option value="">{t("Not sure")}</option>
              {stations.map((station) => (
                <option key={station.id} value={station.id}>
                  {station.name}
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
