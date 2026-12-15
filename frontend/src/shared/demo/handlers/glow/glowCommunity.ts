import type { DemoAccount } from "../../demoAccounts";
import { demoIso } from "../../demoClock";
import {
  type DemoRequest,
  type DemoRoute,
  demoError,
  demoForbidden,
  demoJson,
  demoNoContent,
  demoNotFound,
  demoUnauthorized,
  offsetPage,
  queryNumber,
  readJsonBody,
} from "../../demoHttp";
import { nextDemoId, readDemoState, updateDemoState } from "../../demoStore";
import {
  isWithdrawnAuthor,
  withdrawnAuthorIds,
} from "../adminOps/withdrawnAuthors";
import { countComments } from "./glowComments";
import { likeSnapshot, setLike } from "./glowLikes";

type DemoReport = {
  readonly reason: string | null;
  readonly reportedAt: string;
  readonly reporterId: number;
};

export type DemoCommunityPost = {
  readonly id: number;
  readonly tag: string;
  readonly title: string;
  readonly content: string;
  readonly authorId: number;
  readonly authorName: string;
  readonly createdAt: string;
  readonly updatedAt: string;
  readonly blinded: boolean;
  readonly blindReason: string | null;
  readonly blindedAt: string | null;
  readonly reports: readonly DemoReport[];
};

const STATE_NAME = "glow-community-posts";
const LIKE_TYPE = "GLOW_COMMUNITY_POST";

const TAG_LABELS: Readonly<Record<string, string>> = {
  talk: "수다",
  question: "질문",
  travel: "여행",
};

const seedPost = (
  id: number,
  tag: string,
  title: string,
  content: string,
  authorId: number,
  authorName: string,
  dayOffset: number,
  reports: readonly DemoReport[] = [],
): DemoCommunityPost => ({
  id,
  tag,
  title,
  content,
  authorId,
  authorName,
  createdAt: demoIso(dayOffset, 11),
  updatedAt: demoIso(dayOffset, 11),
  blinded: false,
  blindReason: null,
  blindedAt: null,
  reports,
});

const MY_POST_AUTHORS: readonly (readonly [number, string])[] = [
  [1, "admin"],
  [101, "김민지"],
];

const MY_POSTS: readonly (readonly [string, string, string])[] = [
  [
    "travel",
    "성수 카페 거리 반나절 코스",
    "팝업 두 곳과 카페 한 곳을 묶으면 반나절이면 충분해요.",
  ],
  [
    "question",
    "홍대 메이크업 체험 예약 몇 시가 좋아요?",
    "주말 오후는 붐빈다고 해서 고민 중이에요.",
  ],
  [
    "talk",
    "퍼스널 컬러 결과 겨울 쿨톤 나왔어요",
    "생각보다 진한 색이 잘 어울려서 놀랐어요.",
  ],
  [
    "travel",
    "북촌 한복 산책 사진 명소 다섯 곳",
    "골목 위쪽 전망대가 제일 예쁘게 나와요.",
  ],
  [
    "question",
    "공연장 근처 짐 맡길 곳 있나요?",
    "캐리어를 들고 가야 해서 보관함을 찾고 있어요.",
  ],
  [
    "talk",
    "댄스 클래스 두 번째 수강 후기",
    "첫날보다 훨씬 자연스럽게 따라갔어요.",
  ],
  [
    "travel",
    "을지로 레트로 굿즈 가게 추천",
    "골목 안쪽 가게들이 더 저렴했어요.",
  ],
];

