import { imageUrlOf } from "./archiveItems";
import {
  type ArchiveLocale,
  type ArchiveTextKey,
  archiveTextOf,
} from "./archiveLocales";

export type SchoolRegion = "seoul" | "busan" | "incheon" | "daegu" | "jeonju";
export type SchoolCourse = "regular" | "short";
export type SchoolPerk = "housing" | "earlyApply" | "consult" | "payment";
export type SchoolFeature = "dormitory" | "certified" | "excellent" | "online";
export type SchoolBenefit = "noFee" | "feeDiscount" | "tuitionDiscount";
export type SchoolClassTime = "morning" | "both" | "afternoon";
export type SchoolSeason = "spring" | "summer" | "fall" | "winter";
export type SchoolStatus = "upcoming" | "open" | "closed";

export const SCHOOL_REGIONS: readonly SchoolRegion[] = [
  "seoul",
  "busan",
  "incheon",
  "daegu",
  "jeonju",
];
export const SCHOOL_COURSES: readonly SchoolCourse[] = ["regular", "short"];
export const SCHOOL_PERKS: readonly SchoolPerk[] = [
  "housing",
  "earlyApply",
  "consult",
  "payment",
];
export const SCHOOL_FEATURES: readonly SchoolFeature[] = [
  "dormitory",
  "certified",
  "excellent",
  "online",
];
export const SCHOOL_BENEFITS: readonly SchoolBenefit[] = [
  "noFee",
  "feeDiscount",
  "tuitionDiscount",
];
export const SCHOOL_CLASS_TIMES: readonly SchoolClassTime[] = [
  "morning",
  "both",
  "afternoon",
];

export type SchoolTerm = {
  readonly year: number;
  readonly season: SchoolSeason;
  readonly startsAt: string;
  readonly endsAt: string;
};

export type ArchiveSchool = {
  readonly id: string;
  readonly name: string;
  readonly region: SchoolRegion;
  readonly course: SchoolCourse;
  readonly applyStartsAt: string;
  readonly applyEndsAt: string;
  readonly rating: number;
  readonly reviewCount: number;
  readonly applicantCount: number;
  readonly tuition: number;
  readonly applicationFee: number;
  readonly memberTuition: number;
  readonly memberApplicationFee: number;
  readonly terms: readonly SchoolTerm[];
  readonly perks: readonly SchoolPerk[];
  readonly features: readonly SchoolFeature[];
  readonly benefits: readonly SchoolBenefit[];
  readonly classTime: SchoolClassTime;
  readonly partner: boolean;
  readonly imageUrls: readonly string[];
  readonly sections?: SchoolSections;
};

export type SchoolSections = {
  readonly intro: readonly string[];
  readonly curriculum: readonly string[];
  readonly strengths: readonly string[];
  readonly cautions: readonly string[];
};

type SchoolRow = readonly [
  name: string,
  region: SchoolRegion,
  course: SchoolCourse,
  applyStartsAt: string,
  applyEndsAt: string,
  rating: number,
  reviewCount: number,
  applicantCount: number,
  tuition: number,
  applicationFee: number,
  termCount: number,
  firstSeason: SchoolSeason,
  firstTermStartsAt: string,
  perks: readonly SchoolPerk[],
  features: readonly SchoolFeature[],
  benefits: readonly SchoolBenefit[],
  classTime: SchoolClassTime,
  partner: boolean,
];

const DAY_MS = 86_400_000;
const REGULAR_TERM_DAYS = 70;
const SHORT_TERM_DAYS = 18;
const MONTHS_BETWEEN_TERMS = 3;
const MEMBER_RATE = 0.99;
const PRICE_UNIT = 100;
const GALLERY_SIZE = 5;
const SEASONS: readonly SchoolSeason[] = ["spring", "summer", "fall", "winter"];
const PHOTOS: readonly string[] = [
  "1580582932707-520aed937b7b",
  "1509062522246-3755977927d7",
  "1758270704262-ecc82b23dc37",
  "1635424239131-32dc44986b56",
  "1731703809282-44225fb895a7",
  "1770096732027-3c8adfcafd55",
  "1445375011782-2384686778a0",
  "1511379938547-c1f69419868d",
  "1576495199011-eb94736d05d6",
  "1630050525402-06c617847d27",
  "1758270703928-6a8597669abc",
  "1740635341299-3b8e3490f546",
  "1603647284638-60268b672f55",
  "1696522732406-065ef560da8c",
  "1509566393488-f7eb8dfc1a1f",
];

