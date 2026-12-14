import { translate, translateNow } from "../../ui/i18n/I18nProvider";
import type { MessageKey } from "../../ui/i18n/messages";

export const SEOUL_AREA_CODE = 11;

type DistrictOption = { readonly label: string; readonly signguCode: number };

export const TOUR_AREA_OPTIONS: readonly { readonly label: string; readonly areaCode: number }[] = [
  {
    get label() {
      return translateNow("eventInfo.region.seoul");
    },
    areaCode: 11,
  },
];

const DISTRICT_ENTRIES: readonly { readonly labelKey: MessageKey; readonly signguCode: number }[] = [
  { labelKey: "tour.district.gangnam", signguCode: 11680 },
  { labelKey: "tour.district.gangdong", signguCode: 11740 },
  { labelKey: "tour.district.gangbuk", signguCode: 11305 },
  { labelKey: "tour.district.gangseo", signguCode: 11500 },
  { labelKey: "tour.district.gwanak", signguCode: 11620 },
  { labelKey: "tour.district.gwangjin", signguCode: 11215 },
  { labelKey: "tour.district.guro", signguCode: 11530 },
  { labelKey: "tour.district.geumcheon", signguCode: 11545 },
  { labelKey: "tour.district.nowon", signguCode: 11350 },
  { labelKey: "tour.district.dobong", signguCode: 11320 },
  { labelKey: "tour.district.dongdaemun", signguCode: 11230 },
  { labelKey: "tour.district.dongjak", signguCode: 11590 },
  { labelKey: "tour.district.mapo", signguCode: 11440 },
  { labelKey: "tour.district.seodaemun", signguCode: 11410 },
  { labelKey: "tour.district.seocho", signguCode: 11650 },
  { labelKey: "tour.district.seongdong", signguCode: 11200 },
  { labelKey: "tour.district.seongbuk", signguCode: 11290 },
  { labelKey: "tour.district.songpa", signguCode: 11710 },
  { labelKey: "tour.district.yangcheon", signguCode: 11470 },
  { labelKey: "tour.district.yeongdeungpo", signguCode: 11560 },
  { labelKey: "tour.district.yongsan", signguCode: 11170 },
  { labelKey: "tour.district.eunpyeong", signguCode: 11380 },
  { labelKey: "tour.district.jongno", signguCode: 11110 },
  { labelKey: "tour.district.jung", signguCode: 11140 },
  { labelKey: "tour.district.jungnang", signguCode: 11260 },
];

const districtOption = (entry: (typeof DISTRICT_ENTRIES)[number]): DistrictOption => ({
  get label() {
    return translateNow(entry.labelKey);
  },
  signguCode: entry.signguCode,
});

export const SEOUL_DISTRICT_SIGNGU_OPTIONS: readonly DistrictOption[] = [...DISTRICT_ENTRIES]
  .sort((a, b) => translate("ko", a.labelKey).localeCompare(translate("ko", b.labelKey), "ko"))
  .map(districtOption);

export function findSeoulSignguCode(address: string | null | undefined): number | null {
  if (!address) return null;
  const tokens = address.split(/\s+/);
  const match = DISTRICT_ENTRIES.find((entry) => tokens.includes(translate("ko", entry.labelKey)));
  return match ? match.signguCode : null;
}

export function getDefaultTourBaseYmSeoul(): string {
  const formatter = new Intl.DateTimeFormat("en-US", {
    timeZone: "Asia/Seoul",
    year: "numeric",
    month: "numeric",
  });
  const parts = formatter.formatToParts(new Date());
  const year = Number(parts.find(part => part.type === "year")?.value ?? 0);
  const month = Number(parts.find(part => part.type === "month")?.value ?? 1);
  let resolvedYear = year;
  let resolvedMonth = month - 1;
  if (resolvedMonth < 1) {
    resolvedMonth = 12;
    resolvedYear -= 1;
  }
  return `${resolvedYear}${String(resolvedMonth).padStart(2, "0")}`;
}

export function composeTourBaseYm(year: number, month: number): string {
  const safeYear = Number.isFinite(year) ? Math.trunc(year) : new Date().getFullYear();
  const safeMonth = Number.isFinite(month) ? Math.min(12, Math.max(1, Math.trunc(month))) : 1;
  return `${safeYear}${String(safeMonth).padStart(2, "0")}`;
}

export function parseTourBaseYm(baseYm: string): { year: number; month: number } | null {
  const trimmed = baseYm.trim();
  if (!/^\d{6}$/.test(trimmed)) {
    return null;
  }
  return {
    year: Number(trimmed.slice(0, 4)),
    month: Number(trimmed.slice(4, 6)),
  };
}

export function formatTourSpotLabel(item: {
  readonly areaName: string | null;
  readonly signguName: string | null;
  readonly name: string;
}): string {
  const region = [item.areaName, item.signguName].filter(Boolean).join(" ");
  const name = item.name.trim();
  if (region && name) {
    return `${region} ${name}`;
  }
  if (name) {
    return name;
  }
  return region;
}

export function formatTourBaseYmLabel(baseYm: string): string {
  const matched = /^(\d{4})(\d{2})$/.exec(baseYm);
  return matched ? translateNow("glowReco.yearMonth", { year: matched[1], month: Number(matched[2]) }) : baseYm;
}

const SEOUL_AREA_NAMES: readonly string[] = ["서울특별시", "서울"];

const localizedRegionPart = (part: string | null): string | null => {
  if (!part) return part;
  if (SEOUL_AREA_NAMES.includes(part)) return translateNow("eventInfo.region.seoul");
  const district = DISTRICT_ENTRIES.find((entry) => translate("ko", entry.labelKey) === part);
  return district ? translateNow(district.labelKey) : part;
};

export function formatLocalizedTourSpotLabel(item: {
  readonly areaName: string | null;
  readonly signguName: string | null;
  readonly name: string;
}): string {
  return formatTourSpotLabel({
    areaName: localizedRegionPart(item.areaName),
    signguName: localizedRegionPart(item.signguName),
    name: item.name,
  });
}
