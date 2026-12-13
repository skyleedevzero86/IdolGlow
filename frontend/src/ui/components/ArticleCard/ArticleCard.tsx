import { memo, useEffect, useState } from 'react';
import { createPortal } from 'react-dom';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '../../../auth/AuthContext';
import { setContentLiked } from '../../../shared/data/contentLikeApi';
import type { ArticleViewModel, CategoryType } from "../../../domains/article/domain/article.types";
import styles from './ArticleCard.module.css';
import { useI18n } from '../../i18n/I18nProvider';
import type { TranslationLookup } from '../../../shared/data/contentTranslationApi';
import { TranslatedText } from '../Translated/Translated';

export interface ArticleCardLikeTarget {
  readonly type: string;
  readonly key: string;
  readonly liked: boolean;
}

interface ArticleCardProps {
  readonly article: ArticleViewModel;
  readonly linkTo?: string;
  readonly likeTarget?: ArticleCardLikeTarget;
  readonly translation?: TranslationLookup;
}

const getCategoryClass = (category: CategoryType): string => {
  const classMap: Record<CategoryType, string> = {
    exhibition: styles.categoryExhibition,
    performance: styles.categoryPerformance,
    exchange: styles.categoryExchange,
    archive: styles.categoryArchive,
    video: styles.categoryVideo,
    event: styles.categoryEvent,
  };
  return classMap[category];
};

const HeartIcon = () => (
  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
    <path d="M20.84 4.61a5.5 5.5 0 0 0-7.78 0L12 5.67l-1.06-1.06a5.5 5.5 0 0 0-7.78 7.78l1.06 1.06L12 21.23l7.78-7.78 1.06-1.06a5.5 5.5 0 0 0 0-7.78z" />
  </svg>
);

const ShareIcon = () => (
  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
    <circle cx="18" cy="5" r="3" />
    <circle cx="6" cy="12" r="3" />
    <circle cx="18" cy="19" r="3" />
    <line x1="8.59" y1="13.51" x2="15.42" y2="17.49" />
    <line x1="15.41" y1="6.51" x2="8.59" y2="10.49" />
  </svg>
);

const LinkIcon = () => (
  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
    <path d="M10 13a5 5 0 0 0 7.07.07l2-2a5 5 0 0 0-7.07-7.07l-1.15 1.15" />
    <path d="M14 11a5 5 0 0 0-7.07-.07l-2 2A5 5 0 0 0 12 20l1.15-1.15" />
  </svg>
);

