import {
  ISSUE_CATEGORY_LABELS,
  type IssueCategoryKey,
} from "../../../data/mockIssues";
import { demoDate } from "../../demoClock";
import {
  type DemoRequest,
  type DemoRoute,
  demoJson,
  demoNoContent,
  demoNotFound,
  queryNumber,
  readJsonBody,
} from "../../demoHttp";
import { demoImage } from "../../demoImages";
import { nextDemoId, readDemoState, writeDemoState } from "../../demoStore";
import {
  STATE_PREFIX,
  adminOnly,
  demoUpload,
  numberField,
  oneBasedPage,
  stringField,
  stringList,
} from "./adminContentCommon";

type Section = {
  readonly id: number;
  readonly heading: string | null;
  readonly body: string;
  readonly paragraphs: readonly string[];
  readonly note: string | null;
};

type Article = {
  readonly id: number;
  readonly slug: string;
  readonly issueSlug: string;
  readonly volume: number;
  readonly issueDate: string;
  readonly title: string;
  readonly kicker: string;
  readonly summary: string;
  readonly heroImageUrl: string;
  readonly cardImageUrl: string;
  readonly galleryImageUrls: readonly string[];
  readonly category: IssueCategoryKey;
  readonly categoryLabel: string;
  readonly formatLabel: string;
  readonly tags: readonly string[];
  readonly authorName: string;
  readonly authorEmail: string;
  readonly creditLine: string;
  readonly highlightQuote: string | null;
  readonly sections: readonly Section[];
};

type Issue = {
  readonly id: number;
  readonly slug: string;
  readonly volume: number;
  readonly issueDate: string;
  readonly coverImageUrl: string;
  readonly teaser: string;
  readonly articles: readonly Article[];
};

const ISSUES = `${STATE_PREFIX}issues`;

const CATEGORY_KEYS: readonly IssueCategoryKey[] = [
  "exhibition",
  "performance",
  "forum",
  "event",
  "article",
  "video",
];

const toCategory = (value: unknown): IssueCategoryKey =>
  CATEGORY_KEYS.find((key) => key === value) ?? "article";

const ARTICLE_TITLES: readonly (readonly [string, IssueCategoryKey])[] = [
  ["무대 뒤의 하루, 아이돌 연습실 탐방", "performance"],
  ["응원봉으로 보는 팬덤 디자인의 변화", "exhibition"],
  ["외국인 팬이 꼽은 서울 성지 지도", "article"],
  ["K-뷰티 체험 후기 모음", "event"],
  ["공연 영상으로 배우는 무대 매너", "video"],
  ["팬 문화 포럼 요약", "forum"],
];

const sectionsFor = (title: string, seed: number): Section[] => [
  {
    id: seed * 10 + 1,
    heading: "들어가며",
    body: `${title}에서는 서울 곳곳의 K-컬처 현장을 직접 찾아가 보았습니다.`,
    paragraphs: [
      `${title}에서는 서울 곳곳의 K-컬처 현장을 직접 찾아가 보았습니다.`,
      "처음 방문하는 여행자도 쉽게 따라갈 수 있도록 동선과 팁을 함께 정리했습니다.",
    ],
    note: null,
  },
  {
    id: seed * 10 + 2,
    heading: "현장에서",
    body: "현장에서 만난 팬들은 저마다의 방식으로 좋아하는 아티스트를 응원하고 있었습니다.",
    paragraphs: [
      "현장에서 만난 팬들은 저마다의 방식으로 좋아하는 아티스트를 응원하고 있었습니다.",
      "방문 전 운영 시간과 예약 여부를 꼭 확인해 주세요.",
    ],
    note: "운영 시간과 가격은 현장 사정에 따라 바뀔 수 있습니다.",
  },
];

