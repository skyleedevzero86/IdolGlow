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
import { demoImage } from "../../demoImages";
import { nextDemoId, readDemoState, updateDemoState } from "../../demoStore";
import {
  isWithdrawnAuthor,
  withdrawnAuthorIds,
} from "../adminOps/withdrawnAuthors";
import { commentExtras, commentReactionRoutes } from "./glowCommentReactions";
import { readCommunityPosts } from "./glowCommunity";

type DemoComment = {
  readonly id: number;
  readonly targetType: string;
  readonly targetKey: string;
  readonly targetTitle: string;
  readonly targetPath: string | null;
  readonly parentId: number | null;
  readonly depth: number;
  readonly contentMarkdown: string;
  readonly authorId: number;
  readonly authorName: string;
  readonly createdAt: string;
  readonly updatedAt: string;
  readonly deleted: boolean;
};

type CommentView = {
  readonly id: number;
  readonly targetType: string;
  readonly targetKey: string;
  readonly parentId: number | null;
  readonly depth: number;
  readonly contentMarkdown: string;
  readonly authorName: string | null;
  readonly authorId: number | null;
  readonly createdAt: string | null;
  readonly updatedAt: string | null;
  readonly mine: boolean;
  readonly deleted: boolean;
  readonly replies: readonly CommentView[];
  readonly likeCount: number;
  readonly dislikeCount: number;
  readonly myReaction: "LIKE" | "DISLIKE" | "NONE";
  readonly blinded: boolean;
};

const STATE_NAME = "glow-comments";

const seedComment = (
  id: number,
  targetType: string,
  targetKey: string,
  targetTitle: string,
  parentId: number | null,
  contentMarkdown: string,
  authorId: number,
  authorName: string,
  dayOffset: number,
): DemoComment => ({
  id,
  targetType,
  targetKey,
  targetTitle,
  targetPath: null,
  parentId,
  depth: parentId === null ? 0 : 1,
  contentMarkdown,
  authorId,
  authorName,
  createdAt: demoIso(dayOffset, 14),
  updatedAt: demoIso(dayOffset, 14),
  deleted: false,
});

const PRODUCT_ONE_COMMENTS: readonly (readonly [string, number, string])[] = [
  ["처음 춤춰 보는데도 따라갈 만했어요.", 102, "박서연"],
  ["거울이 넓어서 동작 확인하기 좋았어요.", 103, "이지훈"],
  ["Great class! The teacher explained in English too.", 105, "Emma W"],
  ["마지막에 찍어 준 영상이 제일 좋았어요 **강추**", 107, "최유나"],
  ["주말 오후 타임은 금방 마감되니 일찍 예약하세요.", 112, "한지우"],
  ["とても楽しかったです！また来ます。", 104, "Haruka"],
  ["음악 선곡이 요즘 노래라 신났어요.", 110, "정혜진"],
  ["체력 소모가 커서 물 꼭 챙기세요.", 113, "오태양"],
  ["친구랑 둘이 갔는데 둘 다 만족!", 115, "윤수민"],
  ["老师很有耐心，推荐！", 106, "小雨"],
  ["탈의실이 조금 좁았던 것 빼고는 다 좋아요.", 117, "강도현"],
  ["안무가 어렵지 않게 나눠져 있어서 좋았어요.", 120, "임은지"],
  ["다음엔 심화 클래스도 들어 보고 싶어요.", 119, "신하나"],
  ["성수역에서 가까워서 찾기 쉬웠어요.", 108, "Daniel"],
];

const MY_COMMENT_AUTHORS: readonly (readonly [number, string])[] = [
  [1, "admin"],
  [101, "김민지"],
];