const seedPosts = (): DemoCommunityPost[] => [
  seedPost(
    1,
    "travel",
    "성수 팝업 줄 서는 꿀팁 공유해요",
    "오픈 30분 전에 가면 대기가 짧았어요.",
    901,
    "이서연",
    -1,
  ),
  seedPost(
    2,
    "question",
    "응원봉 배터리 공연장에서 살 수 있나요?",
    "처음 가는 공연이라 궁금합니다.",
    902,
    "서하늘",
    -2,
  ),
  seedPost(
    3,
    "talk",
    "오늘 한복 체험 날씨 최고였어요",
    "북촌 골목 사진 정말 잘 나왔어요.",
    101,
    "김민지",
    -3,
  ),
  seedPost(
    4,
    "travel",
    "공항에서 시내 가는 심야 버스 정리",
    "N6000번과 공항 리무진 심야편을 정리했어요. 출발 전 시간표를 꼭 확인해 주세요.",
    903,
    "박준호",
    -4,
  ),
  seedPost(
    5,
    "talk",
    "[이벤트] 팔로우하면 굿즈 100% 증정!!",
    "링크 들어가서 팔로우만 하면 굿즈를 100% 드려요. 지금 바로 참여하세요!",
    904,
    "glow_event_99",
    -5,
    [
      {
        reason: "광고성 글 같아요",
        reportedAt: demoIso(-1, 15),
        reporterId: 902,
      },
      {
        reason: "같은 글을 여러 번 올렸어요",
        reportedAt: demoIso(0, 9),
        reporterId: 903,
      },
    ],
  ),
  seedPost(
    6,
    "question",
    "퍼스널 컬러 진단 영어로 받을 수 있나요?",
    "외국인 친구와 함께 가려고 해요.",
    905,
    "Emma Park",
    -6,
  ),
  seedPost(
    7,
    "talk",
    "콘서트 티켓 정가 양도합니다 DM 주세요",
    "사정이 생겨서 양도해요. 입금 먼저 해 주시면 바로 보내 드립니다.",
    906,
    "ticket_quick",
    -2,
    [
      {
        reason: "선입금 요구, 사기 의심",
        reportedAt: demoIso(-1, 10),
        reporterId: 901,
      },
      {
        reason: "개인 거래 유도",
        reportedAt: demoIso(-1, 12),
        reporterId: 905,
      },
      {
        reason: "다른 커뮤니티에서도 같은 글로 피해 사례가 있어요",
        reportedAt: demoIso(0, 8),
        reporterId: 903,
      },
    ],
  ),
  seedPost(
    8,
    "travel",
    "명동 환전소 여기 가지 마세요",
    "직원이 너무 불친절했어요. 상호는 사진으로 올립니다.",
    907,
    "travel_kim",
    -3,
    [
      {
        reason: "특정 업체 비방",
        reportedAt: demoIso(-2, 18),
        reporterId: 902,
      },
    ],
  ),
  seedPost(
    9,
    "question",
    "팬미팅 좌석 배치도 아시는 분?",
    "2층 B구역 시야 어떤지 궁금해요.",
    908,
    "Lucas Kim",
    -1,
    [{ reason: null, reportedAt: demoIso(0, 11), reporterId: 904 }],
  ),
  seedPost(
    10,
    "talk",
    "무료 팔로워 늘리는 법 알려드림 ㅋㅋ",
    "프로필 링크 들어오면 하루 만에 1000명 가능합니다.",
    909,
    "grow_fast_kr",
    -1,
    [
      {
        reason: "광고성 글 같아요",
        reportedAt: demoIso(0, 7),
        reporterId: 901,
      },
      { reason: "외부 링크 유도", reportedAt: demoIso(0, 9), reporterId: 906 },
    ],
  ),
  seedPost(
    11,
    "talk",
    "어제 공연장에서 찍은 직캠 공유",
    "무대 앞에서 찍은 영상이에요. 원본은 요청하시면 드려요.",
    910,
    "陈 嘉怡",
    -4,
    [
      {
        reason: "초상권 침해가 걱정돼요",
        reportedAt: demoIso(-3, 20),
        reporterId: 905,
      },
    ],
  ),
  ...MY_POSTS.flatMap(([tag, title, content], index) =>
    MY_POST_AUTHORS.map(([authorId, authorName], authorIndex) =>
      seedPost(
        100 + index * 2 + authorIndex,
        tag,
        title,
        content,
        authorId,
        authorName,
        -(index * 3 + authorIndex + 2),
      ),
    ),
  ),
];

export const readCommunityPosts = (): DemoCommunityPost[] =>
  readDemoState<DemoCommunityPost[]>(STATE_NAME, seedPosts);

const savePosts = (
  update: (posts: DemoCommunityPost[]) => DemoCommunityPost[],
): DemoCommunityPost[] =>
  updateDemoState<DemoCommunityPost[]>(STATE_NAME, seedPosts, update);

export function updateCommunityPostBlind(
  postId: number,
  blind: Pick<DemoCommunityPost, "blinded" | "blindReason" | "blindedAt">,
): void {
  savePosts((posts) =>
    posts.map((post) => (post.id === postId ? { ...post, ...blind } : post)),
  );
}

export function toCommunityPost(
  post: DemoCommunityPost,
  account: DemoAccount | null,
) {
  const like = likeSnapshot(LIKE_TYPE, String(post.id), account);
  return {
    id: post.id,
    tag: post.tag,
    tagLabel: TAG_LABELS[post.tag] ?? post.tag,
    title: post.title,
    content: post.content,
    authorName: post.authorName,
    authorId: post.authorId,
    createdAt: post.createdAt,
    updatedAt: post.updatedAt,
    likeCount: like.likeCount,
    commentCount: countComments(LIKE_TYPE, String(post.id)),
    liked: like.liked,
    likedByMe: like.liked,
    mine: account?.id === post.authorId,
    blinded: post.blinded,
    blindReason: post.blindReason,
  };
}

