import { useCallback, useEffect, useMemo, useRef, useState, type FormEvent } from 'react';
import { useAuth } from '../../../auth/AuthContext';
import {
  fetchAdminProduct,
  fetchAdminProducts,
  fetchProductTourAttractions,
  type AdminProductSummary,
  type ProductTourAttractionItem,
  type ProductTourAttractionResult,
} from '../../../shared/data/adminBookingApi';
import { clearAdminSurveyPlaces, fetchAdminSurvey, upsertAdminSurvey, type SurveyConceptType } from '../../../shared/data/surveyAdminApi';
import { USER_SURVEY_CONCEPT_OPTIONS } from '../../../shared/data/userSurveyApi';
import {
  composeTourBaseYm,
  formatTourSpotLabel,
  SEOUL_DISTRICT_SIGNGU_OPTIONS,
  TOUR_AREA_OPTIONS, formatTourBaseYmLabel } from '../../../shared/data/seoulTourDistrictOptions';
import { AdminMarketingShell } from '../AdminMarketingPage/AdminMarketingShell';
import { PersonalizedRecommendationSection } from '../MySurveyPage/SurveyRecommendationSections';
import shellStyles from '../AdminMarketingPage/AdminMarketingPage.module.css';
import shellToolbar from '../AdminUsersPage/AdminUsersShellToolbar.module.css';
import styles from './AdminGlowRecommendationPage.module.css';
import { useI18n } from '../../i18n/I18nProvider';

const ISO_YMD = /^\d{4}-\d{2}-\d{2}$/;
const TOUR_FALLBACK_SIZE = 20;
const DEFAULT_TOUR_SIGNGU_CODE = 11530;
const TIME_SLOT_OPTIONS = Array.from({ length: 31 }, (_, index) => {
  const totalMinutes = (9 * 60) + (index * 30);
  const hours = Math.floor(totalMinutes / 60);
  const minutes = totalMinutes % 60;
  return `${String(hours).padStart(2, '0')}:${String(minutes).padStart(2, '0')}`;
});

function sanitizeVisitDateTyping(raw: string): string {
  const digits = raw.replace(/\D/g, '').slice(0, 8);
  if (digits.length <= 4) return digits;
  if (digits.length <= 6) return `${digits.slice(0, 4)}-${digits.slice(4)}`;
  return `${digits.slice(0, 4)}-${digits.slice(4, 6)}-${digits.slice(6, 8)}`;
}

function isValidIsoYmd(value: string): boolean {
  if (!ISO_YMD.test(value)) return false;
  const [y, mo, d] = value.split('-').map(Number);
  const dt = new Date(y, mo - 1, d);
  return dt.getFullYear() === y && dt.getMonth() === mo - 1 && dt.getDate() === d;
}

type GlowPlaceRow = { readonly id: string; readonly label: string };

function dedupeLabels(labels: readonly string[]): string[] {
  const seen = new Set<string>();
  const out: string[] = [];
  for (const raw of labels) {
    const label = raw.trim();
    if (!label || seen.has(label)) continue;
    seen.add(label);
    out.push(label);
  }
  return out;
}

function dedupeAttractions(items: readonly ProductTourAttractionItem[]): ProductTourAttractionItem[] {
  const seen = new Set<string>();
  const out: ProductTourAttractionItem[] = [];
  for (const item of items) {
    const key = `${item.attractionCode}|${formatTourSpotLabel(item).trim()}`;
    if (seen.has(key)) continue;
    seen.add(key);
    out.push(item);
  }
  return out;
}

function limitFallbackAttractions(result: ProductTourAttractionResult): ProductTourAttractionResult {
  return { ...result, attractions: result.attractions.slice(0, TOUR_FALLBACK_SIZE) };
}

function resolveBaseYmOrNull(year: number | null, month: number | null): string | null {
  if (year == null || month == null) return null;
  return composeTourBaseYm(year, month);
}

