import { useEffect, useMemo, useState, type CSSProperties } from "react";
import { useAuth } from "../../../auth/AuthContext";
import {
  fetchAirportCrowdCriteria,
  fetchArrivalsCongestion,
  fetchDepartureCongestion,
  fetchParkingCongestion,
  fetchPassengerForecast,
  type AirportCrowdCriteriaItem,
  type AirportCrowdLevel,
  type ArrivalCongestionItem,
  type DepartureCongestionItem,
  type ParkingCongestionItem,
  type PassengerForecastBundle,
  type PassengerForecastItem,
} from "../../../shared/data/airportCrowdApi";
import { AdminMarketingShell } from "../AdminMarketingPage/AdminMarketingShell";
import styles from "./AirportCrowdPage.module.css";
import { translateNow, useI18n } from "../../i18n/I18nProvider";
import type { MessageKey } from "../../i18n/messages";

type CrowdLevel = AirportCrowdLevel;
type ZoneType = "departure" | "arrival" | "parking";
type DayType = "today" | "tomorrow";
type TerminalType = "T1" | "T2";

type GateStatus = {
  readonly id: string;
  readonly name: string;
  readonly area: string;
  readonly metricValue: number;
  readonly metricLabel: string;
  readonly level: CrowdLevel;
  readonly tip: string;
};

type HourStatus = {
  readonly hour: string;
  readonly value: number;
  readonly count: number;
  readonly level: CrowdLevel;
};

const CROWD_META: Record<CrowdLevel, { readonly labelKey: MessageKey; readonly en: string; readonly color: string }> = {
  smooth: { labelKey: "airport.level.smooth", en: "Smooth", color: "#0ac84c" },
  moderate: { labelKey: "airport.level.moderate", en: "Moderate", color: "#fdd83f" },
  busy: { labelKey: "airport.level.busy", en: "Busy", color: "#ff8a00" },
  heavy: { labelKey: "airport.level.heavy", en: "Very busy", color: "#f24548" },
  unknown: { labelKey: "airport.level.unknown", en: "Checking", color: "#d1d5db" },
};

const TERMINAL_ID: Record<TerminalType, string> = {
  T1: "P01",
  T2: "P03",
};

const GATE_AREA: Record<TerminalType, Record<string, string>> = {
  T1: {
    "1": "A/B",
    "2": "C",
    "3": "D",
    "4": "E",
    "5": "F",
    "6": "G",
  },
  T2: {
    "1": "A/B/C/D",
    "2": "E/F/G/H",
  },
};

