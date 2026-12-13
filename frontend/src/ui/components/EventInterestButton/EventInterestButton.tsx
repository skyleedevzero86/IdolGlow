import { useEffect, useState } from "react";
import { useAuth } from "../../../auth/AuthContext";
import { isAbortError } from "../../../shared/data/apiClient";
import {
  type EventInterestStatus,
  fetchEventInterestStatus,
  setEventInterest,
} from "../../../shared/data/eventInterestApi";
import { useI18n } from "../../i18n/I18nProvider";
import styles from "./EventInterestButton.module.css";

type EventInterestButtonProps = {
  readonly source: string;
  readonly contentId: string;
};

export function EventInterestButton({
  source,
  contentId,
}: EventInterestButtonProps) {
  const { t } = useI18n();
  const { accessToken } = useAuth();
  const [status, setStatus] = useState<EventInterestStatus | null>(null);
  const [saving, setSaving] = useState(false);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    if (!accessToken || !source || !contentId) {
      setStatus(null);
      return;
    }
    const controller = new AbortController();
    fetchEventInterestStatus(accessToken, source, contentId, controller.signal)
      .then(setStatus)
      .catch((error: unknown) => {
        if (!isAbortError(error)) setStatus(null);
      });
    return () => controller.abort();
  }, [accessToken, contentId, source]);

  if (!accessToken || !status?.globalId) return null;
  const globalId = status.globalId;

  const toggle = async () => {
    const next = !status.interested;
    setSaving(true);
    setFailed(false);
    try {
      await setEventInterest(accessToken, globalId, next);
      setStatus({ globalId, interested: next });
    } catch {
      setFailed(true);
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className={styles.interest}>
      <button
        type="button"
        className={status.interested ? styles.active : styles.button}
        aria-pressed={status.interested}
        disabled={saving}
        onClick={toggle}
      >
        {status.interested
          ? t("eventInfo.interestRemove")
          : t("eventInfo.interestAdd")}
      </button>
      <p className={styles.hint}>{t("eventInfo.interestHint")}</p>
      {failed ? (
        <p className={styles.error}>{t("eventInfo.interestFailed")}</p>
      ) : null}
    </div>
  );
}
