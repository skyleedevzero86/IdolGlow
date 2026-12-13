import { type FormEvent, useState } from "react";
import { useAuth } from "../../../auth/AuthContext";
import {
  type EventExternalId,
  attachEventExternalId,
  detachEventExternalId,
  fetchEventExternalIds,
} from "../../../shared/data/adminEventMetaApi";
import { apiErrorMessage } from "../../../shared/data/apiClient";
import { useI18n } from "../../i18n/I18nProvider";
import { AdminMarketingShell } from "../AdminMarketingPage/AdminMarketingShell";
import styles from "../AdminPartnersPage/AdminPartnersPage.module.css";

const MANUAL_SCHEME = "WIKIDATA";
const WIKIDATA_FORMAT = /^Q[1-9][0-9]{0,11}$/;

export function AdminEventExternalIdsPage() {
  const { accessToken } = useAuth();
  const { t } = useI18n();
  const [globalIdInput, setGlobalIdInput] = useState("");
  const [loadedGlobalId, setLoadedGlobalId] = useState<string | null>(null);
  const [ids, setIds] = useState<readonly EventExternalId[]>([]);
  const [wikidataId, setWikidataId] = useState("");
  const [notice, setNotice] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const reload = async (globalId: string) => {
    setIds(await fetchEventExternalIds(accessToken, globalId));
    setLoadedGlobalId(globalId);
  };

  const load = async (event: FormEvent) => {
    event.preventDefault();
    const globalId = globalIdInput.trim();
    if (globalId === "") return;
    setLoading(true);
    setError(null);
    setNotice(null);
    try {
      await reload(globalId);
    } catch (caught) {
      setLoadedGlobalId(null);
      setIds([]);
      setError(apiErrorMessage(caught, t("adminMeta.externalIds.loadFailed")));
    } finally {
      setLoading(false);
    }
  };

  const attach = async (event: FormEvent) => {
    event.preventDefault();
    const value = wikidataId.trim();
    if (!loadedGlobalId) {
      setError(t("adminMeta.externalIds.pickFirst"));
      return;
    }
    if (!WIKIDATA_FORMAT.test(value)) {
      setError(t("adminMeta.externalIds.formatInvalid"));
      return;
    }
    setLoading(true);
    setError(null);
    try {
      await attachEventExternalId(
        accessToken,
        loadedGlobalId,
        MANUAL_SCHEME,
        value,
      );
      setWikidataId("");
      setNotice(t("adminMeta.externalIds.attached", { id: value }));
      await reload(loadedGlobalId);
    } catch (caught) {
      setError(
        apiErrorMessage(caught, t("adminMeta.externalIds.attachFailed")),
      );
    } finally {
      setLoading(false);
    }
  };

  const detach = async (item: EventExternalId) => {
    if (!loadedGlobalId) return;
    setLoading(true);
    setError(null);
    try {
      await detachEventExternalId(
        accessToken,
        loadedGlobalId,
        item.scheme,
        item.id,
      );
      setNotice(t("adminMeta.externalIds.detached", { id: item.id }));
      await reload(loadedGlobalId);
    } catch (caught) {
      setError(
        apiErrorMessage(caught, t("adminMeta.externalIds.detachFailed")),
      );
    } finally {
      setLoading(false);
    }
  };

  return (
    <AdminMarketingShell
      currentPath="/admin/event-external-ids"
      title={t("adminMeta.externalIds.title")}
      description={t("adminMeta.externalIds.description")}
      statusText={loading ? t("common.loading") : null}
      stats={[
        { label: t("adminMeta.externalIds.statTotal"), value: ids.length },
        {
          label: t("adminMeta.externalIds.statManual"),
          value: ids.filter((item) => item.scheme === MANUAL_SCHEME).length,
        },
      ]}
    >
      {error ? <p className={styles.error}>{error}</p> : null}
      {notice ? <p className={styles.notice}>{notice}</p> : null}
      <form className={styles.form} onSubmit={(event) => void load(event)}>
        <input
          className={styles.field}
          value={globalIdInput}
          onChange={(event) => setGlobalIdInput(event.target.value)}
          placeholder={t("adminMeta.externalIds.globalId")}
        />
        <button
          className={styles.button}
          type="submit"
          disabled={loading || globalIdInput.trim() === ""}
        >
          {t("adminMeta.externalIds.load")}
        </button>
      </form>
      {loadedGlobalId ? (
        <>
          <p className={styles.hint}>
            {t("adminMeta.externalIds.globalId")}:{" "}
            <code className={styles.key}>{loadedGlobalId}</code>
          </p>
          <form
            className={styles.form}
            onSubmit={(event) => void attach(event)}
          >
            <input
              className={styles.field}
              value={wikidataId}
              onChange={(event) => setWikidataId(event.target.value)}
              placeholder={t("adminMeta.externalIds.wikidataPlaceholder")}
            />
            <button
              className={styles.button}
              type="submit"
              disabled={loading || wikidataId.trim() === ""}
            >
              {t("adminMeta.externalIds.attach")}
            </button>
          </form>
          <table className={styles.table}>
            <thead>
              <tr>
                <th>{t("adminMeta.externalIds.colScheme")}</th>
                <th>{t("adminMeta.externalIds.colValue")}</th>
                <th>{t("adminMeta.externalIds.colAction")}</th>
              </tr>
            </thead>
            <tbody>
              {ids.length === 0 ? (
                <tr>
                  <td colSpan={3}>{t("adminMeta.externalIds.empty")}</td>
                </tr>
              ) : (
                ids.map((item) => (
                  <tr key={`${item.scheme}|${item.id}`}>
                    <td>{item.scheme}</td>
                    <td>{item.id}</td>
                    <td>
                      {item.scheme === MANUAL_SCHEME ? (
                        <button
                          className={`${styles.button} ${styles.secondary}`}
                          type="button"
                          disabled={loading}
                          onClick={() => void detach(item)}
                        >
                          {t("adminMeta.externalIds.detach")}
                        </button>
                      ) : (
                        t("adminMeta.externalIds.fromSource")
                      )}
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </>
      ) : (
        <p className={styles.hint}>{t("adminMeta.externalIds.pickFirst")}</p>
      )}
    </AdminMarketingShell>
  );
}