const fallbackGates = (): Record<TerminalType, Record<ZoneType, readonly GateStatus[]>> => ({
  T1: {
    departure: [
      { id: "1", name: translateNow("airport.departureGate", { id: "1" }), area: "A/B", metricValue: 12, metricLabel: translateNow("airport.waitMinutes", { min: "12" }), level: "smooth", tip: translateNow("airport.sampleTip.1") },
      { id: "2", name: translateNow("airport.departureGate", { id: "2" }), area: "C", metricValue: 24, metricLabel: translateNow("airport.waitMinutes", { min: "24" }), level: "moderate", tip: translateNow("airport.sampleTip.2") },
      { id: "3", name: translateNow("airport.departureGate", { id: "3" }), area: "D", metricValue: 34, metricLabel: translateNow("airport.waitMinutes", { min: "34" }), level: "busy", tip: translateNow("airport.sampleTip.3") },
      { id: "4", name: translateNow("airport.departureGate", { id: "4" }), area: "E", metricValue: 46, metricLabel: translateNow("airport.waitMinutes", { min: "46" }), level: "heavy", tip: translateNow("airport.sampleTip.4") },
      { id: "5", name: translateNow("airport.departureGate", { id: "5" }), area: "F", metricValue: 28, metricLabel: translateNow("airport.waitMinutes", { min: "28" }), level: "moderate", tip: translateNow("airport.sampleTip.5") },
      { id: "6", name: translateNow("airport.departureGate", { id: "6" }), area: "G", metricValue: 0, metricLabel: translateNow("airport.level.unknown"), level: "unknown", tip: translateNow("airport.sampleTip.6") },
    ],
    arrival: [
      { id: "A", name: translateNow("airport.arrivalGate", { id: "A" }), area: translateNow("airport.area.east"), metricValue: 180, metricLabel: translateNow("airport.people", { count: "180" }), level: "moderate", tip: translateNow("airport.sampleTip.7") },
      { id: "B", name: translateNow("airport.arrivalGate", { id: "B" }), area: translateNow("airport.area.east"), metricValue: 438, metricLabel: translateNow("airport.people", { count: "438" }), level: "busy", tip: translateNow("airport.sampleTip.8") },
      { id: "C", name: translateNow("airport.immigration", { id: "C" }), area: translateNow("airport.area.center"), metricValue: 621, metricLabel: translateNow("airport.people", { count: "621" }), level: "heavy", tip: translateNow("airport.sampleTip.9") },
      { id: "D", name: translateNow("airport.immigration", { id: "D" }), area: translateNow("airport.area.center"), metricValue: 242, metricLabel: translateNow("airport.people", { count: "242" }), level: "moderate", tip: translateNow("airport.sampleTip.10") },
    ],
    parking: [
      { id: "P1", name: translateNow("airport.longTermLot", { id: "P1" }), area: translateNow("airport.area.long"), metricValue: 61, metricLabel: "61%", level: "moderate", tip: translateNow("airport.sampleTip.11") },
      { id: "P2", name: translateNow("airport.longTermLot", { id: "P2" }), area: translateNow("airport.area.long"), metricValue: 42, metricLabel: "42%", level: "smooth", tip: translateNow("airport.sampleTip.12") },
      { id: "P3", name: translateNow("airport.longTermLot", { id: "P3" }), area: translateNow("airport.area.long"), metricValue: 82, metricLabel: "82%", level: "busy", tip: translateNow("airport.sampleTip.13") },
      { id: "단기", name: translateNow("airport.shortTermParking"), area: translateNow("airport.area.short"), metricValue: 92, metricLabel: "92%", level: "heavy", tip: translateNow("airport.sampleTip.14") },
    ],
  },
  T2: {
    departure: [
      { id: "1", name: translateNow("airport.departureGate", { id: "1" }), area: "A/B/C/D", metricValue: 22, metricLabel: translateNow("airport.waitMinutes", { min: "22" }), level: "moderate", tip: translateNow("airport.sampleTip.15") },
      { id: "2", name: translateNow("airport.departureGate", { id: "2" }), area: "E/F/G/H", metricValue: 37, metricLabel: translateNow("airport.waitMinutes", { min: "37" }), level: "busy", tip: translateNow("airport.sampleTip.16") },
    ],
    arrival: [
      { id: "1", name: translateNow("airport.arrivalGate", { id: "1" }), area: translateNow("airport.area.east"), metricValue: 166, metricLabel: translateNow("airport.people", { count: "166" }), level: "smooth", tip: translateNow("airport.sampleTip.17") },
      { id: "2", name: translateNow("airport.arrivalGate", { id: "2" }), area: translateNow("airport.area.west"), metricValue: 394, metricLabel: translateNow("airport.people", { count: "394" }), level: "moderate", tip: translateNow("airport.sampleTip.18") },
    ],
    parking: [
      { id: "단기", name: translateNow("airport.shortTermParking"), area: translateNow("airport.area.short"), metricValue: 70, metricLabel: "70%", level: "moderate", tip: translateNow("airport.sampleTip.19") },
      { id: "장기", name: translateNow("airport.longTermParking"), area: translateNow("airport.area.long"), metricValue: 84, metricLabel: "84%", level: "busy", tip: translateNow("airport.sampleTip.20") },
    ],
  },
});

const FALLBACK_FORECAST: Record<DayType, readonly HourStatus[]> = {
  today: [
    { hour: "09", value: 34, count: 820, level: "smooth" },
    { hour: "10", value: 46, count: 1220, level: "moderate" },
    { hour: "11", value: 62, count: 2860, level: "busy" },
    { hour: "12", value: 74, count: 3420, level: "busy" },
    { hour: "13", value: 88, count: 4620, level: "heavy" },
    { hour: "14", value: 81, count: 4110, level: "heavy" },
    { hour: "15", value: 68, count: 3100, level: "busy" },
    { hour: "16", value: 48, count: 1860, level: "moderate" },
  ],
  tomorrow: [
    { hour: "09", value: 28, count: 710, level: "smooth" },
    { hour: "10", value: 39, count: 1040, level: "moderate" },
    { hour: "11", value: 51, count: 1710, level: "moderate" },
    { hour: "12", value: 66, count: 2780, level: "busy" },
    { hour: "13", value: 72, count: 3240, level: "busy" },
    { hour: "14", value: 59, count: 2210, level: "moderate" },
    { hour: "15", value: 44, count: 1510, level: "moderate" },
    { hour: "16", value: 31, count: 940, level: "smooth" },
  ],
};

