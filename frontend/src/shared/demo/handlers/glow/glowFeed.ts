import { DEMO_PRODUCTS } from "../../demoCatalog";
import { demoDate, demoIso } from "../../demoClock";
import {
  type DemoRequest,
  type DemoRoute,
  demoJson,
  demoNoContent,
  demoUnauthorized,
  offsetPage,
  queryNumber,
  readJsonBody,
} from "../../demoHttp";
import { demoImage } from "../../demoImages";
import { nextDemoId, readDemoState, updateDemoState } from "../../demoStore";
import { isWithdrawnAuthor } from "../adminOps/withdrawnAuthors";
import { readCommunityPosts } from "./glowCommunity";
import { rankedArticles } from "./glowIssues";
import { likeSnapshot } from "./glowLikes";

type FeedItem = {
  readonly id: string;
  readonly category: "trend" | "news" | "recent" | "local";
  readonly kind:
    | "ARTICLE"
    | "EVENT"
    | "PRODUCT_REVIEW"
    | "COMMENT"
    | "COMMUNITY_POST";
  readonly title: string;
  readonly imageUrl: string | null;
  readonly path: string;
  readonly volume: number | null;
  readonly meta: string | null;
  readonly tags: readonly string[];
  readonly publishedAt: string;
  readonly likeTargetType: string;
  readonly likeTargetKey: string;
  readonly likeCount: number;
  readonly liked: boolean;
  readonly likeable: boolean;
  readonly viewerCount: number;
};

const articleItems = (request: DemoRequest): FeedItem[] =>
  rankedArticles(request).map((article, index) => ({
    id: `article-${article.likeTargetKey}`,
    category: index % 3 === 2 ? "news" : "trend",
    kind: "ARTICLE",
    title: article.title,
    imageUrl: article.cardImageUrl,
    path: `/glow?tab=trend&issue=${encodeURIComponent(article.issueSlug)}&article=${encodeURIComponent(article.articleSlug)}`,
    volume: article.volume,
    meta: article.categoryLabel,
    tags: article.tags,
    publishedAt: `${article.issueDate}T09:00:00`,
    likeTargetType: article.likeTargetType,
    likeTargetKey: article.likeTargetKey,
    likeCount: article.likeCount,
    liked: article.liked,
    likeable: true,
    viewerCount: article.viewerCount,
  }));

const communityItems = (request: DemoRequest): FeedItem[] =>
  readCommunityPosts()
    .filter((post) => !post.blinded && !isWithdrawnAuthor(post.authorId))
    .map((post) => {
      const like = likeSnapshot(
        "GLOW_COMMUNITY_POST",
        String(post.id),
        request.account,
      );
      return {
        id: `community-${post.id}`,
        category: "local",
        kind: "COMMUNITY_POST",
        title: post.title,
        imageUrl: null,
        path: `/glow?tab=local&post=${post.id}`,
        volume: null,
        meta: post.authorName,
        tags: [post.tag],
        publishedAt: post.createdAt,
        likeTargetType: "GLOW_COMMUNITY_POST",
        likeTargetKey: String(post.id),
        likeCount: like.likeCount,
        liked: like.liked,
        likeable: true,
        viewerCount: 20 + post.id * 9,
      };
    });

const reviewItems = (request: DemoRequest): FeedItem[] =>
  DEMO_PRODUCTS.slice(0, 5).map((product, index) => {
    const key = `review-${product.id}`;
    const like = likeSnapshot("PRODUCT_REVIEW", key, request.account);
    return {
      id: `review-${product.id}`,
      category: "recent",
      kind: "PRODUCT_REVIEW",
      title: `${product.name.ko} 후기: 다시 가고 싶어요`,
      imageUrl: product.imageUrl,
      path: `/products/${product.id}`,
      volume: null,
      meta: `★ ${product.rating.toFixed(1)}`,
      tags: product.tags,
      publishedAt: demoIso(-index, 18),
      likeTargetType: "PRODUCT_REVIEW",
      likeTargetKey: key,
      likeCount: like.likeCount,
      liked: like.liked,
      likeable: true,
      viewerCount: 40 + index * 13,
    };
  });

const feedItems = (request: DemoRequest): FeedItem[] =>
  [
    ...articleItems(request),
    ...communityItems(request),
    ...reviewItems(request),
  ].sort((a, b) => b.publishedAt.localeCompare(a.publishedAt));

const myLikes = (request: DemoRequest): Response => {
  if (!request.account) return demoUnauthorized();
  return demoJson(
    feedItems(request)
      .filter((item) => item.liked)
      .map((item) => ({
        targetType: item.likeTargetType,
        targetKey: item.likeTargetKey,
        title: item.title,
        path: item.path,
        imageUrl: item.imageUrl,
      })),
  );
};