const buildArticle = (
  issue: Omit<Issue, "articles">,
  index: number,
): Article => {
  const [title, category] =
    ARTICLE_TITLES[(issue.volume + index) % ARTICLE_TITLES.length];
  const id = issue.volume * 100 + index + 1;
  return {
    id,
    slug: `article-${id}`,
    issueSlug: issue.slug,
    volume: issue.volume,
    issueDate: issue.issueDate,
    title,
    kicker: ISSUE_CATEGORY_LABELS[category],
    summary: "IdolGlow 매거진 에디터가 직접 다녀온 K-컬처 현장 이야기입니다.",
    heroImageUrl: demoImage(`Vol.${issue.volume} #${index + 1}`, id, 1600, 800),
    cardImageUrl: demoImage(`Vol.${issue.volume} #${index + 1}`, id),
    galleryImageUrls: [
      demoImage("Gallery 1", id + 1),
      demoImage("Gallery 2", id + 2),
    ],
    category,
    categoryLabel: ISSUE_CATEGORY_LABELS[category],
    formatLabel: index % 2 === 0 ? "리포트" : "인터뷰",
    tags: ["K-컬처", ISSUE_CATEGORY_LABELS[category]],
    authorName: "IdolGlow 에디터팀",
    authorEmail: "editor@example.com",
    creditLine: "사진 IdolGlow 에디터팀",
    highlightQuote:
      index === 0 ? "좋아하는 마음이 여행의 이유가 됩니다." : null,
    sections: sectionsFor(title, id),
  };
};

const seed = (): Issue[] =>
  [12, 11, 10, 9, 8, 7, 6, 5, 4, 3, 2, 1].map((volume, index) => {
    const base = {
      id: volume,
      slug: `vol-${volume}`,
      volume,
      issueDate: demoDate(-index * 30),
      coverImageUrl: demoImage(`IdolGlow Vol.${volume}`, volume, 900, 1200),
      teaser: `IdolGlow 매거진 Vol.${volume} — 이번 달 K-컬처 이야기`,
    };
    return {
      ...base,
      articles: [0, 1, 2].map((articleIndex) =>
        buildArticle(base, articleIndex),
      ),
    };
  });

const read = (): Issue[] => readDemoState(ISSUES, seed);
const save = (rows: Issue[]): void => writeDemoState(ISSUES, rows);
const findIssue = (slug: string): Issue | null =>
  read().find((item) => item.slug === slug) ?? null;

const yearOf = (issue: Issue): number => Number(issue.issueDate.slice(0, 4));
const monthOf = (issue: Issue): number => Number(issue.issueDate.slice(5, 7));

const cardOf = (article: Article) => ({
  id: article.id,
  slug: article.slug,
  issueSlug: article.issueSlug,
  volume: article.volume,
  issueDate: article.issueDate,
  title: article.title,
  kicker: article.kicker,
  summary: article.summary,
  cardImageUrl: article.cardImageUrl,
  category: article.category,
  categoryLabel: article.categoryLabel,
  formatLabel: article.formatLabel,
  tags: article.tags,
  authorName: article.authorName,
});

const issueMeta = (issue: Issue) => ({
  id: issue.id,
  slug: issue.slug,
  volume: issue.volume,
  issueDate: issue.issueDate,
  issueYear: yearOf(issue),
  issueMonth: monthOf(issue),
  coverImageUrl: issue.coverImageUrl,
  teaser: issue.teaser,
  articleCount: issue.articles.length,
});

const volumeOf = (issue: Issue) => ({
  ...issueMeta(issue),
  articles: issue.articles.map(cardOf),
});

const articleDetail = (issue: Issue, article: Article) => ({
  ...article,
  relatedContents: issue.articles
    .filter((item) => item.slug !== article.slug)
    .map((item) => ({
      id: item.id,
      slug: item.slug,
      title: item.title,
      category: item.category,
      categoryLabel: item.categoryLabel,
      imageUrl: item.cardImageUrl,
    })),
});

const unique = (values: readonly number[]): number[] =>
  Array.from(new Set(values)).sort((left, right) => right - left);

