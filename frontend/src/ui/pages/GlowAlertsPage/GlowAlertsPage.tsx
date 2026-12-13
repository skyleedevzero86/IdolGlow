import { useEffect, useMemo, useState, type FormEvent } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import {
  fetchGlowAlerts,
  markGlowAlertRead,
  type GlowAlertCategoryId,
  type GlowAlertPageResponse,
  type GlowAlertStatus,
} from '../../../shared/data/glowAlertsApi';
import { useAuth } from '../../../auth/AuthContext';
import { fetchNotifications, resolveNotificationLink } from '../../../shared/data/notificationApi';
import { AdminMarketingShell } from '../AdminMarketingPage/AdminMarketingShell';
import styles from './GlowAlertsPage.module.css';
import { useI18n } from '../../i18n/I18nProvider';
import type { MessageKey } from '../../i18n/messages';

const PAGE_SIZE = 4;
const STATUS_TABS: ReadonlyArray<{ id: GlowAlertStatus; labelKey: MessageKey }> = [
  { id: 'unread', labelKey: 'alerts.unread' },
  { id: 'read', labelKey: 'alerts.read' },
];

const CATEGORY_KEYS: Readonly<Record<string, MessageKey>> = {
  all: 'alerts.category.all',
  verification: 'alerts.category.verification',
  activity: 'alerts.category.activity',
  finance: 'alerts.category.finance',
};

function parseStatus(raw: string | null): GlowAlertStatus {
  return raw === 'read' ? 'read' : 'unread';
}

function parseCategory(raw: string | null): GlowAlertCategoryId {
  if (raw === 'verification' || raw === 'activity' || raw === 'finance') {
    return raw;
  }
  return 'all';
}

function parsePage(raw: string | null): number {
  const parsed = Number(raw);
  return Number.isFinite(parsed) && parsed > 0 ? Math.floor(parsed) : 1;
}

