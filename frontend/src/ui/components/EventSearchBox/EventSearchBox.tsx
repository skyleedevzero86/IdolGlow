import { type FormEvent, useState } from "react";
import { Link } from "react-router-dom";
import { ApiError } from "../../../shared/data/apiClient";
import {
  type EventSearchItem,
  searchEvents,
} from "../../../shared/data/eventSearchApi";
import { useI18n } from "../../i18n/I18nProvider";
import styles from "./EventSearchBox.module.css";

const UNAVAILABLE_STATUS = 503;

const detailPath = (item: EventSearchItem): string | null =>
  item.source && item.sourceId
    ? `/event-info/${encodeURIComponent(item.source)}/${encodeURIComponent(item.sourceId)}`
    : null;

export function EventSearchBox() {
  const { t, formatDate } = useI18n();
  const [query, setQuery] = useState("");
  const [items, setItems] = useState<readonly EventSearchItem[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    const text = query.trim();
    if (text === "") return;
    setLoading(true);
    setError(null);
    try {
      setItems(await searchEvents(text));
    } catch (caught) {
      setItems(null);
      const unavailable =
        caught instanceof ApiError && caught.status === UNAVAILABLE_STATUS;
      setError(
        unavailable
          ? t("eventInfo.search.unavailable")
          : t("eventInfo.search.failed"),
      );
    } finally {
      setLoading(false);
    }
  };

  const period = (item: EventSearchItem): string =>
    [item.startDate, item.endDate]
      .filter((value): value is string => Boolean(value))
      .map((value) => formatDate(value))
      .join(" ~ ");

  return (
    <section className={styles.search} aria-label={t("eventInfo.search.label")}>
      <form className={styles.form} onSubmit={(event) => void submit(event)}>
        <input
          className={styles.field}
          type="search"
          value={query}
          onChange={(event) => setQuery(event.target.value)}
          placeholder={t("eventInfo.search.placeholder")}
          aria-label={t("eventInfo.search.label")}
        />
        <button
          className={styles.button}
          type="submit"
          disabled={loading || query.trim() === ""}
        >
          {t("eventInfo.search.submit")}
        </button>
      </form>
      {error ? <p className={styles.error}>{error}</p> : null}
      {items && items.length === 0 ? (
        <p className={styles.hint}>{t("eventInfo.search.empty")}</p>
      ) : null}
      {items && items.length > 0 ? (
        <>
          <p className={styles.hint}>
            {t("eventInfo.search.count", { count: items.length })}
          </p>
          <ul className={styles.list}>
            {items.map((item) => {
              const path = detailPath(item);
              return (
                <li key={item.globalId} className={styles.item}>
                  {path ? (
                    <Link className={styles.title} to={path}>
                      {item.title}
                    </Link>
                  ) : (
                    <span className={styles.title}>{item.title}</span>
                  )}
                  {item.title !== item.originalTitle ? (
                    <span className={styles.original} lang="ko">
                      {item.originalTitle}
                    </span>
                  ) : null}
                  <span className={styles.meta}>
                    {[item.venue, period(item)].filter(Boolean).join(" · ")}
                  </span>
                </li>
              );
            })}
          </ul>
        </>
      ) : null}
    </section>
  );
}
