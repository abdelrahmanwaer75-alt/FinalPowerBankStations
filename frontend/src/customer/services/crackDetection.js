/**
 * Browser port of the CSE281 "Concrete Crack Detection and Segmentation"
 * pipeline (Final-Project-Image), frozen final method "Baseline 1".
 *
 * The Python source it mirrors:
 *   python/src/segmentation.py  run_pipeline_details() -> baseline_1()
 *   python/src/morphology.py    measure_mask()
 *
 * Steps, in the same order as the Python code:
 *   1. RGB(A) image -> grayscale (cv2.COLOR_RGB2GRAY coefficients).
 *   2. Fixed inverse threshold at 127 with max value 1: every pixel with
 *      gray <= 127 becomes foreground ("dark cracks" polarity).
 *   3. 8-connected component statistics on the binary mask.
 *
 * Running the same calls through OpenCV.js keeps the numbers identical to the
 * Python demo: on the reference images the foreground pixel count, the area
 * fraction and the component count match exactly.
 */

export const OPENCV_URL = "https://docs.opencv.org/5.1.0/opencv.js";
const OPENCV_SCRIPT_ID = "crack-demo-opencv";
export const FROZEN_METHOD = "Baseline 1";
export const THRESHOLD = 127;
export const OVERLAY_ALPHA = 0.45;
/** Guard so a 100 MP scan cannot lock the tab up. */
export const MAX_PIXELS = 40 * 1000 * 1000;

let enginePromise = null;
let engineModule = null;

/** The initialised OpenCV.js module, or null before loadEngine() resolves. */
export function getEngine() {
  return engineModule;
}

/**
 * Load OpenCV.js once per page visit.
 *
 * The promise resolves with nothing on purpose: the Emscripten module is a
 * thenable, and resolving a promise with a thenable makes the promise
 * machinery call its .then() again, which never settles.
 */
export function loadEngine() {
  if (engineModule) return Promise.resolve();
  if (enginePromise) return enginePromise;

  enginePromise = new Promise((resolve, reject) => {
    if (typeof window === "undefined") {
      reject(new Error("no-window"));
      return;
    }

    const finish = () => {
      const module = window.cv;
      if (module && module.Mat) {
        engineModule = module;
        resolve();
      } else {
        reject(new Error("engine-unusable"));
      }
    };

    const existing = window.cv;
    if (existing && existing.Mat) {
      engineModule = existing;
      resolve();
      return;
    }
    if (existing && typeof existing.then === "function") {
      existing.then(() => finish());
      return;
    }

    const script = document.createElement("script");
    script.id = OPENCV_SCRIPT_ID;
    script.async = true;
    script.src = OPENCV_URL;
    script.onload = () => {
      const module = window.cv;
      if (!module) {
        reject(new Error("engine-missing"));
        return;
      }
      if (typeof module.then === "function") {
        module.then(() => finish());
      } else if (module.Mat) {
        engineModule = module;
        resolve();
      } else {
        module.onRuntimeInitialized = finish;
      }
    };
    script.onerror = () => reject(new Error("engine-network"));
    document.head.appendChild(script);
  });

  enginePromise.catch(() => {
    enginePromise = null;
  });

  return enginePromise;
}

/**
 * Run the frozen method on decoded pixels.
 * @param {object} cv initialised OpenCV.js module
 * @param {ImageData} imageData RGBA pixels at the analysis resolution
 */
