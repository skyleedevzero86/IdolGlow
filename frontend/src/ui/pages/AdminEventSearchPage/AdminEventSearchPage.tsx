import { useState } from "react";
import { useAuth } from "../../../auth/AuthContext";
import { apiErrorMessage } from "../../../shared/data/apiClient";
import {
  type EventSearchReindexResult,
  reindexEventSearch,
} from "../../../shared/data/eventSearchApi";
import { EventSearchBox } from "../../components/EventSearchBox/EventSearchBox";
import { useI18n } from "../../i18n/I18nProvider";
import { AdminMarketingShell } from "../AdminMarketingPage/AdminMarketingShell";
import styles from "../AdminPartnersPage/AdminPartnersPage.module.css";

export function AdminEventSearchPage() {
  const { accessToken } = useAuth();
  const { t } = useI18n();
  const [result, setResult] = useState<EventSearchReindexResult | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const reindex = async () => {
    setLoading(true);
    setError(null);
    try {
      setResult(await reindexEventSearch(accessToken));
    } catch (caught) {
      setError(apiErrorMessage(caught, t("adminMeta.search.reindexFailed")));
    } finally {
      setLoading(false);
    }
  };

  return (
    <AdminMarketingShell
      currentPath="/admin/event-search"
      title={t("adminMeta.search.title")}
      description={t("adminMeta.search.description")}
      statusText={loading ? t("common.loading") : null}
      stats={[
        {
          label: t("adminMeta.search.statIndexed"),
          value: result?.indexed ?? "—",
        },
        { label: t("adminMeta.search.statStale"), value: result?.stale ?? "—" },
      ]}
    >
      {error ? <p className={styles.error}>{error}</p> : null}
      {result ? (
        <p className={styles.notice}>
          {t("adminMeta.search.reindexed", {
            indexed: result.indexed,
            stale: result.stale,
          })}
        </p>
      ) : null}
      <div className={styles.keyRow}>
        <button
          className={styles.button}
          type="button"
          disabled={loading}
          onClick={() => void reindex()}
        >
          {t("adminMeta.search.reindex")}
        </button>
      </div>
      <h2 className={styles.issuedTitle}>{t("adminMeta.search.tryTitle")}</h2>
      <EventSearchBox />
    </AdminMarketingShell>
  );
}
