import { useCallback, useEffect, useId, useState } from "react";
import { Link } from "react-router-dom";
import { formatIdolGlowDate } from "../../../shared/format/idolGlowDateTime";
import {
  type RecommendationMailConsentSource,
  type RecommendationMailPreferredBasis,
  type RecommendationMailSetting,
  fetchRecommendationMailSetting,
  subscribeRecommendationMail,
  unsubscribeRecommendationMail,
} from "../../../shared/data/recommendationMailApi";
import styles from "./RecommendationMailPanel.module.css";
import { useI18n } from "../../i18n/I18nProvider";
import type { MessageKey } from "../../i18n/messages";

type RecommendationMailPanelProps = {
  readonly accessToken: string;
  readonly consentSource: RecommendationMailConsentSource;
  readonly showBasisOptions: boolean;
  readonly reloadKey?: number;
};

const BASIS_OPTIONS: ReadonlyArray<{
  readonly value: RecommendationMailPreferredBasis;
  readonly label: MessageKey;
}> = [
  { value: "AUTO", label: "recoMail.basis.auto" },
  { value: "POPULAR", label: "recoMail.basis.popular" },
];

const expectedBasisLabel = (setting: RecommendationMailSetting): MessageKey =>
  setting.expectedBasis === "PERSONALIZED"
    ? "recoMail.expected.personal"
    : "recoMail.expected.popular";

