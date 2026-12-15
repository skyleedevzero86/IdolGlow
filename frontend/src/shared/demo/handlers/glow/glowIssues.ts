import { demoDate } from "../../demoClock";
import {
  type DemoRequest,
  type DemoRoute,
  demoJson,
  demoNotFound,
  offsetPage,
  queryNumber,
} from "../../demoHttp";
import { demoImage } from "../../demoImages";
import { likeSnapshot } from "./glowLikes";

type DemoArticleSeed = {
  readonly slug: string;
  readonly title: string;
  readonly kicker: string;
  readonly summary: string;
  readonly category: string;
  readonly categoryLabel: string;
  readonly formatLabel: string;
  readonly tags: readonly string[];
};

type DemoIssueSeed = {
  readonly slug: string;
  readonly volume: number;
  readonly dayOffset: number;
  readonly teaser: string;
  readonly articles: readonly DemoArticleSeed[];
};

const article = (
  slug: string,
  title: string,
  category: string,
  categoryLabel: string,
  tags: readonly string[],
): DemoArticleSeed => ({
  slug,
  title,
  kicker: categoryLabel,
  summary: `${title}, 에디터가 직접 다녀온 코스와 팁을 정리했습니다.`,
  category,
  categoryLabel,
  formatLabel: "피처",
  tags,
});

export const DEMO_ISSUES: readonly DemoIssueSeed[] = [
  {
    slug: "vol-3",
    volume: 3,
    dayOffset: -5,
    teaser: "겨울 서울, 무대 밖의 K-컬처를 걷다",
    articles: [
      article(
        "winter-stage-walk",
        "겨울밤 성수 팝업 산책 코스",
        "TRAVEL",
        "여행",
        ["성수", "팝업"],
      ),
      article("lightstick-diy", "응원봉 꾸미기 입문 가이드", "KPOP", "K-POP", [
        "응원봉",
        "DIY",
      ]),
      article(
        "glow-skin-routine",
        "공연 전날 피부 루틴 5단계",
        "BEAUTY",
        "K-뷰티",
        ["스킨케어"],
      ),
      article("late-night-food", "공연 끝나고 가는 야식 골목", "FOOD", "음식", [
        "야식",
        "을지로",
      ]),
    ],
  },
  {
    slug: "vol-2",
    volume: 2,
    dayOffset: -35,
    teaser: "가을 페스티벌 시즌 준비물",
    articles: [
      article(
        "festival-checklist",
        "야외 페스티벌 준비물 체크리스트",
        "TRAVEL",
        "여행",
        ["페스티벌"],
      ),
      article("hanbok-photo", "한복 사진 잘 나오는 시간대", "TRAVEL", "여행", [
        "한복",
        "사진",
      ]),
      article("dance-cover-tips", "댄스 커버 영상 찍는 법", "KPOP", "K-POP", [
        "댄스",
      ]),
    ],
  },
  {
    slug: "vol-1",
    volume: 1,
    dayOffset: -65,
    teaser: "IdolGlow 창간호, 서울 첫 여행",
    articles: [
      article(
        "first-seoul-trip",
        "처음 오는 서울, 하루 동선 짜기",
        "TRAVEL",
        "여행",
        ["서울", "동선"],
      ),
      article(
        "personal-color-101",
        "퍼스널 컬러 진단 미리 알기",
        "BEAUTY",
        "K-뷰티",
        ["퍼스널컬러"],
      ),
      article("goods-shopping-map", "굿즈 쇼핑 지도 만들기", "KPOP", "K-POP", [
        "굿즈",
      ]),
    ],
  },
];

const ARTICLE_LIKE_TYPE = "ARTICLE";

export const articleLikeKey = (
  issueSlug: string,
  articleSlug: string,
): string => `${issueSlug}/${articleSlug}`;

const issueDate = (issue: DemoIssueSeed): string => demoDate(issue.dayOffset);

const coverImage = (issue: DemoIssueSeed): string =>
  demoImage(`VOL.${issue.volume}`, issue.volume, 600, 800);

const cardImage = (issue: DemoIssueSeed, index: number): string =>
  demoImage(issue.articles[index].tags[0] ?? "GLOW", issue.volume + index);

