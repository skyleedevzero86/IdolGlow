import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../../../auth/AuthContext';
import { requestBillingAuth } from '../../../shared/data/tossBilling/requestBillingAuth';
import {
  cancelTossBillingSubscription,
  chargeTossBillingNow,
  deactivateTossBillingMethod,
  fetchTossBillingClientConfig,
  fetchTossBillingOverview,
  retryTossBillingCharge,
  setTossBillingDefaultMethod,
  startTossBillingSubscription,
  withdrawTossBillingCancel,
} from '../../../shared/data/tossBilling/tossBillingApi';
import type { TossBillingOverview } from '../../../shared/data/tossBilling/types/TossBillingOverview';
import { BillingChargeList } from './components/BillingChargeList';
import { BillingMethodCard } from './components/BillingMethodCard';
import { BillingSubscriptionCard } from './components/BillingSubscriptionCard';
import styles from './BillingPage.module.css';
import { useI18n } from '../../i18n/I18nProvider';

const SET_AS_DEFAULT_KEY = 'tossBilling.setAsDefault';

export function BillingPage() {
  const { t } = useI18n();
  const { accessToken, authReady, user } = useAuth();
  const [overview, setOverview] = useState<TossBillingOverview | null>(null);
  const [selectedMethodId, setSelectedMethodId] = useState<number | null>(null);
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [message, setMessage] = useState<string | null>(null);

  const reload = useCallback(async () => {
    if (!accessToken) return;
    setLoading(true);
    setError(null);
    try {
      const next = await fetchTossBillingOverview(accessToken);
      setOverview(next);
      setSelectedMethodId(prev => {
        if (prev && next.methods.some(method => method.id === prev)) return prev;
        return next.method?.id ?? next.methods[0]?.id ?? null;
      });
    } catch (loadError) {
      setError(loadError instanceof Error ? loadError.message : t("billing.loadFailed"));
    } finally {
      setLoading(false);
    }
  }, [accessToken]);

  useEffect(() => {
    if (!authReady || !accessToken || !user) return;
    void reload();
  }, [authReady, accessToken, user, reload]);

  const handleRegisterCard = async (setAsDefault: boolean) => {
    if (!accessToken) return;
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      sessionStorage.setItem(SET_AS_DEFAULT_KEY, setAsDefault ? 'true' : 'false');
      const config = await fetchTossBillingClientConfig(accessToken);
      await requestBillingAuth({
        config,
        customerEmail: user?.email,
        customerName: user?.nickname ?? user?.email,
      });
    } catch (registerError) {
      setError(registerError instanceof Error ? registerError.message : t("billing.registerFailed"));
      setBusy(false);
    }
  };

  const handleStartSubscription = async () => {
    if (!accessToken) return;
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      await startTossBillingSubscription(accessToken, { chargeImmediately: true });
      setMessage(t("billing.started"));
      await reload();
    } catch (startError) {
      setError(startError instanceof Error ? startError.message : t("billing.startFailed"));
    } finally {
      setBusy(false);
    }
  };

  const handleCancelSubscription = async () => {
    if (!accessToken) return;
    if (!window.confirm(t("billing.confirmCancel"))) return;
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      await cancelTossBillingSubscription(accessToken);
      setMessage(t("billing.cancelScheduled"));
      await reload();
    } catch (cancelError) {
      setError(cancelError instanceof Error ? cancelError.message : t("billing.cancelFailed"));
    } finally {
      setBusy(false);
    }
  };

  const handleWithdrawCancel = async () => {
    if (!accessToken) return;
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      await withdrawTossBillingCancel(accessToken);
      setMessage(t("billing.withdrawn"));
      await reload();
    } catch (withdrawError) {
      setError(withdrawError instanceof Error ? withdrawError.message : t("billing.withdrawFailed"));
    } finally {
      setBusy(false);
    }
  };

  const handleChargeNow = async () => {
    if (!accessToken) return;
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      await chargeTossBillingNow(accessToken);
      setMessage(t("billing.testCharged"));
      await reload();
    } catch (chargeError) {
      setError(chargeError instanceof Error ? chargeError.message : t("billing.chargeFailed"));
    } finally {
      setBusy(false);
    }
  };

  const handleChangeDefault = async (methodId: number) => {
    if (!accessToken) return;
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      await setTossBillingDefaultMethod(accessToken, methodId);
      setSelectedMethodId(methodId);
      const unpaidCharges = (overview?.charges ?? []).filter(charge => charge.status === 'FAILED');
      if (unpaidCharges.length > 0) {
        const payUnpaid = window.confirm(
          t("billing.confirmPayUnpaid"),
        );
        if (payUnpaid) {
          for (const charge of unpaidCharges) {
            await retryTossBillingCharge(accessToken, charge.id, {
              methodId,
              setAsDefault: false,
            });
          }
          setMessage(t("billing.changedAndPaid"));
        } else {
          setMessage(t("billing.changed"));
        }
      } else {
        setMessage(t("billing.changed"));
      }
      await reload();
    } catch (defaultError) {
      setError(defaultError instanceof Error ? defaultError.message : t("billing.changeFailed"));
    } finally {
      setBusy(false);
    }
  };

  const handleDeactivate = async (methodId: number) => {
    if (!accessToken) return;
    if (!window.confirm(t("billing.confirmDeleteCard"))) return;
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      await deactivateTossBillingMethod(accessToken, methodId);
      setMessage(t("billing.cardDeleted"));
      await reload();
    } catch (deactivateError) {
      setError(deactivateError instanceof Error ? deactivateError.message : t("billing.cardDeleteFailed"));
    } finally {
      setBusy(false);
    }
  };

  const handleRetry = async (chargeId: number, setAsDefault: boolean) => {
    if (!accessToken || !selectedMethodId) return;
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      await retryTossBillingCharge(accessToken, chargeId, {
        methodId: selectedMethodId,
        setAsDefault,
      });
      setMessage(
        setAsDefault
          ? t("billing.paidAndChanged")
          : t("billing.paidWithCard"),
      );
      await reload();
    } catch (retryError) {
      setError(retryError instanceof Error ? retryError.message : t("billing.retryFailed"));
    } finally {
      setBusy(false);
    }
  };

  if (!authReady) {
    return (
      <main className={styles.page}>
        <div className={styles.container}>
          <p className={styles.status}>{t("billing.checkingLogin")}</p>
        </div>
      </main>
    );
  }

  if (!accessToken || !user) {
    return (
      <main className={styles.page}>
        <div className={styles.container}>
          <h1 className={styles.title}>{t("billing.title")}</h1>
          <p className={styles.lead}>{t("billing.loginLead")}</p>
          <Link to="/" className={styles.secondaryButton}>
            {t("billing.home")}
          </Link>
        </div>
      </main>
    );
  }

  const methods = overview?.methods ?? [];
  const unpaid = overview?.charges.some(charge => charge.status === 'FAILED') ?? false;

  return (
    <main className={styles.page}>
      <div className={styles.container}>
        <header>
          <h1 className={styles.title}>{t("billing.passTitle")}</h1>
          <p className={styles.lead}>
            {t('billing.lead2')}
          </p>
        </header>

        {loading ? <p className={styles.status}>{t("common.loadingDots")}</p> : null}
        {error ? <p className={styles.error}>{error}</p> : null}
        {message ? <p className={styles.success}>{message}</p> : null}
        {unpaid ? (
          <p className={styles.error}>
            {t('billing.unpaidNotice')}
          </p>
        ) : null}

        <BillingMethodCard
          methods={methods}
          selectedMethodId={selectedMethodId}
          hasUnpaid={unpaid}
          busy={busy}
          onSelect={setSelectedMethodId}
          onRegister={setAsDefault => {
            void handleRegisterCard(setAsDefault);
          }}
          onChangeDefault={methodId => {
            void handleChangeDefault(methodId);
          }}
          onDeactivate={methodId => {
            void handleDeactivate(methodId);
          }}
        />
        <BillingSubscriptionCard
          subscription={overview?.subscription ?? null}
          hasMethod={methods.length > 0}
          busy={busy}
          onStart={() => {
            void handleStartSubscription();
          }}
          onCancel={() => {
            void handleCancelSubscription();
          }}
          onWithdrawCancel={() => {
            void handleWithdrawCancel();
          }}
          onChargeNow={() => {
            void handleChargeNow();
          }}
        />
        <BillingChargeList
          charges={overview?.charges ?? []}
          methods={methods}
          selectedMethodId={selectedMethodId}
          busy={busy}
          onRetryThisCycle={chargeId => {
            void handleRetry(chargeId, false);
          }}
          onRetryAndSetDefault={chargeId => {
            void handleRetry(chargeId, true);
          }}
        />

        <div className={styles.rowActions}>
          <Link to="/my-payments" className={styles.secondaryButton}>
            {t("billing.paymentHistory")}
          </Link>
          <Link to="/mypage" className={styles.secondaryButton}>
            {t("billing.myPage")}
          </Link>
        </div>
      </div>
    </main>
  );
}

export default BillingPage;
