import { useCallback, useEffect, useMemo, useState } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import {
  fetchPublicProductDetail,
  fetchPublicProductTourAttractions,
  type AdminProductDetail,
  type ProductTourAttractionItem,
  type ProductTourAttractionResult,
} from "../../../shared/data/adminBookingApi";
import {
  composeTourBaseYm,
  formatTourSpotLabel,
  getDefaultTourBaseYmSeoul,
  parseTourBaseYm,
  SEOUL_DISTRICT_SIGNGU_OPTIONS,
  TOUR_AREA_OPTIONS, formatTourBaseYmLabel } from "../../../shared/data/seoulTourDistrictOptions";
import { useAuth } from "../../../auth/AuthContext";
import { fetchUserSurvey, saveUserSurvey } from "../../../shared/data/userSurveyApi";
import { ContentComments } from "../../components/ContentComments/ContentComments";
import { useRecordContentView } from "../../hooks/useContentView";
import styles from "./ProductPublicDetailPage.module.css";
import { useI18n } from "../../i18n/I18nProvider";
import { useContentTranslations } from "../../i18n/useContentTranslations";
import { TranslatedText, TranslationStatusBar, useShowOriginal } from "../../components/Translated/Translated";

export function ProductPublicDetailPage() {
  const { t, formatCurrency } = useI18n();
  const { id } = useParams<{ id: string }>();
  const [showOriginal, toggleOriginal] = useShowOriginal();
  const productTranslation = useContentTranslations("PRODUCT", id ? [id] : [])(id);
  const { user, accessToken } = useAuth();
  const navigate = useNavigate();
  const [placeSaveState, setPlaceSaveState] = useState<
    { readonly kind: "idle" | "saving" | "done" | "needSurvey" | "error"; readonly message?: string }
  >({ kind: "idle" });
  const productId = useMemo(() => Number(id), [id]);
  const [product, setProduct] = useState<AdminProductDetail | null>(null);
  const [loading, setLoading] = useState(false);
  const productViewEntry = useMemo(
    () =>
      product
        ? {
            contentType: "PRODUCT" as const,
            contentKey: String(product.id),
            title: product.name,
            path: `/products/${product.id}`,
            imageUrl: product.thumbnailUrl ?? product.imageUrls[0] ?? null,
          }
        : null,
    [product],
  );
  useRecordContentView(productViewEntry);
  const [error, setError] = useState<string | null>(null);

  const [attractionData, setAttractionData] = useState<ProductTourAttractionResult | null>(null);
  const [attractionLoading, setAttractionLoading] = useState(false);
  const [attractionError, setAttractionError] = useState<string | null>(null);

  const defaultTourYm = useMemo(() => parseTourBaseYm(getDefaultTourBaseYmSeoul()), []);
  const [tourAreaCode, setTourAreaCode] = useState(TOUR_AREA_OPTIONS[0]?.areaCode ?? 11);
  const [tourSignguCode, setTourSignguCode] = useState(11530);
  const [tourYear, setTourYear] = useState(defaultTourYm?.year ?? new Date().getFullYear());
  const [tourMonth, setTourMonth] = useState(defaultTourYm?.month ?? 1);
  const [tourResultLimit, setTourResultLimit] = useState(200);
  const [pickedAttractions, setPickedAttractions] = useState<readonly ProductTourAttractionItem[]>([]);

  const tourYearOptions = useMemo(() => {
    const current = new Date().getFullYear();
    const years: number[] = [];
    for (let year = current + 1; year >= 2018; year -= 1) {
      years.push(year);
    }
    return years;
  }, []);

  useEffect(() => {
    if (!Number.isFinite(productId) || productId <= 0) {
      setError(t("product.invalidId"));
      setLoading(false);
      return;
    }

    const load = async () => {
      setLoading(true);
      setError(null);
      try {
        const productResponse = await fetchPublicProductDetail(productId);
        setProduct(productResponse);
      } catch (loadError) {
        setProduct(null);
        setError(
          loadError instanceof Error
            ? loadError.message
            : t("product.loadFailed"),
        );
      } finally {
        setLoading(false);
      }
    };

    void load();
  }, [productId]);

  const handleTourSearch = useCallback(async () => {
    if (!Number.isFinite(productId) || productId <= 0) {
      return;
    }
    const baseYm = composeTourBaseYm(tourYear, tourMonth);
    setAttractionLoading(true);
    setAttractionError(null);
    try {
      const response = await fetchPublicProductTourAttractions(
        productId,
        tourResultLimit,
        tourAreaCode,
        tourSignguCode,
        baseYm,
      );
      setAttractionData(response);
    } catch (loadError) {
      setAttractionData(null);
      setAttractionError(
        loadError instanceof Error
          ? loadError.message
          : t("product.tourFailed"),
      );
    } finally {
      setAttractionLoading(false);
    }
  }, [productId, tourAreaCode, tourMonth, tourResultLimit, tourSignguCode, tourYear]);

  const pickedCodeSet = useMemo(
    () => new Set(pickedAttractions.map(item => item.attractionCode)),
    [pickedAttractions],
  );

  const togglePickAttraction = useCallback((item: ProductTourAttractionItem) => {
    setPlaceSaveState(previous => (previous.kind === "done" ? { kind: "idle" } : previous));
    setPickedAttractions(previous => {
      const exists = previous.some(entry => entry.attractionCode === item.attractionCode);
      if (exists) {
        return previous.filter(entry => entry.attractionCode !== item.attractionCode);
      }
      return [...previous, item];
    });
  }, []);

  const removePickedAttraction = useCallback((attractionCode: string) => {
    setPickedAttractions(previous => previous.filter(entry => entry.attractionCode !== attractionCode));
  }, []);

  const clearPickedAttractions = useCallback(() => {
    setPickedAttractions([]);
  }, []);

  const addPickedToMySurvey = useCallback(async () => {
    if (!accessToken || pickedAttractions.length === 0) return;
    setPlaceSaveState({ kind: "saving" });
    try {
      const survey = await fetchUserSurvey(accessToken);
      if (!survey) {
        setPlaceSaveState({ kind: "needSurvey" });
        return;
      }
      const existing = survey.places.map(place => place.trim()).filter(Boolean);
      const additions = pickedAttractions.map(item => formatTourSpotLabel(item).trim()).filter(Boolean);
      const merged = Array.from(new Set([...existing, ...additions]));
      const addedCount = merged.length - new Set(existing).size;
      await saveUserSurvey(accessToken, {
        concept: survey.concept,
        idolName: survey.idolName,
        visitStartDate: survey.visitStartDate,
        visitEndDate: survey.visitEndDate,
        visitStartTime: survey.visitStartTime ?? null,
        visitEndTime: survey.visitEndTime ?? null,
        places: merged,
      });
      setPickedAttractions([]);
      setPlaceSaveState({
        kind: "done",
        message: addedCount > 0 ? t("product.added", { count: addedCount }) : t("product.alreadyAdded"),
      });
    } catch (saveError) {
      setPlaceSaveState({
        kind: "error",
        message: saveError instanceof Error ? saveError.message : t("product.saveFailed"),
      });
    }
  }, [accessToken, pickedAttractions]);

  return (
    <main className={styles.page}>
      <section className={styles.panel}>
        <div className={styles.panelBody}>
          <div className={styles.metaRow}>
            <Link to="/my-payments">{t("product.toPayments")}</Link>
          </div>
          {loading ? <p className={styles.helper}>{t("product.loading")}</p> : null}
          {error ? <p className={styles.error}>{error}</p> : null}
          {!loading && !error && product ? (
            <>
              <TranslatedText as="h1" className={styles.title} translation={productTranslation} field="name" original={product.name} showOriginal={showOriginal} />
              <TranslationStatusBar translation={productTranslation} showOriginal={showOriginal} onToggleOriginal={toggleOriginal} />
              <TranslatedText as="p" className={styles.description} translation={productTranslation} field="description" original={product.description} showOriginal={showOriginal} />
              <div className={styles.metaRow}>
                <span className={styles.chip}>
                  {t("product.minPrice", { price: formatCurrency(product.minPrice) })}
                </span>
                <span className={styles.chip}>
                  {t("product.totalPrice", { price: formatCurrency(product.totalPrice) })}
                </span>
                <span className={styles.chip}>
                  {t("product.tags", { tags: product.tagNames.length > 0 ? product.tagNames.join(", ") : t("article.none") })}
                </span>
              </div>
            </>
          ) : null}
        </div>
      </section>

      {!loading && !error && product ? (
        <section className={styles.panel}>
          <div className={styles.panelBody}>
            <h2 className={styles.title}>{t("product.tourTitle")}</h2>
            <div className={styles.tourFilterTopSpacer} aria-hidden />
            <div className={styles.tourFilterGrid}>
              <div className={styles.tourFilterField}>
                <select
                  className={styles.select}
                  aria-label={t("product.region")}
                  value={tourAreaCode}
                  onChange={event => setTourAreaCode(Number(event.target.value))}
                >
                  {TOUR_AREA_OPTIONS.map(option => (
                    <option key={option.areaCode} value={option.areaCode}>
                      {option.label}
                    </option>
                  ))}
                </select>
              </div>
              <div className={styles.tourFilterField}>
                <select
                  className={styles.select}
                  aria-label={t("product.district")}
                  value={tourSignguCode}
                  onChange={event => setTourSignguCode(Number(event.target.value))}
                >
                  {SEOUL_DISTRICT_SIGNGU_OPTIONS.map(option => (
                    <option key={option.signguCode} value={option.signguCode}>
                      {option.label}
                    </option>
                  ))}
                </select>
              </div>
              <div className={styles.tourFilterField}>
                <select
                  className={styles.select}
                  aria-label={t("product.baseYear")}
                  value={tourYear}
                  onChange={event => setTourYear(Number(event.target.value))}
                >
                  {tourYearOptions.map(year => (
                    <option key={year} value={year}>
                      {t("product.year", { year })}
                    </option>
                  ))}
                </select>
              </div>
              <div className={styles.tourFilterField}>
                <select
                  className={styles.select}
                  aria-label={t("product.baseMonth")}
                  value={tourMonth}
                  onChange={event => setTourMonth(Number(event.target.value))}
                >
                  {Array.from({ length: 12 }, (_, index) => index + 1).map(month => (
                    <option key={month} value={month}>
                      {t("product.month", { month: String(month).padStart(2, "0") })}
                    </option>
                  ))}
                </select>
              </div>
              <div className={styles.tourFilterField}>
                <select
                  className={styles.select}
                  aria-label={t("product.maxCount")}
                  value={tourResultLimit}
                  onChange={event => setTourResultLimit(Number(event.target.value))}
                >
                  {[50, 100, 200, 500, 1000].map(limit => (
                    <option key={limit} value={limit}>
                      {t("product.limit", { count: limit })}
                    </option>
                  ))}
                </select>
              </div>
              <button
                type="button"
                className={styles.primaryButton}
                onClick={() => void handleTourSearch()}
                disabled={attractionLoading}
              >
                {attractionLoading ? t("product.searching") : t("product.search")}
              </button>
            </div>
            {attractionLoading ? <p className={styles.helper}>{t("product.tourLoading")}</p> : null}
            {!attractionLoading && attractionError ? <p className={styles.error}>{attractionError}</p> : null}
            {!attractionLoading && !attractionError && !attractionData ? (
              <p className={styles.tourSearchPrompt}>{t("product.tourPrompt")}</p>
            ) : null}
            {placeSaveState.kind === "done" ? (
              <div className={styles.tourSavedPanel}>
                <p className={styles.tourSavedMessage}>{t("product.savedAsk", { message: placeSaveState.message ?? "" })}</p>
                <div className={styles.tourPickedActions}>
                  <button type="button" className={styles.primaryButton} onClick={() => navigate("/user/glow-recommendation")}>
                    {t("product.goGlow")}
                  </button>
                  <button type="button" className={styles.ghostButton} onClick={() => setPlaceSaveState({ kind: "idle" })}>
                    {t("product.keepAdding")}
                  </button>
                </div>
              </div>
            ) : null}
            {pickedAttractions.length > 0 ? (
              <div className={styles.tourPickedPanel}>
                <div className={styles.tourPickedHeader}>
                  <span className={styles.tourPickedTitle}>{t("product.picked", { count: pickedAttractions.length })}</span>
                  <div className={styles.tourPickedActions}>
                    {user && accessToken ? (
                      <button
                        type="button"
                        className={styles.primaryButton}
                        disabled={placeSaveState.kind === "saving"}
                        onClick={() => void addPickedToMySurvey()}
                      >
                        {placeSaveState.kind === "saving" ? t("product.adding") : t("product.addToMine")}
                      </button>
                    ) : null}
                    <button type="button" className={styles.ghostButton} onClick={() => clearPickedAttractions()}>
                      {t("product.clearPicked")}
                    </button>
                  </div>
                </div>
                {!user || !accessToken ? (
                  <p className={styles.tourPickedNote}>{t("product.loginToSave")}</p>
                ) : null}
                {placeSaveState.kind === "needSurvey" ? (
                  <p className={styles.tourPickedNote}>
                    {t("product.needSurvey")} <Link to="/user/glow-recommendation">{t("product.needSurveyLink")}</Link>
                  </p>
                ) : null}
                {placeSaveState.kind === "error" ? <p className={styles.error}>{placeSaveState.message}</p> : null}
                <ul className={styles.tourPickedList}>
                  {pickedAttractions.map(item => (
                    <li key={item.attractionCode} className={styles.tourPickedRow}>
                      <span className={styles.tourPickedLabel}>{formatTourSpotLabel(item)}</span>
                      <button
                        type="button"
                        className={styles.tourPickedRemove}
                        onClick={() => removePickedAttraction(item.attractionCode)}
                      >
                        {t("product.remove")}
                      </button>
                    </li>
                  ))}
                </ul>
              </div>
            ) : null}
            {!attractionLoading && !attractionError && attractionData ? (
              <>
                {attractionData.requestedBaseYm && attractionData.requestedBaseYm !== attractionData.baseYm ? (
                  <p className={styles.helper}>
                    {t("product.baseFallback", {
                      requested: formatTourBaseYmLabel(attractionData.requestedBaseYm),
                      used: formatTourBaseYmLabel(attractionData.baseYm),
                    })}
                  </p>
                ) : null}
                {attractionData.attractions.length === 0 ? (
                  <p className={styles.empty}>
                    {t("product.noTour")}
                  </p>
                ) : (
                  <ul className={styles.tourAddressList}>
                    {attractionData.attractions.map(item => {
                      const selected = pickedCodeSet.has(item.attractionCode);
                      return (
                        <li key={item.attractionCode}>
                          <button
                            type="button"
                            className={selected ? `${styles.tourAddressButton} ${styles.tourAddressButtonActive}` : styles.tourAddressButton}
                            onClick={() => togglePickAttraction(item)}
                          >
                            {formatTourSpotLabel(item)}
                          </button>
                        </li>
                      );
                    })}
                  </ul>
                )}
              </>
            ) : null}
          </div>
        </section>
      ) : null}

      {!loading && !error && product ? (
        <ContentComments
          targetType="PRODUCT"
          targetKey={String(product.id)}
          targetTitle={product.name}
          targetPath={`/products/${product.id}`}
        />
      ) : null}
    </main>
  );
}

export default ProductPublicDetailPage;
