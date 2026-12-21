import { useEffect, useRef, useState } from "react";
import "../../../../shared/styles/details.css";
import "../../../../shared/styles/auth.css";
import { api } from "../../../api.js";
import { useI18n } from "../../../../shared/i18n/index.jsx";
import { stationText } from "../../../station/domain/station.js";
import {
  analyzePixels,
  getEngine,
  loadEngine,
  paintOverlay,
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
 * this browser tab with the method the project's report pins (Baseline 1); the
 * server only stores the photos and opens a maintenance ticket.
 */
export default function ReportCrackPage() {
  const { t, lang } = useI18n();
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
      photos.forEach((item) => URL.revokeObjectURL(item.previewUrl));
    },
    [photos],
  );

  async function measureOne(picked) {
    // loadEngine() resolves with nothing on purpose (the OpenCV module is a
    // thenable), so the module itself comes from getEngine().
    await loadEngine();
    const measured = analyzePixels(getEngine(), picked.imageData, PINNED_METHOD);
    const overlayData = paintOverlay(measured, picked.imageData);
    const overlayBlob = await imageDataToBlob(overlayData);
    return { ...picked, measured, overlayBlob };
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
        setBusy("measure");
        added.push(await measureOne(picked));
        setPhotos((prev) => [...prev, picked]);
      }
      setPhotos((prev) => {
        const measured = added.map((item) => ({
          previewUrl: item.previewUrl,
          measured: item.measured,
          overlayBlob: item.overlayBlob,
        }));
        return prev.map((item) => {
          const match = measured.find((m) => m.previewUrl === item.previewUrl);
          return match ? { ...item, ...match } : item;
        });
      });
    } catch {
      setError(t("The photo could not be analysed. Try a closer, well-lit picture."));
    } finally {
      setBusy("");
      if (fileRef.current) fileRef.current.value = "";
    }
  }

  function removePhoto(url) {
    URL.revokeObjectURL(url);
    setPhotos((prev) => prev.filter((item) => item.previewUrl !== url));
  }

  const worst = photos.reduce(
    (best, item) =>
      item.measured && (!best || item.measured.fraction > best.fraction)
        ? item.measured
        : best,
    null,
  );
  const regions = photos.reduce(
    (sum, item) => sum + (item.measured ? item.measured.objects.length : 0),
    0,
  );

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
    const worstPhoto = photos.find((item) => item.measured === worst);
    if (worstPhoto?.overlayBlob) {
      form.append("overlay", worstPhoto.overlayBlob, "crack-overlay.jpg");
    }
    form.append("stationId", values.stationId);
    if (values.reporterName.trim()) form.append("reporterName", values.reporterName.trim());
    if (values.reporterPhone.trim()) form.append("reporterPhone", values.reporterPhone.trim());
    if (values.note.trim()) form.append("note", values.note.trim());
    form.append("method", PINNED_METHOD);
    if (worst) {
      form.append("crackPercent", (worst.fraction * 100).toFixed(2));
      form.append("objectCount", String(regions));
      form.append("pixels", String(worst.width));
    }
    try {
      const saved = await api.complaints.create(form);
      setDone(saved);
      photos.forEach((item) => URL.revokeObjectURL(item.previewUrl));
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
          <div className="admin-photo-grid">
            {photos.map((item) => (
              <figure className="admin-photo-card" key={item.previewUrl}>
                <img src={item.previewUrl} alt={t("Your photo")} />
                <figcaption>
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
