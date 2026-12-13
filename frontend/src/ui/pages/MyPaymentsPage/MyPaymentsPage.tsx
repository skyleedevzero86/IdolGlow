import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { useAuth } from "../../../auth/AuthContext";
import {
  type MyPaymentSummary,
  cancelMyPayment,
  downloadMyPaymentReceipt,
  fetchMyPayments,
} from "../../../auth/authApi";
import shellStyles from "../AdminMarketingPage/AdminMarketingPage.module.css";
import { AdminMarketingShell } from "../AdminMarketingPage/AdminMarketingShell";
import { formatIdolGlowDateTime, formatIdolGlowTime } from "../../../shared/format/idolGlowDateTime";
import plainStyles from "../MyPagePage/MyPagePlain.module.css";
import { useI18n } from "../../i18n/I18nProvider";

export function MyPaymentsPage() {
  const { accessToken, authReady, user } = useAuth();
  const { t, formatCurrency } = useI18n();
  const [payments, setPayments] = useState<readonly MyPaymentSummary[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [actingPaymentId, setActingPaymentId] = useState<number | null>(null);

  useEffect(() => {
    if (!authReady || !accessToken || !user) {
      return;
    }
    const load = async () => {
      setLoading(true);
      setError(null);
      try {
        const response = await fetchMyPayments(accessToken);
        setPayments(response ?? []);
      } catch (loadError) {
        setError(
          loadError instanceof Error
            ? loadError.message
            : t("payments.loadFailed"),
        );
      } finally {
        setLoading(false);
      }
    };
    void load();
  }, [accessToken, authReady, user]);

  const handlePaymentCancel = async (paymentId: number) => {
    if (!accessToken) return;
    const reason = window.prompt(
      t("payments.cancelReasonPrompt"),
      t("payments.cancelReasonDefault"),
    );
    if (reason === null) return;
    setActingPaymentId(paymentId);
    setError(null);
    try {
      const updated = await cancelMyPayment(accessToken, paymentId, reason);
      if (!updated) throw new Error(t("payments.cancelFailed"));
      setPayments((previous) =>
        previous.map((payment) =>
          payment.paymentId === paymentId ? updated : payment,
        ),
      );
    } catch (cancelError) {
      setError(
        cancelError instanceof Error
          ? cancelError.message
          : t("payments.cancelFailed"),
      );
    } finally {
      setActingPaymentId(null);
    }
  };

  const handleReceiptDownload = async (paymentId: number) => {
    if (!accessToken) return;
    setActingPaymentId(paymentId);
    setError(null);
    try {
      await downloadMyPaymentReceipt(accessToken, paymentId);
    } catch (receiptError) {
      setError(
        receiptError instanceof Error
          ? receiptError.message
          : t("payments.receiptFailed"),
      );
    } finally {
      setActingPaymentId(null);
    }
  };

  const totalAmount = payments.reduce((sum, payment) => sum + payment.amount, 0);
  const cancelableCount = payments.filter((payment) => payment.canCancel).length;

  if (!authReady) {
    return (
      <main className={shellStyles.page}>
        <div className={shellStyles.loading}>
          {t("payments.loading")}
        </div>
      </main>
    );
  }

  return (
    <AdminMarketingShell
      currentPath="/my-payments"
      title={t("payments.title")}
      description={t("payments.description")}
      statusText={user ? t("payments.ofUser", { name: user.nickname || user.email }) : null}
      classNames={{
        toolbarCard: plainStyles.flatToolbar,
      }}
      stats={[
        { label: t("payments.count"), value: loading ? "…" : String(payments.length) },
        {
          label: t("payments.total"),
          value: loading ? "…" : formatCurrency(totalAmount),
        },
        { label: t("payments.cancelable"), value: loading ? "…" : String(cancelableCount) },
      ]}
    >
      <section className={`${shellStyles.panel} ${plainStyles.flatPanel}`}>
        <div className={shellStyles.panelHeader}>
          <h2 className={shellStyles.panelTitle}>{t("payments.manage")}</h2>
        </div>
        <div className={shellStyles.panelBody}>
          {error ? (
            <p className={plainStyles.userPaymentError}>{error}</p>
          ) : null}
          {loading ? (
            <div className={shellStyles.empty}>
              {t("payments.listLoading")}
            </div>
          ) : payments.length === 0 ? (
            <div className={shellStyles.empty}>{t("payments.empty")}</div>
          ) : (
            <div className={plainStyles.userPaymentList}>
              {payments.map((payment) => (
                <article
                  key={payment.paymentId}
                  className={plainStyles.userPaymentCard}
                >
                  <div className={plainStyles.userPaymentMeta}>
                    <strong>
                      <Link to={`/products/${payment.productId}`}>
                        {payment.productName}
                      </Link>
                    </strong>
                    <span className={plainStyles.userPaymentDate}>
                      {payment.visitDate}{" "}
                      {formatIdolGlowTime(payment.visitStartTime)} -{" "}
                      {formatIdolGlowTime(payment.visitEndTime)}
                    </span>
                    <span className={plainStyles.userPaymentText}>
                      {t("payments.statusLine", { status: payment.status })}
                    </span>
                    <span className={plainStyles.userPaymentText}>
                      {t("payments.amountLine", { amount: formatCurrency(payment.amount) })}
                    </span>
                    {payment.cancelDeadlineAt ? (
                      <span className={plainStyles.userPaymentText}>
                        {t("payments.deadlineLine", { date: formatIdolGlowDateTime(payment.cancelDeadlineAt) })}
                      </span>
                    ) : null}
                    {payment.failureReason ? (
                      <span className={plainStyles.userPaymentText}>
                        {t("payments.failureLine", { reason: payment.failureReason })}
                      </span>
                    ) : null}
                  </div>
                  <div className={plainStyles.userPaymentActions}>
                    <button
                      type="button"
                      className={shellStyles.secondaryButton}
                      onClick={() =>
                        void handleReceiptDownload(payment.paymentId)
                      }
                      disabled={
                        actingPaymentId === payment.paymentId ||
                        !payment.receiptAvailable
                      }
                    >
                      {t("payments.receipt")}
                    </button>
                    <button
                      type="button"
                      className={shellStyles.primaryButton}
                      onClick={() =>
                        void handlePaymentCancel(payment.paymentId)
                      }
                      disabled={
                        actingPaymentId === payment.paymentId ||
                        !payment.canCancel
                      }
                    >
                      {t("payments.cancel")}
                    </button>
                  </div>
                </article>
              ))}
            </div>
          )}
        </div>
      </section>
    </AdminMarketingShell>
  );
}

export default MyPaymentsPage;