const list = (request: DemoRequest): Response => {
  const all = read()
    .slice()
    .sort((left, right) => right.volume - left.volume);
  const year = queryNumber(request, "year", 0);
  const month = queryNumber(request, "month", 0);
  const volume = queryNumber(request, "volume", 0);
  const filtered = all.filter(
    (issue) =>
      (!year || yearOf(issue) === year) &&
      (!month || monthOf(issue) === month) &&
      (!volume || issue.volume === volume),
  );
  const { items, ...meta } = oneBasedPage(
    filtered,
    queryNumber(request, "page", 1),
    queryNumber(request, "size", 8),
  );
  return demoJson({
    issues: items.map((issue) => ({
      ...issueMeta(issue),
      headlines: issue.articles.slice(0, 3).map((article) => ({
        slug: article.slug,
        title: article.title,
        category: article.category,
        categoryLabel: article.categoryLabel,
      })),
    })),
    ...meta,
    latestVolume: all[0]?.volume ?? 0,
    totalArticleCount: all.reduce(
      (sum, issue) => sum + issue.articles.length,
      0,
    ),
    availableYears: unique(all.map(yearOf)),
    availableMonths: unique(all.map(monthOf)),
    availableVolumes: unique(all.map((issue) => issue.volume)),
  });
};

const issueFromBody = (request: DemoRequest, previous: Issue | null): Issue => {
  const body = readJsonBody<Record<string, unknown>>(request);
  const volume = numberField(
    body.volume,
    previous?.volume ?? nextDemoId(`${ISSUES}-volume`, 12),
  );
  return {
    id: previous?.id ?? volume,
    slug: previous?.slug ?? `vol-${volume}`,
    volume,
    issueDate: stringField(body.issueDate, previous?.issueDate ?? demoDate(0)),
    coverImageUrl:
      stringField(body.coverImageUrl, previous?.coverImageUrl ?? "") ||
      demoImage(`Vol.${volume}`, volume, 900, 1200),
    teaser: stringField(body.teaser, previous?.teaser ?? ""),
    articles: previous?.articles ?? [],
  };
};

const sectionsFromBody = (value: unknown, seedId: number): Section[] =>
  (Array.isArray(value) ? value : []).map((raw: unknown, index: number) => {
    const section =
      raw && typeof raw === "object" ? (raw as Record<string, unknown>) : {};
    const body = stringField(section.body, "");
    return {
      id: seedId * 10 + index + 1,
      heading: stringField(section.heading, "") || null,
      body,
      paragraphs: body
        .split(/\n{2,}|\n/)
        .map((line) => line.trim())
        .filter(Boolean),
      note: stringField(section.note, "") || null,
    };
  });

const articleFromBody = (
  request: DemoRequest,
  issue: Issue,
  previous: Article | null,
): Article => {
  const body = readJsonBody<Record<string, unknown>>(request);
  const id = previous?.id ?? nextDemoId(`${ISSUES}-article`, 5000);
  const category = toCategory(body.category ?? previous?.category);
  const title = stringField(body.title, previous?.title ?? "");
  return {
    id,
    slug: previous?.slug ?? `article-${id}`,
    issueSlug: issue.slug,
    volume: issue.volume,
    issueDate: issue.issueDate,
    title,
    kicker: stringField(body.kicker, previous?.kicker ?? ""),
    summary: stringField(body.summary, previous?.summary ?? ""),
    heroImageUrl:
      stringField(body.heroImageUrl, previous?.heroImageUrl ?? "") ||
      demoImage(title || "Article", id, 1600, 800),
    cardImageUrl:
      stringField(body.cardImageUrl, previous?.cardImageUrl ?? "") ||
      demoImage(title || "Article", id),
    galleryImageUrls: Array.isArray(body.galleryImageUrls)
      ? stringList(body.galleryImageUrls)
      : (previous?.galleryImageUrls ?? []),
    category,
    categoryLabel: ISSUE_CATEGORY_LABELS[category],
    formatLabel: stringField(body.formatLabel, previous?.formatLabel ?? ""),
    tags: Array.isArray(body.tags)
      ? stringList(body.tags)
      : (previous?.tags ?? []),
    authorName: stringField(body.authorName, previous?.authorName ?? ""),
    authorEmail: stringField(body.authorEmail, previous?.authorEmail ?? ""),
    creditLine: stringField(body.creditLine, previous?.creditLine ?? ""),
    highlightQuote:
      stringField(body.highlightQuote, previous?.highlightQuote ?? "") || null,
    sections: Array.isArray(body.sections)
      ? sectionsFromBody(body.sections, id)
      : (previous?.sections ?? []),
  };
};

