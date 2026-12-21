import { useEffect, useState } from "react";
import { api } from "../../api.js";

const EMPTY = {
  stations: "—",
  available: "—",
  rate: "",
  status: "Connecting to the station network…",
};

/** Station count, free units and the hourly rate in force, for the landing page. */
export function useNetworkSummary() {
  const [summary, setSummary] = useState(EMPTY);

  useEffect(() => {
    const controller = new AbortController();
    async function load() {
      try {
        const [stations, pricing] = await Promise.all([
          api.stations.list({ signal: controller.signal }),
          api.pricing.active({ signal: controller.signal }).catch(() => null),
        ]);
        if (!Array.isArray(stations))
          throw new Error("Invalid station response");
        if (controller.signal.aborted) return;
        const available = stations.reduce(
          (sum, station) =>
            sum +
            Number(
              station.availableCount ??
                station.available ??
                0,
            ),
          0,
        );
        const rate = Number(pricing?.hourlyPrice);
        const displayRate = Number.isFinite(rate)
          ? rate
              .toFixed(6)
              .replace(/0+$/, "")
              .replace(/\.$/, "")
          : "";
        setSummary({
          stations: String(stations.length),
          available: String(available),
          rate: displayRate,
          status: stations.length
            ? "Live station availability from the network"
            : "No active stations are listed right now",
        });
      } catch (error) {
        if (
          controller.signal.aborted ||
          error?.name === "AbortError"
        )
          return;
        setSummary({
          stations: "—",
          available: "—",
          rate: "",
          status:
            "Station data is unavailable. Open the map to retry when the service is online.",
        });
      }
    }
    load();
    return () => controller.abort();
  }, []);

  return summary;
}
