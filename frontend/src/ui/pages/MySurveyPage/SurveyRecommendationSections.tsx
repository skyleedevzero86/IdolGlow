import { useCallback, useEffect, useRef, useState } from "react";
import { Link } from "react-router-dom";
import {
  type PersonalizedRecommendationItem,
  fetchPersonalizedRecommendations,
} from "../../../shared/data/productRecommendationApi";
import {
  type SurveyRecommendationResponse,
  type SurveyUsedSignal,
  type SurveyUsedSignalSource,
  type SurveyUsedSignalType,
  fetchMyLatestSurveyRecommendation,
} from "../../../shared/data/surveyFormUserApi";
import styles from "./MySurveyPage.module.css";
import { formatCurrencyNow, translateNow, useI18n } from "../../i18n/I18nProvider";
import type { MessageKey } from "../../i18n/messages";
import { useContentTranslations } from "../../i18n/useContentTranslations";
import type { TranslationLookup } from "../../../shared/data/contentTranslationApi";
import { TranslatedText } from "../../components/Translated/Translated";

const PERSONALIZED_SIZE = 6;
const PERSONALIZED_REASON_LINES = 3;
const LLM_POLL_INTERVAL_MS = 3000;
const LLM_POLL_LIMIT = 5;

const SIGNAL_TYPE_LABEL: Record<SurveyUsedSignalType, MessageKey> = {
  CONCEPT: "survey.signal.concept",
  IDOL: "survey.signal.idol",
  PLACE: "survey.signal.place",
  TAG: "survey.signal.tag",
  BEHAVIOR_TAG: "survey.signal.behaviorTag",
  VISIT_PERIOD: "survey.signal.visitPeriod",
};

const SIGNAL_SOURCE_LABEL: Record<SurveyUsedSignalSource, MessageKey> = {
  FORM: "survey.source.form",
  USER_SURVEY: "survey.source.userSurvey",
  ACTIVITY: "survey.source.activity",
};

function formatPrice(value: number): string {
  if (!Number.isFinite(value) || value <= 0) {
    return translateNow("product.priceInquiry");
  }
  return translateNow("survey.priceFrom", { price: formatCurrencyNow(Math.round(value)) });
}

export function RecommendationProductCard({
  item,
  maxReasons,
  translation,
}: {
  readonly item: PersonalizedRecommendationItem;
  readonly maxReasons: number;
  readonly translation?: TranslationLookup;
}) {
  const { t } = useI18n();
  const reasons = item.reasons.slice(0, maxReasons);
  return (
    <li className={styles.recoCard}>
      <Link to={`/products/${item.id}`} className={styles.recoLink}>
        <span className={styles.recoThumb}>
          {item.thumbnailUrl ? (
            <img src={item.thumbnailUrl} alt="" loading="lazy" />
          ) : null}
        </span>
        <span className={styles.recoBody}>
          <TranslatedText translation={translation} field="name" original={item.name} className={styles.recoName} />
          <span className={styles.recoPrice}>{formatPrice(item.minPrice)}</span>
          {reasons.length > 0 ? (
            <ul className={styles.recoReasons}>
              {reasons.map((reason) => (
                <li key={`${reason.code}-${reason.label}`}>{reason.label}</li>
              ))}
            </ul>
          ) : null}
        </span>
      </Link>
    </li>
  );
}

function UsedSignalChips({
  signals,
}: { readonly signals: readonly SurveyUsedSignal[] }) {
  const { t } = useI18n();
  if (signals.length === 0) {
    return null;
  }
  return (
    <div className={styles.signalBlock}>
      <p className={styles.signalHeading}>{t("survey.usedSignals")}</p>
      <ul className={styles.signalChips}>
        {signals.map((signal) => (
          <li
            key={`${signal.source}-${signal.type}`}
            className={styles.signalChip}
          >
            <strong>{t(SIGNAL_TYPE_LABEL[signal.type])}</strong>
            <span>{signal.values.join(", ")}</span>
            <em>{t(SIGNAL_SOURCE_LABEL[signal.source])}</em>
          </li>
        ))}
      </ul>
    </div>
  );
}

