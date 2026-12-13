import type { ArchiveItem } from "../archiveItems";
import type { ArchiveSchool } from "../archiveSchools";
import { enArchiveLocale } from "./en";
import { jaArchiveLocale } from "./ja";
import { type ArchiveLocale, type ArchiveTextKey, koArchiveLocale } from "./ko";
import { zhArchiveLocale } from "./zh";

export type { ArchiveLocale, ArchiveTextKey } from "./ko";

const LOCALES: Readonly<Record<string, ArchiveLocale>> = {
  ko: koArchiveLocale,
  en: enArchiveLocale,
  ja: jaArchiveLocale,
  zh: zhArchiveLocale,
};

export const archiveLocaleOf = (lang: string): ArchiveLocale =>
  LOCALES[lang] ?? koArchiveLocale;

export const archiveTextOf = (
  locale: ArchiveLocale,
  key: ArchiveTextKey,
  params: Readonly<Record<string, string>> = {},
): string =>
  Object.entries(params).reduce(
    (text, [name, value]) => text.replace(`{${name}}`, value),
    locale.texts[key],
  );

export const localizeArchiveItem = (
  item: ArchiveItem,
  locale: ArchiveLocale,
): ArchiveItem => {
  const text = locale.items[item.id];
  return {
    ...item,
    formatLabel: locale.formatLabels[item.formatLabel] ?? item.formatLabel,
    title: text?.title ?? item.title,
    summary: text?.summary ?? item.summary,
    tags: text?.tags ?? item.tags,
  };
};

export const localizeArchiveSchool = (
  school: ArchiveSchool,
  locale: ArchiveLocale,
): ArchiveSchool => ({
  ...school,
  name: locale.schoolNames[school.id] ?? school.name,
});
