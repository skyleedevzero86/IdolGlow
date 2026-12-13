import { apiRequest } from "./apiClient";

export type ContentLikeTargetType =
  | "ARTICLE"
  | "EVENT_INFO"
  | "PRODUCT_REVIEW"
  | "CONTENT_COMMENT"
  | "GLOW_COMMUNITY_POST";

export type ContentLikeResult = {
  readonly liked: boolean;
  readonly likeCount: number;
};

export type MyLikedItem = {
  readonly targetType: ContentLikeTargetType;
  readonly targetKey: string;
  readonly title: string;
  readonly path: string;
  readonly imageUrl: string | null;
};

export function fetchMyLikes(
  accessToken: string,
): Promise<readonly MyLikedItem[]> {
  return apiRequest<readonly MyLikedItem[]>("/api/likes/me", { accessToken });
}

const likePath =(targetType: string, targetKey: string): string =>
  `/api/likes/${encodeURIComponent(targetType)}/${targetKey
    .split("/")
    .map((part) => encodeURIComponent(part))
    .join("/")}`;

export function setContentLiked(
  targetType: string,
  targetKey: string,
  liked: boolean,
  accessToken: string,
): Promise<ContentLikeResult> {
  return apiRequest<ContentLikeResult>(likePath(targetType, targetKey), {
    method: liked ? "POST" : "DELETE",
    accessToken,
  });
}
