import type { DemoAccount } from "../../demoAccounts";
import {
  type DemoRequest,
  type DemoRoute,
  demoJson,
  demoUnauthorized,
} from "../../demoHttp";
import { readDemoState, writeDemoState } from "../../demoStore";

type DemoLikeEntry = {
  readonly likedBy: readonly number[];
};

type DemoLikeState = Readonly<Record<string, DemoLikeEntry>>;

export type DemoLikeSnapshot = {
  readonly liked: boolean;
  readonly likeCount: number;
};

const STATE_NAME = "glow-likes";

const baseCountFor = (targetKey: string): number =>
  [...targetKey].reduce((sum, char) => sum + char.charCodeAt(0), 0) % 30;

const DEMO_LIKER_IDS: readonly number[] = [101, 1];

const seedLikes = (): DemoLikeState => ({
  "GLOW_COMMUNITY_POST:1": { likedBy: DEMO_LIKER_IDS },
  "GLOW_COMMUNITY_POST:2": { likedBy: DEMO_LIKER_IDS },
  "GLOW_COMMUNITY_POST:4": { likedBy: DEMO_LIKER_IDS },
  "GLOW_COMMUNITY_POST:6": { likedBy: DEMO_LIKER_IDS },
  "PRODUCT_REVIEW:review-1": { likedBy: DEMO_LIKER_IDS },
  "PRODUCT_REVIEW:review-2": { likedBy: DEMO_LIKER_IDS },
  "PRODUCT_REVIEW:review-3": { likedBy: DEMO_LIKER_IDS },
});

const readLikes = (): DemoLikeState =>
  readDemoState<DemoLikeState>(STATE_NAME, seedLikes);

const likeId = (targetType: string, targetKey: string): string =>
  `${targetType}:${targetKey}`;

export function likeSnapshot(
  targetType: string,
  targetKey: string,
  account: DemoAccount | null,
): DemoLikeSnapshot {
  const baseCount = baseCountFor(targetKey);
  const entry = readLikes()[likeId(targetType, targetKey)];
  const likedBy = entry?.likedBy ?? [];
  return {
    liked: account ? likedBy.includes(account.id) : false,
    likeCount: baseCount + likedBy.length,
  };
}

export function setLike(
  targetType: string,
  targetKey: string,
  account: DemoAccount,
  liked: boolean,
): DemoLikeSnapshot {
  const baseCount = baseCountFor(targetKey);
  const state = readLikes();
  const id = likeId(targetType, targetKey);
  const others = (state[id]?.likedBy ?? []).filter(
    (userId) => userId !== account.id,
  );
  const likedBy = liked ? [...others, account.id] : others;
  writeDemoState<DemoLikeState>(STATE_NAME, { ...state, [id]: { likedBy } });
  return { liked, likeCount: baseCount + likedBy.length };
}

const handleLike = (request: DemoRequest, liked: boolean): Response => {
  if (!request.account) return demoUnauthorized();
  const targetKey = (request.params.rest ?? "")
    .split("/")
    .map((part) => decodeURIComponent(part))
    .join("/");
  const targetType = request.params.targetType;
  return demoJson(setLike(targetType, targetKey, request.account, liked));
};

export const glowLikeRoutes: readonly DemoRoute[] = [
  {
    method: "POST",
    path: "/api/likes/:targetType/**",
    handle: (request) => handleLike(request, true),
  },
  {
    method: "DELETE",
    path: "/api/likes/:targetType/**",
    handle: (request) => handleLike(request, false),
  },
];