const reportedPost = (post: DemoCommunityPost) => ({
  postId: post.id,
  tag: post.tag,
  title: post.title,
  authorId: post.authorId,
  authorName: post.authorName,
  reportCount: post.reports.length,
  lastReportedAt: post.reports[post.reports.length - 1]?.reportedAt ?? null,
  blinded: post.blinded,
  blindedAt: post.blindedAt,
  blindReason: post.blindReason,
  createdAt: post.createdAt,
  reports: post.reports.map((report) => ({
    reason: report.reason,
    reportedAt: report.reportedAt,
  })),
});

const postNotFound = (): Response =>
  demoError(404, "GLOW_COMMUNITY_POST_NOT_FOUND", "게시글을 찾을 수 없습니다.");

const visiblePosts = (request: DemoRequest): DemoCommunityPost[] => {
  const tag = request.query.get("tag") ?? "all";
  const keyword = (request.query.get("q") ?? "").trim();
  const admin = request.account?.role === "ADMIN";
  const withdrawn = withdrawnAuthorIds();
  const filtered = readCommunityPosts()
    .filter((post) => !post.blinded)
    .filter((post) => admin || !withdrawn.has(post.authorId))
    .filter((post) => tag === "all" || post.tag === tag)
    .filter(
      (post) => !keyword || `${post.title} ${post.content}`.includes(keyword),
    )
    .sort((a, b) => b.createdAt.localeCompare(a.createdAt));
  if (request.query.get("sort") !== "popular") return filtered;
  return filtered.sort(
    (a, b) =>
      likeSnapshot(LIKE_TYPE, String(b.id), null).likeCount -
      likeSnapshot(LIKE_TYPE, String(a.id), null).likeCount,
  );
};

const pageOf = (request: DemoRequest, posts: DemoCommunityPost[]): Response =>
  demoJson(
    offsetPage(
      posts.map((post) => toCommunityPost(post, request.account)),
      queryNumber(request, "page", 0),
      queryNumber(request, "size", 10),
    ),
  );

const findPost = (request: DemoRequest): DemoCommunityPost | undefined =>
  readCommunityPosts().find(
    (post) => post.id === Number(request.params.postId),
  );

type PostInput = { tag: string; title: string; content: string };

const validInput = (request: DemoRequest): PostInput | null => {
  const body = readJsonBody<PostInput>(request);
  const title = body.title?.trim() ?? "";
  const content = body.content?.trim() ?? "";
  if (!title || !content) return null;
  return { tag: body.tag ?? "talk", title, content };
};

const createPost = (request: DemoRequest): Response => {
  const account = request.account;
  if (!account) return demoUnauthorized();
  const input = validInput(request);
  if (!input)
    return demoError(400, "INVALID_INPUT", "제목과 내용을 입력해 주세요.");
  const post: DemoCommunityPost = {
    ...seedPost(
      nextDemoId("glow-community-post", 100),
      input.tag,
      input.title,
      input.content,
      account.id,
      account.nickname,
      0,
    ),
    createdAt: new Date().toISOString(),
    updatedAt: new Date().toISOString(),
  };
  savePosts((posts) => [post, ...posts]);
  return demoJson(toCommunityPost(post, account), 201);
};

const updatePost = (request: DemoRequest): Response => {
  const account = request.account;
  if (!account) return demoUnauthorized();
  const post = findPost(request);
  if (!post) return demoNotFound();
  if (post.authorId !== account.id) return demoForbidden();
  const input = validInput(request);
  if (!input)
    return demoError(400, "INVALID_INPUT", "제목과 내용을 입력해 주세요.");
  const updated: DemoCommunityPost = {
    ...post,
    ...input,
    updatedAt: new Date().toISOString(),
  };
  savePosts((posts) =>
    posts.map((item) => (item.id === post.id ? updated : item)),
  );
  return demoJson(toCommunityPost(updated, account));
};

const deletePost = (request: DemoRequest): Response => {
  const account = request.account;
  if (!account) return demoUnauthorized();
  const post = findPost(request);
  if (!post) return demoNotFound();
  if (post.authorId !== account.id && account.role !== "ADMIN")
    return demoForbidden();
  savePosts((posts) => posts.filter((item) => item.id !== post.id));
  return demoNoContent();
};