const ZONE_KEYS: Record<ZoneType, MessageKey> = {
  departure: "airport.zone.departure",
  arrival: "airport.zone.arrival",
  parking: "airport.zone.parking",
};

const DAY_KEYS: Record<DayType, MessageKey> = {
  today: "airport.day.today",
  tomorrow: "airport.day.tomorrow",
};

const levelOrder: Record<CrowdLevel, number> = {
  unknown: 0,
  smooth: 1,
  moderate: 2,
  busy: 3,
  heavy: 4,
};

function normalizeLevel(level: string | null | undefined): CrowdLevel {
  if (level === "smooth" || level === "moderate" || level === "busy" || level === "heavy") return level;
  return "unknown";
}

function crowdLevelByValue(value: number): CrowdLevel {
  if (value < 1000) return "smooth";
  if (value < 2500) return "moderate";
  if (value < 4000) return "busy";
  return "heavy";
}

function worstLevel(gates: readonly GateStatus[]): CrowdLevel {
  return gates.reduce<CrowdLevel>((worst, gate) => (levelOrder[gate.level] > levelOrder[worst] ? gate.level : worst), "unknown");
}

function bestGate(gates: readonly GateStatus[]): GateStatus | null {
  const active = gates.filter(gate => gate.level !== "unknown");
  if (active.length === 0) return null;
  return [...active].sort((a, b) => a.metricValue - b.metricValue)[0];
}

function parseDepartureGateNumber(gateId: string): string {
  return /DG(\d+)/i.exec(gateId)?.[1] ?? /\d+/.exec(gateId)?.[0] ?? gateId;
}

function toDepartureGates(rows: readonly DepartureCongestionItem[], terminal: TerminalType): readonly GateStatus[] {
  if (rows.length === 0) return fallbackGates()[terminal].departure;

  const grouped = new Map<string, DepartureCongestionItem[]>();
  for (const row of rows) {
    const id = parseDepartureGateNumber(row.gateId);
    grouped.set(id, [...(grouped.get(id) ?? []), row]);
  }

  return Array.from(grouped.entries())
    .sort(([a], [b]) => a.localeCompare(b, "ko", { numeric: true }))
    .map(([id, items]) => {
      const waitTime = Math.max(...items.map(item => item.waitTimeMinutes ?? 0));
      const waitLength = Math.max(...items.map(item => item.waitLength ?? 0));
      const value = waitTime || waitLength;
      const level = items.reduce<CrowdLevel>((worst, item) => {
        const current = normalizeLevel(item.level);
        return levelOrder[current] > levelOrder[worst] ? current : worst;
      }, "unknown");
      return {
        id,
        name: translateNow("airport.departureGate", { id }),
        area: GATE_AREA[terminal][id] ?? items.map(item => item.gateId).join(", "),
        metricValue: value,
        metricLabel: waitTime
          ? translateNow("airport.waitMinutes", { min: waitTime })
          : waitLength
            ? translateNow("airport.queueMeters", { m: waitLength })
            : translateNow("airport.level.unknown"),
        level,
        tip: level === "heavy" ? translateNow("airport.tipHeavy") : translateNow("airport.tipNormal"),
      };
    });
}

