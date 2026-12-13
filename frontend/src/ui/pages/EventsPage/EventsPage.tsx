import { useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { fetchPublicEvents, type PublicEventSummary } from '../../../shared/data/publicEventsApi';
import styles from './EventsPage.module.css';
import { translateNow, useI18n } from '../../i18n/I18nProvider';
import { pickTranslated, useContentTranslations } from '../../i18n/useContentTranslations';
import { TranslatedText } from '../../components/Translated/Translated';

const PAGE_SIZE = 10;

const isEnded = (event: PublicEventSummary) => {
  if (!event.endDate) return false;
  const end = new Date(`${event.endDate}T23:59:59`);
  return Number.isFinite(end.getTime()) ? Date.now() > end.getTime() : false;
};

export const EventsPage = () => {
  const { t } = useI18n();
  const [items, setItems] = useState<readonly PublicEventSummary[]>([]);
  const translations = useContentTranslations('EVENT', items.map(item => item.documentId));
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [page, setPage] = useState(1);
  const [totalPages, setTotalPages] = useState(1);

  useEffect(() => {
    const load = async () => {
      setLoading(true);
      setError(null);
      try {
        const response = await fetchPublicEvents(page, PAGE_SIZE);
        setItems(response.items);
        setTotalPages(response.totalPages);
      } catch (loadError) {
        setError(loadError instanceof Error ? loadError.message : translateNow('event.loadFailed'));
      } finally {
        setLoading(false);
      }
    };
    void load();
  }, [page]);

  const pageNumbers = useMemo(
    () => Array.from({ length: totalPages }, (_, index) => index + 1),
    [totalPages]
  );

  return (
    <main className={styles.main}>
      <section className={styles.section}>
        <div className={styles.wrap}>
          <h4 className={styles.title}>{t("event.title")}</h4>
          {error ? <div className={styles.error}>{error}</div> : null}
          {loading ? (
            <div className={styles.empty}>{t("event.loading")}</div>
          ) : items.length === 0 ? (
            <div className={styles.empty}>{t("event.empty")}</div>
          ) : (
            <ul className={styles.list}>
              {items.map(item => (
                <li key={item.documentId}>
                  <div className={styles.eventBox}>
                    <Link to={`/events/${item.documentId}`} className={styles.eventLink}>
                      <div className={styles.thumbWrap}>
                        {item.thumbnailImageUrl ? (
                          <>
                            <img src={item.thumbnailImageUrl} alt={pickTranslated(translations(item.documentId), 'title', item.title).text} className={styles.thumb} />
                            {isEnded(item) ? <span className={styles.endedOverlay}>{t("event.ended")}</span> : null}
                          </>
                        ) : (
                          <div className={styles.thumbFallback}>NO IMAGE</div>
                        )}
                      </div>
                      <div className={styles.info}>
                        <div className={`${styles.category} ${isEnded(item) ? styles.categoryEnded : ''}`}>{t("event.category")}</div>
                        <h5 className={styles.subject}>
                          {isEnded(item) ? <span className={styles.status}>{t('event.endedTag')}</span> : null}{' '}
                          <TranslatedText translation={translations(item.documentId)} field="title" original={item.title} />
                        </h5>
                        <div className={styles.subInfo}>
                          {item.startDate && item.endDate ? (
                            <ul className={styles.subList}>
                              <li>{t('event.period', { start: item.startDate, end: item.endDate })}</li>
                            </ul>
                          ) : null}
                        </div>
                      </div>
                    </Link>
                  </div>
                </li>
              ))}
            </ul>
          )}
          <div className={styles.pagination}>
            {pageNumbers.map(number => (
              <button
                key={number}
                type="button"
                className={`${styles.pageButton} ${number === page ? styles.pageCurrent : ''}`}
                onClick={() => setPage(number)}
              >
                {number}
              </button>
            ))}
          </div>
        </div>
      </section>
    </main>
  );
};

export default EventsPage;
