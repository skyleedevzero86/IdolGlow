import { useEffect, useMemo, useState } from "react";
import { useAuth } from "../../../auth/AuthContext";
import { ApiError, apiErrorMessage } from "../../../shared/data/apiClient";
import {
  type GlowCommunityPost,
  deleteGlowCommunityPost,
  fetchGlowCommunityPost,
  glowCommunityPostPath,
  glowCommunityTagLabel,
  reportGlowCommunityPost,
  toggleGlowCommunityLike,
} from "../../../shared/data/glowCommunityApi";
import { firstMarkdownImage } from "../../../shared/data/recentViewsStore";
import { formatIdolGlowDateTime } from "../../../shared/format/idolGlowDateTime";
import { ContentComments } from "../../components/ContentComments/ContentComments";
import { SafeMarkdown } from "../../components/SafeMarkdown/SafeMarkdown";
import { useRecordContentView } from "../../hooks/useContentView";
import styles from "./GlowCommunity.module.css";
import { GlowCommunityEditor } from "./GlowCommunityEditor";
import { GlowCommunityLoginPrompt } from "./GlowCommunityLoginPrompt";
import { CommentIcon, ThumbIcon } from "./GlowCommunityIcons";
import { useI18n } from "../../i18n/I18nProvider";
import type { MessageKey } from "../../i18n/messages";
import { pickTranslated, useContentTranslations } from "../../i18n/useContentTranslations";
import { TranslatedText, TranslationStatusBar, useShowOriginal } from "../../components/Translated/Translated";

type GlowCommunityPostDetailProps = {
  readonly postId: number;
  readonly onBack: () => void;
  readonly onDeleted: () => void;
};

const TAG_KEYS: Readonly<Record<string, MessageKey>> = {
  talk: "community.tag.talk",
  question: "community.tag.question",
  travel: "community.tag.travel",
};