const MY_COMMENTS: readonly (readonly [string, string, string, string])[] = [
  [
    "ARTICLE",
    "vol-3/winter-stage-walk",
    "겨울밤 성수 팝업 산책 코스",
    "코스 순서대로 걸으니 동선이 딱 맞았어요.",
  ],
  [
    "GLOW_COMMUNITY_POST",
    "2",
    "응원봉 배터리 공연장에서 살 수 있나요?",
    "입구 편의점에서 팔았어요!",
  ],
  [
    "PRODUCT",
    "2",
    "홍대 아이돌 메이크업 체험",
    "메이크업 지속력이 좋아서 밤까지 그대로였어요.",
  ],
  [
    "GLOW_COMMUNITY_POST",
    "4",
    "공항에서 시내 가는 심야 버스 정리",
    "정리 감사해요. 덕분에 시간 맞춰 탔어요.",
  ],
  [
    "PRODUCT",
    "3",
    "한남 퍼스널 컬러 진단",
    "진단표를 영어로도 받아서 친구에게 보여 줬어요.",
  ],
  [
    "GLOW_COMMUNITY_POST",
    "6",
    "퍼스널 컬러 진단 영어로 받을 수 있나요?",
    "네, 저는 영어 진단표 받았어요.",
  ],
  [
    "PRODUCT",
    "4",
    "북촌 한복 산책과 사진",
    "한복 대여 상태가 깨끗해서 좋았어요.",
  ],
];

const seedComments = (): DemoComment[] => [
  seedComment(
    1,
    "ARTICLE",
    "vol-3/winter-stage-walk",
    "겨울밤 성수 팝업 산책 코스",
    null,
    "코스 그대로 따라가 봤어요! **추천**합니다.",
    902,
    "서하늘",
    -2,
  ),
  seedComment(
    2,
    "ARTICLE",
    "vol-3/winter-stage-walk",
    "겨울밤 성수 팝업 산책 코스",
    1,
    "저도 다음 주에 가 보려고요.",
    101,
    "김민지",
    -1,
  ),
  seedComment(
    3,
    "GLOW_COMMUNITY_POST",
    "1",
    "성수 팝업 줄 서는 꿀팁 공유해요",
    null,
    "평일 오전이 제일 한산했어요.",
    903,
    "박준호",
    -1,
  ),
  seedComment(
    4,
    "PRODUCT",
    "1",
    "성수 K-팝 댄스 원데이 클래스",
    null,
    "강사님 설명이 친절했어요.",
    101,
    "김민지",
    -3,
  ),
  ...MY_COMMENTS.flatMap(([targetType, targetKey, targetTitle, text], index) =>
    MY_COMMENT_AUTHORS.map(([authorId, authorName], authorIndex) =>
      seedComment(
        200 + index * 2 + authorIndex,
        targetType,
        targetKey,
        targetTitle,
        null,
        text,
        authorId,
        authorName,
        -(index * 2 + authorIndex + 1),
      ),
    ),
  ),
  ...PRODUCT_ONE_COMMENTS.map(([text, authorId, authorName], index) =>
    seedComment(
      100 + index,
      "PRODUCT",
      "1",
      "성수 K-팝 댄스 원데이 클래스",
      null,
      text,
      authorId,
      authorName,
      -4 - index,
    ),
  ),
];

const readComments = (): DemoComment[] =>
  readDemoState<DemoComment[]>(STATE_NAME, seedComments);

const saveComments = (
  update: (items: DemoComment[]) => DemoComment[],
): DemoComment[] =>
  updateDemoState<DemoComment[]>(STATE_NAME, seedComments, update);

export function isActiveDemoComment(commentId: number): boolean {
  return readComments().some((item) => item.id === commentId && !item.deleted);
}

export function countComments(targetType: string, targetKey: string): number {
  return readComments().filter(
    (item) =>
      item.targetType === targetType &&
      item.targetKey === targetKey &&
      !item.deleted,
  ).length;
}

const withoutWithdrawnAuthors = (
  items: readonly DemoComment[],
): DemoComment[] => {
  const withdrawn = withdrawnAuthorIds();
  const byId = new Map(items.map((item) => [item.id, item]));
  const reachable = (item: DemoComment | undefined): boolean => {
    if (!item) return true;
    if (withdrawn.has(item.authorId)) return false;
    return item.parentId === null || reachable(byId.get(item.parentId));
  };
  return items.filter((item) => reachable(item));
};

