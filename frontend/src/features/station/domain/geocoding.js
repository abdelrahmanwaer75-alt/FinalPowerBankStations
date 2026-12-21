const NOMINATIM = "https://nominatim.openstreetmap.org/search";

/**
 * Turns a typed address into a point, restricted to Egypt the way the route
 * page always has. Null means nothing matched; the page owns the wording.
 */
export async function geocodeAddress(text) {
  const response = await fetch(
    `${NOMINATIM}?format=jsonv2&limit=1&countrycodes=eg&q=${encodeURIComponent(text)}`,
    { headers: { Accept: "application/json" } },
  );
  const found = await response.json();
  if (!response.ok || !found.length) return null;
  return { lat: Number(found[0].lat), lng: Number(found[0].lon) };
}