const rows: readonly SchoolRow[] = [
  [
    "한빛예술학교 단기 프로그램",
    "seoul",
    "short",
    "2026-09-30",
    "2026-12-24",
    3,
    2,
    106,
    1650000,
    115000,
    1,
    "winter",
    "2027-01-11",
    ["earlyApply"],
    ["online"],
    [],
    "morning",
    true,
  ],
  [
    "새솔공연예술학교 정규 과정",
    "seoul",
    "regular",
    "2026-12-07",
    "2027-01-22",
    5,
    12,
    402,
    2180000,
    138000,
    4,
    "spring",
    "2027-03-29",
    ["housing", "consult", "payment"],
    ["dormitory", "certified"],
    ["feeDiscount"],
    "both",
    true,
  ],
  [
    "서강나루예술원 정규 과정",
    "seoul",
    "regular",
    "2026-12-04",
    "2026-12-13",
    5,
    28,
    716,
    2120000,
    115000,
    4,
    "spring",
    "2027-03-09",
    ["earlyApply", "payment"],
    ["certified", "excellent"],
    [],
    "morning",
    true,
  ],
  [
    "한울무대예술학교 정규 과정",
    "seoul",
    "regular",
    "2026-12-01",
    "2027-01-15",
    5,
    5,
    170,
    2120000,
    172000,
    4,
    "spring",
    "2027-03-03",
    ["consult"],
    ["dormitory"],
    ["tuitionDiscount"],
    "afternoon",
    true,
  ],
  [
    "동녘예술학교 정규 과정",
    "seoul",
    "regular",
    "2026-12-11",
    "2026-12-20",
    5,
    3,
    84,
    2120000,
    115000,
    4,
    "spring",
    "2027-03-15",
    ["housing"],
    ["certified"],
    [],
    "both",
    true,
  ],
  [
    "이화마루예술학교 정규 과정",
    "seoul",
    "regular",
    "2026-12-07",
    "2027-01-26",
    5,
    21,
    508,
    2180000,
    138000,
    4,
    "spring",
    "2027-03-05",
    ["housing", "earlyApply", "payment"],
    ["dormitory", "excellent"],
    ["feeDiscount"],
    "morning",
    true,
  ],
  [
    "관악예술학교 정규 과정",
    "seoul",
    "regular",
    "2026-12-10",
    "2027-01-22",
    5,
    74,
    1108,
    1890000,
    57000,
    4,
    "spring",
    "2027-03-08",
    ["consult", "payment"],
    ["certified", "excellent", "online"],
    ["feeDiscount"],
    "both",
    true,
  ],
  [
    "해운대공연예술학교 한국어 과정",
    "busan",
    "regular",
    "2026-12-22",
    "2026-12-31",
    0,
    0,
    52,
    1890000,
    80000,
    4,
    "spring",
    "2027-03-08",
    [],
    ["dormitory"],
    ["tuitionDiscount"],
    "morning",
    false,
  ],
  [
    "송도예술학교 정규 과정",
    "incheon",
    "regular",
    "2026-12-18",
    "2026-12-27",
    5,
    4,
    108,
    2060000,
    115000,
    4,
    "spring",
    "2027-03-08",
    ["housing"],
    ["dormitory", "online"],
    [],
    "afternoon",
    false,
  ],
  [
    "연희무대예술학교 정규 과정",
    "seoul",
    "regular",
    "2026-12-07",
    "2027-01-15",
    5,
    39,
    944,
    2190000,
    138000,
    4,
    "spring",
    "2027-03-05",
    ["housing", "consult", "payment"],
    ["certified", "excellent"],
    ["feeDiscount"],
    "both",
    false,
  ],
  [
    "달구벌예술학교 정규 과정",
    "daegu",
    "regular",
    "2026-11-29",
    "2026-12-08",
    5,
    3,
    114,
    2180000,
    172000,
    4,
    "spring",
    "2027-03-03",
    ["earlyApply"],
    ["dormitory", "certified"],
    [],
    "morning",
    false,
  ],
  [
    "안암예술학교 정규 과정",
    "seoul",
    "regular",
    "2026-12-07",
    "2027-01-22",
    4.8,
    6,
    254,
    2120000,
    138000,
    4,
    "spring",
    "2027-03-04",
    ["consult"],
    ["excellent"],
    ["tuitionDiscount"],
    "afternoon",
    false,
  ],
  [
    "전주한옥예술학교 정규 과정",
    "jeonju",
    "regular",
    "2026-12-01",
    "2027-01-29",
    4.6,
    10,
    178,
    1920000,
    115000,
    4,
    "spring",
    "2027-03-04",
    ["housing", "payment"],
    ["dormitory", "certified"],
    ["noFee"],
    "morning",
    false,
  ],
  [
    "명륜공연예술학교 정규 과정",
    "seoul",
    "regular",
    "2026-12-07",
    "2027-01-22",
    4.9,
    12,
    208,
    2100000,
    92000,
    1,
    "spring",
    "2027-03-03",
    ["payment"],
    ["certified", "online"],
    ["feeDiscount"],
    "both",
    false,
  ],
];

