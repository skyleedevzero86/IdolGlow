import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import {
  ApiError,
  apiErrorMessage,
  isAbortError,
} from "../../../shared/data/apiClient";
import {
  type IdolglowIssueDetail,
  fetchIdolglowIssue,
} from "../../../shared/data/idolglowPublicApi";
import styles from "./GlowTrendDetail.module.css";
import { useI18n } from "../../i18n/I18nProvider";

type LinkBuilder = (update: {
  readonly issue?: string | null;
  readonly article?: string | null;
}) => string;

type GlowTrendIssueDetailProps = {
  readonly issueSlug: string;
  readonly linkTo: LinkBuilder;
  readonly onBack: () => void;
};

export function GlowTrendIssueDetail({
  issueSlug,
  linkTo,
  onBack,
}: GlowTrendIssueDetailProps) {
  const { t } = useI18n();
  const [issue, setIssue] = useState<IdolglowIssueDetail | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setError(null);
    fetchIdolglowIssue(issueSlug, controller.signal)
      .then((response) => {
        setIssue(response);
        setLoading(false);
      })
      .catch((loadError: unknown) => {
        if (isAbortError(loadError)) return;
        setIssue(null);
        setError(
          loadError instanceof ApiError && loadError.status === 404
            ? t("glow.issueNotFound")
            : apiErrorMessage(loadError, t("glow.issueFailed")),
        );
        setLoading(false);
      });
    return () => controller.abort();
  }, [issueSlug]);

  return (
    <section className={styles.detail} aria-label={t("glow.issueDetail")}>
      <button type="button" className={styles.backButton} onClick={onBack}>
        {t("glow.backToTrends")}
      </button>

      {loading ? (
        <output className={styles.status}>{t("glow.issueLoading")}</output>
      ) : error || !issue ? (
        <p className={styles.status} role="alert">
          {error ?? t("glow.issueFailed")}
        </p>
      ) : (
        <>
          <header className={styles.issueHeader}>
            <div className={styles.issueCover}>
              <img src={issue.coverImageUrl} alt={t("glow.cover", { volume: issue.volume })} />
            </div>
            <div className={styles.issueIntro}>
              <p className={styles.meta}>
                <strong>Vol.{issue.volume}</strong>
                <span>{issue.issueDate}</span>
                <span>{t("glow.articleCount", { count: issue.articleCount })}</span>
              </p>
              <h2 className={styles.issueTitle}>{t("glow.trendVol", { volume: issue.volume })}</h2>
              <p className={styles.issueTeaser}>{issue.teaser}</p>
            </div>
          </header>

          <ul className={styles.cardGrid}>
            {issue.articles.map((article) => (
              <li key={article.slug} className={styles.card}>
                <Link
                  to={linkTo({ issue: issue.slug, article: article.slug })}
                  className={styles.cardLink}
                >
                  <span className={styles.cardImage}>
                    <img src={article.cardImageUrl} alt="" loading="lazy" />
                  </span>
                  <span className={styles.cardBody}>
                    <span className={styles.badges}>
                      <span className={styles.badge}>
                        {article.categoryLabel}
                      </span>
                      <span className={styles.badgeOutline}>
                        {article.formatLabel}
                      </span>
                    </span>
                    <strong className={styles.cardTitle}>
                      {article.title}
                    </strong>
                    <span className={styles.cardKicker}>{article.kicker}</span>
                    <span className={styles.cardSummary}>
                      {article.summary}
                    </span>
                  </span>
                </Link>
              </li>
            ))}
          </ul>
        </>
      )}
    </section>
  );
}

export default GlowTrendIssueDetail;