const COMMUNITY_POST_TYPE = "GLOW_COMMUNITY_POST";
const DELETED_PARENT_TEXT = "삭제된 댓글입니다";

const onWithdrawnAuthorPost = (
  targetType: string,
  targetKey: string,
): boolean =>
  targetType === COMMUNITY_POST_TYPE &&
  readCommunityPosts().some(
    (post) => String(post.id) === targetKey && isWithdrawnAuthor(post.authorId),
  );

const hiddenFrom = (
  comment: DemoComment,
  blinded: boolean,
  account: DemoAccount | null,
): boolean =>
  comment.deleted ||
  (blinded && account?.id !== comment.authorId && account?.role !== "ADMIN");

const toView = (
  comment: DemoComment,
  all: readonly DemoComment[],
  account: DemoAccount | null,
): CommentView => {
  const extras = commentExtras(comment.id, account?.id ?? null);
  return {
    ...extras,
    id: comment.id,
    targetType: comment.targetType,
    targetKey: comment.targetKey,
    parentId: comment.parentId,
    depth: comment.depth,
    contentMarkdown: hiddenFrom(comment, extras.blinded, account)
      ? ""
      : comment.contentMarkdown,
    authorName: comment.deleted ? null : comment.authorName,
    authorId: comment.deleted ? null : comment.authorId,
    createdAt: comment.createdAt,
    updatedAt: comment.updatedAt,
    mine: account?.id === comment.authorId,
    deleted: comment.deleted,
    replies: all
      .filter((item) => item.parentId === comment.id)
      .map((item) => toView(item, all, account)),
  };
};

const listComments = (request: DemoRequest): Response => {
  const targetType = request.query.get("targetType") ?? "";
  const targetKey = request.query.get("targetKey") ?? "";
  const scoped = withoutWithdrawnAuthors(
    readComments().filter(
      (item) => item.targetType === targetType && item.targetKey === targetKey,
    ),
  );
  const roots = scoped
    .filter((item) => item.parentId === null)
    .map((item) => toView(item, scoped, request.account));
  return demoJson(
    offsetPage(
      roots,
      queryNumber(request, "page", 0),
      queryNumber(request, "size", 20),
    ),
  );
};

type CreateInput = {
  targetType: string;
  targetKey: string;
  targetTitle: string | null;
  targetPath: string | null;
  contentMarkdown: string;
  parentId: number | null;
};

const nextCommentId = (existing: readonly DemoComment[]): number => {
  const sequence = nextDemoId("glow-comment", 100);
  const highest = existing.reduce((max, item) => Math.max(max, item.id), 0);
  return Math.max(sequence, highest + 1);
};

const createComment = (request: DemoRequest): Response => {
  const account = request.account;
  if (!account) return demoUnauthorized();
  const body = readJsonBody<CreateInput>(request);
  const content = body.contentMarkdown?.trim() ?? "";
  if (!content || !body.targetType || !body.targetKey) {
    return demoError(400, "INVALID_INPUT", "댓글 내용을 입력해 주세요.");
  }
  if (onWithdrawnAuthorPost(body.targetType, body.targetKey)) {
    return demoError(
      404,
      "GLOW_COMMUNITY_POST_NOT_FOUND",
      "게시글을 찾을 수 없습니다.",
    );
  }
  const existing = readComments();
  const parent = existing.find((item) => item.id === body.parentId);
  if (parent && isWithdrawnAuthor(parent.authorId)) {
    return demoError(
      400,
      "INVALID_INPUT",
      "답글을 달 댓글을 찾을 수 없습니다.",
    );
  }
  const comment: DemoComment = {
    id: nextCommentId(existing),
    targetType: body.targetType,
    targetKey: body.targetKey,
    targetTitle: body.targetTitle ?? body.targetKey,
    targetPath: body.targetPath ?? null,
    parentId: parent?.id ?? null,
    depth: parent ? parent.depth + 1 : 0,
    contentMarkdown: content,
    authorId: account.id,
    authorName: account.nickname,
    createdAt: new Date().toISOString(),
    updatedAt: new Date().toISOString(),
    deleted: false,
  };
  const all = saveComments((items) => [...items, comment]);
  return demoJson(toView(comment, all, account), 201);
};

