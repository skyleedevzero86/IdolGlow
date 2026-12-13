import { type ServerGuidePlace, serverGuidePlaceOf } from "./archiveGuidePlaceApi";
import type { ArchiveItem } from "./archiveItems";

export type AcademyKind = "shortStay" | "language" | "online";

export type AcademyFilter = "all" | "new" | AcademyKind;

export type AcademyArea = "gangnam" | "hongdae" | "seongsu" | "sinchon" | "apgujeong" | "hapjeong";

export type AcademyMeta = {
  readonly code: string;
  readonly area: AcademyArea;
  readonly price: number;
  readonly rating: number;
  readonly reviewCount: number;
  readonly kind: AcademyKind;
  readonly instant: boolean;
  readonly english: boolean;
};

export type Academy = AcademyMeta & {
  readonly item: ArchiveItem;
  readonly isNew: boolean;
};

export const ACADEMY_FILTERS: readonly AcademyFilter[] = ["all", "new", "shortStay", "language", "online"];

const ACADEMY_SUB_MENU = "academy";
const NEW_LIMIT = 2;

const INSTANT_TAG = "instant";
const ENGLISH_TAG = "english";
const ACADEMY_KINDS: readonly AcademyKind[] = ["shortStay", "language", "online"];
const ACADEMY_AREAS: readonly AcademyArea[] = ["gangnam", "hongdae", "seongsu", "sinchon", "apgujeong", "hapjeong"];

let academyMetas: readonly AcademyMeta[] = [
  { code: "hairStyling", area: "gangnam", price: 180000, rating: 5, reviewCount: 33, kind: "shortStay", instant: true, english: true },
  { code: "kBeautyMakeup", area: "hongdae", price: 95000, rating: 4.9, reviewCount: 22, kind: "language", instant: false, english: true },
  { code: "stageCostume", area: "apgujeong", price: 120000, rating: 4.8, reviewCount: 18, kind: "shortStay", instant: false, english: true },
  { code: "photoShoot", area: "seongsu", price: 60000, rating: 5, reviewCount: 5, kind: "online", instant: true, english: false },
  { code: "randomDance", area: "sinchon", price: 240000, rating: 4.8, reviewCount: 8, kind: "language", instant: false, english: false },
  { code: "songwriting", area: "hapjeong", price: 75000, rating: 5, reviewCount: 21, kind: "online", instant: false, english: true },
];

const mergeAcademyMeta = (meta: AcademyMeta, row: ServerGuidePlace | undefined): AcademyMeta => {
  if (!row) return meta;
  return {
    code: meta.code,
    area: ACADEMY_AREAS.find((area) => row.tags.includes(area)) ?? meta.area,
    price: row.price,
    rating: row.rating,
    reviewCount: row.reviewCount,
    kind: ACADEMY_KINDS.find((kind) => kind === row.category) ?? meta.kind,
    instant: row.tags.includes(INSTANT_TAG),
    english: row.tags.includes(ENGLISH_TAG),
  };
};

export const applyServerAcademies = (rows: readonly ServerGuidePlace[]): void => {
  academyMetas = academyMetas.map((meta) => mergeAcademyMeta(meta, serverGuidePlaceOf(rows, meta.code)));
};

const byNewest = (a: ArchiveItem, b: ArchiveItem): number => b.publishedAt.localeCompare(a.publishedAt);

export const academiesOf = (items: readonly ArchiveItem[]): readonly Academy[] =>
  items
    .filter((item) => item.subMenu === ACADEMY_SUB_MENU)
    .slice()
    .sort(byNewest)
    .map((item, index) => ({ ...academyMetas[index % academyMetas.length], item, isNew: index < NEW_LIMIT }));

export const matchesAcademyFilter = (academy: Academy, filter: AcademyFilter): boolean => {
  if (filter === "all") return true;
  if (filter === "new") return academy.isNew;
  return academy.kind === filter;
};