export const ArticleCard = memo<ArticleCardProps>(({ article, linkTo, likeTarget, translation }) => {
  const { t } = useI18n();
  const navigate = useNavigate();
  const location = useLocation();
  const { accessToken, authReady, user } = useAuth();
  const [isLiked, setIsLiked] = useState(likeTarget?.liked ?? false);
  const [likeCount, setLikeCount] = useState(article.likeCount);
  const [likePending, setLikePending] = useState(false);
  const [shareOpen, setShareOpen] = useState(false);
  const [isCopied, setIsCopied] = useState(false);
  const articlePath = linkTo ?? `/articles/${article.id}`;
  const articleUrl = new URL(articlePath, window.location.origin).toString();
  const initialLiked = likeTarget?.liked ?? false;

  useEffect(() => {
    setIsLiked(initialLiked);
    setLikeCount(article.likeCount);
  }, [initialLiked, article.likeCount]);

  useEffect(() => {
    if (!shareOpen) return;
    const closeOnEscape = (event: KeyboardEvent) => {
      if (event.key === 'Escape') setShareOpen(false);
    };
    window.addEventListener('keydown', closeOnEscape);
    return () => window.removeEventListener('keydown', closeOnEscape);
  }, [shareOpen]);

  const openSharePopup = () => {
    setIsCopied(false);
    setShareOpen(true);
  };

  const copyArticleUrl = async () => {
    try {
      await navigator.clipboard.writeText(articleUrl);
      setIsCopied(true);
    } catch {
      setIsCopied(false);
    }
  };

  const toggleRemoteLike = async (target: ArticleCardLikeTarget, token: string) => {
    const nextLiked = !isLiked;
    const previous = { liked: isLiked, count: likeCount };
    setLikePending(true);
    setIsLiked(nextLiked);
    setLikeCount((count) => Math.max(0, count + (nextLiked ? 1 : -1)));
    try {
      const result = await setContentLiked(target.type, target.key, nextLiked, token);
      setIsLiked(result.liked);
      setLikeCount(result.likeCount);
    } catch {
      setIsLiked(previous.liked);
      setLikeCount(previous.count);
    } finally {
      setLikePending(false);
    }
  };

  const toggleLike = () => {
    if (!authReady) return;
    if (!user) {
      const redirect = encodeURIComponent(`${location.pathname}${location.search}${location.hash}`);
      navigate(`/?login=1&redirect=${redirect}`);
      return;
    }

    if (likeTarget) {
      if (likePending || !accessToken) return;
      void toggleRemoteLike(likeTarget, accessToken);
      return;
    }

    setIsLiked((liked) => {
      setLikeCount((count) => Math.max(0, count + (liked ? -1 : 1)));
      return !liked;
    });
  };

  return (
    <>
    <article className={styles.card}>
      <Link
        to={articlePath}
        className={styles.imageWrapper}
        tabIndex={-1}
        aria-hidden="true"
      >
        <img
          src={article.thumbnailUrl}
          alt=""
          className={styles.image}
          loading="lazy"
        />
      </Link>

      <div className={styles.content}>
        <div className={styles.meta}>
          <span
            className={`${styles.categoryBadge} ${getCategoryClass(article.categoryType)}`}
          >
            {article.categoryLabel}
          </span>

          <div className={styles.actions}>
            <button
              type="button"
              className={`${styles.actionButton} ${styles.likeButton} ${isLiked ? styles.liked : ''}`}
              aria-label={isLiked ? t("like.unlike") : t("like.like")}
              aria-pressed={isLiked}
              disabled={likePending}
              onClick={toggleLike}
            >
              <HeartIcon />
              <span className={styles.likeCount} aria-hidden="true">{likeCount}</span>
            </button>
            <button
              type="button"
              className={styles.actionButton}
              aria-label={t("share.title")}
              onClick={openSharePopup}
            >
              <ShareIcon />
            </button>
          </div>
        </div>

        <h3 className={styles.title}>
          <Link
            to={articlePath}
            className={styles.titleLink}
          >
            <TranslatedText translation={translation} field="title" original={article.title} />
          </Link>
        </h3>

        <p className={styles.volume}>{article.volumeLabel}</p>

        <div className={styles.tags} aria-label={t("common.tags")}>
          {article.tags.slice(0, 4).map(tag => (
            <span key={tag} className={styles.tag}>
              {tag}
            </span>
          ))}
        </div>
      </div>
    </article>
    {shareOpen ? createPortal(
      <div className={styles.shareOverlay} role="presentation" onMouseDown={() => setShareOpen(false)}>
        <section
          className={styles.sharePopup}
          role="dialog"
          aria-modal="true"
          aria-labelledby={`article-share-title-${article.id}`}
          onMouseDown={(event) => event.stopPropagation()}
        >
          <div className={styles.sharePopupHeader}>
            <h2 id={`article-share-title-${article.id}`}>{t("share.title")}</h2>
            <button type="button" aria-label={t("share.close")} onClick={() => setShareOpen(false)}>×</button>
          </div>
          <p className={styles.shareArticleTitle}>{article.title}</p>
          <div className={styles.shareUrlRow}>
            <input aria-label={t("share.url")} value={articleUrl} readOnly onFocus={(event) => event.currentTarget.select()} />
            <button type="button" aria-label={t("share.copy")} onClick={() => void copyArticleUrl()}>
              <LinkIcon />
            </button>
          </div>
          <p className={styles.copyStatus} role="status">{isCopied ? t("share.copied") : ''}</p>
        </section>
      </div>,
      document.body,
    ) : null}
    </>
  );
});

ArticleCard.displayName = 'ArticleCard';

export default ArticleCard;
