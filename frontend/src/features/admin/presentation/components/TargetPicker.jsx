import { useEffect, useMemo, useState } from "react";

import { humanizeCode } from "../../domain/auditLabels.js";
import { useI18n } from "../../../../shared/i18n/index.jsx";

/**
 * Searchable, grouped picker for maintenance targets.
 *
 * It replaces a native select that held every station and every PowerBank in one flat list (330
 * entries). Typing filters both, and the results stay grouped as station -> its PowerBanks.
 * The value keeps the old "station:<id>" / "bank:<id>" shape so the create call is unchanged.
 */
export default function TargetPicker({
  stations = [],
  banks = [],
  value,
  onChange,
}) {
  const { t } = useI18n();
  const [query, setQuery] = useState("");

  // After the form is submitted the parent clears the value; start the next search clean too.
  useEffect(() => {
    if (!value) setQuery("");
  }, [value]);

  const selected = useMemo(() => {
    if (!value) return "";
    const [kind, rawId] = String(value).split(":");
    if (kind === "station") {
      const station = stations.find((s) => String(s.id) === rawId);
      return station ? `Station · ${station.name}` : "";
    }
    const bank = banks.find((b) => String(b.id) === rawId);
    return bank
      ? `PowerBank · ${bank.serialNumber || bank.serial || `#${bank.id}`}`
      : "";
  }, [value, stations, banks]);

  // The station comes first: until one is chosen the list holds stations only, and after
  // that it holds just that station's PowerBanks. Nobody scrolls every unit in the network.
  const chosenStationId = useMemo(() => {
    const [kind, rawId] = String(value || "").split(":");
    if (kind === "station") return rawId;
    if (kind === "bank") {
      const bank = banks.find((b) => String(b.id) === rawId);
      return bank ? String(bank.stationId) : "";
    }
    return "";
  }, [value, banks]);

  const groups = useMemo(() => {
    const needle = query.trim().toLowerCase();
    const matches = (text) =>
      !needle || String(text || "").toLowerCase().includes(needle);
    const result = [];

    stations.forEach((station) => {
      const isChosen = String(station.id) === chosenStationId;
      const stationMatches = matches(
        `${station.name} ${station.nameEn || ""} ${station.city || ""}`,
      );
      const own = banks.filter(
        (bank) => String(bank.stationId) === String(station.id),
      );
      const bankMatches = own.filter((bank) =>
        matches(
          `${bank.serialNumber || bank.serial || ""} ${bank.status || ""} ${bank.model || ""}`,
        ),
      );
      if (!isChosen) {
        // Before a station is picked, only stations are offered, filtered by the search.
        if (!stationMatches) return;
        result.push({ key: `s${station.id}`, station, banks: [] });
        return;
      }
      // The chosen station stays visible with only its own units under it.
      result.push({
        key: `s${station.id}`,
        station,
        banks: !needle || stationMatches ? own : bankMatches,
      });
    });

    if (!chosenStationId) {
      const loose = banks.filter(
        (bank) =>
          !bank.stationId &&
          matches(`${bank.serialNumber || bank.serial || ""} ${bank.status || ""}`),
      );
      if (loose.length) {
        result.push({ key: "loose", station: null, banks: loose });
      }
    }
    return result;
  }, [stations, banks, query, chosenStationId]);

  const shown = groups.reduce(
    (count, group) => count + group.banks.length + (group.station ? 1 : 0),
    0,
  );

  return (
    <div className="target-picker">
      <input
        type="search"
        className="target-picker__search"
        placeholder={t("Search a station or PowerBank…")}
        aria-label={t("Search a station or PowerBank")}
        value={query}
        onChange={(event) => setQuery(event.target.value)}
        autoComplete="off"
      />
      <p className="target-picker__value" aria-live="polite">
        {selected || t("Nothing selected yet")}
      </p>
      <div className="target-picker__list" role="listbox" aria-label={t("Maintenance targets")}>
        {shown === 0 ? (
          <p className="target-picker__empty">{t("No station or PowerBank matches that search.")}</p>
        ) : null}
        {groups.map((group) => (
          <div className="target-picker__group" key={group.key}>
            {group.station ? (
              <button
                type="button"
                role="option"
                aria-selected={value === `station:${group.station.id}`}
                className={`target-picker__option${
                  value === `station:${group.station.id}` ? " is-selected" : ""
                }`}
                onClick={() => onChange(`station:${group.station.id}`)}
              >
                <strong>{group.station.name}</strong>
                <span>{group.station.city || t("Station")}</span>
              </button>
            ) : (
              <p className="target-picker__heading">{t("PowerBanks with no station")}</p>
            )}
            {group.banks.map((bank) => (
              <button
                type="button"
                role="option"
                key={`b${bank.id}`}
                aria-selected={value === `bank:${bank.id}`}
                className={`target-picker__option target-picker__option--bank${
                  value === `bank:${bank.id}` ? " is-selected" : ""
                }`}
                onClick={() => onChange(`bank:${bank.id}`)}
              >
                <strong>{bank.serialNumber || bank.serial || `#${bank.id}`}</strong>
                <span>
                  {bank.status ? t(humanizeCode(bank.status)) : "—"}
                  {bank.model ? ` · ${bank.model}` : ""}
                </span>
              </button>
            ))}
          </div>
        ))}
      </div>
    </div>
  );
}