export const GlowAlertsPage = () => {
  const { accessToken, user } = useAuth();
  const { t } = useI18n();
  const navigate = useNavigate();
  const [linkById, setLinkById] = useState<ReadonlyMap<number, string>>(new Map());
  const [searchParams, setSearchParams] = useSearchParams();
  const status = parseStatus(searchParams.get('status'));
  const category = parseCategory(searchParams.get('category'));
  const page = parsePage(searchParams.get('page'));
  const query = (searchParams.get('q') ?? '').trim();
  const [data, setData] = useState<GlowAlertPageResponse | null>(null);
  const [loading, setLoading] = useState(false);
  const [searchText, setSearchText] = useState(query);

  useEffect(() => {
    setSearchText(query);
  }, [query]);

  useEffect(() => {
    let active = true;
    setLoading(true);

    fetchGlowAlerts({ page, size: PAGE_SIZE, status, category, q: query, accessToken })
      .then(response => {
        if (active) {
          setData(response);
        }
      })
      .finally(() => {
        if (active) {
          setLoading(false);
        }
      });

    return () => {
      active = false;
    };
  }, [accessToken, category, page, query, status]);

  useEffect(() => {
    if (!accessToken || !user) {
      setLinkById(new Map());
      return;
    }
    let active = true;
    fetchNotifications(accessToken)
      .then(items => {
        if (!active) return;
        setLinkById(new Map(items.filter(item => item.link).map(item => [item.id, item.link as string])));
      })
      .catch(() => undefined);
    return () => {
      active = false;
    };
  }, [accessToken, user]);

  const openAlert = async (alertId: number, unread: boolean) => {
    await markRead(alertId, unread);
    const target = resolveNotificationLink(linkById.get(alertId));
    if (!target) return;
    if ('internal' in target) navigate(target.internal);
    else window.location.assign(target.external);
  };

  const totalPages = data?.totalPages ?? 0;
  const visiblePages = useMemo(() => {
    if (totalPages <= 0) return [1];
    return Array.from({ length: totalPages }, (_, index) => index + 1);
  }, [totalPages]);

  const updateQuery = (next: Partial<{ status: GlowAlertStatus; category: GlowAlertCategoryId; page: number; q: string }>) => {
    const params = new URLSearchParams(searchParams);
    params.set('status', next.status ?? status);
    params.set('category', next.category ?? category);
    params.set('page', String(next.page ?? page));
    const nextQuery = next.q ?? query;
    if (nextQuery.trim()) {
      params.set('q', nextQuery.trim());
    } else {
      params.delete('q');
    }
    setSearchParams(params);
  };

  const selectStatus = (nextStatus: GlowAlertStatus) => {
    updateQuery({ status: nextStatus, category: 'all', page: 1 });
  };

  const selectCategory = (nextCategory: GlowAlertCategoryId) => {
    updateQuery({ category: nextCategory, page: 1 });
  };

  const goToPage = (nextPage: number) => {
    updateQuery({ page: Math.max(1, Math.min(nextPage, Math.max(totalPages, 1))) });
  };

  const submitSearch = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    updateQuery({ q: searchText, page: 1 });
  };

  const clearSearch = () => {
    setSearchText('');
    updateQuery({ q: '', page: 1 });
  };

  const markRead = async (alertId: number, unread: boolean) => {
    if (!unread) return;
    await markGlowAlertRead(alertId, accessToken);
    setData(current => {
      if (!current) return current;
      const nextItems = current.items
        .map(item => (item.id === alertId ? { ...item, unread: false } : item))
        .filter(item => status !== 'unread' || item.unread);

      return {
        ...current,
        items: nextItems,
        totalElements: Math.max(0, current.totalElements - 1),
      };
    });
  };

  return (
    <AdminMarketingShell
      currentPath="/glow-alerts"
      title={t("alerts.title")}
      description={t("alerts.description")}
      statusText={t("alerts.retention")}
      stats={[]}
      classNames={{ main: styles.shellMain, toolbarCard: styles.toolbarCard }}
    >
      <section className={styles.contentShell} aria-labelledby="glow-alerts-title">
        <h1 id="glow-alerts-title" className={styles.srOnly}>
          {t("alerts.title")}
        </h1>

        <div className={styles.alertPanel}>
          <div className={styles.topTabs} role="tablist" aria-label={t("alerts.tabs")}>
            {STATUS_TABS.map(item => (
              <button
                key={item.id}
                type="button"
                className={`${styles.topTab} ${status === item.id ? styles.topTabActive : ''}`}
                onClick={() => selectStatus(item.id)}
                role="tab"
                aria-selected={status === item.id}
              >
                {t(item.labelKey)}
              </button>
            ))}
          </div>

            <div className={styles.alertBody}>
              <div className={styles.sectionHeader}>
                <h2>{t("alerts.previous")}</h2>
                {data ? (
                  <span className={styles.totalCount}>{t('alerts.count', { count: data.totalElements })}</span>
                ) : null}
              </div>

              <form className={styles.searchForm} role="search" onSubmit={submitSearch}>
                <label className={styles.srOnly} htmlFor="glow-alert-search">
                  {t("alerts.searchLabel")}
                </label>
                <input
                  id="glow-alert-search"
                  type="search"
                  value={searchText}
                  onChange={event => setSearchText(event.target.value)}
                  placeholder={t("alerts.searchPlaceholder")}
                  className={styles.searchInput}
                />
                {query ? (
                  <button type="button" className={styles.searchClearButton} onClick={clearSearch}>
                    {t("alerts.clear")}
                  </button>
                ) : null}
                <button type="submit" className={styles.searchButton}>
                  {t("common.search")}
                </button>
              </form>

              <div className={styles.filterRow} aria-label={t("alerts.categories")}>
                {(data?.categories ?? []).map(item => (
                  <button
                    key={item.id}
                    type="button"
                    className={`${styles.filterButton} ${category === item.id ? styles.filterButtonActive : ''}`}
                    onClick={() => selectCategory(item.id)}
                  >
                    {CATEGORY_KEYS[item.id] ? t(CATEGORY_KEYS[item.id]) : item.label}
                  </button>
                ))}
              </div>

              <ul className={styles.alertList} aria-busy={loading}>
                {(data?.items ?? []).map(item => (
                  <li key={item.id}>
                    <button
                      type="button"
                      onClick={() => void openAlert(item.id, item.unread)}
                      aria-label={t('alerts.itemAria', {
                      sender: item.senderName,
                      action: t(linkById.has(item.id) ? 'alerts.open' : item.unread ? 'alerts.markRead' : 'alerts.view'),
                    })}
                      disabled={!item.unread && !linkById.has(item.id)}
                      className={`${styles.alertCard} ${item.unread ? styles.alertCardUnread : ''}`}
                    >
                      <span
                        className={styles.avatar}
                        style={{ backgroundColor: item.iconTone }}
                        aria-hidden="true"
                      >
                        {item.iconText}
                      </span>
                      <div className={styles.alertText}>
                        <div className={styles.metaLine}>
                          <strong>{item.senderName}</strong>
                          {item.channelLabel ? <span>{item.channelLabel}</span> : null}
                          <time dateTime={item.receivedAt}>{item.receivedAtLabel}</time>
                        </div>
                        <p>{item.message}</p>
                      </div>
                    </button>
                  </li>
                ))}
              </ul>

              {!loading && data && data.items.length === 0 ? (
                <p className={styles.emptyState}>{t("alerts.empty")}</p>
              ) : null}

              <nav className={styles.pagination} aria-label={t("alerts.paging")}>
                <button
                  type="button"
                  className={styles.pageButton}
                  disabled={page <= 1}
                  onClick={() => goToPage(page - 1)}
                  aria-label={t("common.prevPage")}
                >
                  ‹
                </button>
                {visiblePages.map(item => (
                  <button
                    key={item}
                    type="button"
                    className={`${styles.pageButton} ${page === item ? styles.pageButtonActive : ''}`}
                    onClick={() => goToPage(item)}
                    aria-current={page === item ? 'page' : undefined}
                  >
                    {item}
                  </button>
                ))}
                <button
                  type="button"
                  className={styles.pageButton}
                  disabled={totalPages === 0 || page >= totalPages}
                  onClick={() => goToPage(page + 1)}
                  aria-label={t("common.nextPage")}
                >
                  ›
                </button>
              </nav>
            </div>
          </div>
      </section>
    </AdminMarketingShell>
  );
};

export default GlowAlertsPage;
