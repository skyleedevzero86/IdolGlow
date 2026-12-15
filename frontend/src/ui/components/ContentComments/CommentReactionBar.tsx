import type {
  CommentReaction,
  ContentComment,
} from "../../../shared/data/contentCommentApi";
import { useI18n } from "../../i18n/I18nProvider";
import styles from "./CommentReactions.module.css";

type CommentReactionBarProps = {
  readonly comment: ContentComment;
  readonly busy: boolean;
  readonly onReact: (
    comment: ContentComment,
    reaction: CommentReaction,
  ) => void;
  readonly onReport: (comment: ContentComment) => void;
};

const nextReaction = (
  current: CommentReaction,
  pressed: CommentReaction,
): CommentReaction => (current === pressed ? "NONE" : pressed);

export function CommentReactionBar({
  comment,
  busy,
  onReact,
  onReport,
}: CommentReactionBarProps) {
  const { t, formatNumber } = useI18n();
  if (comment.mine) {
    return (
      <span className={styles.bar}>
        <span className={styles.count} title={t("comment.likeCount")}>
          👍 {formatNumber(comment.likeCount)}
        </span>
        <span className={styles.count} title={t("comment.dislikeCount")}>
          👎 {formatNumber(comment.dislikeCount)}
        </span>
      </span>
    );
  }
  return (
    <span className={styles.bar}>
      <button
        type="button"
        className={
          comment.myReaction === "LIKE" ? styles.active : styles.reaction
        }
        aria-pressed={comment.myReaction === "LIKE"}
        aria-label={t("comment.like")}
        disabled={busy}
        onClick={() =>
          onReact(comment, nextReaction(comment.myReaction, "LIKE"))
        }
      >
        👍 {formatNumber(comment.likeCount)}
      </button>
      <button
        type="button"
        className={
          comment.myReaction === "DISLIKE" ? styles.active : styles.reaction
        }
        aria-pressed={comment.myReaction === "DISLIKE"}
        aria-label={t("comment.dislike")}
        disabled={busy}
        onClick={() =>
          onReact(comment, nextReaction(comment.myReaction, "DISLIKE"))
        }
      >
        👎 {formatNumber(comment.dislikeCount)}
      </button>
      <button
        type="button"
        className={styles.report}
        disabled={busy}
        onClick={() => onReport(comment)}
      >
        {t("comment.report")}
      </button>
    </span>
  );
}
