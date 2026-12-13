import { DEMO_MODE } from "../demo/demoMode";
import { apiRequest } from "./apiClient";
import {
  type ArchiveGroup,
  type ArchiveSubMenu,
  archiveItems,
} from "./archiveItems";
import {
  type ArchiveLocale,
  localizeArchiveItem,
  localizeArchiveSchool,
} from "./archiveLocales";
import { SERVER_ID_PREFIX } from "./archiveSchoolApi";
import { archiveSchools } from "./archiveSchools";

export type ArchiveSearchKind = "article" | "school";

export type ArchiveSearchResult = {
  readonly key: string;
  readonly kind: ArchiveSearchKind;
  readonly title: string;
  readonly summary: string | null;
  readonly tags: readonly string[];
  readonly membersOnly: boolean;
  readonly published: boolean;
  readonly path: string;
};

export type ArchiveSearchFilter = {
  readonly group: ArchiveGroup | null;
  readonly subMenu: ArchiveSubMenu | null;
};

export const NO_ARCHIVE_SEARCH_FILTER: ArchiveSearchFilter = {
  group: null,
  subMenu: null,
};

export type ArchiveSearchReindexResult = {
  readonly indexed: number;
  readonly stale: number;
};

type ServerItem = {
  readonly targetType: string;
  readonly targetId: number;
  readonly title: string;
  readonly summary: string | null;
  readonly tags: readonly string[];
  readonly membersOnly: boolean;
  readonly issueSlug: string | null;
  readonly articleSlug: string | null;
  readonly published: boolean;
};

type ServerResponse = {
  readonly query: string;
  readonly items: readonly ServerItem[];
};

export const ARCHIVE_SEARCH_MAX_LENGTH = 100;

const VISITOR_PATH = "/api/idolglow/archive/search";
const ADMIN_PATH = "/admin/archive/search";
const RESULT_LIMIT = 50;
const ID_SEPARATOR = "~";

export const archiveSearchLengthOf = (text: string): number =>
  Array.from(text).length;

const pathOf = (item: ServerItem): string =>
  item.targetType === "SCHOOL"
    ? `/archive/schools/${SERVER_ID_PREFIX}${item.targetId}`
    : `/archive/${item.issueSlug}${ID_SEPARATOR}${item.articleSlug}`;

const toResult = (item: ServerItem): ArchiveSearchResult => ({
  key: `${item.targetType}-${item.targetId}`,
  kind: item.targetType === "SCHOOL" ? "school" : "article",
  title: item.title,
  summary: item.summary,
  tags: item.tags,
  membersOnly: item.membersOnly,
  published: item.published,
  path: pathOf(item),
});

const contains = (needle: string, values: readonly (string | null)[]): boolean =>
  values.some((value) => value?.toLowerCase().includes(needle));

const SCHOOL_GROUP: ArchiveGroup = "glow";
const SCHOOL_SUB_MENU: ArchiveSubMenu = "schoolList";

const schoolsOnly = (filter: ArchiveSearchFilter): boolean =>
  filter.subMenu === SCHOOL_SUB_MENU;

const includesSchools = (filter: ArchiveSearchFilter): boolean =>
  (filter.group === null || filter.group === SCHOOL_GROUP) &&
  (filter.subMenu === null || schoolsOnly(filter));

const searchSamples = (
  query: string,
  locale: ArchiveLocale,
  filter: ArchiveSearchFilter,
): readonly ArchiveSearchResult[] => {
  const needle = query.toLowerCase();
  const articles = archiveItems
    .filter(
      (item) =>
        (filter.group === null || item.group === filter.group) &&
        (filter.subMenu === null || item.subMenu === filter.subMenu),
    )
    .map((item) => localizeArchiveItem(item, locale))
    .filter((item) => contains(needle, [item.title, item.summary, ...item.tags]))
    .map(
      (item): ArchiveSearchResult => ({
        key: `sample-article-${item.id}`,
        kind: "article",
        title: item.title,
        summary: item.summary,
        tags: item.tags,
        membersOnly: item.membersOnlyTag,
        published: true,
        path: `/archive/${item.id}`,
      }),
    );
  const schools = (includesSchools(filter) ? archiveSchools : [])
    .map((school) => localizeArchiveSchool(school, locale))
    .filter((school) => contains(needle, [school.name]))
    .map(
      (school): ArchiveSearchResult => ({
        key: `sample-school-${school.id}`,
        kind: "school",
        title: school.name,
        summary: null,
        tags: [],
        membersOnly: false,
        published: true,
        path: `/archive/schools/${school.id}`,
      }),
    );
  return [...articles, ...schools].slice(0, RESULT_LIMIT);
};

const searchServer = async (
  path: string,
  query: string,
  accessToken: string | null,
  filter: ArchiveSearchFilter,
): Promise<readonly ArchiveSearchResult[]> => {
  const response = await apiRequest<ServerResponse>(path, {
    query: {
      q: query,
      size: RESULT_LIMIT,
      group: filter.group,
      subMenu: schoolsOnly(filter) ? null : filter.subMenu,
      targetType: schoolsOnly(filter) ? "SCHOOL" : null,
    },
    accessToken,
  });
  return response.items.map(toResult);
};

export async function searchArchive(
  query: string,
  locale: ArchiveLocale,
  filter: ArchiveSearchFilter = NO_ARCHIVE_SEARCH_FILTER,
): Promise<readonly ArchiveSearchResult[]> {
  const samples = searchSamples(query, locale, filter);
  if (DEMO_MODE) return samples;
  try {
    return [
      ...(await searchServer(VISITOR_PATH, query, null, filter)),
      ...samples,
    ];
  } catch (error) {
    console.warn("아카이브 서버 검색에 실패해 견본에서만 찾았습니다.", error);
    return samples;
  }
}

export async function searchArchiveAsAdmin(
  query: string,
  locale: ArchiveLocale,
  accessToken: string | null,
): Promise<readonly ArchiveSearchResult[]> {
  if (DEMO_MODE) {
    return searchSamples(query, locale, NO_ARCHIVE_SEARCH_FILTER);
  }
  return searchServer(ADMIN_PATH, query, accessToken, NO_ARCHIVE_SEARCH_FILTER);
}

export function reindexArchiveSearch(
  accessToken: string | null,
): Promise<ArchiveSearchReindexResult> {
  if (DEMO_MODE) {
    return Promise.resolve({
      indexed: archiveItems.length + archiveSchools.length,
      stale: 0,
    });
  }
  return apiRequest<ArchiveSearchReindexResult>(`${ADMIN_PATH}/reindex`, {
    method: "POST",
    accessToken,
  });
}