export function GlowCommunityPostDetail({
  postId,
  onBack,
  onDeleted,
}: GlowCommunityPostDetailProps) {
  const { accessToken, authReady, user } = useAuth();
  const { t } = useI18n();
  const [post, setPost] = useState<GlowCommunityPost | null>(null);
  const [showOriginal, toggleOriginal] = useShowOriginal();
  const translation = useContentTranslations("GLOW_COMMUNITY_POST", post ? [post.id] : [])(post?.id);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [editing, setEditing] = useState(false);
  const [loginMessage, setLoginMessage] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (!authReady) return;
    let cancelled = false;
    setLoading(true);
    setError(null);
    fetchGlowCommunityPost(postId, accessToken)
      .then((response) => {
        if (!cancelled) setPost(response);
      })
      .catch((loadError: unknown) => {
        if (cancelled) return;
        setPost(null);
        if (loadError instanceof ApiError && loadError.status === 404) {
          setError(
            t("community.notFound"),
          );
          return;
        }
        setError(apiErrorMessage(loadError, t("community.loadFailed")));
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [accessToken, authReady, postId]);

  useEffect(() => {
    if (!notice) return;
    const timer = window.setTimeout(() => setNotice(null), 2400);
    return () => window.clearTimeout(timer);
  }, [notice]);

  const path = glowCommunityPostPath(postId);
  const viewEntry = useMemo(
    () =>
      post && !post.blinded
        ? {
            contentType: "GLOW_COMMUNITY_POST" as const,
            contentKey: String(post.id),
            title: post.title,
            path,
            imageUrl: firstMarkdownImage(post.content),
          }
        : null,
    [path, post],
  );
  useRecordContentView(viewEntry);

  const loggedIn = Boolean(user && accessToken);

  const handleLike = async () => {
    if (!post) return;
    if (!loggedIn || !accessToken) {
      setLoginMessage(t("like.loginRequired"));
      return;
    }
    try {
      const result = await toggleGlowCommunityLike(post.id, accessToken);
      setPost({
        ...post,
        liked: result.liked,
        likedByMe: result.liked,
        likeCount: result.likeCount,
      });
    } catch (likeError) {
      setNotice(apiErrorMessage(likeError, t("community.likeFailed")));
    }
  };

  const handleReport = async () => {
    if (!post) return;
    if (!loggedIn || !accessToken) {
      setLoginMessage(t("community.loginToReport"));
      return;
    }
    if (
      !window.confirm(
        t("community.confirmReport"),
      )
    ) {
      return;
    }
    setBusy(true);
    try {
      await reportGlowCommunityPost(post.id, accessToken);
      setNotice(t("community.reported"));
    } catch (reportError) {
      setNotice(apiErrorMessage(reportError, t("community.reportFailed")));
    } finally {
      setBusy(false);
    }
  };

  const handleDelete = async () => {
    if (!post || !accessToken) return;
    if (
      !window.confirm(t("community.confirmDelete"))
    )
      return;
    setBusy(true);
    try {
      await deleteGlowCommunityPost(post.id, accessToken);
      onDeleted();
    } catch (deleteError) {
      setNotice(apiErrorMessage(deleteError, t("community.deleteFailed")));
      setBusy(false);
    }
  };

  const edited =
    Boolean(post?.updatedAt && post?.createdAt) &&
    post?.updatedAt !== post?.createdAt;

  return (
    <div className={styles.detail}>
      <div className={styles.detailTopBar}>
        <button type="button" className={styles.backButton} onClick={onBack}>
          {t("community.backToList")}
        </button>
      </div>

      {loading ? (
        <p className={styles.status}>{t("community.loading")}</p>
      ) : null}
      {error ? (
        <p className={styles.errorBox} role="alert">
          {error}
        </p>
      ) : null}

      {post ? (
        <>
          <article className={styles.detailCard}>
            {post.blinded ? (
              <div className={styles.blindedBanner} role="note">
                <strong>{t("community.blindedTitle")}</strong>
                <span>
                  {post.blindReason
                    ? t("community.blindReason", { reason: post.blindReason })
                    : t("community.blindedBody")}
                </span>
              </div>
            ) : null}
            <header className={styles.detailHead}>
              <span className={styles.tagBadge}>
                {TAG_KEYS[post.tag] ? t(TAG_KEYS[post.tag]) : glowCommunityTagLabel(post)}
              </span>
              <TranslatedText as="h1" className={styles.detailTitle} translation={translation} field="title" original={post.title} showOriginal={showOriginal} />
              <p className={styles.postMeta}>
                <span>{post.authorName}</span>
                <time dateTime={post.createdAt ?? undefined}>
                  {formatIdolGlowDateTime(post.createdAt)}
                </time>
                {edited ? <em>{t("comment.edited")}</em> : null}
              </p>
            </header>
            <TranslationStatusBar translation={translation} showOriginal={showOriginal} onToggleOriginal={toggleOriginal} />
            <div lang={pickTranslated(translation, "content", post.content, showOriginal).lang}>
              <SafeMarkdown
                markdown={pickTranslated(translation, "content", post.content, showOriginal).text}
                className={styles.detailBody}
              />
            </div>
            <footer className={styles.detailFooter}>
              <div className={styles.counts}>
                <button
                  type="button"
                  className={
                    post.liked || post.likedByMe
                      ? styles.likedButton
                      : undefined
                  }
                  aria-pressed={post.liked || post.likedByMe}
                  aria-label={t("community.likes", { count: post.likeCount })}
                  onClick={() => void handleLike()}
                >
                  <ThumbIcon />
                  {post.likeCount}
                </button>
                <span aria-label={t("community.comments", { count: post.commentCount })}>
                  <CommentIcon />
                  {post.commentCount}
                </span>
              </div>
              <div className={styles.detailActions}>
                {post.mine ? (
                  <>
                    <button
                      type="button"
                      disabled={busy}
                      onClick={() => setEditing(true)}
                    >
                      {t("comment.save")}
                    </button>
                    <button
                      type="button"
                      className={styles.dangerText}
                      disabled={busy}
                      onClick={() => void handleDelete()}
                    >
                      {t("comment.delete")}
                    </button>
                  </>
                ) : (
                  <button
                    type="button"
                    className={styles.dangerText}
                    disabled={busy}
                    onClick={() => void handleReport()}
                  >
                    {t("community.reportShort")}
                  </button>
                )}
              </div>
            </footer>
          </article>

          <ContentComments
            targetType="GLOW_COMMUNITY_POST"
            targetKey={String(post.id)}
            targetTitle={post.title}
            targetPath={path}
          />
        </>
      ) : null}

      {notice ? (
        <p className={styles.toast} aria-live="polite">
          {notice}
        </p>
      ) : null}

      {editing && post && accessToken ? (
        <GlowCommunityEditor
          accessToken={accessToken}
          post={post}
          onClose={() => setEditing(false)}
          onSaved={(saved) => {
            setPost(saved);
            setEditing(false);
            setNotice(t("community.updated"));
          }}
        />
      ) : null}

      {loginMessage ? (
        <GlowCommunityLoginPrompt
          message={loginMessage}
          onClose={() => setLoginMessage(null)}
        />
      ) : null}
    </div>
  );
}

export default GlowCommunityPostDetail;
