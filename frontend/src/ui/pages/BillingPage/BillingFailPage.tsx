import { Link, useSearchParams } from 'react-router-dom';
import styles from './BillingPage.module.css';
import { useI18n } from '../../i18n/I18nProvider';

export function BillingFailPage() {
  const { t } = useI18n();
  const [searchParams] = useSearchParams();
  const code = searchParams.get('code') ?? '';
  const message = searchParams.get('message') ?? t('billing.cardFailed');

  return (
    <main className={styles.page}>
      <div className={styles.container}>
        <h1 className={styles.title}>{t("billing.cardFailedTitle")}</h1>
        <p className={styles.error}>{message}</p>
        {code ? <p className={styles.meta}>{t('billing.errorCode', { code })}</p> : null}
        <div className={styles.rowActions}>
          <Link to="/billing" className={styles.primaryButton}>
            {t("common.retry")}
          </Link>
          <Link to="/mypage" className={styles.secondaryButton}>
            {t("billing.myPage")}
          </Link>
        </div>
      </div>
    </main>
  );
}

export default BillingFailPage;
