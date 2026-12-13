import type { ArchiveItem } from "./archiveItems";
import {
  type ArchiveLocale,
  type ArchiveTextKey,
  archiveTextOf,
} from "./archiveLocales";

export type CourseFaq = {
  readonly question: string;
  readonly answer: string;
};

export type CourseDetail = {
  readonly fee: number;
  readonly capacity: string;
  readonly time: string;
  readonly place: string;
  readonly supplies: string;
  readonly intro: readonly string[];
  readonly weeks: readonly string[];
  readonly cautions: readonly string[];
  readonly tips: readonly string[];
  readonly faqs: readonly CourseFaq[];
  readonly reactionCounts: readonly number[];
};

const COURSE_SUB_MENU = "glowRecommendedCourse";
const BASE_FEE = 60000;
const FEE_STEP = 15000;
const FEE_STEPS = 5;
const TRENDING_LIMIT = 6;
const TOGETHER_LIMIT = 2;
const REACTION_DIVISORS: readonly number[] = [7, 110, 140, 190, 140, 160];
const WEEK_KEYS: readonly ArchiveTextKey[] = [
  "course.week1",
  "course.week2",
  "course.week3",
  "course.week4",
];
const CAUTION_KEYS: readonly ArchiveTextKey[] = [
  "course.caution1",
  "course.caution2",
  "course.caution3",
];
const TIP_KEYS: readonly ArchiveTextKey[] = [
  "course.tip1",
  "course.tip2",
  "course.tip3",
];
const FAQ_KEYS: readonly (readonly [ArchiveTextKey, ArchiveTextKey])[] = [
  ["course.faq1q", "course.faq1a"],
  ["course.faq2q", "course.faq2a"],
  ["course.faq3q", "course.faq3a"],
];

export const isArchiveCourse = (item: ArchiveItem): boolean =>
  item.subMenu === COURSE_SUB_MENU;

export const courseDetailOf = (
  item: ArchiveItem,
  locale: ArchiveLocale,
): CourseDetail => {
  const text = (key: ArchiveTextKey) => archiveTextOf(locale, key);
  return {
    fee: BASE_FEE + (item.viewCount % FEE_STEPS) * FEE_STEP,
    capacity: text("course.capacity"),
    time: text("course.time"),
    place: text("course.place"),
    supplies: text("course.supplies"),
    intro: [
      archiveTextOf(locale, "course.intro1", { title: item.title }),
      text("course.intro2"),
    ],
    weeks: WEEK_KEYS.map(text),
    cautions: CAUTION_KEYS.map(text),
    tips: TIP_KEYS.map(text),
    faqs: FAQ_KEYS.map(([question, answer]) => ({
      question: text(question),
      answer: text(answer),
    })),
    reactionCounts: REACTION_DIVISORS.map((divisor) =>
      Math.max(1, Math.round(item.viewCount / divisor / 10)),
    ),
  };
};

export const trendingArchiveItems = (
  current: ArchiveItem,
  items: readonly ArchiveItem[],
): readonly ArchiveItem[] =>
  items
    .filter((other) => other.id !== current.id)
    .sort((a, b) => b.viewCount - a.viewCount)
    .slice(0, TRENDING_LIMIT);

export const togetherCourseItems = (
  current: ArchiveItem,
  items: readonly ArchiveItem[],
): readonly ArchiveItem[] =>
  items
    .filter((other) => isArchiveCourse(other) && other.id !== current.id)
    .sort((a, b) => b.publishedAt.localeCompare(a.publishedAt))
    .slice(0, TOGETHER_LIMIT);
