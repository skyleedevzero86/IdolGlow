import { useState, useCallback, useMemo } from 'react';
import { useSearchParams } from 'react-router-dom';
import type { SortOption } from "../../../domains/article/domain/article.types";
import { useInfiniteArticles } from '../../hooks/useArticles';
import { useInfiniteScroll } from '../../hooks/useInfiniteScroll';
import { ArticleCard } from '../../components/ArticleCard/ArticleCard';
import { SortFilter } from '../../components/SortFilter/SortFilter';
import { LoadingSpinner } from '../../components/LoadingSpinner/LoadingSpinner';
import styles from './ArticleListPage.module.css';
import { useI18n } from '../../i18n/I18nProvider';

type ArticleListPageProps = {
  readonly embed?: boolean;
};

export const ArticleListPage = ({ embed = false }: ArticleListPageProps) => {
  const [searchParams] = useSearchParams();
  const { t } = useI18n();
  const searchQuery = (searchParams.get('q') ?? '').trim();

  const [sortBy, setSortBy] = useState<SortOption>('latest');

  const { articles, loading, hasMore, error, loadMore } = useInfiniteArticles(sortBy, 6);

  const displayedArticles = useMemo(() => {
    if (!searchQuery) return articles;
    const lower = searchQuery.toLowerCase();
    return articles.filter(
      article =>
        article.title.toLowerCase().includes(lower) ||
        article.categoryLabel.toLowerCase().includes(lower) ||
        article.tags.some(tag => tag.toLowerCase().includes(lower))
    );
  }, [articles, searchQuery]);

  const listTitle = searchQuery
    ? t('article.searchCount', { query: searchQuery, count: displayedArticles.length })
    : t('article.totalCount', { count: articles.length });

  const { observerRef } = useInfiniteScroll(loadMore, {
    threshold: 0.1,
    rootMargin: '200px',
  });

  const handleSortChange = useCallback((newSort: SortOption) => {
    setSortBy(newSort);
    window.scrollTo({ top: 0, behavior: 'smooth' });
  }, []);

  const content = (
    <>
      <div className={styles.container}>
        <header className={styles.header}>
          <h1 className={styles.title}>{t("article.title")}</h1>
          <p className={styles.description}>
            {t('article.description')}
          </p>
        </header>

        <SortFilter
          currentSort={sortBy}
          onSortChange={handleSortChange}
          title={listTitle}
        />

        {error && (
          <div role="alert" className={styles.error}>
            <p>{t("article.loadError")}</p>
          </div>
        )}

        <div className={styles.grid}>
          {displayedArticles.map(article => (
            <ArticleCard key={article.id} article={article} />
          ))}
        </div>

        {!loading && searchQuery && displayedArticles.length === 0 && (
          <p className={styles.emptySearch} role="status">
            {t('article.noSearchResult', { query: searchQuery })}
          </p>
        )}

        <div ref={observerRef} className={styles.scrollTrigger}>
          {loading && <LoadingSpinner text={t("article.loading")} />}
          {!loading && !hasMore && articles.length > 0 && (
            <p className={styles.endMessage}>{t("article.allLoaded")}</p>
          )}
        </div>
      </div>
    </>
  );

  if (embed) {
    return <div className={styles.embedRoot}>{content}</div>;
  }

  return (
    <main className={styles.main} id="main-content">
      {content}
    </main>
  );
};

export default ArticleListPage;