type ContentView = {
  readonly id: number;
  readonly ownerId: number;
  readonly contentType: string;
  readonly contentKey: string;
  readonly title: string;
  readonly path: string;
  readonly imageUrl: string | null;
  readonly viewedAt: string;
};

const VIEW_STATE = "glow-content-views";

const seedViews = (): ContentView[] => [
  {
    id: 1,
    ownerId: 101,
    contentType: "ARTICLE",
    contentKey: "vol-3/winter-stage-walk",
    title: "겨울밤 성수 팝업 산책 코스",
    path: "/glow?tab=trend&issue=vol-3&article=winter-stage-walk",
    imageUrl: demoImage("성수", 3),
    viewedAt: demoIso(-1, 20),
  },
  {
    id: 2,
    ownerId: 101,
    contentType: "PRODUCT",
    contentKey: "2",
    title: DEMO_PRODUCTS[1].name.ko,
    path: "/products/2",
    imageUrl: DEMO_PRODUCTS[1].imageUrl,
    viewedAt: demoIso(-2, 13),
  },
  ...[1, 101].flatMap((ownerId, ownerIndex) =>
    DEMO_PRODUCTS.map((product, index) => ({
      id: 10 + ownerIndex * 20 + index,
      ownerId,
      contentType: "PRODUCT",
      contentKey: String(product.id),
      title: product.name.ko,
      path: `/products/${product.id}`,
      imageUrl: product.imageUrl,
      viewedAt: demoIso(-(index + 3), 10 + (index % 8)),
    })),
  ),
];

const publicView = (view: ContentView) => ({
  id: view.id,
  contentType: view.contentType,
  contentKey: view.contentKey,
  title: view.title,
  path: view.path,
  imageUrl: view.imageUrl,
  viewedAt: view.viewedAt,
});

type RecordInput = {
  contentType: string;
  contentKey: string;
  title: string | null;
  path: string;
  imageUrl: string | null;
};

const recordView = (request: DemoRequest): Response => {
  const account = request.account;
  if (!account) return demoUnauthorized();
  const body = readJsonBody<RecordInput>(request);
  const view: ContentView = {
    id: nextDemoId("glow-content-view", 100),
    ownerId: account.id,
    contentType: body.contentType ?? "OTHER",
    contentKey: body.contentKey ?? "",
    title: body.title ?? body.contentKey ?? "",
    path: body.path ?? "/",
    imageUrl: body.imageUrl ?? null,
    viewedAt: new Date().toISOString(),
  };
  updateDemoState<ContentView[]>(VIEW_STATE, seedViews, (views) =>
    [
      view,
      ...views.filter(
        (item) =>
          !(
            item.ownerId === account.id &&
            item.contentType === view.contentType &&
            item.contentKey === view.contentKey
          ),
      ),
    ].slice(0, 100),
  );
  return demoJson(publicView(view));
};

const listViews = (request: DemoRequest): Response => {
  const account = request.account;
  if (!account) return demoUnauthorized();
  const views = readDemoState<ContentView[]>(VIEW_STATE, seedViews)
    .filter((view) => view.ownerId === account.id)
    .map(publicView);
  return demoJson(
    offsetPage(
      views,
      queryNumber(request, "page", 0),
      queryNumber(request, "size", 20),
    ),
  );
};

const deleteViews = (request: DemoRequest, viewId: number | null): Response => {
  const account = request.account;
  if (!account) return demoUnauthorized();
  updateDemoState<ContentView[]>(VIEW_STATE, seedViews, (views) =>
    views.filter(
      (view) =>
        view.ownerId !== account.id || (viewId !== null && view.id !== viewId),
    ),
  );
  return demoNoContent();
};

const PHOTO_PLACES: readonly string[] = [
  "서울 성수",
  "서울 명동",
  "북촌",
  "서울 홍대",
  "광화문",
  "서울 용산",
];

const todayPhotos = Array.from({ length: 24 }, (_, index) => ({
  id: index + 1,
  imageUrl: demoImage(
    PHOTO_PLACES[index % PHOTO_PLACES.length],
    index,
    480,
    300,
  ),
  caption: `오늘의 사진 ${index + 1}`,
  placeName: PHOTO_PLACES[index % PHOTO_PLACES.length],
  linkUrl: "/glow",
}));

const REVIEWER_NAMES: readonly string[] = [
  "이서연",
  "Emma Park",
  "佐藤 美咲",
  "王 小雨",
  "박준호",
  "Lucas Kim",
  "김하린",
  "陈 嘉怡",
];

const todayReviews = DEMO_PRODUCTS.map((product, index) => ({
  id: index + 1,
  regionLabel: product.location.split(" (")[0],
  placeName: product.name.ko,
  placeRating: Number(product.rating.toFixed(1)),
  placeReviewCount: product.reviewCount,
  placeImageUrl: demoImage(product.name.en.slice(0, 14), product.id, 160, 160),
  rating: 5 - (index % 2),
  content: `${product.description.ko} 친절하고 즐거웠어요. 다음에 또 오고 싶어요.`,
  reviewerName: REVIEWER_NAMES[index % REVIEWER_NAMES.length],
  createdAt: demoDate(-index),
  linkUrl: `/products/${product.id}`,
}));

