import { useEffect, useRef } from "react";
import L from "leaflet";
import "leaflet/dist/leaflet.css";

export default function StationPickerMap({
  latitude,
  longitude,
  onPick,
}) {
  const containerRef = useRef(null);
  const mapRef = useRef(null);
  const markerRef = useRef(null);
  const onPickRef = useRef(onPick);
  onPickRef.current = onPick;

  useEffect(() => {
    if (!containerRef.current) return undefined;
    const lat = Number(latitude) || 30.0444;
    const lng = Number(longitude) || 31.2357;
    const map = L.map(containerRef.current).setView(
      [lat, lng],
      13,
    );
    L.tileLayer(
      "https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png",
      { attribution: "&copy; OpenStreetMap" },
    ).addTo(map);
    const marker = L.circleMarker([lat, lng], {
      radius: 8,
      color: "#2563eb",
      fillColor: "#3b82f6",
      fillOpacity: 0.9,
    }).addTo(map);
    map.on("click", (event) => {
      const nextLat = Number(event.latlng.lat.toFixed(6));
      const nextLng = Number(event.latlng.lng.toFixed(6));
      marker.setLatLng([nextLat, nextLng]);
      onPickRef.current(nextLat, nextLng);
    });
    mapRef.current = map;
    markerRef.current = marker;
    const timer = window.setTimeout(
      () => map.invalidateSize(),
      150,
    );
    return () => {
      window.clearTimeout(timer);
      map.remove();
      mapRef.current = null;
      markerRef.current = null;
    };
  }, []);

  useEffect(() => {
    const lat = Number(latitude);
    const lng = Number(longitude);
    if (
      mapRef.current &&
      markerRef.current &&
      Number.isFinite(lat) &&
      Number.isFinite(lng) &&
      lat !== 0 &&
      lng !== 0
    ) {
      markerRef.current.setLatLng([lat, lng]);
    }
  }, [latitude, longitude]);

  return (
    <div className="wide">
      <span
        className="admin-muted"
        style={{ display: "block", marginBottom: "6px" }}
      >
        Click on the map to set station location automatically
      </span>
      <div
        ref={containerRef}
        className="admin-station-picker-map"
      />
    </div>
  );
}