export function analyzePixels(cv, imageData) {
  const started = performance.now();
  const src = cv.matFromImageData(imageData);
  const gray = new cv.Mat();
  const mask = new cv.Mat();
  const labels = new cv.Mat();
  const stats = new cv.Mat();
  const centroids = new cv.Mat();

  try {
    cv.cvtColor(src, gray, cv.COLOR_RGBA2GRAY);
    cv.threshold(gray, mask, THRESHOLD, 1, cv.THRESH_BINARY_INV);
    const componentCount = cv.connectedComponentsWithStats(
      mask,
      labels,
      stats,
      centroids,
      8,
      cv.CV_32S,
    );

    const width = mask.cols;
    const height = mask.rows;
    const total = width * height;
    const binary = new Uint8Array(total);
    let foreground = 0;
    for (let index = 0; index < total; index += 1) {
      if (mask.data[index]) {
        binary[index] = 1;
        foreground += 1;
      }
    }

    const objects = [];
    for (let label = 1; label < componentCount; label += 1) {
      const offset = label * 5;
      objects.push({
        area: stats.data32S[offset + 4],
        x: stats.data32S[offset],
        y: stats.data32S[offset + 1],
        width: stats.data32S[offset + 2],
        height: stats.data32S[offset + 3],
      });
    }
    objects.sort((a, b) => b.area - a.area);

    return {
      method: FROZEN_METHOD,
      threshold: THRESHOLD,
      width,
      height,
      total,
      binary,
      foreground,
      fraction: total ? foreground / total : 0,
      objects,
      elapsedMs: performance.now() - started,
    };
  } finally {
    src.delete();
    gray.delete();
    mask.delete();
    labels.delete();
    stats.delete();
    centroids.delete();
  }
}

/** White mask on black, the same picture the Python demo saves as the mask. */
export function paintMask(result) {
  const data = new Uint8ClampedArray(result.total * 4);
  for (let index = 0; index < result.total; index += 1) {
    const value = result.binary[index] ? 255 : 0;
    const offset = index * 4;
    data[offset] = value;
    data[offset + 1] = value;
    data[offset + 2] = value;
    data[offset + 3] = 255;
  }
  return new ImageData(data, result.width, result.height);
}

/** Red highlight at 45% over the source pixels, as create_overlay() does. */
export function paintOverlay(result, sourcePixels) {
  const data = new Uint8ClampedArray(sourcePixels.data);
  for (let index = 0; index < result.total; index += 1) {
    if (!result.binary[index]) continue;
    const offset = index * 4;
    data[offset] = Math.floor(
      data[offset] * (1 - OVERLAY_ALPHA) + 255 * OVERLAY_ALPHA,
    );
    data[offset + 1] = Math.floor(
      data[offset + 1] * (1 - OVERLAY_ALPHA),
    );
    data[offset + 2] = Math.floor(
      data[offset + 2] * (1 - OVERLAY_ALPHA),
    );
  }
  return new ImageData(data, result.width, result.height);
}

function decodeImage(url) {
  return new Promise((resolve, reject) => {
    const image = new Image();
    image.decoding = "async";
    image.onload = () => resolve(image);
    image.onerror = () => reject(new Error("decode"));
    image.src = url;
  });
}

/**
 * Decode a picked file at full resolution.
 * Returns the pixels plus an object URL the page can show as the original.
 */
export async function readImageFile(file) {
  const objectUrl = URL.createObjectURL(file);
  try {
    const image = await decodeImage(objectUrl);
    const width = image.naturalWidth || image.width;
    const height = image.naturalHeight || image.height;
    if (!width || !height) throw new Error("decode");
    if (width * height > MAX_PIXELS) {
      URL.revokeObjectURL(objectUrl);
      throw new Error("too-large");
    }
    const canvas = document.createElement("canvas");
    canvas.width = width;
    canvas.height = height;
    const context = canvas.getContext("2d", { willReadFrequently: true });
    context.drawImage(image, 0, 0);
    const imageData = context.getImageData(0, 0, width, height);
    return { objectUrl, width, height, imageData };
  } catch (error) {
    URL.revokeObjectURL(objectUrl);
    throw error;
  }
}

/** Canvas -> object URL, so a 12 MP result never becomes a huge data URL. */
export function canvasToObjectUrl(imageData) {
  const canvas = document.createElement("canvas");
  canvas.width = imageData.width;
  canvas.height = imageData.height;
  canvas.getContext("2d").putImageData(imageData, 0, 0);
  return new Promise((resolve) => {
    canvas.toBlob((blob) => {
      resolve(blob ? URL.createObjectURL(blob) : "");
    }, "image/png");
  });
}
