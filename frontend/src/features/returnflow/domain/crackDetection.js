/**
 * Browser port of the CSE281 "Concrete Crack Detection and Segmentation"
 * pipeline (Final-Project-Image), for all five methods the project's demo
 * server exposes through POST /api/process?method=...
 *
 * The Python source it mirrors:
 *   python/src/segmentation.py  run_pipeline_details() -> baseline_1(), baseline_2(),
 *                               pipeline_a(), pipeline_b(), pipeline_c()
 *   python/src/morphology.py    fill_binary_holes(), remove_small_components(),
 *                               measure_mask()
 *
 * Every method ends with the same measurement step: 8-connected component
 * statistics on the binary mask, exactly as measure_mask() does it.
 */

export const OPENCV_URL = "https://docs.opencv.org/5.1.0/opencv.js";
const OPENCV_SCRIPT_ID = "crack-demo-opencv";
export const OVERLAY_ALPHA = 0.45;
/** Guard so a 100 MP scan cannot lock the tab up. */
export const MAX_PIXELS = 40 * 1000 * 1000;

/** The five methods from python/src/pipeline.py AVAILABLE_METHODS, in that order. */
export const METHODS = [
  {
    key: "Baseline 1",
    steps:
      "Grayscale, then a fixed inverse threshold at 127: every pixel with gray ≤ 127 counts as crack.",
  },
  {
    key: "Baseline 2",
    steps:
      "Grayscale, Otsu inverse threshold, then a 3×3 opening to drop single-pixel noise.",
  },
  {
    key: "Pipeline A",
    steps:
      "Grayscale, CLAHE contrast enhancement (clip 2.0, 8×8 tiles), 5×5 Gaussian smoothing, then an Otsu inverse threshold.",
  },
  {
    key: "Pipeline B (C=33)",
    steps:
      "Grayscale, 5×5 median filter, CLAHE (clip 3.0, 8×8 tiles), adaptive Gaussian threshold (block 31, C 33), then a 3×3 closing.",
  },
  {
    key: "Pipeline C",
    steps:
      "Grayscale, 9×9 elliptical black-hat, Otsu threshold, 3×3 elliptical closing, fill enclosed holes, then drop regions under 20 px.",
  },
];

export const DEFAULT_METHOD = "Baseline 1";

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

/* ---------- mask helpers, matching python/src/morphology.py ---------- */

/** cv.Mat (0/1 or 0/255) -> Uint8Array of 0/1, like to_binary_u8 + (mask > 0). */
function toBinaryArray(mat) {
  const total = mat.rows * mat.cols;
  const out = new Uint8Array(total);
  const data = mat.data;
  for (let index = 0; index < total; index += 1) {
    out[index] = data[index] ? 1 : 0;
  }
  return out;
}

function arrayToMat(cv, binary, width, height) {
  const mat = new cv.Mat(height, width, cv.CV_8UC1);
  mat.data.set(binary);
  return mat;
}

/**
 * scipy.ndimage.binary_fill_holes: fill background regions that a 4-connected
 * flood fill from the image border cannot reach.
 */
function fillBinaryHoles(binary, width, height) {
  const total = width * height;
  const reachable = new Uint8Array(total);
  const stack = new Int32Array(total);
  let top = 0;

  const push = (index) => {
    if (binary[index] || reachable[index]) return;
    reachable[index] = 1;
    stack[top] = index;
    top += 1;
  };

  for (let x = 0; x < width; x += 1) {
    push(x);
    push((height - 1) * width + x);
  }
  for (let y = 0; y < height; y += 1) {
    push(y * width);
    push(y * width + width - 1);
  }

  while (top > 0) {
    top -= 1;
    const index = stack[top];
    const x = index % width;
    const y = (index - x) / width;
    if (x > 0) push(index - 1);
    if (x < width - 1) push(index + 1);
    if (y > 0) push(index - width);
    if (y < height - 1) push(index + width);
  }

  const out = new Uint8Array(total);
  for (let index = 0; index < total; index += 1) {
    out[index] = binary[index] || !reachable[index] ? 1 : 0;
  }
  return out;
}

