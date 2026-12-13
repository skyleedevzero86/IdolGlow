import { type ReactNode, useCallback, useEffect, useMemo, useRef, useState } from "react";
import { useNavigate } from "react-router-dom";
import { useAuth } from "../../../auth/AuthContext";
import {
  type FestivalEventItem,
  type TourCodeItem,
  fetchFestivalEventsByDate,
  fetchLDongCodes,
  fetchLclsCodes,
  searchFestivalByKeyword,
} from "../../../shared/data/festivalInfoApi";
import { GlowCommunityLoginPrompt } from "../../pages/GlowPage/GlowCommunityLoginPrompt";
import styles from "./EventInfoBrowser.module.css";
import { intlLocaleNow, translateNow, useI18n } from "../../i18n/I18nProvider";
import type { MessageKey } from "../../i18n/messages";

const PAGE_SIZE = 8;

type EventSearchFilters = {
  readonly keyword: string;
  readonly region: string;
  readonly district: string;
  readonly lcls1: string;
  readonly lcls2: string;
  readonly lcls3: string;
};

function emptySearchFilters(): EventSearchFilters {
  return {
    keyword: "",
    region: "",
    district: "",
    lcls1: "",
    lcls2: "",
    lcls3: "",
  };
}

function hasSearchFilters(filters: EventSearchFilters): boolean {
  return Boolean(
    filters.keyword.trim() ||
      filters.region ||
      filters.district ||
      filters.lcls1 ||
      filters.lcls2 ||
      filters.lcls3,
  );
}

export function eventInfoDetailPath(item: Pick<FestivalEventItem, "source" | "contentId">): string {
  return `/event-info/${encodeURIComponent(item.source)}/${encodeURIComponent(item.contentId)}`;
}

function makeTourCodeItem(code: string, name: string): TourCodeItem {
  return {
    code,
    name,
    rnum: null,
    lDongRegnCd: code,
    lDongRegnNm: name,
    lDongSignguCd: null,
    lDongSignguNm: null,
    lclsSystm1Cd: null,
    lclsSystm1Nm: null,
    lclsSystm2Cd: null,
    lclsSystm2Nm: null,
    lclsSystm3Cd: null,
    lclsSystm3Nm: null,
  };
}

const FALLBACK_REGION_OPTIONS: readonly TourCodeItem[] = [
  makeTourCodeItem("11", "서울특별시"),
  makeTourCodeItem("26", "부산광역시"),
  makeTourCodeItem("27", "대구광역시"),
  makeTourCodeItem("28", "인천광역시"),
  makeTourCodeItem("29", "광주광역시"),
  makeTourCodeItem("30", "대전광역시"),
  makeTourCodeItem("31", "울산광역시"),
  makeTourCodeItem("36", "세종특별자치시"),
  makeTourCodeItem("41", "경기도"),
  makeTourCodeItem("43", "충청북도"),
  makeTourCodeItem("44", "충청남도"),
  makeTourCodeItem("46", "전라남도"),
  makeTourCodeItem("47", "경상북도"),
  makeTourCodeItem("48", "경상남도"),
  makeTourCodeItem("50", "제주특별자치도"),
  makeTourCodeItem("51", "강원특별자치도"),
  makeTourCodeItem("52", "전북특별자치도"),
];

const REGION_KEY_BY_CODE: ReadonlyMap<string, MessageKey> = new Map<string, MessageKey>([
  ["11", "eventInfo.region.seoul"],
  ["26", "eventInfo.region.busan"],
  ["27", "eventInfo.region.daegu"],
  ["28", "eventInfo.region.incheon"],
  ["29", "eventInfo.region.gwangju"],
  ["30", "eventInfo.region.daejeon"],
  ["31", "eventInfo.region.ulsan"],
  ["36", "eventInfo.region.sejong"],
  ["41", "eventInfo.region.gyeonggi"],
  ["43", "eventInfo.region.chungbuk"],
  ["44", "eventInfo.region.chungnam"],
  ["46", "eventInfo.region.jeonnam"],
  ["47", "eventInfo.region.gyeongbuk"],
  ["48", "eventInfo.region.gyeongnam"],
  ["50", "eventInfo.region.jeju"],
  ["51", "eventInfo.region.gangwon"],
  ["52", "eventInfo.region.jeonbuk"],
]);

