import type { TossBillingCharge } from '../../../../shared/data/tossBilling/types/TossBillingCharge';
import type { TossBillingMethod } from '../../../../shared/data/tossBilling/types/TossBillingMethod';
import { formatIdolGlowDateTime } from '../../../../shared/format/idolGlowDateTime';
import styles from '../BillingPage.module.css';
import { useI18n } from '../../../i18n/I18nProvider';

type BillingChargeListProps = {
  readonly charges: readonly TossBillingCharge[];
  readonly methods: readonly TossBillingMethod[];
  readonly selectedMethodId: number | null;
  readonly busy: boolean;
  readonly onRetryThisCycle: (chargeId: number) => void;
  readonly onRetryAndSetDefault: (chargeId: number) => void;
};

export function BillingChargeList({
  charges,
  methods,
  selectedMethodId,
  busy,
  onRetryThisCycle,
  onRetryAndSetDefault,
}: BillingChargeListProps) {
  const { t, formatCurrency } = useI18n();
  const selected = methods.find(method => method.id === selectedMethodId) ?? null;

  return (
    <section className={styles.card}>
      <h2 className={styles.cardTitle}>{t("billing.chargeHistory")}</h2>
      {charges.length === 0 ? (
        <p className={styles.meta}>{t("billing.noCharges")}</p>
      ) : (
        <ul className={styles.chargeList}>
          {charges.map(charge => {
            const unpaid = charge.status === 'FAILED';
            return (
              <li key={charge.id} className={styles.chargeItem}>
                <p className={styles.chargeTitle}>
                  {charge.orderName} · {formatCurrency(charge.amount)} · {charge.status}
                </p>
                <p className={styles.chargeMeta}>
                  {charge.orderId}
                  {charge.approvedAt ? ` · ${formatIdolGlowDateTime(charge.approvedAt)}` : ''}
                  {charge.failMessage ? ` · ${charge.failMessage}` : ''}
                </p>
                {charge.attempts.length > 0 ? (
                  <ul className={styles.attemptList}>
                    {charge.attempts.map(attempt => (
                      <li key={attempt.id} className={styles.attemptItem}>
                        {t('billing.attempt', { no: attempt.attemptNo, card: attempt.cardCompany ?? t('billing.card') })}{' '}
                        {attempt.cardNumber ?? ''} · {attempt.status}
                        {attempt.failMessage ? ` · ${attempt.failMessage}` : ''}
                      </li>
                    ))}
                  </ul>
                ) : null}
                {unpaid ? (
                  <div className={styles.rowActions}>
                    <button
                      type="button"
                      className={styles.primaryButton}
                      disabled={busy || !selected}
                      onClick={() => onRetryThisCycle(charge.id)}
                    >
                      {selected
                        ? t('billing.payUnpaidWith', { card: selected.cardCompany ?? t('billing.selectedCard') })
                        : t("billing.selectCardFirst")}
                    </button>
                    <button
                      type="button"
                      className={styles.secondaryButton}
                      disabled={busy || !selected}
                      onClick={() => onRetryAndSetDefault(charge.id)}
                    >
                      {t("billing.payAndChange")}
                    </button>
                  </div>
                ) : null}
              </li>
            );
          })}
        </ul>
      )}
    </section>
  );
}