/** remove_small_components(): keep 8-connected components of at least minArea. */
function removeSmallComponents(cv, binary, width, height, minArea) {
  const source = arrayToMat(cv, binary, width, height);
  const labels = new cv.Mat();
  const stats = new cv.Mat();
  const centroids = new cv.Mat();
  try {
    const count = cv.connectedComponentsWithStats(
      source,
      labels,
      stats,
      centroids,
      8,
      cv.CV_32S,
    );
    const keep = new Uint8Array(count);
    for (let label = 1; label < count; label += 1) {
      keep[label] = stats.data32S[label * 5 + 4] >= minArea ? 1 : 0;
    }
    const labelData = labels.data32S;
    const out = new Uint8Array(width * height);
    for (let index = 0; index < out.length; index += 1) {
      out[index] = keep[labelData[index]] ? 1 : 0;
    }
    return out;
  } finally {
    source.delete();
    labels.delete();
    stats.delete();
    centroids.delete();
  }
}

/** A 0/1 mask as a cv.Mat, for the shared measurement step. */
function binaryMat(cv, binary, width, height) {
  return arrayToMat(cv, binary, width, height);
}

function otsuThreshold(cv, source, inverse) {
  const out = new cv.Mat();
  const type = inverse ? cv.THRESH_BINARY_INV + cv.THRESH_OTSU : cv.THRESH_BINARY + cv.THRESH_OTSU;
  cv.threshold(source, out, 0, 1, type);
  return out;
}

function morphology(cv, source, op, shape, size) {
  const kernel = cv.getStructuringElement(shape, new cv.Size(size, size));
  const out = new cv.Mat();
  try {
    cv.morphologyEx(
      source,
      out,
      op,
      kernel,
      new cv.Point(-1, -1),
      1,
      cv.BORDER_CONSTANT,
      new cv.Scalar(0),
    );
  } finally {
    kernel.delete();
  }
  return out;
}

/** Build the 0/1 mask for one method, mirroring run_pipeline_details(). */
function buildMask(cv, gray, methodKey) {
  const width = gray.cols;
  const height = gray.rows;

  if (methodKey === "Baseline 1") {
    const out = new cv.Mat();
    cv.threshold(gray, out, 127, 1, cv.THRESH_BINARY_INV);
    try {
      return toBinaryArray(out);
    } finally {
      out.delete();
    }
  }

  if (methodKey === "Baseline 2") {
    const otsu = otsuThreshold(cv, gray, true);
    const opened = morphology(cv, otsu, cv.MORPH_OPEN, cv.MORPH_RECT, 3);
    try {
      return toBinaryArray(opened);
    } finally {
      otsu.delete();
      opened.delete();
    }
  }

  if (methodKey === "Pipeline A") {
    const clahe = new cv.CLAHE(2.0, new cv.Size(8, 8));
    const enhanced = new cv.Mat();
    const smoothed = new cv.Mat();
    clahe.apply(gray, enhanced);
    cv.GaussianBlur(enhanced, smoothed, new cv.Size(5, 5), 0, 0, cv.BORDER_DEFAULT);
    const otsu = otsuThreshold(cv, smoothed, true);
    try {
      return toBinaryArray(otsu);
    } finally {
      clahe.delete();
      enhanced.delete();
      smoothed.delete();
      otsu.delete();
    }
  }

  if (methodKey === "Pipeline B (C=33)") {
    const smoothed = new cv.Mat();
    cv.medianBlur(gray, smoothed, 5);
    const clahe = new cv.CLAHE(3.0, new cv.Size(8, 8));
    const enhanced = new cv.Mat();
    clahe.apply(smoothed, enhanced);
    const adaptive = new cv.Mat();
    cv.adaptiveThreshold(
      enhanced,
      adaptive,
      1,
      cv.ADAPTIVE_THRESH_GAUSSIAN_C,
      cv.THRESH_BINARY_INV,
      31,
      33,
    );
    const closed = morphology(cv, adaptive, cv.MORPH_CLOSE, cv.MORPH_RECT, 3);
    try {
      return toBinaryArray(closed);
    } finally {
      smoothed.delete();
      clahe.delete();
      enhanced.delete();
      adaptive.delete();
      closed.delete();
    }
  }

  if (methodKey === "Pipeline C") {
    const blackhat = morphology(cv, gray, cv.MORPH_BLACKHAT, cv.MORPH_ELLIPSE, 9);
    const otsu = otsuThreshold(cv, blackhat, false);
    const closed = morphology(cv, otsu, cv.MORPH_CLOSE, cv.MORPH_ELLIPSE, 3);
    try {
      const filled = fillBinaryHoles(toBinaryArray(closed), width, height);
      return removeSmallComponents(cv, filled, width, height, 20);
    } finally {
      blackhat.delete();
      otsu.delete();
      closed.delete();
    }
  }

  throw new Error(`unknown-method:${methodKey}`);
}

