import { useEffect, useState } from "react";
import { isAbortError } from "../../../shared/data/apiClient";
import {
  type EventSessionItem,
  fetchEventSessions,
} from "../../../shared/data/eventSessionApi";
import { useI18n } from "../../i18n/I18nProvider";
import styles from "./EventSessionList.module.css";

const VISIBLE_COUNT = 10;

const SESSION_TIME_FORMAT: Intl.DateTimeFormatOptions = {
  timeZone: "Asia/Seoul",
  month: "short",
  day: "numeric",
  weekday: "short",
  hour: "2-digit",
  minute: "2-digit",
};

type EventSessionListProps = {
  readonly source: string;
  readonly contentId: string;
};

export function EventSessionList({ source, contentId }: EventSessionListProps) {
  const { t, formatDate } = useI18n();
  const [sessions, setSessions] = useState<readonly EventSessionItem[]>([]);

  useEffect(() => {
    if (!source || !contentId) {
      setSessions([]);
      return;
    }
    const controller = new AbortController();
    fetchEventSessions(source, contentId, controller.signal)
      .then((result) => setSessions(result.sessions))
      .catch((error: unknown) => {
        if (!isAbortError(error)) setSessions([]);
      });
    return () => controller.abort();
  }, [contentId, source]);

  if (sessions.length === 0) return null;
  const hidden = sessions.length - VISIBLE_COUNT;

  return (
    <section className={styles.sessions}>
      <h3 className={styles.title}>
        {t("eventInfo.sessions.title")}
        <span className={styles.zone}>{t("eventInfo.sessions.timezone")}</span>
      </h3>
      <ul className={styles.list}>
        {sessions.slice(0, VISIBLE_COUNT).map((session) => (
          <li
            key={session.startsAt}
            className={
              session.status === "CANCELLED" ? styles.cancelled : styles.item
            }
          >
            <time dateTime={session.startsAt}>
              {formatDate(session.startsAt, SESSION_TIME_FORMAT)}
            </time>
            {session.status === "CANCELLED" ? (
              <span className={styles.badge}>
                {t("eventInfo.sessions.cancelled")}
              </span>
            ) : null}
          </li>
        ))}
      </ul>
      {hidden > 0 ? (
        <p className={styles.hint}>
          {t("eventInfo.sessions.more", { count: hidden })}
        </p>
      ) : null}
      <p className={styles.hint}>{t("eventInfo.sessions.hint")}</p>
    </section>
  );
}
