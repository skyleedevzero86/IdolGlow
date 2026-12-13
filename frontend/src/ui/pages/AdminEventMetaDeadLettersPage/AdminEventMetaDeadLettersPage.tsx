import { useCallback, useEffect, useState } from "react";
import { useAuth } from "../../../auth/AuthContext";
import {
  type EventMetaApplyResult,
  type EventMetaDeadLetter,
  fetchEventMetaDeadLetters,
  reprocessEventMetaDeadLetter,
} from "../../../shared/data/adminEventMetaApi";
import { apiErrorMessage } from "../../../shared/data/apiClient";
import { useI18n } from "../../i18n/I18nProvider";
import type { MessageKey } from "../../i18n/messages";
import { AdminMarketingShell } from "../AdminMarketingPage/AdminMarketingShell";
import styles from "../AdminPartnersPage/AdminPartnersPage.module.css";

const RESULT_KEYS: Readonly<Record<EventMetaApplyResult, MessageKey>> = {
  APPLIED: "adminMeta.deadLetters.result.APPLIED",
  DUPLICATE: "adminMeta.deadLetters.result.DUPLICATE",
  STALE: "adminMeta.deadLetters.result.STALE",
  IGNORED: "adminMeta.deadLetters.result.IGNORED",
};

const CONSUMER_KEYS: Readonly<Record<string, MessageKey>> = {
  "event-meta-projection": "adminMeta.deadLetters.consumer.projection",
  "event-meta-interest-alert": "adminMeta.deadLetters.consumer.interestAlert",
};

export function AdminEventMetaDeadLettersPage() {
  const { accessToken } = useAuth();
  const { t, formatDate } = useI18n();
  const [items, setItems] = useState<readonly EventMetaDeadLetter[]>([]);
  const [pendingOnly, setPendingOnly] = useState(true);
  const [notice, setNotice] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      setItems(await fetchEventMetaDeadLetters(accessToken, pendingOnly));
    } catch (caught) {
      setError(apiErrorMessage(caught, t("adminMeta.deadLetters.loadFailed")));
    } finally {
      setLoading(false);
    }
  }, [accessToken, pendingOnly, t]);

  useEffect(() => {
    void load();
  }, [load]);

  const reprocess = async (id: number) => {
    setLoading(true);
    setError(null);
    setNotice(null);
    try {
      const done = await reprocessEventMetaDeadLetter(accessToken, id);
      setNotice(
        t("adminMeta.deadLetters.reprocessed", {
          id,
          result: t(RESULT_KEYS[done.result]),
        }),
      );
      await load();
    } catch (caught) {
      setError(
        apiErrorMessage(caught, t("adminMeta.deadLetters.reprocessFailed")),
      );
      setLoading(false);
    }
  };

  const consumerLabel = (name: string): string => {
    const key = CONSUMER_KEYS[name];
    return key ? t(key) : name;
  };

  const timeText = (value: string | null): string =>
    value
      ? formatDate(value, { dateStyle: "short", timeStyle: "medium" })
      : "—";

  return (
    <AdminMarketingShell
      currentPath="/admin/event-meta/dead-letters"
      title={t("adminMeta.deadLetters.title")}
      description={t("adminMeta.deadLetters.description")}
      statusText={loading ? t("common.loading") : null}
      stats={[
        {
          label: t("adminMeta.deadLetters.statPending"),
          value: items.filter((item) => !item.reprocessedAt).length,
        },
        { label: t("adminMeta.deadLetters.statShown"), value: items.length },
      ]}
    >
      {error ? <p className={styles.error}>{error}</p> : null}
      {notice ? <p className={styles.notice}>{notice}</p> : null}
      <div className={styles.keyRow}>
        <label className={styles.check}>
          <input
            type="checkbox"
            checked={pendingOnly}
            onChange={(event) => setPendingOnly(event.target.checked)}
          />
          {t("adminMeta.deadLetters.pendingOnly")}
        </label>
        <button
          className={`${styles.button} ${styles.secondary}`}
          type="button"
          disabled={loading}
          onClick={() => void load()}
        >
          {t("adminMeta.deadLetters.refresh")}
        </button>
      </div>
      <table className={styles.table}>
        <thead>
          <tr>
            <th>{t("adminMeta.partners.colId")}</th>
            <th>{t("adminMeta.deadLetters.colConsumer")}</th>
            <th>{t("adminMeta.deadLetters.colEventId")}</th>
            <th>{t("adminMeta.deadLetters.colError")}</th>
            <th>{t("adminMeta.deadLetters.colFailedAt")}</th>
            <th>{t("adminMeta.deadLetters.colReprocessedAt")}</th>
            <th>{t("adminMeta.deadLetters.colAction")}</th>
          </tr>
        </thead>
        <tbody>
          {items.length === 0 ? (
            <tr>
              <td colSpan={7}>{t("adminMeta.deadLetters.empty")}</td>
            </tr>
          ) : (
            items.map((item) => (
              <tr key={item.id}>
                <td>{item.id}</td>
                <td>{consumerLabel(item.consumerName)}</td>
                <td className={styles.key}>{item.eventId}</td>
                <td>{item.errorType ?? "—"}</td>
                <td>{timeText(item.failedAt)}</td>
                <td>{timeText(item.reprocessedAt)}</td>
                <td>
                  {item.reprocessedAt ? null : (
                    <button
                      className={styles.button}
                      type="button"
                      disabled={loading}
                      onClick={() => void reprocess(item.id)}
                    >
                      {t("adminMeta.deadLetters.reprocess")}
                    </button>
                  )}
                </td>
              </tr>
            ))
          )}
        </tbody>
      </table>
    </AdminMarketingShell>
  );
}
