import { useState } from "react";
import { COMMENT_REPORT_REASON_MAX } from "../../../shared/data/contentCommentApi";
import { useI18n } from "../../i18n/I18nProvider";
import styles from "./CommentReactions.module.css";

type CommentReportDialogProps = {
  readonly authorName: string;
  readonly submitting: boolean;
  readonly error: string | null;
  readonly onSubmit: (reason: string) => void;
  readonly onCancel: () => void;
};

const codePointLength = (value: string): number =>
  Array.from(value.trim()).length;

export function CommentReportDialog({
  authorName,
  submitting,
  error,
  onSubmit,
  onCancel,
}: CommentReportDialogProps) {
  const { t } = useI18n();
  const [reason, setReason] = useState("");
  const length = codePointLength(reason);
  const tooLong = length > COMMENT_REPORT_REASON_MAX;

  return (
    <div className={styles.backdrop} role="presentation" onClick={onCancel}>
      <div
        className={styles.dialog}
        role="dialog"
        aria-modal="true"
        aria-labelledby="comment-report-title"
        onClick={(event) => event.stopPropagation()}
      >
        <h3 id="comment-report-title" className={styles.dialogTitle}>
          {t("comment.reportTitle", { name: authorName })}
        </h3>
        <p className={styles.dialogHint}>{t("comment.reportHint")}</p>
        <textarea
          className={styles.reason}
          value={reason}
          rows={4}
          placeholder={t("comment.reportPlaceholder")}
          aria-label={t("comment.reportReason")}
          aria-invalid={tooLong}
          onChange={(event) => setReason(event.target.value)}
        />
        <p className={tooLong ? styles.overLimit : styles.remaining}>
          {t("comment.reportRemaining", {
            count: COMMENT_REPORT_REASON_MAX - length,
          })}
        </p>
        {error ? (
          <p className={styles.dialogError} role="alert">
            {error}
          </p>
        ) : null}
        <div className={styles.dialogActions}>
          <button type="button" className={styles.cancel} onClick={onCancel}>
            {t("comment.reportCancel")}
          </button>
          <button
            type="button"
            className={styles.submit}
            disabled={submitting || tooLong}
            onClick={() => onSubmit(reason)}
          >
            {t("comment.reportSubmit")}
          </button>
        </div>
      </div>
    </div>
  );
}
