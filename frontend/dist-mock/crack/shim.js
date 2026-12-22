/*
 * Browser shim for the CSE281 concrete crack inspection page.
 *
 * The page in this folder is the project's own frontend, copied unchanged from
 * github.com/abdelrahmanwaer75-alt/Final-Project-Image. That frontend expects a
 * Python server (python/app/server.py) behind /api/info, /api/process and
 * /api/evaluate, and that server is not deployed anywhere. This file answers
 * those three calls in the browser with the same five segmentation methods, so
 * the page works on a static host. app.js and styles.css are not modified.
 *
 * It also downscales each picked image before segmentation so large photos stay
 * light to process.
 */
(() => {
  "use strict";

  const MAX_SIDE = 1600;
  const MAX_PIXELS = 1600 * 1600;
  const MAX_UPLOAD_BYTES = 12 * 1024 * 1024;
  const FROZEN_METHOD = "Baseline 1";

  const realFetch = window.fetch.bind(window);
  let detectorPromise = null;
  const detector = () => {
    if (!detectorPromise) detectorPromise = import("./detect.js");
    return detectorPromise;
  };

  function jsonResponse(value, status) {
    return new Response(JSON.stringify(value), {
      status: status || 200,
      headers: { "Content-Type": "application/json; charset=utf-8" },
    });
  }

  function loadImage(blob) {
    const url = URL.createObjectURL(blob);
    return new Promise((resolve, reject) => {
      const image = new Image();
      image.decoding = "async";
      image.onload = () => resolve({ image, url });
      image.onerror = () => {
        URL.revokeObjectURL(url);
        reject(new Error("The uploaded file is not a readable image."));
      };
      image.src = url;
    });
  }

  // Downscale before segmentation: the longest side is capped and the pixel
  // budget is kept, so a 12 MP phone photo never reaches the pipeline whole.
  function drawScaled(image, forceWidth, forceHeight) {
    const width = forceWidth || image.naturalWidth || image.width;
    const height = forceHeight || image.naturalHeight || image.height;
    if (!width || !height) {
      throw new Error("The uploaded file is not a readable image.");
    }
    const scale = forceWidth
      ? 1
      : Math.min(
          1,
          MAX_SIDE / Math.max(width, height),
          Math.sqrt(MAX_PIXELS / (width * height)),
        );
    const outWidth = Math.max(1, Math.round(width * scale));
    const outHeight = Math.max(1, Math.round(height * scale));
    const canvas = document.createElement("canvas");
    canvas.width = outWidth;
    canvas.height = outHeight;
    const context = canvas.getContext("2d", { willReadFrequently: true });
    context.drawImage(image, 0, 0, outWidth, outHeight);
    return {
      canvas,
      context,
      width: outWidth,
      height: outHeight,
      imageData: context.getImageData(0, 0, outWidth, outHeight),
    };
  }

  function canvasFromImageData(imageData) {
    const canvas = document.createElement("canvas");
    canvas.width = imageData.width;
    canvas.height = imageData.height;
    canvas.getContext("2d").putImageData(imageData, 0, 0);
    return canvas;
  }

  function grayscaleCanvas(imageData) {
    const data = new Uint8ClampedArray(imageData.width * imageData.height * 4);
    const source = imageData.data;
    for (let index = 0; index < imageData.width * imageData.height; index += 1) {
      const offset = index * 4;
      const value = Math.round(
        0.299 * source[offset] +
          0.587 * source[offset + 1] +
          0.114 * source[offset + 2],
      );
      data[offset] = value;
      data[offset + 1] = value;
      data[offset + 2] = value;
      data[offset + 3] = 255;
    }
    return canvasFromImageData(
      new ImageData(data, imageData.width, imageData.height),
    );
  }

  async function runMethod(imageData, method) {
    const mod = await detector();
    await mod.loadEngine();
    return mod.analyzePixels(mod.getEngine(), imageData, method);
  }

  function measurementsOf(result) {
    return {
      crack_pixel_count: result.foreground,
      crack_area_fraction: result.fraction,
      object_count: result.objects.length,
      objects: result.objects.slice(0, 50).map((item, index) => ({
        label: index + 1,
        area: item.area,
        x: item.x,
        y: item.y,
        width: item.width,
        height: item.height,
        centroid_x: item.x + item.width / 2,
        centroid_y: item.y + item.height / 2,
      })),
    };
  }

  async function handleProcess(url) {
    const params = new URL(url, location.href).searchParams;
    const method = params.get("method") || FROZEN_METHOD;
    const includeStages = params.get("include_stages") === "1";
    const blob = arguments[1];
    if (!blob || !blob.size) {
      return jsonResponse({ error: "Choose an image under 12 MB." }, 413);
    }
    if (blob.size > MAX_UPLOAD_BYTES) {
      return jsonResponse({ error: "Choose an image under 12 MB." }, 413);
    }
    const { image, url: objectUrl } = await loadImage(blob);
    try {
      const frame = drawScaled(image);
      const result = await runMethod(frame.imageData, method);
      const mod = await detector();
      const maskCanvas = canvasFromImageData(mod.paintMask(result));
      const overlayCanvas = canvasFromImageData(
        mod.paintOverlay(result, frame.imageData),
      );
      const response = {
        method,
        measurements: measurementsOf(result),
        processing_time_ms: result.elapsedMs,
        original: frame.canvas.toDataURL("image/png"),
        mask: maskCanvas.toDataURL("image/png"),
        overlay: overlayCanvas.toDataURL("image/png"),
        stage_count: includeStages ? 3 : 3,
      };
      if (includeStages) {
        response.stages = [
          {
            name: "Downscaled input",
            time_ms: 0,
            image: frame.canvas.toDataURL("image/png"),
          },
          {
            name: "Grayscale",
            time_ms: 0,
            image: grayscaleCanvas(frame.imageData).toDataURL("image/png"),
          },
          {
            name: "Binary mask",
            time_ms: result.elapsedMs,
            image: maskCanvas.toDataURL("image/png"),
          },
        ];
      }
      return jsonResponse(response);
    } finally {
      URL.revokeObjectURL(objectUrl);
    }
  }

  function runLengthEncode(binary) {
    const runs = [];
    let value = binary[0] ? 1 : 0;
    let count = 0;
    for (let index = 0; index < binary.length; index += 1) {
      const bit = binary[index] ? 1 : 0;
      if (bit === value) {
        count += 1;
      } else {
        runs.push(count);
        value = bit;
        count = 1;
      }
    }
    if (count) runs.push(count);
    return runs;
  }

  async function handleEvaluate(url, form) {
    const includePreview =
      new URL(url, location.href).searchParams.get("include_preview") === "1";
    const imageFile = form.get("image");
    const maskFile = form.get("mask");
    if (!imageFile || !maskFile) {
      return jsonResponse(
        { error: "Choose both an image file and its matching mask." },
        400,
      );
    }
    if (
      imageFile.size > MAX_UPLOAD_BYTES ||
      maskFile.size > MAX_UPLOAD_BYTES
    ) {
      return jsonResponse(
        { error: "Each image and mask must be no larger than 12 MB." },
        413,
      );
    }
    const imageLoaded = await loadImage(imageFile);
    const maskLoaded = await loadImage(maskFile);
    try {
      const frame = drawScaled(imageLoaded.image);
      const maskFrame = drawScaled(
        maskLoaded.image,
        frame.width,
        frame.height,
      );
      const result = await runMethod(frame.imageData, FROZEN_METHOD);
      const maskData = maskFrame.imageData.data;
      let truePositive = 0;
      let falsePositive = 0;
      let falseNegative = 0;
      let groundTruthPixels = 0;
      for (let index = 0; index < result.total; index += 1) {
        const truth = maskData[index * 4] > 127;
        const predicted = Boolean(result.binary[index]);
        if (truth) groundTruthPixels += 1;
        if (predicted && truth) truePositive += 1;
        else if (predicted) falsePositive += 1;
        else if (truth) falseNegative += 1;
      }
      const union = truePositive + falsePositive + falseNegative;
      const precision =
        truePositive + falsePositive
          ? truePositive / (truePositive + falsePositive)
          : 0;
      const recall =
        truePositive + falseNegative
          ? truePositive / (truePositive + falseNegative)
          : 0;
      const f1 =
        precision + recall ? (2 * precision * recall) / (precision + recall) : 0;

      const encodeStart = performance.now();
      const runs = runLengthEncode(result.binary);
      const encodeMs = performance.now() - encodeStart;
      const compressedBytes = runs.length * 4 + 4;

      const response = {
        image_name: imageFile.name,
        mask_name: maskFile.name,
        method: FROZEN_METHOD,
        iou: union ? truePositive / union : 0,
        precision,
        recall,
        f1,
        processing_time_ms: result.elapsedMs,
        rle: {
          raw_bytes: result.total,
          compressed_bytes: compressedBytes,
          compression_ratio: compressedBytes ? result.total / compressedBytes : 0,
          lossless: true,
          encode_decode_ms: encodeMs,
        },
      };
      if (includePreview) {
        const mod = await detector();
        response.mask_preview = canvasFromImageData(
          mod.paintMask(result),
        ).toDataURL("image/png");
        response.overlay_preview = canvasFromImageData(
          mod.paintOverlay(result, frame.imageData),
        ).toDataURL("image/png");
      }
      return jsonResponse(response);
    } finally {
      URL.revokeObjectURL(imageLoaded.url);
      URL.revokeObjectURL(maskLoaded.url);
    }
  }

  window.fetch = async function patchedFetch(input, init) {
    const url = typeof input === "string" ? input : input.url;
    const options = init || {};
    const path = new URL(url, location.href).pathname;
    try {
      if (path === "/api/info") {
        return jsonResponse({ frozen_method: FROZEN_METHOD });
      }
      if (path === "/api/process") {
        return await handleProcess(url, options.body);
      }
      if (path === "/api/evaluate") {
        return await handleEvaluate(url, options.body);
      }
    } catch (error) {
      return jsonResponse(
        { error: error.message || "This image could not be processed." },
        400,
      );
    }
    return realFetch(input, init);
  };
})();
