import { useMemo } from 'react';
import { useParams, Link } from 'react-router-dom';
import { ContentComments } from '../../components/ContentComments/ContentComments';
import { useRecordContentView } from '../../hooks/useContentView';
import { useArticleDetail, useAdjacentArticles } from '../../hooks/useArticles';
import { LoadingSpinner } from '../../components/LoadingSpinner/LoadingSpinner';
import styles from './ArticleDetailPage.module.css';
import { useI18n } from '../../i18n/I18nProvider';

export const ArticleDetailPage = () => {
  const { id } = useParams<{ id: string }>();
  const { t } = useI18n();

  const { data: article, loading, error } = useArticleDetail(id || '');

  const { data: adjacent } = useAdjacentArticles(id || '');

  const articleViewEntry = useMemo(
    () =>
      article
        ? {
            contentType: 'ARTICLE' as const,
            contentKey: String(article.id),
            title: article.title,
            path: `/articles/${article.id}`,
            imageUrl: article.thumbnailUrl || null,
          }
        : null,
    [article],
  );
  useRecordContentView(articleViewEntry);

  if (loading) {
    return (
      <main className={styles.main} id="main-content">
        <LoadingSpinner text={t("article.loading")} />
      </main>
    );
  }

  if (error || !article) {
    return (
      <main className={styles.main} id="main-content">
        <div className={styles.errorContainer}>
          <h1 className={styles.errorTitle}>{t("article.notFoundTitle")}</h1>
          <p className={styles.errorText}>
            {t("article.notFoundBody")}
          </p>
          <Link to="/articles" className={styles.backButton}>
            {t("article.backToList")}
          </Link>
        </div>
      </main>
    );
  }

  return (
    <main className={styles.main} id="main-content">
      <header className={styles.hero}>
        <img
          src={article.thumbnailUrl}
          alt=""
          className={styles.heroImage}
        />
        <div className={styles.heroOverlay} aria-hidden="true" />

        <div className={styles.heroContent}>
          <span className={styles.categoryBadge}>{article.categoryLabel}</span>
          <h1 className={styles.heroTitle}>{article.title}</h1>

          <div className={styles.heroMeta}>
            <span className={styles.metaItem}>{article.volumeLabel}</span>
            <span className={styles.metaItem}>{article.publishDateFormatted}</span>
            <span className={styles.metaItem}>{t('article.author', { name: article.authorName })}</span>
          </div>
        </div>
      </header>

      <article className={styles.container}>
        <div
          className={styles.content}
          // biome-ignore lint/security/noDangerouslySetInnerHtml: Content is from trusted mock data
          dangerouslySetInnerHTML={{ __html: article.content }}
        />

        <div className={styles.tags} aria-label={t("article.relatedTags")}>
          {article.tags.map(tag => (
            <span key={tag} className={styles.tag}>
              {tag}
            </span>
          ))}
        </div>

        <nav className={styles.navigation} aria-label={t("article.prevNext")}>
          {adjacent?.prev ? (
            <Link to={`/articles/${adjacent.prev.id}`} className={styles.navItem}>
              <span className={styles.navLabel}>{t("article.prev")}</span>
              <span className={styles.navTitle}>{adjacent.prev.title}</span>
            </Link>
          ) : (
            <div className={`${styles.navItem} ${styles.navEmpty}`}>
              <span className={styles.navLabel}>{t("article.prev")}</span>
              <span className={styles.navTitle}>{t("article.none")}</span>
            </div>
          )}

          {adjacent?.next ? (
            <Link to={`/articles/${adjacent.next.id}`} className={`${styles.navItem} ${styles.navItemNext}`}>
              <span className={styles.navLabel}>{t("article.next")}</span>
              <span className={styles.navTitle}>{adjacent.next.title}</span>
            </Link>
          ) : (
            <div className={`${styles.navItem} ${styles.navItemNext} ${styles.navEmpty}`}>
              <span className={styles.navLabel}>{t("article.next")}</span>
              <span className={styles.navTitle}>{t("article.none")}</span>
            </div>
          )}
        </nav>

        <ContentComments
          targetType="ARTICLE"
          targetKey={String(article.id)}
          targetTitle={article.title}
          targetPath={`/articles/${article.id}`}
        />
      </article>
    </main>
  );
};

export default ArticleDetailPage;
