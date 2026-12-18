/**
 * A station is stored in both languages. The site shows the one it is in and
 * falls back to the other side rather than showing nothing.
 */
export function stationText(station, lang) {
  if (!station) {
    return { name: "", address: "", city: "", description: "" };
  }
  const arabic = lang === "ar";
  const pick = (ar, en, plain) => {
    const first = arabic ? ar : en;
    const second = arabic ? en : ar;
    return first || plain || second || "";
  };
  return {
    name: pick(station.nameAr, station.nameEn, station.name),
    address: pick(station.addressAr, station.addressEn, station.address),
    city: pick(station.cityAr, station.cityEn, station.city),
    description: pick(
      station.descriptionAr,
      station.descriptionEn,
      station.description,
    ),
  };
}

/** The two languages of one station, as the admin form edits them. */
export function stationLanguages(station) {
  return {
    nameAr: station?.nameAr || "",
    nameEn: station?.nameEn || "",
    addressAr: station?.addressAr || "",
    addressEn: station?.addressEn || "",
    cityAr: station?.cityAr || "",
    cityEn: station?.cityEn || "",
    descriptionAr: station?.descriptionAr || "",
    descriptionEn: station?.descriptionEn || "",
  };
}

/** The pickup station's name on a rental, in the language the site is in. */
export function rentalStationName(rental, lang) {
  if (!rental) return "";
  const arabic = lang === "ar";
  return (
    (arabic ? rental.pickupStationNameAr : rental.pickupStationNameEn) ||
    rental.pickupStationName ||
    ""
  );
}

/** The station a rental was returned to, in the language the site is in. */
export function returnStationName(ret, lang) {
  if (!ret) return "";
  const arabic = lang === "ar";
  return (
    (arabic ? ret.returnStationNameAr : ret.returnStationNameEn) ||
    ret.returnStationName ||
    ""
  );
}

/** The station on a reservation, in the language the site is in. */
export function holdStationName(hold, lang) {
  if (!hold) return "";
  const arabic = lang === "ar";
  return (
    (arabic ? hold.stationNameAr : hold.stationNameEn) || hold.stationName || ""
  );
}

export function holdStationAddress(hold, lang) {
  if (!hold) return "";
  const arabic = lang === "ar";
  return (
    (arabic ? hold.stationAddressAr : hold.stationAddressEn) ||
    hold.stationAddress ||
    ""
  );
}
