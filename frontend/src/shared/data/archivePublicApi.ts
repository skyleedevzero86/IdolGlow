import { ApiError, type OffsetPage, apiRequest } from "./apiClient";
import type { CourseDetail } from "./archiveCourseDetails";
import {
  ARCHIVE_SUB_MENUS,
  type ArchiveGroup,
  type ArchiveItem,
  type ArchiveSubMenu,
} from "./archiveItems";

type RankedArticle = {
  readonly issueSlug: string;
  readonly volume: number;
  readonly issueDate: string;
  readonly articleSlug: string;
  readonly title: string;
  readonly summary: string;
  readonly cardImageUrl: string;
  readonly categoryLabel: string;
  readonly tags: readonly string[];
  readonly likeCount: number;
  readonly viewerCount: number;
  readonly archiveGroup: string | null;
  readonly archiveSubMenu: string | null;
  readonly archiveMembersOnly: boolean;
};

type PublicCourse = {
  readonly fee: number;
  readonly capacity: string;
  readonly classTime: string;
  readonly place: string;
  readonly supplies: string;
  readonly intro: string;
  readonly weeks: readonly string[];
  readonly cautions: readonly string[];
  readonly tips: readonly string[];
  readonly faqs: readonly { readonly question: string; readonly answer: string }[];
};

const GROUPS: readonly ArchiveGroup[] = ["news", "glow", "guide", "travel"];
const SUB_MENUS: readonly ArchiveSubMenu[] = [
  ...ARCHIVE_SUB_MENUS.glow,
  ...ARCHIVE_SUB_MENUS.guide,
  ...ARCHIVE_SUB_MENUS.travel,
];
const PAGE_SIZE = 50;
const ID_SEPARATOR = "~";
const REACTION_DIVISORS: readonly number[] = [7, 110, 140, 190, 140, 160];

const publishedAtOf = (issueDate: string): string => {
  const [year, month] = issueDate.split(".");
  return year && month ? `${year}-${month.padStart(2, "0")}-01` : issueDate;
};

const toItem = (group: ArchiveGroup, article: RankedArticle): ArchiveItem => ({
  id: `${article.issueSlug}${ID_SEPARATOR}${article.articleSlug}`,
  group,
  subMenu: SUB_MENUS.find((code) => code === article.archiveSubMenu) ?? null,
  formatLabel: article.categoryLabel,
  title: article.title,
  volume: article.volume,
  tags: article.tags,
  likeCount: article.likeCount,
  viewCount: article.viewerCount,
  publishedAt: publishedAtOf(article.issueDate),
  imageUrl: article.cardImageUrl,
  summary: article.summary,
  membersOnlyTag: article.archiveMembersOnly,
  source: { issueSlug: article.issueSlug, articleSlug: article.articleSlug },
});

async function fetchGroup(group: ArchiveGroup): Promise<readonly ArchiveItem[]> {
  const page = await apiRequest<OffsetPage<RankedArticle>>(
    "/api/idolglow/articles",
    { query: { sort: "latest", page: 0, size: PAGE_SIZE, archiveGroup: group } },
  );
  return page.items.map((article) => toItem(group, article));
}

export type ArchiveItemPage = {
  readonly items: readonly ArchiveItem[];
  readonly hasNext: boolean;
};

export async function fetchArchivePage(
  group: ArchiveGroup,
  subMenu: ArchiveSubMenu | null,
  page: number,
): Promise<ArchiveItemPage> {
  const response = await apiRequest<OffsetPage<RankedArticle>>(
    "/api/idolglow/articles",
    {
      query: {
        sort: "latest",
        page,
        size: PAGE_SIZE,
        archiveGroup: group,
        archiveSubMenu: subMenu,
      },
    },
  );
  return {
    items: response.items.map((article) => toItem(group, article)),
    hasNext: response.hasNext,
  };
}

export async function fetchArchiveItems(): Promise<readonly ArchiveItem[]> {
  const groups = await Promise.all(GROUPS.map(fetchGroup));
  return groups.flat();
}

export async function fetchArchiveCourse(
  item: ArchiveItem,
  signal?: AbortSignal,
): Promise<CourseDetail | null> {
  if (!item.source) return null;
  const issue = encodeURIComponent(item.source.issueSlug);
  const article = encodeURIComponent(item.source.articleSlug);
  try {
    const course = await apiRequest<PublicCourse>(
      `/api/idolglow/issues/${issue}/articles/${article}/course`,
      { signal },
    );
    return {
      fee: course.fee,
      capacity: course.capacity,
      time: course.classTime,
      place: course.place,
      supplies: course.supplies,
      intro: course.intro.split("\n").filter((line) => line.trim()),
      weeks: course.weeks,
      cautions: course.cautions,
      tips: course.tips,
      faqs: course.faqs,
      reactionCounts: REACTION_DIVISORS.map((divisor) =>
        Math.max(1, Math.round(item.viewCount / divisor / 10)),
      ),
    };
  } catch (error) {
    if (error instanceof ApiError && error.status === 404) return null;
    throw error;
  }
}