function toArrivalGates(rows: readonly ArrivalCongestionItem[], terminal: TerminalType): readonly GateStatus[] {
  if (rows.length === 0) return fallbackGates()[terminal].arrival;

  const grouped = new Map<string, ArrivalCongestionItem[]>();
  for (const row of rows) {
    const id = row.entryGate || row.gateNumber || row.airport || translateNow("airport.arrivalDefault");
    grouped.set(id, [...(grouped.get(id) ?? []), row]);
  }

  return Array.from(grouped.entries())
    .sort(([a], [b]) => a.localeCompare(b, "ko", { numeric: true }))
    .map(([id, items]) => {
      const total = items.reduce((sum, item) => sum + item.totalFlow, 0);
      const korean = items.reduce((sum, item) => sum + (item.korean ?? 0), 0);
      const foreigner = items.reduce((sum, item) => sum + (item.foreigner ?? 0), 0);
      const level = items.reduce<CrowdLevel>((worst, item) => {
        const current = normalizeLevel(item.level);
        return levelOrder[current] > levelOrder[worst] ? current : worst;
      }, "unknown");
      const airports = Array.from(new Set(items.map(item => item.airport).filter(Boolean))).join(", ");
      return {
        id,
        name: translateNow("airport.arrivalGate", { id }),
        area: airports || translateNow("airport.flights", { count: items.length }),
        metricValue: total,
        metricLabel: translateNow("airport.people", { count: total.toLocaleString() }),
        level,
        tip: translateNow("airport.nationals", { korean: korean.toLocaleString(), foreign: foreigner.toLocaleString() }),
      };
    });
}

function toParkingGates(rows: readonly ParkingCongestionItem[], terminal: TerminalType): readonly GateStatus[] {
  if (rows.length === 0) return fallbackGates()[terminal].parking;

  return rows.map(row => {
    const occupancy = row.occupancyRate ?? 0;
    return {
      id: row.floor.replace(/^T[12]/i, "").trim() || row.floor,
      name: row.floor,
      area: row.terminal ?? terminal,
      metricValue: occupancy || row.parking || 0,
      metricLabel: row.occupancyRate != null
        ? `${row.occupancyRate}%`
        : row.parking != null && row.parkingArea != null
          ? translateNow("airport.parkingCount", { used: row.parking.toLocaleString(), total: row.parkingArea.toLocaleString() })
          : translateNow("airport.level.unknown"),
      level: normalizeLevel(row.level),
      tip: row.available != null
        ? translateNow("airport.parkingFree", { count: row.available.toLocaleString() })
        : translateNow("airport.parkingChecking"),
    };
  });
}

function forecastMetric(item: PassengerForecastItem, terminal: TerminalType, zone: ZoneType): number {
  if (zone === "arrival") {
    return terminal === "T1" ? item.terminal1ArrivalTotal ?? 0 : item.terminal2ArrivalTotal ?? 0;
  }
  if (terminal === "T1") return item.terminal1DepartureTotal ?? 0;
  return item.terminal2DepartureTotal ?? 0;
}

function toHourLabel(slot: string): string {
  const digits = slot.match(/\d{1,2}/)?.[0];
  return digits ? digits.padStart(2, "0") : slot;
}

function toForecastBars(
  bundle: PassengerForecastBundle | null,
  day: DayType,
  terminal: TerminalType,
  zone: ZoneType,
): readonly HourStatus[] {
  const rows = bundle?.[day] ?? [];
  if (rows.length === 0) return FALLBACK_FORECAST[day];
  const raw = rows.map(item => ({
    hour: toHourLabel(item.timeSlot),
    count: forecastMetric(item, terminal, zone),
  }));
  const max = Math.max(...raw.map(item => item.count), 1);
  return raw.map(item => ({
    hour: item.hour,
    count: item.count,
    value: Math.max(6, Math.round((item.count / max) * 100)),
    level: crowdLevelByValue(item.count),
  }));
}

function latestOf(...values: Array<string | null | undefined>): string | null {
  const sorted = values.filter(Boolean).sort();
  return sorted.length > 0 ? sorted[sorted.length - 1] ?? null : null;
}

function AirportTerminalMap({ gates, terminal, zone }: { readonly gates: readonly GateStatus[]; readonly terminal: TerminalType; readonly zone: ZoneType }) {
  const { t } = useI18n();
  return (
    <div className={styles.terminalMap} aria-label={t("airport.mapAria", { terminal, zone: t(ZONE_KEYS[zone]) })}>
      <div className={styles.mapTerminalLabel}>
        {terminal} {t(ZONE_KEYS[zone])}
      </div>
      <div className={styles.mapSpine} />
      <div className={styles.mapGateGrid}>
        {gates.map(gate => (
          <div key={gate.id} className={styles.mapGate} style={{ "--level-color": CROWD_META[gate.level].color } as CSSProperties}>
            <span className={styles.mapGateNumber}>{gate.id}</span>
            <span className={styles.mapGateName}>{gate.area}</span>
          </div>
        ))}
      </div>
    </div>
  );
}