export function PersonalizedRecommendationSection({
  accessToken,
  hasUserSurvey,
  reloadKey,
  title,
  emptyMessage,
  className,
}: {
  readonly accessToken: string | null;
  readonly hasUserSurvey: boolean;
  readonly reloadKey: number;
  readonly title?: string;
  readonly emptyMessage?: string;
  readonly className?: string;
}) {
  const { t } = useI18n();
  const [items, setItems] = useState<readonly PersonalizedRecommendationItem[]>(
    [],
  );
  const productTranslations = useContentTranslations("PRODUCT", items.map((item) => item.id));
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const enabled = Boolean(accessToken) && hasUserSurvey;

  useEffect(() => {
    void reloadKey;
    if (!enabled || !accessToken) {
      setItems([]);
      return;
    }
    let cancelled = false;
    setLoading(true);
    setError(null);
    fetchPersonalizedRecommendations(accessToken, PERSONALIZED_SIZE)
      .then((next) => {
        if (!cancelled) setItems(next);
      })
      .catch((e: unknown) => {
        if (!cancelled) {
          setError(
            e instanceof Error ? e.message : t("survey.recoFailed"),
          );
        }
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [accessToken, enabled, reloadKey]);

  const popularFallback =
    items.length > 0 && items.every((item) => item.fallback === "POPULAR");

  return (
    <section className={className ? `${styles.recoSection} ${className}` : styles.recoSection}>
      <div className={styles.recoHeader}>
        <h2 className={styles.sectionHeading}>{title ?? t("survey.personalTitle")}</h2>
        <p className={styles.recoHint}>
          {t("survey.bookOnDetail")}
        </p>
      </div>
      {!enabled ? (
        <p className={styles.recoEmpty}>{emptyMessage ?? t("survey.personalEmpty")}</p>
      ) : loading ? (
        <p className={styles.recoEmpty}>{t("survey.recoLoading")}</p>
      ) : error ? (
        <p className={styles.error}>{error}</p>
      ) : items.length === 0 ? (
        <p className={styles.recoEmpty}>{t("survey.noProducts")}</p>
      ) : (
        <>
          {popularFallback ? (
            <p className={styles.recoNotice}>
              {t("survey.popularFallback")}
            </p>
          ) : null}
          <ul className={styles.recoGrid}>
            {items.map((item) => (
              <RecommendationProductCard
                key={item.id}
                item={item}
                maxReasons={PERSONALIZED_REASON_LINES}
                translation={productTranslations(item.id)}
              />
            ))}
          </ul>
        </>
      )}
    </section>
  );
}

export function FormRecommendationSection({
  accessToken,
  reloadKey,
}: {
  readonly accessToken: string;
  readonly reloadKey: number;
}) {
  const { t } = useI18n();
  const [result, setResult] = useState<SurveyRecommendationResponse | null>(
    null,
  );
  const productTranslations = useContentTranslations(
    "PRODUCT",
    (result?.recommendedProducts ?? []).map((item) => item.id),
  );
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const pollCount = useRef(0);

  const load = useCallback(
    async (silent: boolean) => {
      if (!silent) {
        setLoading(true);
        setError(null);
      }
      try {
        const next = await fetchMyLatestSurveyRecommendation(accessToken, true);
        setResult(next);
      } catch (e) {
        if (!silent) {
          setError(
            e instanceof Error ? e.message : t("survey.formRecoFailed"),
          );
        }
      } finally {
        if (!silent) setLoading(false);
      }
    },
    [accessToken],
  );

  useEffect(() => {
    void reloadKey;
    pollCount.current = 0;
    void load(false);
  }, [load, reloadKey]);

  useEffect(() => {
    if (!result?.llmPending || pollCount.current >= LLM_POLL_LIMIT) {
      return;
    }
    const timer = window.setTimeout(() => {
      pollCount.current += 1;
      void load(true);
    }, LLM_POLL_INTERVAL_MS);
    return () => window.clearTimeout(timer);
  }, [load, result]);

  if (loading) {
    return (
      <section className={styles.recoSection}>
        <p className={styles.recoEmpty}>{t("survey.formRecoLoading")}</p>
      </section>
    );
  }

  if (error) {
    return (
      <section className={styles.recoSection}>
        <p className={styles.error}>{error}</p>
        <button
          type="button"
          className={styles.secondaryButton}
          onClick={() => void load(false)}
        >
          {t("survey.reload")}
        </button>
      </section>
    );
  }

  if (!result) {
    return null;
  }

  const popularFallback =
    result.recommendedProducts.length > 0 &&
    result.recommendedProducts.every((item) => item.fallback === "POPULAR");

  return (
    <section className={styles.recoSection}>
      <div className={styles.recoHeader}>
        <p className={styles.boardKicker}>{t("survey.recoKicker")}</p>
        <h2 className={styles.resultTitle}>{result.title}</h2>
        {result.subtitle ? (
          <p className={styles.resultSub}>{result.subtitle}</p>
        ) : null}
      </div>
      {result.narrative ? (
        <p className={styles.resultNarrative}>{result.narrative}</p>
      ) : null}
      {result.llmPending ? (
        <p className={styles.recoHint}>{t("survey.polishing")}</p>
      ) : null}
      <UsedSignalChips signals={result.usedSignals} />

      <h3 className={styles.recoSubheading}>{t("survey.recoProducts")}</h3>
      {result.recommendedProducts.length === 0 ? (
        <p className={styles.recoEmpty}>{t("survey.noProducts")}</p>
      ) : (
        <>
          {popularFallback ? (
            <p className={styles.recoNotice}>
              {t("survey.popularFallback")}
            </p>
          ) : null}
          <ul className={styles.recoGrid}>
            {result.recommendedProducts.map((item) => (
              <RecommendationProductCard
                key={item.id}
                item={item}
                maxReasons={PERSONALIZED_REASON_LINES}
                translation={productTranslations(item.id)}
              />
            ))}
          </ul>
        </>
      )}

      {result.attractions.length > 0 ? (
        <>
          <h3 className={styles.recoSubheading}>{t("survey.nearbySpots")}</h3>
          <ol className={styles.attractionList}>
            {result.attractions.map((attraction) => (
              <li key={attraction.attractionCode}>
                <strong>{attraction.name}</strong>
                {attraction.signguName ? (
                  <span className={styles.attractionMeta}>
                    {attraction.signguName}
                  </span>
                ) : null}
                {attraction.reason ? (
                  <p className={styles.attractionReason}>{attraction.reason}</p>
                ) : null}
              </li>
            ))}
          </ol>
        </>
      ) : null}
    </section>
  );
}