const headline = (issue: DemoIssueSeed, index: number) => ({
  slug: issue.articles[index].slug,
  order: index + 1,
  title: issue.articles[index].title,
  category: issue.articles[index].category,
  categoryLabel: issue.articles[index].categoryLabel,
});

const articleCard = (issue: DemoIssueSeed, index: number) => {
  const seed = issue.articles[index];
  return {
    slug: seed.slug,
    order: index + 1,
    title: seed.title,
    kicker: seed.kicker,
    summary: seed.summary,
    cardImageUrl: cardImage(issue, index),
    category: seed.category,
    categoryLabel: seed.categoryLabel,
    formatLabel: seed.formatLabel,
  };
};

const issueSummary = (issue: DemoIssueSeed) => ({
  slug: issue.slug,
  volume: issue.volume,
  issueDate: issueDate(issue),
  issueYear: Number(issueDate(issue).slice(0, 4)),
  issueMonth: Number(issueDate(issue).slice(5, 7)),
  coverImageUrl: coverImage(issue),
  teaser: issue.teaser,
  articleCount: issue.articles.length,
  leadArticleSlug: issue.articles[0]?.slug ?? null,
  articles: issue.articles.map((_, index) => headline(issue, index)),
});

const issueDetail = (issue: DemoIssueSeed) => ({
  ...issueSummary(issue),
  articles: issue.articles.map((_, index) => articleCard(issue, index)),
});

const articleDetail = (issue: DemoIssueSeed, index: number) => {
  const seed = issue.articles[index];
  return {
    slug: seed.slug,
    issueSlug: issue.slug,
    volume: issue.volume,
    issueDate: issueDate(issue),
    title: seed.title,
    kicker: seed.kicker,
    summary: seed.summary,
    heroImageUrl: demoImage(seed.title, issue.volume + index, 1200, 640),
    cardImageUrl: cardImage(issue, index),
    galleryImageUrls: [1, 2, 3].map((n) => demoImage(`PHOTO ${n}`, index + n)),
    category: seed.category,
    categoryLabel: seed.categoryLabel,
    formatLabel: seed.formatLabel,
    tags: seed.tags,
    authorName: "정유나 에디터",
    creditLine: "글·사진 IdolGlow 편집팀",
    highlightQuote: "무대 밖에서 만나는 서울이 진짜 여행의 시작입니다.",
    sections: [
      {
        order: 1,
        heading: "왜 지금인가",
        paragraphs: [
          `${seed.title}, IdolGlow 에디터가 직접 걸으며 기록한 이야기입니다.`,
          "등장하는 장소·가게·인물은 모두 지어낸 것이며 실제와 관계가 없습니다.",
        ],
        note: null,
      },
      {
        order: 2,
        heading: "이렇게 즐겨 보세요",
        paragraphs: [
          "오전에는 가벼운 산책, 오후에는 체험 상품, 저녁에는 공연 일정을 넣어 보세요.",
          "마음에 드는 기사는 좋아요를 눌러 GLOW 피드 순위에 반영할 수 있습니다.",
        ],
        note: "마음에 드는 기사에 좋아요와 댓글을 남겨 주세요.",
      },
    ],
    previousArticle: index > 0 ? headline(issue, index - 1) : null,
    nextArticle:
      index + 1 < issue.articles.length ? headline(issue, index + 1) : null,
    relatedArticles: issue.articles
      .map((_, other) => other)
      .filter((other) => other !== index)
      .slice(0, 3)
      .map((other) => articleCard(issue, other)),
  };
};

export type DemoRankedArticle = {
  readonly issueSlug: string;
  readonly volume: number;
  readonly issueDate: string;
  readonly articleSlug: string;
  readonly title: string;
  readonly summary: string;
  readonly cardImageUrl: string;
  readonly category: string;
  readonly categoryLabel: string;
  readonly tags: readonly string[];
  readonly likeTargetType: string;
  readonly likeTargetKey: string;
  readonly likeCount: number;
  readonly viewerCount: number;
  readonly liked: boolean;
};