export function AirportCrowdPage() {
  const { t } = useI18n();
  const { accessToken, authReady } = useAuth();
  const [zone, setZone] = useState<ZoneType>("departure");
  const [day, setDay] = useState<DayType>("today");
  const [terminal, setTerminal] = useState<TerminalType>("T1");
  const [departureRows, setDepartureRows] = useState<readonly DepartureCongestionItem[]>([]);
  const [arrivalRows, setArrivalRows] = useState<readonly ArrivalCongestionItem[]>([]);
  const [parkingRows, setParkingRows] = useState<readonly ParkingCongestionItem[]>([]);
  const [forecastBundle, setForecastBundle] = useState<PassengerForecastBundle | null>(null);
  const [criteriaRows, setCriteriaRows] = useState<readonly AirportCrowdCriteriaItem[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [lastUpdatedAt, setLastUpdatedAt] = useState<string | null>(null);

  useEffect(() => {
    if (!authReady) return;
    if (!accessToken) {
      setError(t("comment.loginRequired"));
      return;
    }

    let cancelled = false;
    setLoading(true);
    setError(null);

    void (async () => {
      try {
        const selectedDate = day === "today" ? 0 : 1;
        const forecastPromise = fetchPassengerForecast(accessToken, selectedDate);

        if (zone === "departure") {
          const [forecast, departures] = await Promise.all([
            forecastPromise,
            fetchDepartureCongestion(accessToken, { terminalId: TERMINAL_ID[terminal] }),
          ]);
          if (cancelled) return;
          setForecastBundle(forecast);
          setDepartureRows(departures);
          setArrivalRows([]);
          setParkingRows([]);
          setLastUpdatedAt(latestOf(...departures.map(item => item.occurredAt)));
        } else if (zone === "arrival") {
          const [forecast, arrivals] = await Promise.all([
            forecastPromise,
            fetchArrivalsCongestion(accessToken, { terminal }),
          ]);
          if (cancelled) return;
          setForecastBundle(forecast);
          setArrivalRows(arrivals);
          setDepartureRows([]);
          setParkingRows([]);
          setLastUpdatedAt(latestOf(...arrivals.map(item => item.estimatedTime ?? item.scheduleTime)));
        } else {
          const [forecast, parking] = await Promise.all([
            forecastPromise,
            fetchParkingCongestion(accessToken, { terminal }),
          ]);
          if (cancelled) return;
          setForecastBundle(forecast);
          setParkingRows(parking);
          setDepartureRows([]);
          setArrivalRows([]);
          setLastUpdatedAt(latestOf(...parking.map(item => item.observedAt)));
        }
      } catch (e) {
        if (cancelled) return;
        setError(e instanceof Error ? e.message : t("airport.loadFailed"));
      } finally {
        if (!cancelled) setLoading(false);
      }
    })();

    return () => {
      cancelled = true;
    };
  }, [accessToken, authReady, day, terminal, zone]);

  useEffect(() => {
    if (!authReady || !accessToken) {
      setCriteriaRows([]);
      return;
    }

    let cancelled = false;

    void fetchAirportCrowdCriteria(accessToken, zone)
      .then(rows => {
        if (!cancelled) setCriteriaRows(rows);
      })
      .catch(() => {
        if (!cancelled) setCriteriaRows([]);
      });

    return () => {
      cancelled = true;
    };
  }, [accessToken, authReady, zone]);

  const gates = useMemo(() => {
    if (zone === "departure") return toDepartureGates(departureRows, terminal);
    if (zone === "arrival") return toArrivalGates(arrivalRows, terminal);
    return toParkingGates(parkingRows, terminal);
  }, [arrivalRows, departureRows, parkingRows, terminal, zone]);

  const forecast = useMemo(() => toForecastBars(forecastBundle, day, terminal, zone), [day, forecastBundle, terminal, zone]);
  const peakLevel = worstLevel(gates);
  const recommendedGate = bestGate(gates);
  const peakMeta = CROWD_META[peakLevel];
  const hasLiveRows =
    (zone === "departure" && departureRows.length > 0) ||
    (zone === "arrival" && arrivalRows.length > 0) ||
    (zone === "parking" && parkingRows.length > 0);
  const isFallbackState = !loading && !error && !hasLiveRows;

  const metricSummary = useMemo(() => {
    if (zone === "departure") {
      const maxWait = Math.max(...gates.map(gate => gate.metricValue), 0);
      return maxWait ? t("airport.maxWait", { min: maxWait }) : t("airport.level.unknown");
    }
    if (zone === "parking") {
      const active = gates.filter(gate => gate.metricValue > 0);
      if (active.length === 0) return t("airport.level.unknown");
      const avg = Math.round(active.reduce((sum, gate) => sum + gate.metricValue, 0) / active.length);
      return t("airport.avgPercent", { percent: avg });
    }
    const total = gates.reduce((sum, gate) => sum + gate.metricValue, 0);
    return t("airport.people", { count: total.toLocaleString() });
  }, [gates, zone, t]);

  const actionMessage = useMemo(() => {
    if (zone === "parking") {
      return recommendedGate
        ? t("airport.actionParking", { gate: recommendedGate.name })
        : t("airport.parkingStatus");
    }
    if (zone === "arrival") {
      return t("airport.actionArrival");
    }
    return recommendedGate
      ? t("airport.actionDeparture", { gate: recommendedGate.name })
      : t("airport.departureStatus");
  }, [recommendedGate, zone, t]);

  return (
    <AdminMarketingShell
      currentPath="/airport-crowd"
      title={t("airport.title")}
      description=""
      classNames={{
        main: styles.shellMain,
        toolbarCard: styles.shellToolbarCard,
        statCard: styles.shellStatCard,
      }}
      stats={[
        { label: t("airport.currentStatus"), value: t(peakMeta.labelKey) },
        { label: zone === "parking" ? t("airport.occupancy") : t("airport.crowdValue"), value: metricSummary },
        { label: t("airport.recommended"), value: recommendedGate?.name ?? t("airport.checking") },
      ]}
    >
      <section className={styles.airportPage} aria-label={t("airport.statusAria")}>
        <div className={styles.heroPanel}>
          <div className={styles.heroCopy}>
            <span className={styles.eyebrow}>Airport Crowd Board</span>
            <h2>{t("airport.heroTitle")}</h2>
            <p>{t("airport.heroBody")}</p>
          </div>
          <div className={styles.heroStatus} style={{ "--level-color": peakMeta.color } as CSSProperties}>
            <span className={styles.statusDot} />
            <strong>{t(peakMeta.labelKey)}</strong>
            <span>{peakMeta.en}</span>
          </div>
        </div>

        <div className={styles.filterBar} aria-label={t("airport.filters")}>
          <label>
            <span>{t("airport.zoneLabel")}</span>
            <select value={zone} onChange={e => setZone(e.target.value as ZoneType)}>
              <option value="departure">{t("airport.zone.departure")}</option>
              <option value="arrival">{t("airport.zone.arrival")}</option>
              <option value="parking">{t("airport.zone.parking")}</option>
            </select>
          </label>
          <label>
            <span>{t("airport.dateLabel")}</span>
            <select value={day} onChange={e => setDay(e.target.value as DayType)}>
              <option value="today">{t("airport.day.today")}</option>
              <option value="tomorrow">{t("airport.day.tomorrow")}</option>
            </select>
          </label>
          <div className={styles.terminalTabs} role="tablist" aria-label={t("airport.terminalTabs")}>
            {(["T1", "T2"] as const).map(item => (
              <button
                key={item}
                type="button"
                className={item === terminal ? styles.terminalTabActive : styles.terminalTab}
                onClick={() => setTerminal(item)}
                role="tab"
                aria-selected={item === terminal}
              >
                {t("airport.terminal", { no: item.slice(1) })}
              </button>
            ))}
          </div>
        </div>

        {loading ? (
          <p className={styles.dataState} aria-live="polite">
            {t("airport.loading")}
          </p>
        ) : null}
        {isFallbackState ? (
          <p className={styles.dataState} aria-live="polite">
            {t("airport.sample")}
          </p>
        ) : null}
        {error ? <p className={styles.errorText}>{error}</p> : null}

        <div className={styles.dashboardGrid}>
          <section className={styles.mainCard}>
            <div className={styles.cardHeader}>
              <div>
                <span className={styles.sectionKicker}>Current</span>
                <h3>
                  {t("airport.crowdTitle", { terminal, zone: t(ZONE_KEYS[zone]) })}
                </h3>
              </div>
              <span className={styles.updatedAt}>{t("airport.basis", { time: lastUpdatedAt ?? t("airport.realtime") })}</span>
            </div>
            <AirportTerminalMap gates={gates} terminal={terminal} zone={zone} />
            <div className={styles.legend}>
              {(["smooth", "moderate", "busy", "heavy", "unknown"] as const).map(level => (
                <span key={level}>
                  <i style={{ backgroundColor: CROWD_META[level].color }} />
                  {t(CROWD_META[level].labelKey)}
                </span>
              ))}
            </div>
          </section>
        </div>

        <div className={styles.contentGrid}>
          <section className={styles.gatePanel}>
            <div className={styles.cardHeader}>
              <div>
                <span className={styles.sectionKicker}>Gate Status</span>
                <h3>{t("airport.byArea")}</h3>
              </div>
            </div>
            <div className={styles.gateList}>
              {gates.map(gate => (
                <article key={`${gate.name}-${gate.id}`} className={styles.gateRow} style={{ "--level-color": CROWD_META[gate.level].color } as CSSProperties}>
                  <div>
                    <strong>{gate.name}</strong>
                    <span>{gate.area} · {gate.tip}</span>
                  </div>
                  <div className={styles.gateMeter}>
                    <span style={{ width: `${Math.min(100, Math.max(8, gate.metricValue))}%` }} />
                  </div>
                  <div className={styles.gateValue}>
                    <strong>{gate.metricLabel}</strong>
                    <span>{t(CROWD_META[gate.level].labelKey)}</span>
                  </div>
                </article>
              ))}
            </div>
          </section>
          <aside className={styles.actionCard} aria-label={t("airport.guide")}>
            <span className={styles.sectionKicker}>Traveler Guide</span>
            <h3>{t("airport.guideTitle")}</h3>
            <p>{actionMessage}</p>
            <div className={styles.guideBox}>
              <strong>For visitors</strong>
              <span>Arrive 3 hours before departure when the airport is busy.</span>
            </div>
          </aside>
        </div>

        <section className={styles.forecastPanel}>
          <div className={styles.cardHeader}>
            <div>
              <span className={styles.sectionKicker}>Forecast</span>
              <h3>{t("airport.hourly", { day: t(DAY_KEYS[day]) })}</h3>
            </div>
          </div>
          <div className={styles.forecastBars}>
            {forecast.map(item => (
              <div key={`${item.hour}-${item.count}`} className={styles.forecastItem}>
                <div className={styles.forecastBar}>
                  <span style={{ height: `${item.value}%`, backgroundColor: CROWD_META[item.level].color }} />
                </div>
                <strong>{t("airport.hour", { hour: item.hour })}</strong>
                <em>{t("airport.people", { count: item.count.toLocaleString() })}</em>
              </div>
            ))}
          </div>
        </section>

        <details className={styles.criteriaCard}>
          <summary>{t("airport.criteria")}</summary>
          {criteriaRows.length > 0 ? (
            <div className={styles.criteriaList}>
              {criteriaRows.map(item => (
                <article
                  key={item.level}
                  className={styles.criteriaItem}
                  style={{ "--criteria-color": item.color } as CSSProperties}
                >
                  <strong>{item.title}</strong>
                  <span>{item.description}</span>
                </article>
              ))}
            </div>
          ) : (
            <span className={styles.criteriaEmpty}>{t("airport.criteriaLoading")}</span>
          )}
        </details>

        <a className={styles.serviceBanner} href="/exchange-rate">
          <div>
            <strong>{t("airport.toolsTitle")}</strong>
            <span>{t("airport.toolsBody")}</span>
          </div>
          <span className={styles.busIcon} aria-hidden="true">
            <img draggable={false} src="/airport-traffic-info/bus.svg" alt="" />
          </span>
        </a>
      </section>
    </AdminMarketingShell>
  );
}

export default AirportCrowdPage;
