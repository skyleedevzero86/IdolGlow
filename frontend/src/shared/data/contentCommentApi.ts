import type { MessageKey } from "../../ui/i18n/messages";
import { translateNow } from "../../ui/i18n/I18nProvider";
import { type OffsetPage, apiRequest } from "./apiClient";

export type ContentTargetType =
  | "ARTICLE"
  | "PRODUCT"
  | "GLOW"
  | "GLOW_COMMUNITY_POST"
  | "EVENT_INFO"
  | "ARCHIVE"
  | "SUBWAY"
  | "AIRPORT_CROWD"
  | "EXCHANGE_RATE"
  | "GLOW_WEATHER"
  | "GLOW_MAP"
  | "OTHER";

export const CONTENT_TARGET_TYPE_LABEL_KEYS: Record<ContentTargetType, MessageKey> = {
  ARTICLE: "comment.target.article",
  PRODUCT: "comment.target.product",
  GLOW: "comment.target.glow",
  GLOW_COMMUNITY_POST: "comment.target.community",
  EVENT_INFO: "comment.target.eventInfo",
  ARCHIVE: "comment.target.archive",
  SUBWAY: "comment.target.subway",
  AIRPORT_CROWD: "comment.target.airportCrowd",
  EXCHANGE_RATE: "comment.target.exchangeRate",
  GLOW_WEATHER: "comment.target.weather",
  GLOW_MAP: "comment.target.map",
  OTHER: "comment.target.other",
};

export const contentTargetTypeLabel = (value: string): string => {
  const key = CONTENT_TARGET_TYPE_LABEL_KEYS[value as ContentTargetType];
  return key ? translateNow(key) : value;
};

export const COMMENT_MAX_DEPTH = 5;

export type ContentComment = {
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
  readonly replies: readonly ContentComment[];
};

export type MyReview = {
  readonly commentId: number;
  readonly targetType: string;
  readonly targetKey: string;
  readonly targetTitle: string;
  readonly targetPath: string | null;
  readonly contentMarkdown: string;
  readonly excerpt: string;
  readonly parentId: number | null;
  readonly parentExcerpt: string | null;
  readonly depth: number;
  readonly createdAt: string | null;
  readonly updatedAt: string | null;
};

export type ContentCommentTargetRef = {
  readonly targetType: ContentTargetType;
  readonly targetKey: string;
};

export type CreateContentCommentInput = ContentCommentTargetRef & {
  readonly targetTitle?: string | null;
  readonly targetPath?: string | null;
  readonly contentMarkdown: string;
  readonly parentId?: number | null;
};

export function fetchContentComments(
  target: ContentCommentTargetRef,
  page: number,
  size: number,
  accessToken?: string | null,
): Promise<OffsetPage<ContentComment>> {
  return apiRequest<OffsetPage<ContentComment>>("/api/comments", {
    accessToken,
    query: {
      targetType: target.targetType,
      targetKey: target.targetKey,
      page,
      size,
      sort: "oldest",
    },
  });
}

export function createContentComment(
  input: CreateContentCommentInput,
  accessToken: string,
): Promise<ContentComment> {
  return apiRequest<ContentComment>("/api/comments", {
    method: "POST",
    accessToken,
    json: {
      targetType: input.targetType,
      targetKey: input.targetKey,
      targetTitle: input.targetTitle?.slice(0, 300) || null,
      targetPath: input.targetPath || null,
      contentMarkdown: input.contentMarkdown,
      parentId: input.parentId ?? null,
    },
  });
}

export function updateContentComment(
  commentId: number,
  contentMarkdown: string,
  accessToken: string,
): Promise<ContentComment> {
  return apiRequest<ContentComment>(`/api/comments/${commentId}`, {
    method: "PUT",
    accessToken,
    json: { contentMarkdown },
  });
}

export function deleteContentComment(
  commentId: number,
  accessToken: string,
): Promise<void> {
  return apiRequest<void>(`/api/comments/${commentId}`, {
    method: "DELETE",
    accessToken,
  });
}

export async function uploadCommentImage(
  file: File,
  accessToken: string,
): Promise<string> {
  const formData = new FormData();
  formData.append("file", file);
  const result = await apiRequest<{ url: string }>("/api/comments/images", {
    method: "POST",
    accessToken,
    formData,
  });
  return result.url;
}

export function fetchMyContentReviews(
  accessToken: string,
  page: number,
  size: number,
): Promise<OffsetPage<MyReview>> {
  return apiRequest<OffsetPage<MyReview>>("/me/reviews", {
    accessToken,
    query: { page, size },
  });
}
