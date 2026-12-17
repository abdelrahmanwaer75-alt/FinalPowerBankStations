import { useCallback, useEffect, useRef, useState } from "react";
import { useI18n } from "../../shared/i18n/index.jsx";
import {
  DEFAULT_METHOD,
  METHODS,
  analyzePixels,
  canvasToObjectUrl,
  getEngine,
  loadEngine,
  paintMask,
  paintOverlay,
  readImageFile,
} from "../services/crackDetection.js";
import "../styles/crack-demo.css";

const PROJECT_URL =
  "https://github.com/abdelrahmanwaer75-alt/Final-Project-Image";
const MAX_ROWS = 8;

const ERROR_COPY = {
  decode:
    "This file could not be read as an image. Use a JPEG, PNG or WebP photo; iPhone HEIC files need to be shared as JPEG first.",
  "too-large":
    "That image is larger than 40 megapixels. Pick a smaller photo so the browser can finish the analysis.",
  "engine-network":
    "The vision engine could not be downloaded. Check your connection and try again.",
  "engine-missing":
    "The vision engine did not start in this browser. Try reloading the page.",
  "engine-unusable":
    "The vision engine loaded but is not usable in this browser.",
  "no-window": "This page has to run in a browser.",
};

function nextFrame() {
  return new Promise((resolve) => {
    window.setTimeout(resolve, 0);
  });
}