function regionCodeOf(item: TourCodeItem): string {
  return (item.lDongRegnCd ?? item.code ?? "").trim();
}

function regionLabelOf(item: TourCodeItem): string {
  const code = regionCodeOf(item);
  const key = REGION_KEY_BY_CODE.get(code);
  if (key) return translateNow(key);
  return (item.lDongRegnNm ?? item.name ?? code).trim() || code;
}

function codeKeyOf(item: TourCodeItem): string {
  return [
    item.code,
    item.lDongRegnCd,
    item.lDongSignguCd,
    item.lclsSystm1Cd,
    item.lclsSystm2Cd,
    item.lclsSystm3Cd,
  ].join("|");
}

function mergeCodeItems(previous: readonly TourCodeItem[], next: readonly TourCodeItem[]): readonly TourCodeItem[] {
  return Array.from(new Map([...previous, ...next].map(item => [codeKeyOf(item), item])).values());
}

function mergeRegionOptions(apiRows: readonly TourCodeItem[]): readonly TourCodeItem[] {
  const map = new Map<string, TourCodeItem>();
  for (const item of FALLBACK_REGION_OPTIONS) {
    map.set(regionCodeOf(item), item);
  }
  for (const item of apiRows) {
    const code = regionCodeOf(item);
    if (code && !map.has(code)) map.set(code, item);
  }
  return Array.from(map.values());
}

const weekdayName = (date: Date, style: "short" | "long"): string =>
  new Intl.DateTimeFormat(intlLocaleNow(), { weekday: style }).format(date);

const WEEKDAY_HEADERS = (): string[] =>
  Array.from({ length: 7 }, (_, index) => weekdayName(new Date(2024, 0, 7 + index), "short"));

