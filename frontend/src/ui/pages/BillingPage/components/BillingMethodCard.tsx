import type { TossBillingMethod } from '../../../../shared/data/tossBilling/types/TossBillingMethod';
import styles from '../BillingPage.module.css';
import { useI18n } from '../../../i18n/I18nProvider';

type BillingMethodCardProps = {
  readonly methods: readonly TossBillingMethod[];
  readonly selectedMethodId: number | null;
  readonly hasUnpaid: boolean;
  readonly busy: boolean;
  readonly onSelect: (methodId: number) => void;
  readonly onRegister: (setAsDefault: boolean) => void;
  readonly onChangeDefault: (methodId: number) => void;
  readonly onDeactivate: (methodId: number) => void;
};

export function BillingMethodCard({
  methods,
  selectedMethodId,
  hasUnpaid,
  busy,
  onSelect,
  onRegister,
  onChangeDefault,
  onDeactivate,
}: BillingMethodCardProps) {
  const { t } = useI18n();
  return (
    <section className={styles.card}>
      <h2 className={styles.cardTitle}>{t("billing.methods")}</h2>
      <p className={styles.meta}>
        {t('billing.methodLead')}
      </p>
      {methods.length === 0 ? (
        <p className={styles.meta}>{t("billing.noCards")}</p>
      ) : (
        <ul className={styles.chargeList}>
          {methods.map(method => {
            const selected = method.id === selectedMethodId;
            return (
              <li key={method.id} className={styles.chargeItem}>
                <p className={styles.chargeTitle}>
                  {method.cardCompany ?? t('billing.card')} · {method.cardNumber ?? t('billing.noNumber')}
                  {method.isDefault ? ` · ${t('billing.defaultCard')}` : ''}
                </p>
                <p className={styles.chargeMeta}>
                  {[method.cardType, method.ownerType].filter(Boolean).join(' · ') || t('billing.cardInfo')}
                  {hasUnpaid && selected ? ` · ${t('billing.selectedForRetry')}` : ''}
                </p>
                <div className={styles.rowActions}>
                  {method.isDefault ? (
                    <button type="button" className={styles.secondaryButton} disabled>
                      {t("billing.currentDefault")}
                    </button>
                  ) : (
                    <button
                      type="button"
                      className={styles.primaryButton}
                      disabled={busy}
                      onClick={() => onChangeDefault(method.id)}
                    >
                      {t("billing.useThis")}
                    </button>
                  )}
                  {hasUnpaid ? (
                    <button
                      type="button"
                      className={styles.secondaryButton}
                      disabled={busy || selected}
                      onClick={() => onSelect(method.id)}
                    >
                      {t("billing.selectForUnpaid")}
                    </button>
                  ) : null}
                  <button
                    type="button"
                    className={styles.dangerButton}
                    disabled={busy || (methods.length === 1 && method.isDefault)}
                    onClick={() => onDeactivate(method.id)}
                  >
                    {t("comment.delete")}
                  </button>
                </div>
              </li>
            );
          })}
        </ul>
      )}
      <div className={styles.rowActions}>
        <button type="button" className={styles.primaryButton} onClick={() => onRegister(true)} disabled={busy}>
          {methods.length === 0 ? t("billing.registerCard") : t("billing.registerAndDefault")}
        </button>
        {methods.length > 0 ? (
          <button type="button" className={styles.secondaryButton} onClick={() => onRegister(false)} disabled={busy}>
            {t("billing.addOnly")}
          </button>
        ) : null}
      </div>
    </section>
  );
}