export default function CrackDemoPage() {
  const { t } = useI18n();
  const pixelsRef = useRef(null);
  const urlsRef = useRef({ photo: "", overlay: "", mask: "" });
  const runRef = useRef(0);

  const [photo, setPhoto] = useState(null);
  const [method, setMethod] = useState(DEFAULT_METHOD);
  const [result, setResult] = useState(null);
  const [overlayUrl, setOverlayUrl] = useState("");
  const [maskUrl, setMaskUrl] = useState("");
  const [stage, setStage] = useState("");
  const [error, setError] = useState("");
  const [dragging, setDragging] = useState(false);
  const [engineMs, setEngineMs] = useState(0);

  const releaseUrl = useCallback((key) => {
    const url = urlsRef.current[key];
    if (url) {
      URL.revokeObjectURL(url);
      urlsRef.current[key] = "";
    }
  }, []);

  useEffect(() => () => {
    const urls = urlsRef.current;
    ["photo", "overlay", "mask"].forEach((key) => {
      if (urls[key]) URL.revokeObjectURL(urls[key]);
    });
  }, []);

  const runMethod = useCallback(
    async (methodKey) => {
      const pixels = pixelsRef.current;
      if (!pixels) return;
      const run = runRef.current + 1;
      runRef.current = run;
      setStage("analyse");
      await nextFrame();
      try {
        const analysis = analyzePixels(getEngine(), pixels, methodKey);
        const overlay = await canvasToObjectUrl(paintOverlay(analysis, pixels));
        const mask = await canvasToObjectUrl(paintMask(analysis));
        if (runRef.current !== run) {
          URL.revokeObjectURL(overlay);
          URL.revokeObjectURL(mask);
          return;
        }
        releaseUrl("overlay");
        releaseUrl("mask");
        urlsRef.current.overlay = overlay;
        urlsRef.current.mask = mask;
        setOverlayUrl(overlay);
        setMaskUrl(mask);
        setResult(analysis);
        setError("");
      } catch (caught) {
        if (runRef.current === run) setError(caught?.message || "unknown");
      } finally {
        if (runRef.current === run) setStage("");
      }
    },
    [releaseUrl],
  );

  const handleFile = useCallback(
    async (file) => {
      if (!file) return;
      setError("");
      setResult(null);
      releaseUrl("photo");
      releaseUrl("overlay");
      releaseUrl("mask");
      pixelsRef.current = null;
      setPhoto(null);
      setOverlayUrl("");
      setMaskUrl("");
      runRef.current += 1;
      try {
        if (!getEngine()) {
          setStage("engine");
          const started = performance.now();
          await loadEngine();
          setEngineMs(performance.now() - started);
        }
        setStage("decode");
        const decoded = await readImageFile(file);
        urlsRef.current.photo = decoded.objectUrl;
        pixelsRef.current = decoded.imageData;
        setPhoto({
          name: file.name,
          url: decoded.objectUrl,
          width: decoded.width,
          height: decoded.height,
        });
        await runMethod(method);
      } catch (caught) {
        setError(caught?.message || "unknown");
        setStage("");
      }
    },
    [method, releaseUrl, runMethod],
  );

  const changeMethod = useCallback(
    (next) => {
      setMethod(next);
      if (pixelsRef.current) runMethod(next);
    },
    [runMethod],
  );

  const stageLabel =
    stage === "engine"
      ? t("Downloading the vision engine (about 4.5 MB, first visit only)…")
      : stage === "decode"
        ? t("Reading the image…")
        : stage === "analyse"
          ? t("Analysing the pixels on your device…")
          : stage === "paint"
            ? t("Drawing the mask and the overlay…")
            : "";

  const errorText = error
    ? t(ERROR_COPY[error]) || t("The analysis stopped unexpectedly. Try another photo.")
    : "";

  const busy = Boolean(stage);
  const percent = result ? (result.fraction * 100).toFixed(2) : "0.00";
  const selected = METHODS.find((item) => item.key === method) || METHODS[0];

  return (
    <>
      <a className="skip-link" href="#main-content">
        {t("Skip to main content")}
      </a>

      <main id="main-content" className="details-main crack-main">
        <section className="card crack-intro">
          <p className="crack-eyebrow">{t("CSE281 · Digital Image Processing")}</p>
          <h1>{t("PowerBank image inspection demo")}</h1>
          <p className="muted-lg">
            {t(
              "Pick a photo of a PowerBank and our university project's crack-detection pipeline runs on it right here in your browser, with all five methods and the same measurements as the Python demo.",
            )}
          </p>

          <ul className="crack-note">
            <li>
              {t(
                "This is a university image-processing project. It is not a safety assessment and not a damage verdict for a PowerBank.",
              )}
            </li>
            <li>
              {t(
                "Your photo is processed on your device and is never uploaded to a server.",
              )}
            </li>
            <li>
              {t(
                "The method looks for dark pixels, which is what cracks look like on concrete. It was measured on concrete photos, not on PowerBank shells, so treat the highlight as a demonstration only.",
              )}
            </li>
          </ul>
        </section>

        <section className="card">
          <h2>{t("Choose a photo")}</h2>
          <p className="muted">
            {t(
              "JPEG, PNG or WebP. Full resolution is analysed, so a phone photo of a few megapixels is ideal.",
            )}
          </p>

          <div
            className={`crack-drop ${dragging ? "is-dragging" : ""}`}
            onDragOver={(event) => {
              event.preventDefault();
              setDragging(true);
            }}
            onDragLeave={() => setDragging(false)}
            onDrop={(event) => {
              event.preventDefault();
              setDragging(false);
              if (busy) return;
              handleFile(event.dataTransfer?.files?.[0]);
            }}
          >
            <p className="crack-drop-title">
              {t("Drop an image here, or choose one from your device")}
            </p>
            <label className="btn-primary crack-file-label">
              <span>{busy ? t("Working…") : t("Choose an image")}</span>
              <input
                type="file"
                accept="image/*"
                disabled={busy}
                onChange={(event) => {
                  const file = event.target.files?.[0];
                  event.target.value = "";
                  handleFile(file);
                }}
              />
            </label>
            {photo && (
              <p className="crack-file-name" title={photo.name}>
                {photo.name} · <span dir="ltr">{photo.width} × {photo.height}</span>
              </p>
            )}
          </div>

          <div className="crack-method-picker">
            <label className="crack-method-label" htmlFor="crack-method">
              {t("Method")}
            </label>
            <select
              id="crack-method"
              className="crack-method-select"
              value={method}
              onChange={(event) => changeMethod(event.target.value)}
            >
              {METHODS.map((item) => (
                <option key={item.key} value={item.key}>
                  {t(item.key)}
                </option>
              ))}
            </select>
            <p className="crack-method-steps">{t(selected.steps)}</p>
          </div>

          <p className="crack-status" role="status" aria-live="polite">
            {stageLabel}
          </p>

          {errorText && (
            <div className="data-banner is-error" role="alert">
              {errorText}
            </div>
          )}
        </section>

        {result && (
          <>
            <section className="card">
              <h2>{t("Measurements")}</h2>
              <div className="crack-stats">
                <div className="crack-stat">
                  <span className="crack-stat-label">
                    {t("Crack area")}
                  </span>
                  <strong className="crack-stat-value">{percent}%</strong>
                </div>
                <div className="crack-stat">
                  <span className="crack-stat-label">
                    {t("Highlighted pixels")}
                  </span>
                  <strong className="crack-stat-value">
                    {result.foreground.toLocaleString("en-US")}
                  </strong>
                </div>
                <div className="crack-stat">
                  <span className="crack-stat-label">
                    {t("Connected regions")}
                  </span>
                  <strong className="crack-stat-value">
                    {result.objects.length.toLocaleString("en-US")}
                  </strong>
                </div>
                <div className="crack-stat">
                  <span className="crack-stat-label">
                    {t("Image size")}
                  </span>
                  <strong className="crack-stat-value">
                    {result.width} × {result.height}
                  </strong>
                </div>
                <div className="crack-stat">
                  <span className="crack-stat-label">
                    {t("Analysis time")}
                  </span>
                  <strong className="crack-stat-value">
                    {result.elapsedMs.toFixed(0)} ms
                  </strong>
                </div>
              </div>
              <p className="crack-method">
                {t("Method")}: <strong>{t(result.method)}</strong> ·{" "}
                {t("8-connected components")} ·{" "}
                <a href={PROJECT_URL} target="_blank" rel="noreferrer">
                  {t("project source")}
                </a>
                {engineMs > 0 && (
                  <>
                    {" · "}
                    {t("vision engine ready in {seconds} s", {
                      seconds: (engineMs / 1000).toFixed(1),
                    })}
                  </>
                )}
              </p>
            </section>

            <section className="card">
              <h2>{t("Original, overlay and mask")}</h2>
              <div className="crack-panels">
                <figure className="crack-panel">
                  <img src={photo?.url} alt={t("The uploaded image")} />
                  <figcaption>{t("Original")}</figcaption>
                </figure>
                <figure className="crack-panel">
                  <img
                    src={overlayUrl}
                    alt={t(
                      "The uploaded image with the detected regions highlighted in red",
                    )}
                  />
                  <figcaption>{t("Overlay (45% red)")}</figcaption>
                </figure>
                <figure className="crack-panel">
                  <img
                    src={maskUrl}
                    alt={t("Binary mask of the detected regions")}
                  />
                  <figcaption>{t("Binary mask")}</figcaption>
                </figure>
              </div>
            </section>

            {result.objects.length > 0 && (
              <section className="card">
                <h2>{t("Largest regions")}</h2>
                <p className="muted">
                  {t(
                    "The biggest connected groups of highlighted pixels, largest first.",
                  )}
                </p>
                <div className="crack-table-wrap">
                  <table className="crack-table">
                    <thead>
                      <tr>
                        <th scope="col">#</th>
                        <th scope="col">{t("Area (px)")}</th>
                        <th scope="col">{t("Bounding box")}</th>
                      </tr>
                    </thead>
                    <tbody>
                      {result.objects
                        .slice(0, MAX_ROWS)
                        .map((object, index) => (
                          <tr key={`${object.x}-${object.y}-${object.area}`}>
                            <td>{index + 1}</td>
                            <td>
                              {object.area.toLocaleString("en-US")}
                            </td>
                            <td>
                              <span dir="ltr">
                                {object.width} × {object.height} @ ({object.x},{" "}
                                {object.y})
                              </span>
                            </td>
                          </tr>
                        ))}
                    </tbody>
                  </table>
                </div>
                {result.objects.length > MAX_ROWS && (
                  <p className="muted-sm">
                    {t("Showing the first {shown} of {total} regions.", {
                      shown: MAX_ROWS,
                      total: result.objects.length,
                    })}
                  </p>
                )}
              </section>
            )}
          </>
        )}
      </main>
    </>
  );
}