const findOwned = (request: DemoRequest): DemoComment | Response => {
  const account = request.account;
  if (!account) return demoUnauthorized();
  const comment = readComments().find(
    (item) => item.id === Number(request.params.commentId),
  );
  if (!comment) return demoNotFound();
  if (comment.authorId !== account.id && account.role !== "ADMIN")
    return demoForbidden();
  return comment;
};

const updateComment = (request: DemoRequest): Response => {
  const found = findOwned(request);
  if (found instanceof Response) return found;
  const content = readJsonBody<{ contentMarkdown: string }>(
    request,
  ).contentMarkdown?.trim();
  if (!content)
    return demoError(400, "INVALID_INPUT", "댓글 내용을 입력해 주세요.");
  const updated: DemoComment = {
    ...found,
    contentMarkdown: content,
    updatedAt: new Date().toISOString(),
  };
  const all = saveComments((items) =>
    items.map((item) => (item.id === found.id ? updated : item)),
  );
  return demoJson(toView(updated, all, request.account));
};

const deleteComment = (request: DemoRequest): Response => {
  const found = findOwned(request);
  if (found instanceof Response) return found;
  saveComments((items) =>
    items.map((item) =>
      item.id === found.id ? { ...item, deleted: true } : item,
    ),
  );
  return demoNoContent();
};

const excerpt = (text: string): string =>
  text.length > 80 ? `${text.slice(0, 80)}…` : text;

const myReviews = (request: DemoRequest): Response => {
  const account = request.account;
  if (!account) return demoUnauthorized();
  const all = readComments();
  const mine = all
    .filter((item) => item.authorId === account.id && !item.deleted)
    .sort((a, b) => b.createdAt.localeCompare(a.createdAt))
    .map((item) => {
      const parent = all.find((other) => other.id === item.parentId);
      const parentWithdrawn = parent
        ? isWithdrawnAuthor(parent.authorId)
        : false;
      const parentBlinded = parent
        ? !parentWithdrawn &&
          !parent.deleted &&
          parent.authorId !== account.id &&
          commentExtras(parent.id, account.id).blinded
        : false;
      return {
        commentId: item.id,
        targetType: item.targetType,
        targetKey: item.targetKey,
        targetTitle: item.targetTitle,
        targetPath: item.targetPath,
        contentMarkdown: item.contentMarkdown,
        excerpt: excerpt(item.contentMarkdown),
        parentId: item.parentId,
        parentExcerpt: parentWithdrawn
          ? DELETED_PARENT_TEXT
          : parent && !parentBlinded
            ? excerpt(parent.contentMarkdown)
            : null,
        parentBlinded,
        parentDeleted: parent ? parent.deleted || parentWithdrawn : false,
        depth: item.depth,
        createdAt: item.createdAt,
        updatedAt: item.updatedAt,
      };
    });
  return demoJson(
    offsetPage(
      mine,
      queryNumber(request, "page", 0),
      queryNumber(request, "size", 10),
    ),
  );
};

const uploadImage = (request: DemoRequest): Response => {
  if (!request.account) return demoUnauthorized();
  const file = request.formData?.get("file");
  const label = file instanceof File ? file.name.slice(0, 16) : "IMAGE";
  return demoJson({ url: demoImage(label, Date.now() % 6, 640, 400) });
};

const findComment = (commentId: number): DemoComment | undefined =>
  readComments().find((item) => item.id === commentId);

export const glowCommentRoutes: readonly DemoRoute[] = [
  ...commentReactionRoutes(findComment),
  { method: "GET", path: "/api/comments", handle: listComments },
  { method: "POST", path: "/api/comments", handle: createComment },
  { method: "POST", path: "/api/comments/images", handle: uploadImage },
  { method: "PUT", path: "/api/comments/:commentId", handle: updateComment },
  { method: "DELETE", path: "/api/comments/:commentId", handle: deleteComment },
  { method: "GET", path: "/me/reviews", handle: myReviews },
];
