/**
 * Turns a chosen photo into a small square JPEG before it is uploaded, so a
 * 6 MB phone photo does not have to travel to the server and back.
 * Centre-crops to a square and keeps the file well under the server's limit.
 */
export async function squareAvatar(file, size = 384, quality = 0.85) {
  if (!file) throw new Error("Choose a photo first.");
  if (!/^image\/(jpeg|png|webp|heic|heif)$/.test(file.type || "")) {
    throw new Error("Choose a JPG or PNG photo.");
  }

  const url = URL.createObjectURL(file);
  try {
    const image = await new Promise((resolve, reject) => {
      const element = new Image();
      element.onload = () => resolve(element);
      element.onerror = () =>
        reject(new Error("That photo could not be opened."));
      element.src = url;
    });

    const source = Math.min(image.naturalWidth, image.naturalHeight);
    if (!source) throw new Error("That photo could not be opened.");
    const sx = (image.naturalWidth - source) / 2;
    const sy = (image.naturalHeight - source) / 2;

    const canvas = document.createElement("canvas");
    canvas.width = size;
    canvas.height = size;
    const context = canvas.getContext("2d");
    if (!context) throw new Error("The photo could not be prepared.");
    context.imageSmoothingQuality = "high";
    // White base so a transparent PNG does not turn black in JPEG.
    context.fillStyle = "#ffffff";
    context.fillRect(0, 0, size, size);
    context.drawImage(image, sx, sy, source, source, 0, 0, size, size);

    const blob = await new Promise((resolve) =>
      canvas.toBlob(resolve, "image/jpeg", quality),
    );
    if (!blob) throw new Error("The photo could not be prepared.");
    return new File([blob], "avatar.jpg", { type: "image/jpeg" });
  } finally {
    URL.revokeObjectURL(url);
  }
}