const CURRICULUM_KEYS: readonly ArchiveTextKey[] = [
  "school.curriculum1",
  "school.curriculum2",
  "school.curriculum3",
  "school.curriculum4",
];
const STRENGTH_KEYS: readonly ArchiveTextKey[] = [
  "school.strength1",
  "school.strength2",
  "school.strength3",
];
const CAUTION_KEYS: readonly ArchiveTextKey[] = [
  "school.caution1",
  "school.caution2",
  "school.caution3",
  "school.caution4",
];

const isoDateOf = (time: number): string =>
  new Date(time).toISOString().slice(0, 10);

const memberPriceOf = (price: number): number =>
  Math.round((price * MEMBER_RATE) / PRICE_UNIT) * PRICE_UNIT;

const termOf = (row: SchoolRow, index: number): SchoolTerm => {
  const start = new Date(`${row[12]}T00:00:00Z`);
  start.setUTCMonth(start.getUTCMonth() + MONTHS_BETWEEN_TERMS * index);
  const days = row[2] === "short" ? SHORT_TERM_DAYS : REGULAR_TERM_DAYS;
  return {
    year: start.getUTCFullYear(),
    season: SEASONS[(SEASONS.indexOf(row[11]) + index) % SEASONS.length],
    startsAt: isoDateOf(start.getTime()),
    endsAt: isoDateOf(start.getTime() + days * DAY_MS),
  };
};

const galleryOf = (index: number): readonly string[] =>
  Array.from({ length: GALLERY_SIZE }, (_, offset) =>
    imageUrlOf(PHOTOS[(index + offset) % PHOTOS.length]),
  );

export const archiveSchools: readonly ArchiveSchool[] = rows.map(
  (row, index) => ({
    id: `school-${String(index + 1).padStart(3, "0")}`,
    name: row[0],
    region: row[1],
    course: row[2],
    applyStartsAt: row[3],
    applyEndsAt: row[4],
    rating: row[5],
    reviewCount: row[6],
    applicantCount: row[7],
    tuition: row[8],
    applicationFee: row[9],
    memberTuition: memberPriceOf(row[8]),
    memberApplicationFee: memberPriceOf(row[9]),
    terms: Array.from({ length: row[10] }, (_, term) => termOf(row, term)),
    perks: row[13],
    features: row[14],
    benefits: row[15],
    classTime: row[16],
    partner: row[17],
    imageUrls: galleryOf(index),
  }),
);

const applyEndTimeOf = (school: ArchiveSchool): number =>
  new Date(`${school.applyEndsAt}T23:59:59`).getTime();

export const schoolStatusOf = (
  school: ArchiveSchool,
  now: number,
): SchoolStatus => {
  if (now < new Date(`${school.applyStartsAt}T00:00:00`).getTime())
    return "upcoming";
  return now <= applyEndTimeOf(school) ? "open" : "closed";
};

export const schoolDaysLeftOf = (school: ArchiveSchool, now: number): number =>
  Math.max(0, Math.ceil((applyEndTimeOf(school) - now) / DAY_MS));

export const schoolSectionsOf = (
  school: ArchiveSchool,
  locale: ArchiveLocale,
): SchoolSections => {
  if (school.sections) return school.sections;
  const text = (key: ArchiveTextKey) => archiveTextOf(locale, key);
  return {
    intro: [
      archiveTextOf(locale, "school.intro1", { name: school.name }),
      text("school.intro2"),
    ],
    curriculum: CURRICULUM_KEYS.map(text),
    strengths: STRENGTH_KEYS.map(text),
    cautions: CAUTION_KEYS.map(text),
  };
};