export function rankedArticles(request: DemoRequest): DemoRankedArticle[] {
  return DEMO_ISSUES.flatMap((issue) =>
    issue.articles.map((seed, index) => {
      const key = articleLikeKey(issue.slug, seed.slug);
      const like = likeSnapshot(ARTICLE_LIKE_TYPE, key, request.account);
      return {
        issueSlug: issue.slug,
        volume: issue.volume,
        issueDate: issueDate(issue),
        articleSlug: seed.slug,
        title: seed.title,
        summary: seed.summary,
        cardImageUrl: cardImage(issue, index),
        category: seed.category,
        categoryLabel: seed.categoryLabel,
        tags: seed.tags,
        likeTargetType: ARTICLE_LIKE_TYPE,
        likeTargetKey: key,
        likeCount: like.likeCount,
        viewerCount: 120 + issue.volume * 37 + index * 11,
        liked: like.liked,
      };
    }),
  );
}

const sortRanked = (
  items: DemoRankedArticle[],
  sort: string,
): DemoRankedArticle[] => {
  if (sort === "likes")
    return [...items].sort((a, b) => b.likeCount - a.likeCount);
  if (sort === "popular")
    return [...items].sort((a, b) => b.viewerCount - a.viewerCount);
  return items;
};

const filteredIssues = (request: DemoRequest): DemoIssueSeed[] => {
  const year = queryNumber(request, "year", 0);
  const month = queryNumber(request, "month", 0);
  const volume = queryNumber(request, "volume", 0);
  const keyword = (request.query.get("keyword") ?? "").trim();
  return DEMO_ISSUES.filter((issue) => {
    const date = issueDate(issue);
    if (year && Number(date.slice(0, 4)) !== year) return false;
    if (month && Number(date.slice(5, 7)) !== month) return false;
    if (volume && issue.volume !== volume) return false;
    if (!keyword) return true;
    return [issue.teaser, ...issue.articles.map((item) => item.title)].some(
      (text) => text.includes(keyword),
    );
  });
};

const issueFilters = () => {
  const months: Record<string, number[]> = {};
  for (const issue of DEMO_ISSUES) {
    const date = issueDate(issue);
    const year = date.slice(0, 4);
    const month = Number(date.slice(5, 7));
    months[year] = [...new Set([...(months[year] ?? []), month])].sort(
      (a, b) => b - a,
    );
  }
  return {
    latestVolume: DEMO_ISSUES[0].volume,
    latestIssueSlug: DEMO_ISSUES[0].slug,
    years: Object.keys(months)
      .map(Number)
      .sort((a, b) => b - a),
    months,
    volumes: DEMO_ISSUES.map((issue) => ({
      slug: issue.slug,
      volume: issue.volume,
      year: Number(issueDate(issue).slice(0, 4)),
      month: Number(issueDate(issue).slice(5, 7)),
    })),
  };
};

const findIssue = (slug: string): DemoIssueSeed | undefined =>
  DEMO_ISSUES.find((issue) => issue.slug === slug);

export const glowIssueRoutes: readonly DemoRoute[] = [
  {
    method: "GET",
    path: "/api/idolglow/issues",
    handle: (request) =>
      demoJson(
        offsetPage(
          filteredIssues(request).map(issueSummary),
          queryNumber(request, "page", 0),
          queryNumber(request, "size", 10),
        ),
      ),
  },
  {
    method: "GET",
    path: "/api/idolglow/issues/filters",
    handle: () => demoJson(issueFilters()),
  },
  {
    method: "GET",
    path: "/api/idolglow/issues/:issueSlug",
    handle: (request) => {
      const issue = findIssue(request.params.issueSlug);
      return issue ? demoJson(issueDetail(issue)) : demoNotFound();
    },
  },
  {
    method: "GET",
    path: "/api/idolglow/issues/:issueSlug/articles/:articleSlug",
    handle: (request) => {
      const issue = findIssue(request.params.issueSlug);
      const index =
        issue?.articles.findIndex(
          (item) => item.slug === request.params.articleSlug,
        ) ?? -1;
      return issue && index >= 0
        ? demoJson(articleDetail(issue, index))
        : demoNotFound();
    },
  },
  {
    method: "GET",
    path: "/api/idolglow/articles",
    handle: (request) =>
      demoJson(
        offsetPage(
          sortRanked(
            rankedArticles(request),
            request.query.get("sort") ?? "latest",
          ),
          queryNumber(request, "page", 0),
          queryNumber(request, "size", 12),
        ),
      ),
  },
];
