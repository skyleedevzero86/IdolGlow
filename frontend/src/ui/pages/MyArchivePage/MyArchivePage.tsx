
import { useMemo } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import shellStyles from '../AdminMarketingPage/AdminMarketingPage.module.css';
import { AdminMarketingShell } from '../AdminMarketingPage/AdminMarketingShell';
import styles from './MyArchivePage.module.css';
import { useI18n } from '../../i18n/I18nProvider';

type ArchiveTab = 'all' | 'saved' | 'recent';

function parseTab(raw: string | null): ArchiveTab {
  if (raw === 'saved' || raw === 'recent') return raw;
  return 'all';
}

export const MyArchivePage = () => {
  const { t } = useI18n();
  const [searchParams] = useSearchParams();
  const tab = useMemo(() => parseTab(searchParams.get('tab')), [searchParams]);

  const title =
    tab === 'saved' ? t('archive.saved') : tab === 'recent' ? t('archive.recent') : t('glow.tab.all');

  return (
    <AdminMarketingShell
      currentPath="/my-archive"
      title={t("archive.title")}
      description={t("archive.description")}
      statusText={t("archive.status")}
      classNames={{
        toolbarCard: styles.flatToolbar,
      }}
      stats={[
        { label: t("archive.current"), value: title },
        { label: t("archive.saved"), value: '0' },
        { label: t("archive.recent"), value: '0' },
      ]}
    >
      <section className={`${shellStyles.panel} ${styles.archivePanel}`} aria-label={t("archive.aria")}>
        <nav className={styles.tabNav} aria-label={t("archive.tabs")}>
          <ul className={styles.tabList}>
            <li>
              <Link
                to="/my-archive"
                className={tab === 'all' ? styles.tabActive : styles.tab}
                aria-current={tab === 'all' ? 'page' : undefined}
              >
                {t("glow.tab.all")}
              </Link>
            </li>
            <li>
              <Link
                to="/my-archive?tab=saved"
                className={tab === 'saved' ? styles.tabActive : styles.tab}
                aria-current={tab === 'saved' ? 'page' : undefined}
              >
                {t("archive.saved")}
              </Link>
            </li>
            <li>
              <Link
                to="/my-archive?tab=recent"
                className={tab === 'recent' ? styles.tabActive : styles.tab}
                aria-current={tab === 'recent' ? 'page' : undefined}
              >
                {t("archive.recent")}
              </Link>
            </li>
          </ul>
        </nav>

        <div className={styles.panelBody}>
          <h2 className={styles.panelTitle}>{title}</h2>
          <section className={styles.archiveEmpty} aria-labelledby="my-archive-section-title">
            <h2 id="my-archive-section-title" className={styles.srOnly}>
              {title}
            </h2>
            <p className={styles.placeholder} role="status">
              {tab === 'all' && t('archive.emptyAll')}
              {tab === 'saved' && t('archive.emptySaved')}
              {tab === 'recent' && t('archive.emptyRecent')}
            </p>
          </section>
        </div>
      </section>
    </AdminMarketingShell>
  );
};

export default MyArchivePage;
