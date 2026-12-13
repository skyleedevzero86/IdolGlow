import { type FormEvent, useCallback, useEffect, useState } from "react";
import { useAuth } from "../../../auth/AuthContext";
import {
  PARTNER_LOCALES,
  type PartnerIssued,
  type PartnerSummary,
  changePartnerEnabled,
  fetchPartners,
  issuePartner,
} from "../../../shared/data/adminPartnerApi";
import { apiErrorMessage } from "../../../shared/data/apiClient";
import { useI18n } from "../../i18n/I18nProvider";
import type { MessageKey } from "../../i18n/messages";
import { AdminMarketingShell } from "../AdminMarketingPage/AdminMarketingShell";
import styles from "./AdminPartnersPage.module.css";

const DEFAULT_RATE_LIMIT = 60;

const LOCALE_KEYS: Readonly<Record<string, MessageKey>> = {
  en: "adminMeta.locale.en",
  ja: "adminMeta.locale.ja",
  zh: "adminMeta.locale.zh",
};

export function AdminPartnersPage() {
  const { accessToken } = useAuth();
  const { t } = useI18n();
  const [partners, setPartners] = useState<readonly PartnerSummary[]>([]);
  const [name, setName] = useState("");
  const [locales, setLocales] = useState<readonly string[]>(["en"]);
  const [rateLimit, setRateLimit] = useState(String(DEFAULT_RATE_LIMIT));
  const [issued, setIssued] = useState<PartnerIssued | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      setPartners(await fetchPartners(accessToken));
    } catch (caught) {
      setError(apiErrorMessage(caught, t("adminMeta.partners.loadFailed")));
    } finally {
      setLoading(false);
    }
  }, [accessToken, t]);

  useEffect(() => {
    void load();
  }, [load]);

  const localeLabel = (locale: string): string => {
    const key = LOCALE_KEYS[locale];
    return key ? t(key) : locale;
  };

  const toggleLocale = (locale: string) => {
    setLocales((current) =>
      current.includes(locale)
        ? current.filter((item) => item !== locale)
        : [...current, locale],
    );
  };

  const validationError = (): string | null => {
    if (name.trim() === "") return t("adminMeta.partners.nameRequired");
    const limit = Number(rateLimit);
    if (!Number.isInteger(limit) || limit < 1)
      return t("adminMeta.partners.rateLimitInvalid");
    return null;
  };

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    const invalid = validationError();
    if (invalid) {
      setError(invalid);
      return;
    }
    setLoading(true);
    setError(null);
    setNotice(null);
    try {
      setIssued(
        await issuePartner(
          accessToken,
          name.trim(),
          locales,
          Number(rateLimit),
        ),
      );
      setName("");
      await load();
    } catch (caught) {
      setError(apiErrorMessage(caught, t("adminMeta.partners.issueFailed")));
      setLoading(false);
    }
  };

  const toggleEnabled = async (partner: PartnerSummary) => {
    setLoading(true);
    setError(null);
    try {
      await changePartnerEnabled(accessToken, partner.id, !partner.enabled);
      await load();
    } catch (caught) {
      setError(apiErrorMessage(caught, t("adminMeta.partners.changeFailed")));
      setLoading(false);
    }
  };

  const copyKey = async (apiKey: string) => {
    try {
      await navigator.clipboard.writeText(apiKey);
      setNotice(t("adminMeta.partners.copied"));
    } catch (caught) {
      setError(apiErrorMessage(caught, t("adminMeta.partners.issueFailed")));
    }
  };

  const enabledCount = partners.filter((partner) => partner.enabled).length;

  return (
    <AdminMarketingShell
      currentPath="/admin/partners"
      title={t("adminMeta.partners.title")}
      description={t("adminMeta.partners.description")}
      statusText={loading ? t("common.loading") : null}
      stats={[
        { label: t("adminMeta.partners.statTotal"), value: partners.length },
        { label: t("adminMeta.partners.statEnabled"), value: enabledCount },
        {
          label: t("adminMeta.partners.statDisabled"),
          value: partners.length - enabledCount,
        },
      ]}
    >
      {error ? <p className={styles.error}>{error}</p> : null}
      {notice ? <p className={styles.notice}>{notice}</p> : null}
      {issued ? (
        <section className={styles.issued}>
          <h2 className={styles.issuedTitle}>
            {t("adminMeta.partners.issuedTitle", { name: issued.name })}
          </h2>
          <p className={styles.warning}>
            {t("adminMeta.partners.issuedWarning")}
          </p>
          <div className={styles.keyRow}>
            <code className={styles.key}>{issued.apiKey}</code>
            <button
              className={styles.button}
              type="button"
              onClick={() => void copyKey(issued.apiKey)}
            >
              {t("adminMeta.partners.copy")}
            </button>
            <button
              className={`${styles.button} ${styles.secondary}`}
              type="button"
              onClick={() => setIssued(null)}
            >
              {t("common.close")}
            </button>
          </div>
        </section>
      ) : null}
      <form className={styles.form} onSubmit={(event) => void submit(event)}>
        <input
          className={styles.field}
          value={name}
          onChange={(event) => setName(event.target.value)}
          placeholder={t("adminMeta.partners.name")}
        />
        <fieldset className={styles.locales}>
          <legend>{t("adminMeta.partners.locales")}</legend>
          {PARTNER_LOCALES.map((locale) => (
            <label key={locale} className={styles.check}>
              <input
                type="checkbox"
                checked={locales.includes(locale)}
                onChange={() => toggleLocale(locale)}
              />
              {localeLabel(locale)}
            </label>
          ))}
        </fieldset>
        <label className={styles.limit}>
          {t("adminMeta.partners.rateLimit")}
          <input
            className={styles.field}
            type="number"
            min={1}
            value={rateLimit}
            onChange={(event) => setRateLimit(event.target.value)}
          />
        </label>
        <button className={styles.button} type="submit" disabled={loading}>
          {t("adminMeta.partners.issue")}
        </button>
      </form>
      <p className={styles.hint}>{t("adminMeta.partners.koreanAlways")}</p>
      <table className={styles.table}>
        <thead>
          <tr>
            <th>{t("adminMeta.partners.colId")}</th>
            <th>{t("adminMeta.partners.name")}</th>
            <th>{t("adminMeta.partners.locales")}</th>
            <th>{t("adminMeta.partners.rateLimit")}</th>
            <th>{t("adminMeta.partners.colStatus")}</th>
            <th>{t("adminMeta.partners.colAction")}</th>
          </tr>
        </thead>
        <tbody>
          {partners.length === 0 ? (
            <tr>
              <td colSpan={6}>{t("adminMeta.partners.empty")}</td>
            </tr>
          ) : (
            partners.map((partner) => (
              <tr key={partner.id}>
                <td>{partner.id}</td>
                <td>{partner.name}</td>
                <td>{partner.locales.map(localeLabel).join(", ")}</td>
                <td>{partner.rateLimitPerMinute}</td>
                <td>
                  {partner.enabled
                    ? t("adminMeta.partners.statEnabled")
                    : t("adminMeta.partners.statDisabled")}
                </td>
                <td>
                  <button
                    className={`${styles.button} ${partner.enabled ? styles.secondary : ""}`}
                    type="button"
                    disabled={loading}
                    onClick={() => void toggleEnabled(partner)}
                  >
                    {partner.enabled
                      ? t("adminMeta.partners.disable")
                      : t("adminMeta.partners.enable")}
                  </button>
                </td>
              </tr>
            ))
          )}
        </tbody>
      </table>
    </AdminMarketingShell>
  );
}
