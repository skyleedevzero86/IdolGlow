import { type FormEvent, useEffect, useState } from "react";
import { apiErrorMessage } from "../../../shared/data/apiClient";
import { uploadCommentImage } from "../../../shared/data/contentCommentApi";
import {
  GLOW_COMMUNITY_TAGS,
  GLOW_COMMUNITY_TAG_LABELS,
  type GlowCommunityPost,
  type GlowCommunityTag,
  createGlowCommunityPost,
  isGlowCommunityTag,
  updateGlowCommunityPost,
} from "../../../shared/data/glowCommunityApi";
import { MarkdownEditorField } from "../../components/MarkdownEditorField/MarkdownEditorField";
import { SafeMarkdown } from "../../components/SafeMarkdown/SafeMarkdown";
import styles from "./GlowCommunity.module.css";
import { useI18n } from "../../i18n/I18nProvider";
import type { MessageKey } from "../../i18n/messages";

const TITLE_MAX = 150;
const CONTENT_MAX = 20000;
const MAX_IMAGE_BYTES = 10 * 1024 * 1024;
const ALLOWED_IMAGE_TYPES = [
  "image/png",
  "image/jpeg",
  "image/gif",
  "image/webp",
];

type GlowCommunityEditorProps = {
  readonly accessToken: string;
  readonly post?: GlowCommunityPost | null;
  readonly defaultTag?: GlowCommunityTag;
  readonly onClose: () => void;
  readonly onSaved: (post: GlowCommunityPost, created: boolean) => void;
};

const TAG_KEYS: Readonly<Record<string, MessageKey>> = {
  talk: "community.tag.talk",
  question: "community.tag.question",
  travel: "community.tag.travel",
};

export function GlowCommunityEditor({
  accessToken,
  post,
  defaultTag = "talk",
  onClose,
  onSaved,
}: GlowCommunityEditorProps) {
  const { t } = useI18n();
  const editing = Boolean(post);
  const [tag, setTag] = useState<GlowCommunityTag>(
    post && isGlowCommunityTag(post.tag) ? post.tag : defaultTag,
  );
  const [title, setTitle] = useState(post?.title ?? "");
  const [content, setContent] = useState(post?.content ?? "");
  const [preview, setPreview] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    const closeOnEscape = (event: KeyboardEvent) => {
      if (event.key === "Escape") onClose();
    };
    window.addEventListener("keydown", closeOnEscape);
    const previousOverflow = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    return () => {
      window.removeEventListener("keydown", closeOnEscape);
      document.body.style.overflow = previousOverflow;
    };
  }, [onClose]);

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
      setError(apiErrorMessage(uploadError, t("upload.failed")));
      throw uploadError;
    }
  };

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const trimmedTitle = title.trim();
    const trimmedContent = content.trim();
    if (!trimmedTitle || !trimmedContent || submitting) return;
    if (trimmedContent.length > CONTENT_MAX) {
      setError(
        t("community.bodyTooLong", { max: CONTENT_MAX.toLocaleString() }),
      );
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      const input = { tag, title: trimmedTitle, content: trimmedContent };
      const saved = post
        ? await updateGlowCommunityPost(post.id, input, accessToken)
        : await createGlowCommunityPost(input, accessToken);
      onSaved(saved, !post);
    } catch (saveError) {
      setError(apiErrorMessage(saveError, t("community.saveFailed")));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className={styles.overlay} role="presentation" onMouseDown={onClose}>
      <form
        className={styles.editorDialog}
        // biome-ignore lint/a11y/useSemanticElements: custom overlay modal shared with existing GLOW popups
        role="dialog"
        aria-modal="true"
        aria-labelledby="community-editor-title"
        onMouseDown={(event) => event.stopPropagation()}
        onSubmit={(event) => void handleSubmit(event)}
      >
        <div className={styles.dialogHeader}>
          <h2 id="community-editor-title">{editing ? t("community.editTitle") : t("community.newTitle")}</h2>
          <button type="button" aria-label={t("common.close")} onClick={onClose}>
            ×
          </button>
        </div>
        <fieldset className={styles.editorTags}>
          <legend>{t("community.tag")}</legend>
          {GLOW_COMMUNITY_TAGS.map((option) => (
            <label
              key={option}
              className={tag === option ? styles.tagChipActive : styles.tagChip}
            >
              <input
                type="radio"
                name="community-tag"
                value={option}
                checked={tag === option}
                onChange={() => setTag(option)}
              />
              # {t(TAG_KEYS[option])}
            </label>
          ))}
        </fieldset>
        <label className={styles.editorField}>
          <span>{t("community.titleLabel")}</span>
          <input
            value={title}
            maxLength={TITLE_MAX}
            required
            placeholder={t("community.titlePlaceholder")}
            onChange={(event) => setTitle(event.target.value)}
          />
        </label>
        <div className={styles.editorField}>
          <div
            className={styles.editorTabs}
            role="tablist"
            aria-label={t("community.bodyMode")}
          >
            <button
              type="button"
              role="tab"
              aria-selected={!preview}
              className={!preview ? styles.editorTabActive : styles.editorTab}
              onClick={() => setPreview(false)}
            >
              {t("comment.compose")}
            </button>
            <button
              type="button"
              role="tab"
              aria-selected={preview}
              className={preview ? styles.editorTabActive : styles.editorTab}
              onClick={() => setPreview(true)}
            >
              {t("comment.preview")}
            </button>
            <span className={styles.editorCount}>
              {content.length.toLocaleString()} / {CONTENT_MAX.toLocaleString()}
            </span>
          </div>
          {preview ? (
            <div className={styles.editorPreview}>
              <SafeMarkdown
                markdown={content}
                emptyText={t("comment.previewEmpty")}
              />
            </div>
          ) : (
            <MarkdownEditorField
              label={t("community.bodyLabel")}
              value={content}
              onChange={setContent}
              placeholder={t("community.bodyPlaceholder")}
              minHeight={260}
              showPreview={false}
              onUploadImage={handleUpload}
            />
          )}
        </div>
        {error ? (
          <p className={styles.errorBox} role="alert">
            {error}
          </p>
        ) : null}
        <div className={styles.dialogActions}>
          <button
            type="button"
            className={styles.ghostButton}
            onClick={onClose}
          >
            {t("common.cancel")}
          </button>
          <button
            type="submit"
            className={styles.primaryButton}
            disabled={submitting || !title.trim() || !content.trim()}
          >
            {submitting ? t("common.saving") : editing ? t("comment.save") : t("community.publish")}
          </button>
        </div>
      </form>
    </div>
  );
}

export default GlowCommunityEditor;