const POPULAR_KEYWORDS_STATE = "glow-popular-keywords";

const seedKeywords = (): Record<string, number> => ({
  "K-팝 댄스": 128,
  한복: 96,
  "퍼스널 컬러": 74,
  성수: 61,
  응원봉: 45,
  "공항 버스": 30,
});

const popularKeywords = (request: DemoRequest): Response => {
  const limit = queryNumber(request, "limit", 6);
  const entries = Object.entries(
    readDemoState(POPULAR_KEYWORDS_STATE, seedKeywords),
  )
    .sort((a, b) => b[1] - a[1])
    .slice(0, limit)
    .map(([keyword, searchCount]) => ({ keyword, searchCount }));
  return demoJson(entries);
};

const recordKeyword = (request: DemoRequest): Response => {
  const keyword = readJsonBody<{ keyword: string }>(request).keyword?.trim();
  if (keyword) {
    updateDemoState(POPULAR_KEYWORDS_STATE, seedKeywords, (counts) => ({
      ...counts,
      [keyword]: (counts[keyword] ?? 0) + 1,
    }));
  }
  return demoNoContent();
};

const groundedHits = (query: string) =>
  DEMO_PRODUCTS.slice(0, 3).map((product, index) => ({
    chunkId: 5000 + product.id,
    sourceType: "PRODUCT",
    sourceId: product.id,
    linkKey: `/products/${product.id}`,
    content: `${product.name.ko} — ${product.description.ko} (질의: ${query})`,
    keywordRank: index + 1,
    vectorRank: 3 - index,
    rrfScore: Number((0.032 - index * 0.004).toFixed(4)),
    rerankScore: Number((0.91 - index * 0.12).toFixed(2)),
  }));

const groundedAnswer = (request: DemoRequest): Response => {
  const query = request.query.get("q") ?? "";
  const hits = groundedHits(query);
  return demoJson({
    answer: `"${query}"에 맞는 체험으로 ${DEMO_PRODUCTS[0].name.ko}을(를) 추천합니다 [1]. 함께 둘러보기 좋은 상품도 아래에 정리했어요.`,
    citations: hits.map((hit, index) => ({
      label: `[${index + 1}]`,
      chunkId: hit.chunkId,
      linkKey: hit.linkKey,
      content: hit.content,
    })),
    products: [],
    pipeline: { retrieved: hits.length, mode: "HYBRID" },
  });
};

export const glowFeedRoutes: readonly DemoRoute[] = [
  {
    method: "GET",
    path: "/api/glow/feed",
    handle: (request) =>
      demoJson(
        offsetPage(
          feedItems(request),
          queryNumber(request, "page", 0),
          queryNumber(request, "size", 12),
        ),
      ),
  },
  {
    method: "GET",
    path: "/api/glow/feed/highlights",
    handle: (request) => {
      const items = feedItems(request);
      const sorted =
        request.query.get("sort") === "popular"
          ? [...items].sort(
              (a, b) =>
                b.likeCount + b.viewerCount - (a.likeCount + a.viewerCount),
            )
          : items;
      return demoJson(sorted.slice(0, 6));
    },
  },
  { method: "GET", path: "/api/likes/me", handle: myLikes },
  { method: "POST", path: "/me/content-views", handle: recordView },
  { method: "GET", path: "/me/content-views", handle: listViews },
  {
    method: "DELETE",
    path: "/me/content-views",
    handle: (request) => deleteViews(request, null),
  },
  {
    method: "DELETE",
    path: "/me/content-views/:viewId",
    handle: (request) => deleteViews(request, Number(request.params.viewId)),
  },
  {
    method: "GET",
    path: "/api/glow-reviews/photos",
    handle: (request) =>
      demoJson(
        offsetPage(
          todayPhotos,
          queryNumber(request, "page", 0),
          queryNumber(request, "size", 12),
        ),
      ),
  },
  {
    method: "GET",
    path: "/api/glow-reviews",
    handle: (request) =>
      demoJson(
        offsetPage(
          todayReviews,
          queryNumber(request, "page", 0),
          queryNumber(request, "size", 6),
        ),
      ),
  },
  { method: "GET", path: "/search-keywords/popular", handle: popularKeywords },
  { method: "POST", path: "/search-keywords", handle: recordKeyword },
  {
    method: "GET",
    path: "/api/grounded-search",
    handle: (request) => demoJson(groundedHits(request.query.get("q") ?? "")),
  },
  {
    method: "GET",
    path: "/api/grounded-search/answer",
    handle: groundedAnswer,
  },
];
