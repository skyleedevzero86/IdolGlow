import { demoError } from "../../demoHttp";
import {
  isCommentBlinded,
  setCommentBlinded,
} from "../glow/glowCommentReactions";
import { isActiveDemoComment } from "../glow/glowComments";
import {
  readCommunityPosts,
  updateCommunityPostBlind,
} from "../glow/glowCommunity";

type ModerationSnapshot = {
  readonly blinded: boolean;
  readonly blindReason: string | null;
  readonly blindedAt: string | null;
};

const COMMENT_TYPE = "CONTENT_COMMENT_MODERATION";
const POST_TYPE = "GLOW_POST_MODERATION";
const ADMIN_BLIND_REASON = "관리자 블라인드";

export const isModerationType = (type: string): boolean =>
  type === COMMENT_TYPE || type === POST_TYPE;

function currentSnapshot(
  type: string,
  target: string,
): ModerationSnapshot | null {
  const id = Number(target);
  if (type === COMMENT_TYPE) {
    return isActiveDemoComment(id)
      ? { blinded: isCommentBlinded(id), blindReason: null, blindedAt: null }
      : null;
  }
  const post = readCommunityPosts().find((item) => item.id === id);
  return post
    ? {
        blinded: post.blinded,
        blindReason: post.blindReason,
        blindedAt: post.blindedAt,
      }
    : null;
}

function writeSnapshot(
  type: string,
  target: string,
  next: ModerationSnapshot,
): void {
  const id = Number(target);
  if (type === COMMENT_TYPE) {
    setCommentBlinded(id, next.blinded);
    return;
  }
  updateCommunityPostBlind(id, next);
}

function blindedAfter(payload: string): boolean {
  const order = JSON.parse(payload) as { readonly action?: string };
  return order.action === "BLIND";
}

function appliedSnapshot(type: string, blinded: boolean): ModerationSnapshot {
  if (!blinded) return { blinded: false, blindReason: null, blindedAt: null };
  return {
    blinded: true,
    blindReason: type === POST_TYPE ? ADMIN_BLIND_REASON : null,
    blindedAt: new Date().toISOString(),
  };
}

export function applyModeration(
  type: string,
  target: string,
  payload: string,
): string | Response {
  const before = currentSnapshot(type, target);
  if (!before) {
    return demoError(
      404,
      "MODERATION_TARGET_NOT_FOUND",
      "처리할 콘텐츠를 찾을 수 없습니다.",
    );
  }
  const blinded = blindedAfter(payload);
  if (before.blinded === blinded) {
    return demoError(
      409,
      "MODERATION_ALREADY_IN_STATE",
      "콘텐츠가 이미 요청한 가림 상태입니다.",
    );
  }
  writeSnapshot(type, target, appliedSnapshot(type, blinded));
  return JSON.stringify(before);
}

export function revertModeration(
  type: string,
  target: string,
  beforeSnapshot: string,
): Response | null {
  const current = currentSnapshot(type, target);
  const before = JSON.parse(beforeSnapshot) as ModerationSnapshot;
  if (!current || current.blinded === before.blinded) {
    return demoError(
      409,
      "MODERATION_REVERT_CONFLICT",
      "적용 뒤 콘텐츠 상태가 바뀌어 되돌릴 수 없습니다.",
    );
  }
  writeSnapshot(type, target, before);
  return null;
}