/**
 * Run one method on decoded pixels and measure it the way the Python demo does.
 * @param {object} cv initialised OpenCV.js module
 * @param {ImageData} imageData RGBA pixels at the analysis resolution
 * @param {string} methodKey one of METHODS[].key
 */
export function analyzePixels(cv, imageData, methodKey = DEFAULT_METHOD) {
  const started = performance.now();
  const src = cv.matFromImageData(imageData);
  const gray = new cv.Mat();
  let measureMat = null;
  const labels = new cv.Mat();
  const stats = new cv.Mat();
  const centroids = new cv.Mat();

  try {
    cv.cvtColor(src, gray, cv.COLOR_RGBA2GRAY);
    const width = gray.cols;
    const height = gray.rows;
    const total = width * height;
    const binary = buildMask(cv, gray, methodKey);

    let foreground = 0;
    for (let index = 0; index < total; index += 1) {
      if (binary[index]) foreground += 1;
    }

    measureMat = binaryMat(cv, binary, width, height);
    const componentCount = cv.connectedComponentsWithStats(
      measureMat,
      labels,
      stats,
      centroids,
      8,
      cv.CV_32S,
    );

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
      method: methodKey,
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
    if (measureMat) measureMat.delete();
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
    data[offset + 1] = Math.floor(data[offset + 1] * (1 - OVERLAY_ALPHA));
    data[offset + 2] = Math.floor(data[offset + 2] * (1 - OVERLAY_ALPHA));
  }
  return new ImageData(data, result.width, result.height);
}

/**
 * The same red overlay, with the measured regions boxed and numbered, largest
 * first. The boxes and their order come from the connected-component measurement
 * the pipeline already returns, so this only draws what was measured: a staff
 * note can point at "region 3" instead of describing a spot in words.
 *
 * Regions smaller than minArea are left unboxed (they are usually single dark
 * pixels), and at most maxRegions are numbered so the picture stays readable.
 */
export function paintNumberedOverlay(result, sourcePixels, options = {}) {
  const { maxRegions = 10, minArea = 40 } = options;
  const canvas = document.createElement("canvas");
  canvas.width = result.width;
  canvas.height = result.height;
  const context = canvas.getContext("2d");
  context.putImageData(paintOverlay(result, sourcePixels), 0, 0);

  const fontPx = Math.max(11, Math.round(result.height / 45));
  const line = Math.max(1, Math.round(Math.max(result.width, result.height) / 600));
  context.lineWidth = line;
  context.font = `600 ${fontPx}px system-ui, sans-serif`;
  context.textBaseline = "top";

  const regions = result.objects
    .filter((item) => item.area >= minArea)
    .slice(0, maxRegions);

  regions.forEach((region, index) => {
    context.strokeStyle = "rgba(255,255,255,0.9)";
    context.strokeRect(region.x, region.y, region.width, region.height);
    const label = String(index + 1);
    const labelWidth = context.measureText(label).width + 8;
    const labelHeight = fontPx + 6;
    context.fillStyle = "rgba(180,0,0,0.92)";
    context.fillRect(region.x, region.y, labelWidth, labelHeight);
    context.fillStyle = "#ffffff";
    context.fillText(label, region.x + 4, region.y + 3);
  });

  return canvas;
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