export function RecommendationMailPanel({
  accessToken,
  consentSource,
  showBasisOptions,
  reloadKey = 0,
}: RecommendationMailPanelProps) {
  const { t } = useI18n();
  const consentId = useId();
  const basisName = useId();
  const [setting, setSetting] = useState<RecommendationMailSetting | null>(
    null,
  );
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const [agreed, setAgreed] = useState(false);
  const [basis, setBasis] = useState<RecommendationMailPreferredBasis>("AUTO");

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const next = await fetchRecommendationMailSetting(accessToken);
      setSetting(next);
      setBasis(next.preferredBasis);
    } catch (e) {
      setError(
        e instanceof Error ? e.message : t("recoMail.loadFailed"),
      );
    } finally {
      setLoading(false);
    }
  }, [accessToken]);

  useEffect(() => {
    void reloadKey;
    void load();
  }, [load, reloadKey]);

  const handleSubscribe = async () => {
    if (!agreed) {
      setError(t("recoMail.consentRequired"));
      return;
    }
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      const next = await subscribeRecommendationMail(accessToken, {
        preferredBasis: basis,
        consentSource,
      });
      setSetting(next);
      setBasis(next.preferredBasis);
      setAgreed(false);
      setMessage(t("recoMail.subscribed"));
    } catch (e) {
      setError(e instanceof Error ? e.message : t("recoMail.subscribeFailed"));
    } finally {
      setBusy(false);
    }
  };

  const handleBasisChange = async (next: RecommendationMailPreferredBasis) => {
    setBasis(next);
    if (!setting?.active) {
      return;
    }
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      const saved = await subscribeRecommendationMail(accessToken, {
        preferredBasis: next,
        consentSource,
      });
      setSetting(saved);
      setBasis(saved.preferredBasis);
      setMessage(t("recoMail.basisChanged"));
    } catch (e) {
      setBasis(setting.preferredBasis);
      setError(e instanceof Error ? e.message : t("recoMail.basisFailed"));
    } finally {
      setBusy(false);
    }
  };

  const handleUnsubscribe = async () => {
    if (!window.confirm(t("recoMail.confirmUnsubscribe"))) {
      return;
    }
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      const next = await unsubscribeRecommendationMail(accessToken);
      setSetting(next);
      setMessage(
        t("recoMail.unsubscribed"),
      );
    } catch (e) {
      setError(e instanceof Error ? e.message : t("recoMail.unsubscribeFailed"));
    } finally {
      setBusy(false);
    }
  };

  return (
    <section className={styles.panel} aria-labelledby={`${consentId}-title`}>
      <div className={styles.header}>
        <h2 id={`${consentId}-title`} className={styles.title}>
          {t("recoMail.title")}
        </h2>
        {setting ? (
          <span
            className={`${styles.status} ${setting.active ? styles.statusOn : ""}`}
          >
            {setting.active ? t("recoMail.active") : t("recoMail.inactive")}
          </span>
        ) : null}
      </div>

      {loading ? (
        <p className={styles.muted}>{t("recoMail.loading")}</p>
      ) : !setting ? (
        <>
          {error ? <p className={styles.error}>{error}</p> : null}
          <button
            type="button"
            className={styles.secondaryButton}
            onClick={() => void load()}
          >
            {t("survey.reload")}
          </button>
        </>
      ) : (
        <>
          <dl className={styles.infoList}>
            <div className={styles.infoRow}>
              <dt>{t("recoMail.email")}</dt>
              <dd>{setting.maskedEmail ?? t("recoMail.noEmail")}</dd>
            </div>
            <div className={styles.infoRow}>
              <dt>{t("recoMail.cycle")}</dt>
              <dd>{t("recoMail.cycleValue")}</dd>
            </div>
            <div className={styles.infoRow}>
              <dt>{t("recoMail.content")}</dt>
              <dd>{t(expectedBasisLabel(setting))}</dd>
            </div>
            {setting.active && setting.consentedAt ? (
              <div className={styles.infoRow}>
                <dt>{t("recoMail.consentedAt")}</dt>
                <dd>{formatIdolGlowDate(setting.consentedAt)}</dd>
              </div>
            ) : null}
          </dl>

          {showBasisOptions ? (
            <fieldset className={styles.basisGroup} disabled={busy}>
              <legend className={styles.legend}>{t("recoMail.basis")}</legend>
              {BASIS_OPTIONS.map((option) => (
                <label key={option.value} className={styles.choiceRow}>
                  <input
                    type="radio"
                    name={basisName}
                    value={option.value}
                    checked={basis === option.value}
                    onChange={() => void handleBasisChange(option.value)}
                  />
                  <span>{t(option.label)}</span>
                </label>
              ))}
              {!setting.hasUserSurvey ? (
                <p className={styles.hint}>
                  {t("recoMail.surveyHint")}{" "}
                  <Link to="/my-survey" className={styles.inlineLink}>
                    {t("recoMail.goSurvey")}
                  </Link>
                </p>
              ) : null}
            </fieldset>
          ) : null}

          {setting.active ? (
            <div className={styles.actions}>
              <span className={styles.muted}>
                {t("recoMail.activeHint")}
              </span>
              <button
                type="button"
                className={styles.secondaryButton}
                onClick={() => void handleUnsubscribe()}
                disabled={busy}
              >
                {busy ? t("recoMail.processing") : t("recoMail.unsubscribe")}
              </button>
            </div>
          ) : (
            <div className={styles.consentBox}>
              <label htmlFor={consentId} className={styles.consentRow}>
                <input
                  id={consentId}
                  type="checkbox"
                  checked={agreed}
                  onChange={(event) => setAgreed(event.target.checked)}
                />
                <span>
                  {t("recoMail.consent")}{" "}
                  <em className={styles.optional}>{t("recoMail.optional")}</em>
                </span>
              </label>
              <p className={styles.hint}>
                {t("recoMail.consentHint")}
              </p>
              <button
                type="button"
                className={styles.primaryButton}
                onClick={() => void handleSubscribe()}
                disabled={busy || !agreed || !setting.maskedEmail}
              >
                {busy ? t("recoMail.applying") : t("recoMail.subscribe")}
              </button>
            </div>
          )}

          {error ? <p className={styles.error}>{error}</p> : null}
          {message ? <p className={styles.message}>{message}</p> : null}
        </>
      )}
    </section>
  );
}

export default RecommendationMailPanel;
