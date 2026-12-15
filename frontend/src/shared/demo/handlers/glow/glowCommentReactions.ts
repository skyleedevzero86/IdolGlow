import {
  type DemoRequest,
  type DemoRoute,
  demoError,
  demoForbidden,
  demoJson,
  demoNotFound,
  demoUnauthorized,
  offsetPage,
  queryNumber,
  readJsonBody,
} from "../../demoHttp";
import { readDemoState, updateDemoState } from "../../demoStore";
import { isWithdrawnAuthor } from "../adminOps/withdrawnAuthors";

type DemoReaction = "LIKE" | "DISLIKE";

type DemoReactionRow = {
  readonly commentId: number;
  readonly userId: number;
  readonly reaction: DemoReaction;
};

type DemoReportRow = {
  readonly commentId: number;
  readonly userId: number;
  readonly reason: string | null;
  readonly reportedAt: string;
};

export type DemoCommentRef = {
  readonly id: number;
  readonly targetType: string;
  readonly targetKey: string;
  readonly targetTitle: string;
  readonly targetPath: string | null;
  readonly contentMarkdown: string;
  readonly authorId: number;
  readonly authorName: string;
  readonly deleted: boolean;
};

export type DemoCommentExtras = {
  readonly likeCount: number;
  readonly dislikeCount: number;
  readonly myReaction: DemoReaction | "NONE";
  readonly blinded: boolean;
};

const REACTIONS = "glow-comment-reactions";
const REPORTS = "glow-comment-reports";
const BLINDED = "glow-comment-blinded";
const AUTO_BLIND_REPORT_COUNT = 3;
const REASON_MAX = 200;

const readReactions = (): DemoReactionRow[] =>
  readDemoState<DemoReactionRow[]>(REACTIONS, () => []);
const readReports = (): DemoReportRow[] =>
  readDemoState<DemoReportRow[]>(REPORTS, () => []);
const readBlinded = (): number[] => readDemoState<number[]>(BLINDED, () => []);

export const isCommentBlinded = (commentId: number): boolean =>
  readBlinded().includes(commentId);

export const setCommentBlinded = (commentId: number, blinded: boolean): void =>
  setBlinded(commentId, blinded);

const setBlinded = (commentId: number, blinded: boolean): void => {
  updateDemoState<number[]>(
    BLINDED,
    () => [],
    (ids) =>
      blinded
        ? [...ids.filter((id) => id !== commentId), commentId]
        : ids.filter((id) => id !== commentId),
  );
};

export function commentExtras(
  commentId: number,
  viewerId: number | null,
): DemoCommentExtras {
  const rows = readReactions().filter((row) => row.commentId === commentId);
  const mine =
    viewerId === null ? undefined : rows.find((row) => row.userId === viewerId);
  return {
    likeCount: rows.filter((row) => row.reaction === "LIKE").length,
    dislikeCount: rows.filter((row) => row.reaction === "DISLIKE").length,
    myReaction: mine?.reaction ?? "NONE",
    blinded: readBlinded().includes(commentId),
  };
}

const parseReaction = (raw: unknown): DemoReaction | "NONE" | null =>
  raw === "LIKE" || raw === "DISLIKE" || raw === "NONE" ? raw : null;

