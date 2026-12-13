import { useEffect, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { useAuth } from '../../../auth/AuthContext';
import {
  fetchTossBillingOverview,
  issueTossBillingKey,
  startTossBillingSubscription,
} from '../../../shared/data/tossBilling/tossBillingApi';
import styles from './BillingPage.module.css';
import { useI18n } from '../../i18n/I18nProvider';

const SET_AS_DEFAULT_KEY = 'tossBilling.setAsDefault';

export function BillingSuccessPage() {
  const { t } = useI18n();
  const { accessToken, authReady } = useAuth();
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();
  const [error, setError] = useState<string | null>(null);
  const [done, setDone] = useState(false);

  useEffect(() => {
    if (!authReady) return;
    if (!accessToken) {
      setError(t("comment.loginRequired"));
      return;
    }

    const customerKey = searchParams.get('customerKey')?.trim() ?? '';
    const authKey = searchParams.get('authKey')?.trim() ?? '';
    if (!customerKey || !authKey) {
      setError(t("billing.noAuthInfo"));
      return;
    }

    let cancelled = false;
    void (async () => {
      try {
        const setAsDefault = sessionStorage.getItem(SET_AS_DEFAULT_KEY) !== 'false';
        sessionStorage.removeItem(SET_AS_DEFAULT_KEY);
        await issueTossBillingKey(accessToken, { authKey, customerKey, setAsDefault });
        const overview = await fetchTossBillingOverview(accessToken);
        if (!overview.subscription) {
          await startTossBillingSubscription(accessToken, { chargeImmediately: true });
        }
        if (!cancelled) {
          setDone(true);
          window.setTimeout(() => navigate('/billing', { replace: true }), 1200);
        }
      } catch (issueError) {
        if (!cancelled) {
          setError(issueError instanceof Error ? issueError.message : t("billing.issueFailed"));
        }
      }
    })();

    return () => {
      cancelled = true;
    };
  }, [accessToken, authReady, navigate, searchParams]);

  return (
    <main className={styles.page}>
      <div className={styles.container}>
        <h1 className={styles.title}>{t("billing.cardSuccessTitle")}</h1>
        {done ? <p className={styles.success}>{t("billing.cardSuccess")}</p> : null}
        {error ? <p className={styles.error}>{error}</p> : null}
        {!done && !error ? <p className={styles.status}>{t("billing.issuing")}</p> : null}
        <div className={styles.rowActions}>
          <Link to="/billing" className={styles.primaryButton}>
            {t("billing.toBilling")}
          </Link>
        </div>
      </div>
    </main>
  );
}

export default BillingSuccessPage;