const replaceIssue = (issue: Issue): void =>
  save(read().map((item) => (item.slug === issue.slug ? issue : item)));

export const issueRoutes: readonly DemoRoute[] = [
  { method: "GET", path: "/admin/issues", handle: adminOnly(list) },
  {
    method: "POST",
    path: "/admin/issues/uploads/images",
    handle: adminOnly(async (request) =>
      demoJson(await demoUpload(request, "issues")),
    ),
  },
  {
    method: "GET",
    path: "/admin/issues/:issueSlug",
    handle: adminOnly((request) => {
      const issue = findIssue(request.params.issueSlug);
      return issue ? demoJson(volumeOf(issue)) : demoNotFound();
    }),
  },
  {
    method: "POST",
    path: "/admin/issues",
    handle: adminOnly((request) => {
      const issue = issueFromBody(request, null);
      save([issue, ...read().filter((item) => item.slug !== issue.slug)]);
      return demoJson(volumeOf(issue), 201);
    }),
  },
  {
    method: "PUT",
    path: "/admin/issues/:issueSlug",
    handle: adminOnly((request) => {
      const previous = findIssue(request.params.issueSlug);
      if (!previous) return demoNotFound();
      const issue = issueFromBody(request, previous);
      replaceIssue(issue);
      return demoJson(volumeOf(issue));
    }),
  },
  {
    method: "DELETE",
    path: "/admin/issues/:issueSlug",
    handle: adminOnly((request) => {
      save(read().filter((item) => item.slug !== request.params.issueSlug));
      return demoNoContent();
    }),
  },
  {
    method: "GET",
    path: "/admin/issues/:issueSlug/articles/:articleSlug",
    handle: adminOnly((request) => {
      const issue = findIssue(request.params.issueSlug);
      const article = issue?.articles.find(
        (item) => item.slug === request.params.articleSlug,
      );
      return issue && article
        ? demoJson(articleDetail(issue, article))
        : demoNotFound();
    }),
  },
  {
    method: "POST",
    path: "/admin/issues/:issueSlug/articles",
    handle: adminOnly((request) => {
      const issue = findIssue(request.params.issueSlug);
      if (!issue) return demoNotFound();
      const article = articleFromBody(request, issue, null);
      const next = { ...issue, articles: [...issue.articles, article] };
      replaceIssue(next);
      return demoJson(articleDetail(next, article), 201);
    }),
  },
  {
    method: "PUT",
    path: "/admin/issues/:issueSlug/articles/:articleSlug",
    handle: adminOnly((request) => {
      const issue = findIssue(request.params.issueSlug);
      const previous = issue?.articles.find(
        (item) => item.slug === request.params.articleSlug,
      );
      if (!issue || !previous) return demoNotFound();
      const article = articleFromBody(request, issue, previous);
      const next = {
        ...issue,
        articles: issue.articles.map((item) =>
          item.slug === previous.slug ? article : item,
        ),
      };
      replaceIssue(next);
      return demoJson(articleDetail(next, article));
    }),
  },
  {
    method: "DELETE",
    path: "/admin/issues/:issueSlug/articles/:articleSlug",
    handle: adminOnly((request) => {
      const issue = findIssue(request.params.issueSlug);
      if (!issue) return demoNotFound();
      replaceIssue({
        ...issue,
        articles: issue.articles.filter(
          (item) => item.slug !== request.params.articleSlug,
        ),
      });
      return demoNoContent();
    }),
  },
];