export function commentReactionRoutes(
  findComment: (commentId: number) => DemoCommentRef | undefined,
): readonly DemoRoute[] {
  const loadActive = (request: DemoRequest): DemoCommentRef | Response => {
    if (!request.account) return demoUnauthorized();
    const comment = findComment(Number(request.params.commentId));
    if (!comment || comment.deleted || isWithdrawnAuthor(comment.authorId))
      return demoError(
        404,
        "CONTENT_COMMENT_NOT_FOUND",
        "댓글을 찾을 수 없습니다.",
      );
    return comment;
  };

  const react = (request: DemoRequest): Response => {
    const comment = loadActive(request);
    if (comment instanceof Response) return comment;
    const userId = request.account?.id ?? 0;
    if (comment.authorId === userId)
      return demoError(
        400,
        "COMMENT_SELF_REACTION",
        "내 댓글은 평가할 수 없습니다.",
      );
    const reaction = parseReaction(
      readJsonBody<{ reaction: unknown }>(request).reaction,
    );
    if (!reaction)
      return demoError(
        400,
        "INVALID_INPUT",
        "평가는 LIKE, DISLIKE, NONE 중 하나여야 합니다.",
      );
    updateDemoState<DemoReactionRow[]>(
      REACTIONS,
      () => [],
      (rows) => {
        const others = rows.filter(
          (row) => !(row.commentId === comment.id && row.userId === userId),
        );
        return reaction === "NONE"
          ? others
          : [...others, { commentId: comment.id, userId, reaction }];
      },
    );
    const extras = commentExtras(comment.id, userId);
    return demoJson({
      commentId: comment.id,
      reaction: extras.myReaction,
      likeCount: extras.likeCount,
      dislikeCount: extras.dislikeCount,
    });
  };

  const report = (request: DemoRequest): Response => {
    const raw = readJsonBody<{ reason?: string | null }>(request).reason ?? "";
    const reason = raw.trim();
    if (Array.from(reason).length > REASON_MAX) {
      return demoError(
        400,
        "COMMENT_REPORT_REASON_TOO_LONG",
        "신고 사유는 200자 이하로 적어 주세요.",
      );
    }
    const comment = loadActive(request);
    if (comment instanceof Response) return comment;
    const userId = request.account?.id ?? 0;
    if (comment.authorId === userId)
      return demoError(
        400,
        "COMMENT_SELF_REPORT",
        "내 댓글은 신고할 수 없습니다.",
      );
    if (
      readReports().some(
        (row) => row.commentId === comment.id && row.userId === userId,
      )
    ) {
      return demoError(
        409,
        "COMMENT_ALREADY_REPORTED",
        "이미 신고한 댓글입니다.",
      );
    }
    const rows = updateDemoState<DemoReportRow[]>(
      REPORTS,
      () => [],
      (current) => [
        ...current,
        {
          commentId: comment.id,
          userId,
          reason: reason || null,
          reportedAt: new Date().toISOString(),
        },
      ],
    );
    const reportCount = rows.filter(
      (row) => row.commentId === comment.id,
    ).length;
    if (reportCount === AUTO_BLIND_REPORT_COUNT) setBlinded(comment.id, true);
    return demoJson({
      commentId: comment.id,
      reportCount,
      blinded: readBlinded().includes(comment.id),
    });
  };

  const adminList = (request: DemoRequest): Response => {
    if (!request.account) return demoUnauthorized();
    if (request.account.role !== "ADMIN") return demoForbidden();
    const reports = readReports();
    const ids = [...new Set(reports.map((row) => row.commentId))];
    const items = ids
      .map((id) => {
        const comment = findComment(id);
        if (!comment) return null;
        const own = reports
          .filter((row) => row.commentId === id)
          .sort((a, b) => b.reportedAt.localeCompare(a.reportedAt));
        return {
          commentId: id,
          targetType: comment.targetType,
          targetKey: comment.targetKey,
          targetTitle: comment.targetTitle,
          targetPath: comment.targetPath,
          authorId: comment.authorId,
          authorName: comment.authorName,
          contentMarkdown: comment.contentMarkdown,
          reportCount: own.length,
          blinded: readBlinded().includes(id),
          deleted: comment.deleted,
          lastReportedAt: own[0]?.reportedAt ?? "",
          reasons: own.flatMap((row) => (row.reason ? [row.reason] : [])),
        };
      })
      .filter((item) => item !== null)
      .sort(
        (a, b) =>
          b.lastReportedAt.localeCompare(a.lastReportedAt) ||
          b.commentId - a.commentId,
      );
    return demoJson(
      offsetPage(
        items,
        queryNumber(request, "page", 0),
        queryNumber(request, "size", 20),
      ),
    );
  };

  const moderate =
    (blinded: boolean) =>
    (request: DemoRequest): Response => {
      if (!request.account) return demoUnauthorized();
      if (request.account.role !== "ADMIN") return demoForbidden();
      const commentId = Number(request.params.commentId);
      if (!findComment(commentId)) return demoNotFound();
      setBlinded(commentId, blinded);
      const reportCount = readReports().filter(
        (row) => row.commentId === commentId,
      ).length;
      return demoJson({ commentId, blinded, reportCount });
    };

  return [
    { method: "PUT", path: "/api/comments/:commentId/reaction", handle: react },
    {
      method: "POST",
      path: "/api/comments/:commentId/reports",
      handle: report,
    },
    { method: "GET", path: "/api/admin/comments/reports", handle: adminList },
    {
      method: "POST",
      path: "/api/admin/comments/:commentId/blind",
      handle: moderate(true),
    },
    {
      method: "POST",
      path: "/api/admin/comments/:commentId/unblind",
      handle: moderate(false),
    },
  ];
}