function dateToInput(d: Date): string {
  const pad = (n: number) => String(n).padStart(2, "0");
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

function toInputDate(yyyymmdd: string): string {
  if (!/^\d{8}$/.test(yyyymmdd)) return "";
  return `${yyyymmdd.slice(0, 4)}-${yyyymmdd.slice(4, 6)}-${yyyymmdd.slice(6, 8)}`;
}

function toApiDate(yyyyMmDd: string): string {
  return yyyyMmDd.replace(/-/g, "");
}

function formatPeriod(start: string | null, end: string | null): string {
  if (!start && !end) return translateNow("eventInfo.noSchedule");
  const s = start && /^\d{8}$/.test(start) ? toInputDate(start) : start ?? "-";
  const e = end && /^\d{8}$/.test(end) ? toInputDate(end) : end ?? "-";
  return `${s} ~ ${e}`;
}

function mapQuery(event: FestivalEventItem): string | null {
  if (event.mapX != null && event.mapY != null) {
    return `${event.mapY},${event.mapX}`;
  }
  if (event.address) {
    return event.address;
  }
  return null;
}

function buildDateRail(centerDate: string): readonly string[] {
  const base = new Date(`${centerDate}T00:00:00`);
  return Array.from({ length: 10 }, (_, idx) => {
    const d = new Date(base);
    d.setDate(base.getDate() + idx - 1);
    return dateToInput(d);
  });
}

function CalendarGlyph() {
  return (
    <svg className={styles.calendarGlyph} viewBox="0 0 24 24" fill="none" aria-hidden="true">
      <path
        fill="currentColor"
        d="M16.6 2a.6.6 0 1 0-1.2 0v1.4H8.6V2a.6.6 0 0 0-1.2 0v1.4H5A2.606 2.606 0 0 0 2.4 6v14c0 1.432 1.169 2.6 2.6 2.6h14c1.432 0 2.6-1.168 2.6-2.6V6c0-1.431-1.168-2.6-2.6-2.6h-2.4zm3.8 8.6H3.6V20c0 .769.632 1.4 1.4 1.4h14c.769 0 1.4-.631 1.4-1.4z"
        clipRule="evenodd"
        fillRule="evenodd"
      />
    </svg>
  );
}

type MonthCell = { readonly key: string; readonly day: number | null };

function buildMonthGrid(year: number, month1to12: number): readonly MonthCell[] {
  const first = new Date(year, month1to12 - 1, 1);
  const startPad = first.getDay();
  const daysInMonth = new Date(year, month1to12, 0).getDate();
  const cells: MonthCell[] = [];
  for (let i = 0; i < startPad; i += 1) {
    cells.push({ key: `p-${i}`, day: null });
  }
  for (let d = 1; d <= daysInMonth; d += 1) {
    cells.push({ key: `d-${d}`, day: d });
  }
  while (cells.length % 7 !== 0) {
    cells.push({ key: `t-${cells.length}`, day: null });
  }
  while (cells.length < 42) {
    cells.push({ key: `e-${cells.length}`, day: null });
  }
  return cells;
}

type MonthCalendarProps = {
  readonly year: number;
  readonly month: number;
  readonly selectedDateStr: string;
  readonly onPick: (yyyyMmDd: string) => void;
};

function MonthCalendar({ year, month, selectedDateStr, onPick }: MonthCalendarProps) {
  const { intlLocale } = useI18n();
  const cells = useMemo(() => buildMonthGrid(year, month), [year, month]);
  const selected = new Date(`${selectedDateStr}T12:00:00`);
  const isSelectedDay = (day: number | null) => {
    if (day == null) return false;
    const probe = new Date(year, month - 1, day);
    return (
      probe.getFullYear() === selected.getFullYear() &&
      probe.getMonth() === selected.getMonth() &&
      probe.getDate() === selected.getDate()
    );
  };

  return (
    <div className={styles.monthBlock}>
      <div className={styles.monthTitle}>
        {new Intl.DateTimeFormat(intlLocale, { year: "numeric", month: "long" }).format(new Date(year, month - 1, 1))}
      </div>
      <div className={styles.monthWeekdays}>
        {WEEKDAY_HEADERS().map(d => (
          <span key={d} className={styles.monthWeekday}>
            {d}
          </span>
        ))}
      </div>
      <div className={styles.monthGrid}>
        {cells.map(cell => {
          if (cell.day == null) {
            return <div key={cell.key} className={`${styles.monthCell} ${styles.monthCellEmpty}`} />;
          }
          const active = isSelectedDay(cell.day);
          const dt = new Date(year, month - 1, cell.day);
          const isSun = dt.getDay() === 0;
          return (
            <button
              key={cell.key}
              type="button"
              className={`${styles.monthCell} ${active ? styles.monthCellActive : ""} ${isSun ? styles.monthCellSun : ""}`}
              onClick={() => onPick(dateToInput(dt))}
            >
              {cell.day}
            </button>
          );
        })}
      </div>
    </div>
  );
}

export type EventInfoBrowserVariant = "page" | "embedded";

type EventInfoBrowserProps = {
  readonly variant?: EventInfoBrowserVariant;
  readonly heading?: ReactNode;
  readonly filterBar?: ReactNode;
};

export function EventInfoBrowser({
  variant = "page",
  heading,
  filterBar,
}: EventInfoBrowserProps) {
  const { t } = useI18n();
  const { accessToken, authReady } = useAuth();
  const navigate = useNavigate();
  const [date, setDate] = useState(dateToInput(new Date()));
  const [keyword, setKeyword] = useState("");
  const [selectedRegion, setSelectedRegion] = useState("");
  const [selectedDistrict, setSelectedDistrict] = useState("");
  const [selectedLcls1, setSelectedLcls1] = useState("");
  const [selectedLcls2, setSelectedLcls2] = useState("");
  const [selectedLcls3, setSelectedLcls3] = useState("");
  const [appliedFilters, setAppliedFilters] = useState<EventSearchFilters>(() => emptySearchFilters());
  const [searchRevision, setSearchRevision] = useState(0);
  const [items, setItems] = useState<readonly FestivalEventItem[]>([]);
  const [pageNo, setPageNo] = useState(1);
  const [hasMore, setHasMore] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [regions, setRegions] = useState<readonly TourCodeItem[]>([]);
  const [districts, setDistricts] = useState<readonly TourCodeItem[]>([]);
  const [districtLoading, setDistrictLoading] = useState(false);
  const [lclsAll, setLclsAll] = useState<readonly TourCodeItem[]>([]);
  const [calendarOpen, setCalendarOpen] = useState(false);
  const [advancedSearchOpen, setAdvancedSearchOpen] = useState(true);
  const [guestDetailPath, setGuestDetailPath] = useState<string | null>(null);
  const calendarWrapRef = useRef<HTMLDivElement | null>(null);

  const requestDate = useMemo(() => toApiDate(date), [date]);
  const dateRail = useMemo(() => buildDateRail(date), [date]);
  const tourSearchMode = useMemo(() => hasSearchFilters(appliedFilters), [appliedFilters]);
  const queryKey = useMemo(
    () =>
      tourSearchMode
        ? `search|${searchRevision}|${appliedFilters.keyword.trim()}|${appliedFilters.region}|${appliedFilters.district}|${appliedFilters.lcls1}|${appliedFilters.lcls2}|${appliedFilters.lcls3}`
        : `date|${requestDate}`,
    [
      tourSearchMode,
      requestDate,
      searchRevision,
      appliedFilters,
    ],
  );

  // biome-ignore lint/correctness/useExhaustiveDependencies: queryKey is an intentional reset trigger
  useEffect(() => {
    setPageNo(1);
  }, [queryKey]);

  useEffect(() => {
    if (!authReady) return;
    let cancelled = false;
    setLoading(true);
    setError(null);
    void (async () => {
      try {
        const rows = tourSearchMode
          ? await searchFestivalByKeyword(accessToken, appliedFilters.keyword.trim(), {
              lDongRegnCd: appliedFilters.region || undefined,
              lDongSignguCd: appliedFilters.district || undefined,
              lclsSystm1: appliedFilters.lcls1 || undefined,
              lclsSystm2: appliedFilters.lcls2 || undefined,
              lclsSystm3: appliedFilters.lcls3 || undefined,
              pageNo,
              numOfRows: PAGE_SIZE,
            })
          : await fetchFestivalEventsByDate(accessToken, requestDate, {
              pageNo,
              numOfRows: PAGE_SIZE,
            });
        if (cancelled) return;
        setItems(prev => (pageNo === 1 ? rows : [...prev, ...rows]));
        setHasMore(rows.length >= PAGE_SIZE);
      } catch (e) {
        if (cancelled) return;
        if (pageNo === 1) setItems([]);
        setError(e instanceof Error ? e.message : t("eventInfo.loadFailed"));
      } finally {
        if (!cancelled) setLoading(false);
      }
    })();
    return () => {
      cancelled = true;
    };
  }, [
    authReady,
    accessToken,
    tourSearchMode,
    requestDate,
    pageNo,
    appliedFilters,
  ]);

  useEffect(() => {
    if (!authReady) return;
    let cancelled = false;
    void (async () => {
      try {
        const [regionResult, lclsResult] = await Promise.allSettled([
          fetchLDongCodes(accessToken, undefined, "Y"),
          fetchLclsCodes(accessToken, { lclsSystmListYn: "Y" }),
        ]);
        if (cancelled) return;
        const regionRows = regionResult.status === "fulfilled" ? regionResult.value : [];
        const lclsRows = lclsResult.status === "fulfilled" ? lclsResult.value : [];
        setRegions(regionRows.filter(r => (r.lDongRegnCd ?? r.code ?? "").trim().length > 0));
        setLclsAll(lclsRows.filter(r => (r.lclsSystm1Cd ?? "").length > 0));
        setDistricts([]);
      } catch {
        if (!cancelled) {
          setRegions([]);
          setDistricts([]);
          setLclsAll([]);
        }
      }
    })();
    return () => {
      cancelled = true;
    };
  }, [authReady, accessToken]);

  useEffect(() => {
    if (!authReady) return;
    if (!selectedRegion) {
      setDistricts([]);
      setSelectedDistrict("");
      setDistrictLoading(false);
      return;
    }
    let cancelled = false;
    setDistrictLoading(true);
    void (async () => {
      try {
        const districtRows = await fetchLDongCodes(accessToken, selectedRegion, "N");
        if (cancelled) return;
        const normalizedDistricts = districtRows.filter(r => (r.lDongSignguCd ?? r.code ?? "").trim().length > 0);
        const districtUnique = Array.from(
          new Map(
            normalizedDistricts.map(row => [
              `${row.lDongRegnCd ?? selectedRegion}-${row.lDongSignguCd ?? row.code ?? ""}`,
              row,
            ]),
          ).values(),
        );
        setDistricts(districtUnique);
        setSelectedDistrict(prev =>
          prev && districtUnique.some(d => ((d.lDongSignguCd ?? d.code ?? "").trim()) === prev) ? prev : "",
        );
      } catch {
        if (!cancelled) {
          setDistricts([]);
          setSelectedDistrict("");
        }
      } finally {
        if (!cancelled) setDistrictLoading(false);
      }
    })();
    return () => {
      cancelled = true;
    };
  }, [authReady, accessToken, selectedRegion]);

  useEffect(() => {
    if (!authReady || !selectedLcls1) return;
    let cancelled = false;
    void (async () => {
      try {
        const rows = await fetchLclsCodes(accessToken, {
          lclsSystm1: selectedLcls1,
          lclsSystmListYn: "Y",
        });
        if (!cancelled) setLclsAll(prev => mergeCodeItems(prev, rows));
      } catch {}
    })();
    return () => {
      cancelled = true;
    };
  }, [authReady, accessToken, selectedLcls1]);

  useEffect(() => {
    if (!authReady || !selectedLcls1 || !selectedLcls2) return;
    let cancelled = false;
    void (async () => {
      try {
        const rows = await fetchLclsCodes(accessToken, {
          lclsSystm1: selectedLcls1,
          lclsSystm2: selectedLcls2,
          lclsSystmListYn: "Y",
        });
        if (!cancelled) setLclsAll(prev => mergeCodeItems(prev, rows));
      } catch {}
    })();
    return () => {
      cancelled = true;
    };
  }, [authReady, accessToken, selectedLcls1, selectedLcls2]);

  const regionOptions = useMemo(() => mergeRegionOptions(regions), [regions]);
  const lcls1Options = useMemo(
    () =>
      Array.from(new Map(lclsAll.map(r => [r.lclsSystm1Cd, r])).values()).filter(
        r => r.lclsSystm1Cd && r.lclsSystm1Nm,
      ),
    [lclsAll],
  );
  const lcls2Options = useMemo(
    () => {
      if (!selectedLcls1) return [];
      return (
      Array.from(
        new Map(
          lclsAll
            .filter(r => r.lclsSystm1Cd === selectedLcls1)
            .map(r => [r.lclsSystm2Cd, r]),
        ).values(),
      ).filter(
        r => r.lclsSystm2Cd && r.lclsSystm2Nm,
      )
      );
    },
    [lclsAll, selectedLcls1],
  );
  const lcls3Options = useMemo(
    () => {
      if (!selectedLcls1 || !selectedLcls2) return [];
      return (
      Array.from(
        new Map(
          lclsAll
            .filter(
              r =>
                r.lclsSystm1Cd === selectedLcls1 &&
                r.lclsSystm2Cd === selectedLcls2,
            )
            .map(r => [r.lclsSystm3Cd, r]),
        ).values(),
      ).filter(
        r => r.lclsSystm3Cd && r.lclsSystm3Nm,
      )
      );
    },
    [lclsAll, selectedLcls1, selectedLcls2],
  );
  const districtOptions = useMemo(() => {
    if (!selectedRegion) return [];
    return districts.filter(d => {
      const parent = (d.lDongRegnCd ?? "").trim();
      if (parent === selectedRegion) return true;
      if (!parent && (d.code ?? "").startsWith(selectedRegion)) return true;
      return false;
    });
  }, [districts, selectedRegion]);
  const selectedDate = useMemo(() => new Date(`${date}T00:00:00`), [date]);

  const isGuest = authReady && !accessToken;
  const closeGuestPrompt = useCallback(() => setGuestDetailPath(null), []);

  const openEventDetail = (item: FestivalEventItem, hash = "") => {
    const path = `${eventInfoDetailPath(item)}${hash}`;
    if (isGuest) {
      setGuestDetailPath(path);
      return;
    }
    navigate(path, { state: { item } });
  };

  const submitSearch = () => {
    setAppliedFilters({
      keyword: keyword.trim(),
      region: selectedRegion,
      district: selectedDistrict,
      lcls1: selectedLcls1,
      lcls2: selectedLcls2,
      lcls3: selectedLcls3,
    });
    setSearchRevision(v => v + 1);
  };

  const resetSearch = () => {
    setKeyword("");
    setSelectedRegion("");
    setSelectedDistrict("");
    setSelectedLcls1("");
    setSelectedLcls2("");
    setSelectedLcls3("");
    setAppliedFilters(emptySearchFilters());
    setSearchRevision(v => v + 1);
  };

  const calendarMonths = useMemo(() => {
    return [0, 1, 2, 3].map(offset => {
      const d = new Date(selectedDate.getFullYear(), selectedDate.getMonth() + offset, 1);
      return { year: d.getFullYear(), month: d.getMonth() + 1 };
    });
  }, [selectedDate]);

  useEffect(() => {
    if (!calendarOpen) return;
    const onDocMouseDown = (e: MouseEvent) => {
      const el = calendarWrapRef.current;
      if (!el || !(e.target instanceof Node) || el.contains(e.target)) return;
      setCalendarOpen(false);
    };
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") {
        e.preventDefault();
        setCalendarOpen(false);
      }
    };
    document.addEventListener("mousedown", onDocMouseDown);
    document.addEventListener("keydown", onKeyDown);
    return () => {
      document.removeEventListener("mousedown", onDocMouseDown);
      document.removeEventListener("keydown", onKeyDown);
    };
  }, [calendarOpen]);

  const rootClassName = `${styles.root} ${variant === "embedded" ? styles.embedded : styles.page}`;
  const headingNode = heading ? <h2 className={styles.heading}>{heading}</h2> : null;

  return (
    <div className={rootClassName}>
      {filterBar}
      {headingNode}
      <div className={styles.content}>
        <div className={styles.dayRailWrap}>
          <button
            type="button"
            className={styles.dayArrow}
            onClick={() => {
              const d = new Date(`${date}T00:00:00`);
              d.setDate(d.getDate() - 7);
              setDate(dateToInput(d));
            }}
            aria-label={t("eventInfo.prevDate")}
          >
            ‹
          </button>
          <div className={styles.dayRail}>
            {dateRail.map(day => {
              const dt = new Date(`${day}T00:00:00`);
              const isActive = day === date;
              const isSun = dt.getDay() === 0;
              return (
                <button
                  key={day}
                  type="button"
                  className={`${isActive ? styles.dayBtnActive : styles.dayBtn} ${isSun && !isActive ? styles.dayBtnSun : ""}`}
                  onClick={() => setDate(day)}
                >
                  <span>{weekdayName(dt, "short")}</span>
                  <strong>{dt.getDate()}</strong>
                </button>
              );
            })}
          </div>
          <button
            type="button"
            className={styles.dayArrow}
            onClick={() => {
              const d = new Date(`${date}T00:00:00`);
              d.setDate(d.getDate() + 7);
              setDate(dateToInput(d));
            }}
            aria-label={t("eventInfo.nextDate")}
          >
            ›
          </button>
          <div className={styles.calendarField} ref={calendarWrapRef}>
            <button
              type="button"
              className={styles.calendarTrigger}
              aria-label={t("eventInfo.pickDate")}
              aria-expanded={calendarOpen}
              aria-haspopup="dialog"
              onClick={() => setCalendarOpen(v => !v)}
            >
              <CalendarGlyph />
            </button>
            {calendarOpen ? (
              <div
                className={styles.calendarPopover}
                // biome-ignore lint/a11y/useSemanticElements: anchored popover shares the existing calendar layout
                role="dialog"
                aria-label={t("eventInfo.calendar")}
              >
                <div className={styles.monthRow}>
                  {calendarMonths.map(({ year: y, month: m }) => (
                    <MonthCalendar
                      key={`${y}-${m}`}
                      year={y}
                      month={m}
                      selectedDateStr={date}
                      onPick={next => {
                        setDate(next);
                        setCalendarOpen(false);
                      }}
                    />
                  ))}
                </div>
              </div>
            ) : null}
          </div>
        </div>

        <details
          className={styles.filterBox}
          open={advancedSearchOpen}
          onToggle={e => setAdvancedSearchOpen((e.currentTarget as HTMLDetailsElement).open)}
        >
          <summary>{t("eventInfo.advanced")}</summary>
          <div className={styles.filterGrid}>
            <input className={styles.searchInput} placeholder={t("eventInfo.keyword")} value={keyword} onChange={e => setKeyword(e.target.value)} />
            <select
              className={styles.searchSelect}
              value={selectedRegion}
              onChange={e => {
                setSelectedRegion(e.target.value);
                setSelectedDistrict("");
              }}
            >
              <option value="">{t("eventInfo.allRegions")}</option>
              {regionOptions.map(r => {
                const v = (r.lDongRegnCd ?? r.code ?? "").trim();
                const label = regionLabelOf(r);
                return (
                  <option key={`${v}-${label}`} value={v}>
                    {label}
                  </option>
                );
              })}
            </select>
            <select
              className={styles.searchSelect}
              value={selectedDistrict}
              onChange={e => setSelectedDistrict(e.target.value)}
              disabled={!selectedRegion || districtLoading}
            >
              <option value="">{t("eventInfo.allDistricts")}</option>
              {districtOptions.map(d => {
                const v = (d.lDongSignguCd ?? d.code ?? "").trim();
                const label = (d.lDongSignguNm ?? d.name ?? v).trim() || v;
                return (
                  <option key={`${d.lDongRegnCd ?? ""}-${v}-${label}`} value={v}>
                    {label}
                  </option>
                );
              })}
            </select>
            <select
              className={styles.searchSelect}
              value={selectedLcls1}
              onChange={e => {
                setSelectedLcls1(e.target.value);
                setSelectedLcls2("");
                setSelectedLcls3("");
              }}
            >
              <option value="">{t("eventInfo.category1")}</option>
              {lcls1Options.map(c => (
                <option key={c.lclsSystm1Cd} value={c.lclsSystm1Cd ?? ""}>
                  {c.lclsSystm1Nm}
                </option>
              ))}
            </select>
            <select
              className={styles.searchSelect}
              value={selectedLcls2}
              onChange={e => {
                setSelectedLcls2(e.target.value);
                setSelectedLcls3("");
              }}
              disabled={!selectedLcls1}
            >
              <option value="">{t("eventInfo.category2")}</option>
              {lcls2Options.map(c => (
                <option key={c.lclsSystm2Cd} value={c.lclsSystm2Cd ?? ""}>
                  {c.lclsSystm2Nm}
                </option>
              ))}
            </select>
            <select className={styles.searchSelect} value={selectedLcls3} onChange={e => setSelectedLcls3(e.target.value)} disabled={!selectedLcls2}>
              <option value="">{t("eventInfo.category3")}</option>
              {lcls3Options.map(c => (
                <option key={c.lclsSystm3Cd} value={c.lclsSystm3Cd ?? ""}>
                  {c.lclsSystm3Nm}
                </option>
              ))}
            </select>
          </div>
          <div className={styles.filterActions}>
            <button
              type="button"
              className={styles.filterResetBtn}
              aria-label={t("common.search")}
              onClick={submitSearch}
            >
              {t("glow.resetFilters")}
            </button>
            {tourSearchMode ? <span className={styles.filterModeBadge}>{t("eventInfo.searchMode")}</span> : null}
            {tourSearchMode ? (
              <button type="button" className={styles.filterModeBadge} onClick={resetSearch}>
                {t("eventInfo.reset")}
              </button>
            ) : null}
          </div>
        </details>

        <p className={styles.currentDate}>
          {date} ({weekdayName(selectedDate, "long")})
          {tourSearchMode ? <span className={styles.searchModeNote}>{t("eventInfo.searchModeNote")}</span> : null}
        </p>
        {error ? <p className={styles.error}>{error}</p> : null}
        {loading && pageNo === 1 ? <p className={styles.status}>{t("eventInfo.loading")}</p> : null}

        <ul className={styles.cardGrid}>
          {items.map(item => {
            const image = item.thumbnailImageUrl || item.imageUrl;
            const hasMapTarget = Boolean(mapQuery(item));
            return (
              <li key={`${item.source}-${item.contentId}`} className={styles.eventCard}>
                <button type="button" className={styles.cardButton} onClick={() => openEventDetail(item)}>
                  <div className={styles.cardText}>
                    <h3>{item.title}</h3>
                    <p>{formatPeriod(item.eventStartDate, item.eventEndDate)}</p>
                    <p className={styles.place}>📍 {item.address || t("eventInfo.noPlace")}</p>
                  </div>
                  <div className={styles.cardThumb}>
                    {image ? <img src={image} alt={item.title} loading="lazy" decoding="async" /> : <div className={styles.thumbFallback}>NO IMAGE</div>}
                  </div>
                </button>
                <div className={styles.cardLinks}>
                  <button type="button" onClick={() => openEventDetail(item)}>
                    {t("eventInfo.detail")}
                  </button>
                  {hasMapTarget ? (
                    <button type="button" onClick={() => openEventDetail(item, "#store-info")} aria-label={t("eventInfo.mapAria", { title: item.title })}>
                      {t("eventInfo.map")}
                    </button>
                  ) : null}
                </div>
              </li>
            );
          })}
        </ul>

        {!loading && items.length === 0 ? (
          <p className={styles.status}>
            {tourSearchMode ? t("eventInfo.noMatch") : t("eventInfo.noneOnDate")}
          </p>
        ) : null}
        {hasMore ? (
          <div className={styles.moreWrap}>
            <button type="button" className={styles.moreButton} onClick={() => setPageNo(v => v + 1)} disabled={loading}>
              {loading ? t("common.loadingEllipsisShort") : t("common.more")}
            </button>
          </div>
        ) : null}
      </div>
      {guestDetailPath ? (
        <GlowCommunityLoginPrompt
          message={t("eventInfo.loginForDetail")}
          redirectTo={guestDetailPath}
          onClose={closeGuestPrompt}
        />
      ) : null}
    </div>
  );
}

export default EventInfoBrowser;
