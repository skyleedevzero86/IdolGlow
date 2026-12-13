import { type FormEvent, useState } from "react";
import { uploadCommentImage } from "../../../shared/data/contentCommentApi";
import { MarkdownEditorField } from "../MarkdownEditorField/MarkdownEditorField";
import { SafeMarkdown } from "../SafeMarkdown/SafeMarkdown";
import styles from "./ContentComments.module.css";
import { useI18n } from "../../i18n/I18nProvider";

const MAX_LENGTH = 5000;
const MAX_IMAGE_BYTES = 10 * 1024 * 1024;
const ALLOWED_IMAGE_TYPES = [
  "image/png",
  "image/jpeg",
  "image/gif",
  "image/webp",
];

type CommentComposerProps = {
  readonly accessToken: string;
  readonly initialValue?: string;
  readonly label: string;
  readonly placeholder?: string;
  readonly submitLabel: string;
  readonly minHeight?: number;
  readonly onSubmit: (markdown: string) => Promise<void>;
  readonly onCancel?: () => void;
};

export function CommentComposer({
  accessToken,
  initialValue = "",
  label,
  placeholder,
  submitLabel,
  minHeight = 110,
  onSubmit,
  onCancel,
}: CommentComposerProps) {
  const { t } = useI18n();
  const [value, setValue] = useState(initialValue);
  const [preview, setPreview] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const handleUpload = async (file: File): Promise<string> => {
    setError(null);
    if (!ALLOWED_IMAGE_TYPES.includes(file.type)) {
      const message = t("upload.imageType");
      setError(message);
      throw new Error(message);
    }
    if (file.size > MAX_IMAGE_BYTES) {
      const message = t("upload.imageSize");
      setError(message);
      throw new Error(message);
    }
    try {
      return await uploadCommentImage(file, accessToken);
    } catch (uploadError) {
      const message =
        uploadError instanceof Error
          ? uploadError.message
          : t("upload.failed");
      setError(message);
      throw uploadError;
    }
  };

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const trimmed = value.trim();
    if (!trimmed || submitting) return;
    if (trimmed.length > MAX_LENGTH) {
      setError(t("comment.tooLong", { max: MAX_LENGTH.toLocaleString() }));
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      await onSubmit(trimmed);
      setValue("");
      setPreview(false);
    } catch (submitError) {
      setError(
        submitError instanceof Error
          ? submitError.message
          : t("comment.saveFailed"),
      );
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <form
      className={styles.composer}
      onSubmit={(event) => void handleSubmit(event)}
    >
      <div
        className={styles.composerTabs}
        role="tablist"
        aria-label={t("comment.writeMode", { label })}
      >
        <button
          type="button"
          role="tab"
          aria-selected={!preview}
          className={!preview ? styles.composerTabActive : styles.composerTab}
          onClick={() => setPreview(false)}
        >
          {t("comment.compose")}
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={preview}
          className={preview ? styles.composerTabActive : styles.composerTab}
          onClick={() => setPreview(true)}
        >
          {t("comment.preview")}
        </button>
        <span className={styles.composerCount}>
          {value.length.toLocaleString()} / {MAX_LENGTH.toLocaleString()}
        </span>
      </div>
      {preview ? (
        <div className={styles.composerPreview} style={{ minHeight }}>
          <SafeMarkdown
            markdown={value}
            compact
            emptyText={t("comment.previewEmpty")}
          />
        </div>
      ) : (
        <MarkdownEditorField
          label={label}
          value={value}
          onChange={setValue}
          placeholder={placeholder}
          minHeight={minHeight}
          showPreview={false}
          onUploadImage={handleUpload}
        />
      )}
      {error ? (
        <p className={styles.formError} role="alert">
          {error}
        </p>
      ) : null}
      <div className={styles.composerActions}>
        {onCancel ? (
          <button
            type="button"
            className={styles.ghostButton}
            onClick={onCancel}
          >
            {t("common.cancel")}
          </button>
        ) : null}
        <button
          type="submit"
          className={styles.primaryButton}
          disabled={submitting || !value.trim()}
        >
          {submitting ? t("common.saving") : submitLabel}
        </button>
      </div>
    </form>
  );
}

export default CommentComposer;
