import type { TossBillingSubscription } from '../../../../shared/data/tossBilling/types/TossBillingSubscription';
import { formatIdolGlowDateTime } from '../../../../shared/format/idolGlowDateTime';
import styles from '../BillingPage.module.css';
import { useI18n } from '../../../i18n/I18nProvider';

type BillingSubscriptionCardProps = {
  readonly subscription: TossBillingSubscription | null;
  readonly hasMethod: boolean;
  readonly busy: boolean;
  readonly onStart: () => void;
  readonly onCancel: () => void;
  readonly onWithdrawCancel: () => void;
  readonly onChargeNow: () => void;
};

export function BillingSubscriptionCard({
  subscription,
  hasMethod,
  busy,
  onStart,
  onCancel,
  onWithdrawCancel,
  onChargeNow,
}: BillingSubscriptionCardProps) {
  const { t, formatCurrency } = useI18n();
  const active = subscription?.status === 'ACTIVE';
  const cancelScheduled = subscription?.status === 'CANCEL_SCHEDULED';
  const paused = subscription?.status === 'PAUSED';

  return (
    <section className={styles.card}>
      <h2 className={styles.cardTitle}>{t("billing.passMonthly")}</h2>
      {subscription ? (
        <p className={styles.meta}>
          {subscription.orderName} · {formatCurrency(subscription.amount)} · {subscription.status}
          <br />
          {t('billing.nextBilling', { date: formatIdolGlowDateTime(subscription.nextBillingAt) })}
          <br />
          {t('billing.lastCharged', { date: formatIdolGlowDateTime(subscription.lastChargedAt) })}
          {subscription.failCount > 0 ? (
            <>
              <br />
              {t('billing.failRetry', { count: subscription.failCount, date: formatIdolGlowDateTime(subscription.retryAt) })}
            </>
          ) : null}
          {cancelScheduled ? (
            <>
              <br />
              {t('billing.endsAt', { date: formatIdolGlowDateTime(subscription.endsAt) })}
            </>
          ) : null}
          {paused ? (
            <>
              <br />
              {t("billing.paused")}
            </>
          ) : null}
        </p>
      ) : (
        <p className={styles.meta}>{t("billing.noSubscription")}</p>
      )}
      <div className={styles.rowActions}>
        <button type="button" className={styles.primaryButton} onClick={onStart} disabled={busy || !hasMethod}>
          {active || cancelScheduled ? t("billing.startWithRenew") : t("billing.startPass")}
        </button>
        <button type="button" className={styles.secondaryButton} onClick={onChargeNow} disabled={busy || !hasMethod}>
          {t("billing.testCharge")}
        </button>
        {cancelScheduled ? (
          <button type="button" className={styles.secondaryButton} onClick={onWithdrawCancel} disabled={busy}>
            {t("billing.withdraw")}
          </button>
        ) : (
          <button type="button" className={styles.dangerButton} onClick={onCancel} disabled={busy || (!active && !paused)}>
            {t("billing.scheduleCancel")}
          </button>
        )}
      </div>
    </section>
  );
}
