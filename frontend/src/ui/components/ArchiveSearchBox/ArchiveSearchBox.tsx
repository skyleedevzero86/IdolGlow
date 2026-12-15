import { type FormEvent, useState } from "react";
import { Link } from "react-router-dom";
import { apiErrorMessage } from "../../../shared/data/apiClient";
import {
  ARCHIVE_SEARCH_MAX_LENGTH,
  type ArchiveSearchResult,
  archiveSearchLengthOf,
} from "../../../shared/data/archiveSearchApi";
import { useI18n } from "../../i18n/I18nProvider";
import styles from "./ArchiveSearchBox.module.css";

type ArchiveSearchBoxProps = {
  readonly search: (query: string) => Promise<readonly ArchiveSearchResult[]>;
};

export function ArchiveSearchBox({ search }: ArchiveSearchBoxProps) {
  const { t } = useI18n();
  const [query, setQuery] = useState("");
  const [items, setItems] = useState<readonly ArchiveSearchResult[] | null>(
    null,
  );
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const run = async (text: string) => {
    setLoading(true);
    setError(null);
    try {
      setItems(await search(text));
    } catch (caught) {
      console.warn("아카이브 검색에 실패했습니다.", caught);
      setItems(null);
      setError(apiErrorMessage(caught, t("archiveSearch.failed")));
    } finally {
      setLoading(false);
    }
  };

  const submit = (event: FormEvent) => {
    event.preventDefault();
    const text = query.trim();
    if (text === "") return;
    if (archiveSearchLengthOf(text) > ARCHIVE_SEARCH_MAX_LENGTH) {
      setItems(null);
      setError(t("apiError.ARCHIVE_SEARCH_QUERY_INVALID"));
      return;
    }
    void run(text);
  };

  const clear = () => {
    setQuery("");
    setItems(null);
    setError(null);
  };

  return (
    <section className={styles.search} aria-label={t("archiveSearch.label")}>
      <form className={styles.form} onSubmit={submit}>
        <input
          className={styles.field}
          type="search"
          value={query}
          onChange={(event) => setQuery(event.target.value)}
          placeholder={t("archiveSearch.placeholder")}
          aria-label={t("archiveSearch.label")}
        />
        <button
          className={styles.button}
          type="submit"
          disabled={loading || query.trim() === ""}
        >
          {loading ? t("common.loading") : t("archiveSearch.submit")}
        </button>
        {items || error ? (
          <button className={styles.clear} type="button" onClick={clear}>
            {t("archiveSearch.clear")}
          </button>
        ) : null}
      </form>
      {error ? (
        <p className={styles.error} role="alert">
          {error}
        </p>
      ) : null}
      {items ? (
        <output className={styles.hint}>
          {items.length === 0
            ? t("archiveSearch.empty")
            : t("archiveSearch.count", { count: items.length })}
        </output>
      ) : null}
      {items && items.length > 0 ? (
        <ul className={styles.list}>
          {items.map((item) => (
            <li key={item.key} className={styles.item}>
              <div className={styles.head}>
                <span className={styles.kind}>
                  {t(
                    item.kind === "school"
                      ? "archiveSearch.kind.school"
                      : "archiveSearch.kind.article",
                  )}
                </span>
                {item.membersOnly ? (
                  <span className={styles.badge}>
                    {t("archiveSearch.membersOnly")}
                  </span>
                ) : null}
                {item.published ? null : (
                  <span className={styles.badge}>
                    {t("archiveSearch.unpublished")}
                  </span>
                )}
                <Link className={styles.title} to={item.path}>
                  {item.title}
                </Link>
              </div>
              {item.summary ? (
                <p className={styles.summary}>{item.summary}</p>
              ) : null}
              {item.tags.length > 0 ? (
                <p className={styles.tags}>
                  {item.tags.map((tag) => `#${tag}`).join(" ")}
                </p>
              ) : null}
            </li>
          ))}
        </ul>
      ) : null}
    </section>
  );
}