const toggleLike = (request: DemoRequest): Response => {
  const account = request.account;
  if (!account) return demoUnauthorized();
  const post = findPost(request);
  if (post && isWithdrawnAuthor(post.authorId)) return postNotFound();
  const key = request.params.postId;
  const current = likeSnapshot(LIKE_TYPE, key, account);
  return demoJson(setLike(LIKE_TYPE, key, account, !current.liked));
};

const reportPost = (request: DemoRequest): Response => {
  const account = request.account;
  if (!account) return demoUnauthorized();
  const post = findPost(request);
  if (!post) return demoNotFound();
  if (isWithdrawnAuthor(post.authorId)) return postNotFound();
  const reason = readJsonBody<{ reason: string }>(request).reason ?? null;
  const report: DemoReport = {
    reason,
    reportedAt: new Date().toISOString(),
    reporterId: account.id,
  };
  savePosts((posts) =>
    posts.map((item) =>
      item.id === post.id
        ? { ...item, reports: [...item.reports, report] }
        : item,
    ),
  );
  return demoNoContent();
};

const setBlind = (request: DemoRequest, blinded: boolean): Response => {
  if (request.account?.role !== "ADMIN") return demoForbidden();
  const post = findPost(request);
  if (!post) return demoNotFound();
  const reason = blinded
    ? (readJsonBody<{ reason: string }>(request).reason ?? null)
    : null;
  const updated: DemoCommunityPost = {
    ...post,
    blinded,
    blindReason: reason,
    blindedAt: blinded ? new Date().toISOString() : null,
  };
  savePosts((posts) =>
    posts.map((item) => (item.id === post.id ? updated : item)),
  );
  return demoJson(reportedPost(updated));
};

const listReports = (request: DemoRequest): Response => {
  if (request.account?.role !== "ADMIN") return demoForbidden();
  const reported = readCommunityPosts()
    .filter((post) => post.reports.length > 0)
    .map(reportedPost);
  return demoJson(
    offsetPage(
      reported,
      queryNumber(request, "page", 0),
      queryNumber(request, "size", 20),
    ),
  );
};

const KEYWORDS = [
  "성수 팝업",
  "응원봉",
  "한복 체험",
  "공항 버스",
  "퍼스널 컬러",
  "야식",
];

export const glowCommunityRoutes: readonly DemoRoute[] = [
  {
    method: "GET",
    path: "/api/glow-community/posts",
    handle: (request) => pageOf(request, visiblePosts(request)),
  },
  { method: "POST", path: "/api/glow-community/posts", handle: createPost },
  {
    method: "GET",
    path: "/api/glow-community/posts/:postId",
    handle: (request) => {
      const post = findPost(request);
      if (!post) return demoNotFound();
      if (request.account?.role !== "ADMIN" && isWithdrawnAuthor(post.authorId))
        return postNotFound();
      return demoJson(toCommunityPost(post, request.account));
    },
  },
  {
    method: "PUT",
    path: "/api/glow-community/posts/:postId",
    handle: updatePost,
  },
  {
    method: "DELETE",
    path: "/api/glow-community/posts/:postId",
    handle: deletePost,
  },
  {
    method: "POST",
    path: "/api/glow-community/posts/:postId/like",
    handle: toggleLike,
  },
  {
    method: "POST",
    path: "/api/glow-community/posts/:postId/report",
    handle: reportPost,
  },
  {
    method: "GET",
    path: "/api/glow-community/highlights",
    handle: (request) =>
      demoJson(
        visiblePosts(request)
          .slice(0, 4)
          .map((post) => toCommunityPost(post, request.account)),
      ),
  },
  {
    method: "GET",
    path: "/api/glow-community/keywords",
    handle: () =>
      demoJson({
        keywords: KEYWORDS,
        source: "AGGREGATED",
        generatedAt: demoIso(0, 8),
      }),
  },
  {
    method: "GET",
    path: "/api/glow-community/me/posts",
    handle: (request) => {
      const account = request.account;
      if (!account) return demoUnauthorized();
      return pageOf(
        request,
        readCommunityPosts().filter((post) => post.authorId === account.id),
      );
    },
  },
  {
    method: "GET",
    path: "/api/admin/glow-community/reports",
    handle: listReports,
  },
  {
    method: "POST",
    path: "/api/admin/glow-community/posts/:postId/blind",
    handle: (request) => setBlind(request, true),
  },
  {
    method: "POST",
    path: "/api/admin/glow-community/posts/:postId/unblind",
    handle: (request) => setBlind(request, false),
  },
];