export function AdminGlowRecommendationPage() {
  const { t } = useI18n();
  const { accessToken, authReady, user } = useAuth();
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [message, setMessage] = useState<string | null>(null);

  const [surveyId, setSurveyId] = useState<number | null>(null);
  const [concept, setConcept] = useState<SurveyConceptType | ''>('');
  const [idolName, setIdolName] = useState('');
  const [visitStartDate, setVisitStartDate] = useState('');
  const [visitEndDate, setVisitEndDate] = useState('');
  const [visitStartTime, setVisitStartTime] = useState('09:00');
  const [visitEndTime, setVisitEndTime] = useState('24:00');
  const [placeRows, setPlaceRows] = useState<GlowPlaceRow[]>([]);
  const [presetRows, setPresetRows] = useState<GlowPlaceRow[]>([]);

  const [products, setProducts] = useState<readonly AdminProductSummary[]>([]);
  const [referenceProductId, setReferenceProductId] = useState<number | null>(null);
  const [tourAreaCode, setTourAreaCode] = useState(TOUR_AREA_OPTIONS[0]?.areaCode ?? 11);
  const [tourSignguCode, setTourSignguCode] = useState<number | null>(null);
  const [tourYear, setTourYear] = useState<number | null>(null);
  const [tourMonth, setTourMonth] = useState<number | null>(null);
  const [attractionData, setAttractionData] = useState<ProductTourAttractionResult | null>(null);
  const [attractionLoading, setAttractionLoading] = useState(false);
  const [attractionError, setAttractionError] = useState<string | null>(null);
  const [productTourPicks, setProductTourPicks] = useState<readonly ProductTourAttractionItem[]>([]);
  const [showOnlyRegisteredPicks, setShowOnlyRegisteredPicks] = useState(false);
  const [hasSearched, setHasSearched] = useState(false);
  const [tourFallback, setTourFallback] = useState(false);
  const [recommendationReloadKey, setRecommendationReloadKey] = useState(0);

  const placeRowIdSeq = useRef(0);
  const nextPlaceRowId = useCallback(() => {
    placeRowIdSeq.current += 1;
    return `glow-place-${placeRowIdSeq.current}`;
  }, []);

  const surveyPlacesHydratedKey = useRef<string | null>(null);
  const surveyFormHydratedKey = useRef<string | null>(null);

  const tourYearOptions = useMemo(() => {
    const current = new Date().getFullYear();
    const years: number[] = [];
    for (let year = current + 1; year >= 2018; year -= 1) {
      years.push(year);
    }
    return years;
  }, []);

  useEffect(() => {
    if (!authReady || !accessToken || !user) return;
    let cancelled = false;

    const load = async () => {
      setLoading(true);
      setError(null);
      setMessage(null);
      try {
        const [survey, productList] = await Promise.all([
          fetchAdminSurvey(accessToken),
          fetchAdminProducts(accessToken),
        ]);
        if (cancelled) return;

        setProducts(productList);
        setReferenceProductId(prev =>
          prev != null && productList.some(product => product.id === prev) ? prev : null,
        );

        if (!survey) {
          setSurveyId(null);
          setConcept('');
          setIdolName('');
          setVisitStartDate('');
          setVisitEndDate('');
          setVisitStartTime('09:00');
          setVisitEndTime('24:00');
          setPlaceRows([]);
          setPresetRows([]);
          surveyPlacesHydratedKey.current = null;
          surveyFormHydratedKey.current = null;
          return;
        }

        setSurveyId(survey.id);

        const hydrateKey = `${user?.id ?? ''}|${survey.id}`;
        if (surveyFormHydratedKey.current !== hydrateKey) {
          surveyFormHydratedKey.current = hydrateKey;
          setConcept(survey.concept);
          setIdolName(survey.idolName);
          setVisitStartDate(survey.visitStartDate);
          setVisitEndDate(survey.visitEndDate);
          setVisitStartTime(survey.visitStartTime ?? '09:00');
          setVisitEndTime(survey.visitEndTime ?? '24:00');
        }
        if (surveyPlacesHydratedKey.current !== hydrateKey) {
          surveyPlacesHydratedKey.current = hydrateKey;
          const hydratedRows = dedupeLabels(survey.places).map(label => ({ id: nextPlaceRowId(), label }));
          setPlaceRows(hydratedRows);
          setPresetRows(hydratedRows);
        }
      } catch (e) {
        if (!cancelled) setError(e instanceof Error ? e.message : t("survey.travelLoadFailed"));
      } finally {
        if (!cancelled) setLoading(false);
      }
    };

    void load();
    return () => {
      cancelled = true;
    };
  }, [accessToken, authReady, user?.role, user?.id, nextPlaceRowId]);

  useEffect(() => {
    if (!authReady || !accessToken || !user || !referenceProductId) {
      setProductTourPicks([]);
      setShowOnlyRegisteredPicks(false);
      return;
    }
    let cancelled = false;
    void (async () => {
      try {
        const detail = await fetchAdminProduct(accessToken, referenceProductId);
        if (cancelled) return;
        setProductTourPicks(detail.tourAttractionPicks ?? []);
        setShowOnlyRegisteredPicks(false);
      } catch {
        if (!cancelled) {
          setProductTourPicks([]);
          setShowOnlyRegisteredPicks(false);
        }
      }
    })();
    return () => {
      cancelled = true;
    };
  }, [accessToken, authReady, user?.role, referenceProductId]);

  const hasFixedProductPicks = productTourPicks.length > 0;
  const isAllSelectionMode =
    referenceProductId == null &&
    tourSignguCode == null &&
    tourYear == null &&
    tourMonth == null;

  const registeredPickCodes = useMemo(
    () => new Set(productTourPicks.map(p => p.attractionCode).filter(Boolean)),
    [productTourPicks],
  );

  const displayedAttractions = useMemo(() => {
    if (!attractionData) return [];
    const list = [...attractionData.attractions];
    const labelOf = (item: ProductTourAttractionItem) => formatTourSpotLabel(item).trim();
    const isRegistered = (item: ProductTourAttractionItem) =>
      registeredPickCodes.has(item.attractionCode) ||
      productTourPicks.some(p => labelOf(p) === labelOf(item));

    if (showOnlyRegisteredPicks) {
      return list.filter(isRegistered);
    }
    return list.sort((a, b) => {
      const pa = isRegistered(a) ? 0 : 1;
      const pb = isRegistered(b) ? 0 : 1;
      if (pa !== pb) return pa - pb;
      return a.rank - b.rank;
    });
  }, [attractionData, productTourPicks, registeredPickCodes, showOnlyRegisteredPicks]);

  const displayedAttractionLabelSet = useMemo(
    () => new Set(displayedAttractions.map(item => formatTourSpotLabel(item).trim()).filter(Boolean)),
    [displayedAttractions],
  );
  const presetLabelSet = useMemo(
    () => new Set(presetRows.map(row => row.label.trim()).filter(Boolean)),
    [presetRows],
  );
  const presetRowsOutsideResults = useMemo(
    () => presetRows.filter(row => !displayedAttractionLabelSet.has(row.label.trim())),
    [displayedAttractionLabelSet, presetRows],
  );

  const visiblePickedRows = useMemo(() => {
    if (!hasSearched) {
      return [];
    }
    const hasAnyCondition =
      referenceProductId != null ||
      tourSignguCode != null ||
      tourYear != null ||
      tourMonth != null;
    if (hasAnyCondition) {
      return placeRows.filter(row => displayedAttractionLabelSet.has(row.label.trim()));
    }
    return placeRows;
  }, [displayedAttractionLabelSet, hasSearched, placeRows, referenceProductId, tourMonth, tourSignguCode, tourYear]);

  const handleTourSearch = async () => {
    if (!authReady || !user || !accessToken) return;
    setHasSearched(true);
    setAttractionError(null);
    setAttractionLoading(true);
    setTourFallback(false);
    const baseYm = resolveBaseYmOrNull(tourYear, tourMonth);
    const signguCode = tourSignguCode ?? DEFAULT_TOUR_SIGNGU_CODE;
    const hasConditionFilter = tourSignguCode != null || baseYm != null;
    const fetchAttractions = (productId: number, size: number) =>
      fetchProductTourAttractions(accessToken, productId, size, tourAreaCode, signguCode, baseYm ?? undefined);
    const showFallback = (result: ProductTourAttractionResult) => {
      setAttractionData(limitFallbackAttractions(result));
      setTourFallback(true);
    };

    try {
      if (!referenceProductId) {
        const details = await Promise.all(products.map(product => fetchAdminProduct(accessToken, product.id)));
        const picksByProduct = details
          .map(detail => ({ productId: detail.id, picks: detail.tourAttractionPicks ?? [] }))
          .filter(entry => entry.picks.length > 0);

        let picks: ProductTourAttractionItem[];
        if (!hasConditionFilter) {
          picks = dedupeAttractions(picksByProduct.flatMap(entry => entry.picks));
        } else {
          const filtered = await Promise.all(
            picksByProduct.map(async entry => {
              const fromApi = await fetchAttractions(entry.productId, 1000);
              const allowedCodes = new Set(fromApi.attractions.map(item => item.attractionCode));
              return entry.picks.filter(item => allowedCodes.has(item.attractionCode));
            }),
          );
          picks = dedupeAttractions(filtered.flat());
        }

        const fallbackProductId = products[0]?.id;
        if (picks.length === 0 && !showOnlyRegisteredPicks && fallbackProductId != null) {
          showFallback(await fetchAttractions(fallbackProductId, TOUR_FALLBACK_SIZE));
          return;
        }

        setAttractionData({
          productId: 0,
          productName: t('glowReco.all'),
          district: '',
          areaCode: tourAreaCode,
          signguCode: tourSignguCode ?? 0,
          baseYm: baseYm ?? '',
          attractions: picks,
        });
        return;
      }

      const productName = products.find(p => p.id === referenceProductId)?.name ?? '';
      if (hasFixedProductPicks) {
        const base: ProductTourAttractionResult = {
          productId: referenceProductId,
          productName,
          district: '',
          areaCode: tourAreaCode,
          signguCode: tourSignguCode ?? 0,
          baseYm: baseYm ?? '',
          attractions: [...productTourPicks],
        };
        if (!hasConditionFilter) {
          setAttractionData(base);
          return;
        }
        const filtered = await fetchAttractions(referenceProductId, 1000);
        const allowedCodes = new Set(filtered.attractions.map(item => item.attractionCode));
        const matched = productTourPicks.filter(item => allowedCodes.has(item.attractionCode));
        if (matched.length === 0 && !showOnlyRegisteredPicks) {
          showFallback(filtered);
          return;
        }
        setAttractionData({
          ...base,
          baseYm: filtered.baseYm,
          requestedBaseYm: filtered.requestedBaseYm,
          attractions: matched,
        });
        return;
      }

      if (showOnlyRegisteredPicks) {
        setAttractionData({
          productId: referenceProductId,
          productName,
          district: '',
          areaCode: tourAreaCode,
          signguCode: tourSignguCode ?? 0,
          baseYm: baseYm ?? '',
          attractions: [],
        });
        return;
      }
      showFallback(await fetchAttractions(referenceProductId, TOUR_FALLBACK_SIZE));
    } catch (e) {
      setAttractionData(null);
      setTourFallback(false);
      setAttractionError(e instanceof Error ? e.message : t("glowReco.attractionFailed"));
    } finally {
      setAttractionLoading(false);
    }
  };

  const togglePresetAttraction = (item: ProductTourAttractionItem) => {
    const label = formatTourSpotLabel(item).trim();
    if (!label) return;
    if (presetLabelSet.has(label)) {
      setPresetRows(previous => previous.filter(row => row.label.trim() !== label));
      setPlaceRows(previous => previous.filter(row => row.label.trim() !== label));
      return;
    }
    const row = { id: nextPlaceRowId(), label };
    setPresetRows(previous => [...previous, row]);
    setPlaceRows(previous => (previous.some(existing => existing.label.trim() === label) ? previous : [...previous, row]));
  };

  const applyProductRegisteredPicksToPlaces = () => {
    const labels = dedupeLabels(productTourPicks.map(p => formatTourSpotLabel(p)));
    const nextRows = labels.map(label => ({ id: nextPlaceRowId(), label }));
    setPlaceRows(nextRows);
    setPresetRows(nextRows);
  };

  const addProductPickToPlaces = (pick: ProductTourAttractionItem) => {
    const label = formatTourSpotLabel(pick).trim();
    if (!label) return;
    setPlaceRows(previous => {
      if (previous.some(row => row.label.trim() === label)) return previous;
      const next = [...previous, { id: nextPlaceRowId(), label }];
      setPresetRows(next);
      return next;
    });
  };

  const cancelPresetRowByLabel = (label: string) => {
    setPresetRows(previous => {
      const index = previous.findIndex(row => row.label.trim() === label.trim());
      if (index < 0) return previous;
      return previous.filter((_, i) => i !== index);
    });
  };

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (!accessToken) return;

    const places = dedupeLabels(presetRows.map(p => p.label));
    if (!concept) return setError(t("glowReco.conceptRequired"));
    if (!idolName.trim()) return setError(t("survey.idolRequired"));
    const start = visitStartDate.trim();
    const end = visitEndDate.trim();
    if (!start || !end) return setError(t("glowReco.datesRequired"));
    if (!isValidIsoYmd(start) || !isValidIsoYmd(end)) {
      return setError(t("glowReco.dateFormat"));
    }
    if (end < start) return setError(t("glowReco.endAfterStart"));

    setSaving(true);
    setError(null);
    setMessage(null);
    try {
      if (places.length === 0) {
        await clearAdminSurveyPlaces(accessToken);
        setPlaceRows([]);
        setPresetRows([]);
        setMessage(t("glowReco.cleared"));
        setRecommendationReloadKey(key => key + 1);
        return;
      }
      const res = await upsertAdminSurvey(accessToken, {
        concept: concept as SurveyConceptType,
        idolName: idolName.trim(),
        visitStartDate: start,
        visitEndDate: end,
        visitStartTime,
        visitEndTime,
        places,
      });
      setSurveyId(res.id);
      surveyPlacesHydratedKey.current = `${user?.id ?? ''}|${res.id}`;
      setMessage(t("survey.travelSaved"));
      setRecommendationReloadKey(key => key + 1);
    } catch (e) {
      setError(e instanceof Error ? e.message : t("userinfo.saveFailed"));
    } finally {
      setSaving(false);
    }
  };

  if (!authReady) return <main className={shellStyles.page}><div className={shellStyles.loading}>{t("glowReco.checkingLogin")}</div></main>;
  if (!accessToken || !user) return <main className={shellStyles.page}><div className={shellStyles.denied}>{t("glowReco.membersOnly")}</div></main>;

  return (
    <AdminMarketingShell
      currentPath="/user/glow-recommendation"
      title={t("glowReco.title")}
      description=""
      classNames={{
        toolbarCard: shellToolbar.toolbarCard,
        header: shellToolbar.header,
        title: shellToolbar.title,
        statusText: shellToolbar.statusText,
      }}
      statusText={error ? error : loading ? t("glowReco.travelLoading") : null}
      stats={[]}
    >
      <div className={styles.container}>
        <div className={styles.sheet}>
          <form className={styles.form} onSubmit={handleSubmit}>
            <section className={styles.panel}>
              <div className={styles.panelHeader}><h2 className={styles.panelTitle}>{t("glowReco.travel")}</h2></div>

              <div className={styles.formBody}>
                <label className={`${styles.field} ${styles.fullWidth}`}>
                <span className={styles.label}>{t("survey.concept")}</span>
                <select className={styles.select} value={concept} onChange={e => setConcept((e.target.value || '') as SurveyConceptType | '')}>
                  <option value="">{t("glowReco.all")}</option>
                  {USER_SURVEY_CONCEPT_OPTIONS.map(option => <option key={option.value} value={option.value}>{option.label}</option>)}
                </select>
                </label>

                <label className={`${styles.field} ${styles.fullWidth}`}>
                <span className={styles.label}>{t("glowReco.idolGroup")}</span>
                <input className={styles.input} value={idolName} onChange={e => setIdolName(e.target.value)} />
                </label>

                <div className={styles.gridTwo}>
                <label className={styles.field}>
                  <span className={styles.label}>{t("survey.visitStart")}</span>
                  <input
                    className={styles.input}
                    type="date"
                    value={visitStartDate}
                    onChange={e => setVisitStartDate(e.target.value)}
                  />
                </label>
                <label className={styles.field}>
                  <span className={styles.label}>{t("survey.visitEnd")}</span>
                  <input
                    className={styles.input}
                    type="date"
                    value={visitEndDate}
                    onChange={e => setVisitEndDate(e.target.value)}
                  />
                </label>
                </div>
                <div className={styles.gridTwo}>
                  <label className={styles.field}>
                    <span className={styles.label}>{t("glowReco.startTime")}</span>
                    <div className={styles.timeButtonGroup} role="group" aria-label={t("glowReco.startTime")}>
                      {TIME_SLOT_OPTIONS.map(time => (
                        <button
                          key={`start-${time}`}
                          type="button"
                          className={`${styles.timeButton} ${visitStartTime === time ? styles.timeButtonActive : ''}`}
                          onClick={() => setVisitStartTime(time)}
                        >
                          {time}
                        </button>
                      ))}
                    </div>
                  </label>
                  <label className={styles.field}>
                    <span className={styles.label}>{t("glowReco.endTime")}</span>
                    <div className={styles.timeButtonGroup} role="group" aria-label={t("glowReco.endTime")}>
                      {TIME_SLOT_OPTIONS.map(time => (
                        <button
                          key={`end-${time}`}
                          type="button"
                          className={`${styles.timeButton} ${visitEndTime === time ? styles.timeButtonActive : ''}`}
                          onClick={() => setVisitEndTime(time)}
                        >
                          {time}
                        </button>
                      ))}
                    </div>
                  </label>
                </div>
                <div className={styles.glowTourSection}>
                <h3 className={styles.glowTourTitle}>{t("glowReco.pickTaste")}</h3>
                <div className={styles.glowTourFilterGrid}>
                  <div className={styles.glowTourFilterField}>
                    <select
                      className={styles.select}
                      aria-label={t("glowReco.baseProduct")}
                      value={referenceProductId ?? ''}
                      onChange={e => {
                        const nextValue = e.target.value.trim();
                        const nextProductId = nextValue ? Number(nextValue) : null;
                        setReferenceProductId(nextProductId);
                        if (nextProductId == null) {
                          setTourSignguCode(null);
                          setTourYear(null);
                          setTourMonth(null);
                        } else {
                          setTourSignguCode(prev => prev ?? 11530);
                          setTourYear(prev => prev ?? new Date().getFullYear());
                          setTourMonth(prev => prev ?? 1);
                        }
                        setAttractionError(null);
                      }}
                    >
                      <option value="">{t("glowReco.all")}</option>
                      {products.map(product => <option key={product.id} value={product.id}>{product.name}</option>)}
                    </select>
                  </div>
                  <div className={styles.glowTourFilterField}>
                    <select className={styles.select} aria-label={t("glowReco.area")} value={tourAreaCode} onChange={e => {
                      setTourAreaCode(Number(e.target.value));
                      setAttractionError(null);
                    }}>
                      {TOUR_AREA_OPTIONS.map(option => <option key={option.areaCode} value={option.areaCode}>{option.label}</option>)}
                    </select>
                  </div>
                  <div className={styles.glowTourFilterField}>
                    <select className={styles.select} aria-label={t("glowReco.district")} value={tourSignguCode ?? ''} onChange={e => {
                      setTourSignguCode(e.target.value ? Number(e.target.value) : null);
                      setAttractionError(null);
                    }}>
                      <option value="">{t("glowReco.all")}</option>
                      {SEOUL_DISTRICT_SIGNGU_OPTIONS.map(option => <option key={option.signguCode} value={option.signguCode}>{option.label}</option>)}
                    </select>
                  </div>
                  <div className={styles.glowTourFilterField}>
                    <select className={styles.select} aria-label={t("glowReco.baseYear")} value={tourYear ?? ''} onChange={e => {
                      setTourYear(e.target.value ? Number(e.target.value) : null);
                      setAttractionError(null);
                    }}>
                      <option value="">{t("glowReco.all")}</option>
                      {tourYearOptions.map(year => <option key={year} value={year}>{t('glowReco.year', { year })}</option>)}
                    </select>
                  </div>
                  <div className={styles.glowTourFilterField}>
                    <select className={styles.select} aria-label={t("glowReco.baseMonth")} value={tourMonth ?? ''} onChange={e => {
                      setTourMonth(e.target.value ? Number(e.target.value) : null);
                      setAttractionError(null);
                    }}>
                      <option value="">{t("glowReco.all")}</option>
                      {Array.from({ length: 12 }, (_, index) => index + 1).map(month => <option key={month} value={month}>{t('glowReco.month', { month: String(month).padStart(2, '0') })}</option>)}
                    </select>
                  </div>
                  <button type="button" className={styles.glowTourPrimaryButton} onClick={() => void handleTourSearch()} disabled={attractionLoading}>
                    {attractionLoading ? t("glowReco.searching") : t("glowReco.search")}
                  </button>
                </div>

                {productTourPicks.length > 0 ? (
                  <div className={styles.glowTourRegisteredPanel}>
                    <div className={styles.glowTourRegisteredHeader}>
                      <span className={styles.glowTourRegisteredTitle}>{t('glowReco.registered', { count: productTourPicks.length })}</span>
                      <button type="button" className={styles.glowTourGhostButton} onClick={() => applyProductRegisteredPicksToPlaces()}>
                        {t("glowReco.overwrite")}
                      </button>
                    </div>
                    <ul className={styles.glowTourRegisteredList}>
                      {productTourPicks.map(pick => {
                        const label = formatTourSpotLabel(pick).trim();
                        return (
                          <li key={pick.attractionCode || label} className={styles.glowTourRegisteredRow}>
                            <span className={styles.glowTourRegisteredLabel}>{label}</span>
                            <button type="button" className={styles.glowTourGhostButton} onClick={() => addProductPickToPlaces(pick)}>{t("glowReco.add")}</button>
                          </li>
                        );
                      })}
                    </ul>
                  </div>
                ) : (
                  <p className={styles.glowTourInlineNote}>{t("glowReco.noLinked")}</p>
                )}
                {attractionLoading && <p className={styles.glowTourInlineNote}>{t("glowReco.attractionLoading")}</p>}
                {!attractionLoading && attractionError && <p className={styles.glowTourErrorInline}>{attractionError}</p>}
                {!attractionLoading && !attractionError && !attractionData && (
                  <p className={styles.glowTourSearchPrompt}>{t("glowReco.searchPrompt")}</p>
                )}

                {visiblePickedRows.length > 0 ? (
                  <div className={styles.glowTourPickedPanel}>
                    <div className={styles.glowTourPickedHeader}>
                      <span className={styles.glowTourPickedTitle}>{t('glowReco.picked', { count: visiblePickedRows.length })}</span>
                    </div>
                    <ul className={styles.glowTourPickedList}>
                      {visiblePickedRows.map(row => (
                        <li key={row.id} className={styles.glowTourPickedRow}>
                          <span className={styles.glowTourPickedLabel}>{row.label}</span>
                        </li>
                      ))}
                    </ul>
                  </div>
                ) : null}

                {!attractionLoading && !attractionError && attractionData ? (
                  <>
                    {attractionData.requestedBaseYm && attractionData.requestedBaseYm !== attractionData.baseYm ? (
                      <p className={styles.glowTourSearchPrompt}>
                        {t('glowReco.fallbackMonth', { requested: formatTourBaseYmLabel(attractionData.requestedBaseYm), actual: formatTourBaseYmLabel(attractionData.baseYm) })}
                      </p>
                    ) : null}
                    {tourFallback ? (
                      <p className={styles.glowTourInlineNote}>{t("glowReco.popularFallback")}</p>
                    ) : null}
                    {productTourPicks.length > 0 ? (
                      <label className={styles.glowTourFilterToggle}>
                        <input
                          type="checkbox"
                          checked={showOnlyRegisteredPicks}
                          onChange={e => setShowOnlyRegisteredPicks(e.target.checked)}
                        />
                        <span>{t("glowReco.registeredOnly")}</span>
                      </label>
                    ) : null}
                    {displayedAttractions.length === 0 ? (
                      <p className={styles.glowTourInlineNote}>
                        {showOnlyRegisteredPicks
                          ? t("glowReco.registeredMissing")
                          : t("glowReco.noResults")}
                      </p>
                    ) : (
                      <ul className={styles.glowTourAddressList}>
                        {displayedAttractions.map(item => {
                          const label = formatTourSpotLabel(item).trim();
                          const selected = presetLabelSet.has(label);
                          return (
                            <li key={item.attractionCode || label}>
                              <button
                                type="button"
                                className={`${styles.glowTourAddressButton} ${selected ? styles.glowTourAddressButtonActive : ''}`}
                                aria-pressed={selected}
                                onClick={() => togglePresetAttraction(item)}
                              >
                                {label}
                              </button>
                            </li>
                          );
                        })}
                      </ul>
                    )}
                  </>
                ) : null}

                {presetRowsOutsideResults.length > 0 ? (
                  <ul className={styles.glowTourAddressList}>
                    {presetRowsOutsideResults.map(row => (
                      <li key={`preset-${row.id}`}>
                        <button
                          type="button"
                          className={`${styles.glowTourAddressButton} ${styles.glowTourAddressButtonActive}`}
                          onClick={() => cancelPresetRowByLabel(row.label)}
                        >
                          {row.label}
                        </button>
                      </li>
                    ))}
                  </ul>
                ) : null}
                </div>
              </div>
            </section>

            {message ? <p className={styles.message}>{message}</p> : null}
            <div className={styles.actionBar}><button type="submit" className={styles.submitButton} disabled={saving || loading}>{saving ? t("common.savingEllipsis") : t("glowReco.saveTravel")}</button></div>
          </form>
        </div>
        <PersonalizedRecommendationSection
          accessToken={accessToken}
          hasUserSurvey={surveyId != null}
          reloadKey={recommendationReloadKey}
          title={t("glowReco.myPicks")}
          emptyMessage={t("glowReco.myPicksEmpty")}
          className={styles.recommendationSection}
        />
      </div>
    </AdminMarketingShell>
  );
}

export default AdminGlowRecommendationPage;
