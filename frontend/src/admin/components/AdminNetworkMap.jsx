import { useEffect, useRef } from "react";
import L from "leaflet";
import "leaflet/dist/leaflet.css";
import { useI18n } from "../../shared/i18n/index.jsx";

export default function AdminNetworkMap({ stations }) {
  const { t } = useI18n();
  const containerRef = useRef(null);

  useEffect(() => {
    if (!containerRef.current) return undefined;
    const first = stations[0];
    const center = first
      ? [first.latitude, first.longitude]
      : [30.0444, 31.2357];
    const map = L.map(containerRef.current).setView(center, 12);
    L.tileLayer(
      "https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png",
      { attribution: "&copy; OpenStreetMap" },
    ).addTo(map);

    stations.forEach((station) => {
      const color =
        station.status === "ACTIVE" ? "#16a34a" : "#dc2626";
      const marker = L.circleMarker(
        [station.latitude, station.longitude],
        {
          radius: 9,
          color,
          fillColor: color,
          fillOpacity: 0.85,
        },
      ).addTo(map);
      marker.bindPopup(
        `<div style="min-width:210px;line-height:1.45">` +
          `<strong style="font-size:14px">${station.name}</strong><br/>` +
          `<span style="opacity:.8">${station.address || "—"}, ${station.city || "—"}</span><hr style="margin:6px 0;opacity:.2"/>` +
          `<b>${t("Status")}:</b> ${station.status === "ACTIVE" ? t("Open") : t("Closed")}<br/>` +
          `<b>${t("PowerBanks")}:</b> ${station.availableCount ?? 0} / ${station.totalCapacity ?? 0}<br/>` +
          `<b>${t("Free slots")}:</b> ${Math.max(0, Number(station.totalCapacity || 0) - Number(station.availableCount || 0))}<br/>` +
          `<b>${t("Hours")}:</b> ${station.openingHours || "24/7"}<br/>` +
          (station.contactPhone
            ? `<b>${t("Phone")}:</b> ${station.contactPhone}<br/>`
            : "") +
          (station.description
            ? `<b>${t("Notes")}:</b> ${station.description}<br/>`
            : "") +
          `<small style="opacity:.7">(${Number(station.latitude).toFixed(4)}, ${Number(station.longitude).toFixed(4)})</small>` +
          `</div>`,
      );
    });

    const timer = window.setTimeout(
      () => map.invalidateSize(),
      150,
    );
    return () => {
      window.clearTimeout(timer);
      map.remove();
    };
  }, [stations]);

  return <div className="admin-network-map" ref={containerRef} />;
}
