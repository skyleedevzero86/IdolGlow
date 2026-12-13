import { useEffect, useMemo, useState } from 'react';
import { useAuth } from '../../../auth/AuthContext';
import {
  fetchGlowWeatherDashboard,
  GLOW_WEATHER_REGION_OPTIONS,
  type GlowWeatherDashboardResponse,
  type GlowWeatherRecommendation,
  type GlowWeatherWindPoint,
} from '../../../shared/data/glowWeatherApi';
import { AdminMarketingShell } from '../AdminMarketingPage/AdminMarketingShell';
import styles from './GlowWeatherPage.module.css';
import { useI18n } from '../../i18n/I18nProvider';

type TemperatureUnit = 'C' | 'F';

const toneClassName: Record<string, string> = {
  sunny: styles.recommendCardSunny,
  mint: styles.recommendCardMint,
  rain: styles.recommendCardRain,
  teal: styles.recommendCardTeal,
  sky: styles.recommendCardSky,
  blue: styles.recommendCardBlue,
};

function toFahrenheit(value: number): number {
  return (value * 9) / 5 + 32;
}

function formatTemperature(value: number | null, unit: TemperatureUnit): string {
  if (value == null || Number.isNaN(value)) return '-';
  const target = unit === 'F' ? toFahrenheit(value) : value;
  return `${Number(target.toFixed(1)).toLocaleString()}°${unit}`;
}

function WeatherIcon({ icon }: { readonly icon: string }) {
  if (icon === 'rain') {
    return (
      <svg viewBox="0 0 24 24" className={styles.weatherIcon} aria-hidden="true">
        <path d="M7 17a4 4 0 1 1 .8-7.92A5 5 0 0 1 17 8a4 4 0 1 1 0 8H7Z" fill="currentColor" opacity="0.3" />
        <path d="M9 19l-1 2M13 19l-1 2M17 19l-1 2" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" />
      </svg>
    );
  }
  if (icon === 'snow') {
    return (
      <svg viewBox="0 0 24 24" className={styles.weatherIcon} aria-hidden="true">
        <path d="M12 3v18M5.6 6.7l12.8 10.6M18.4 6.7L5.6 17.3M4 12h16" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" />
      </svg>
    );
  }
  if (icon === 'cloud') {
    return (
      <svg viewBox="0 0 24 24" className={styles.weatherIcon} aria-hidden="true">
        <path d="M7.5 18a4.5 4.5 0 1 1 .7-8.95A5.5 5.5 0 0 1 18.5 10a4 4 0 1 1 0 8H7.5Z" fill="currentColor" opacity="0.35" />
      </svg>
    );
  }
  if (icon === 'partly') {
    return (
      <svg viewBox="0 0 24 24" className={styles.weatherIcon} aria-hidden="true">
        <circle cx="9" cy="9" r="4" fill="currentColor" opacity="0.9" />
        <path d="M9 2.5v2.2M9 13.3v2.2M2.5 9h2.2M13.3 9h2.2M4.5 4.5l1.6 1.6M11.9 11.9l1.6 1.6M13.5 4.5l-1.6 1.6M6.1 11.9l-1.6 1.6" stroke="currentColor" strokeWidth="1.3" strokeLinecap="round" />
        <path d="M10.5 18a4 4 0 1 1 .64-7.95A5.2 5.2 0 0 1 19.5 11a3.6 3.6 0 1 1 0 7h-9Z" fill="currentColor" opacity="0.24" />
      </svg>
    );
  }
  return (
    <svg viewBox="0 0 24 24" className={styles.weatherIcon} aria-hidden="true">
      <circle cx="12" cy="12" r="4" fill="currentColor" />
      <path d="M12 2.5v3M12 18.5v3M2.5 12h3M18.5 12h3M5.4 5.4l2.1 2.1M16.5 16.5l2.1 2.1M18.6 5.4l-2.1 2.1M7.5 16.5l-2.1 2.1" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" />
    </svg>
  );
}

function RecommendationIcon({ icon }: { readonly icon: string }) {
  if (icon === 'rain') {
    return <span className={styles.recommendEmoji} aria-hidden="true">☔</span>;
  }
  if (icon === 'shirt') {
    return <span className={styles.recommendEmoji} aria-hidden="true">👕</span>;
  }
  return <span className={styles.recommendEmoji} aria-hidden="true">☀</span>;
}

function WindCompass({ points, degrees, direction }: { readonly points: readonly GlowWeatherWindPoint[]; readonly degrees: number | null; readonly direction: string }) {
  const uniquePoints = points.filter((point, index) => index === points.findIndex(candidate => candidate.label === point.label));
  return (
    <div className={styles.compassWrap}>
      <div className={styles.compass}>
        <div className={styles.compassRing} />
        <div
          className={styles.compassNeedle}
          style={{ transform: `translate(-50%, -100%) rotate(${degrees ?? 0}deg)` }}
          aria-hidden="true"
        />
        <div className={styles.compassCenter}>
          <strong>{direction}</strong>
          <span>{degrees != null ? `${degrees}°` : '-'}</span>
        </div>
        {uniquePoints.map(point => (
          <span
            key={`${point.label}-${point.degrees}`}
            className={styles.compassPoint}
            style={{ transform: `translate(-50%, -50%) rotate(${point.degrees}deg) translateY(-118px) rotate(-${point.degrees}deg)` }}
          >
            <em>{point.degrees}</em>
            <strong>{point.label}</strong>
          </span>
        ))}
      </div>
    </div>
  );
}

function ForecastBanner() {
  const { t } = useI18n();
  return (
    <div className={styles.forecastBanner}>
      <div className={styles.forecastBannerContent}>
        <strong>{t("weather.bannerTitle")}</strong>
        <p>{t("weather.bannerBody")}</p>
        <span className={styles.forecastBannerChip}>{t("weather.tryNow")}</span>
      </div>
      <div className={styles.forecastBannerMarks} aria-hidden="true">
        <span>☀</span>
        <span>☁</span>
        <span>☂</span>
      </div>
    </div>
  );
}

export const GlowWeatherPage = () => {
  const { t } = useI18n();
  const { accessToken, authReady } = useAuth();
  const [regionId, setRegionId] = useState<string>('seoul');
  const [unit, setUnit] = useState<TemperatureUnit>('C');
  const [expandedForecast, setExpandedForecast] = useState(false);
  const [expandedRecommendationId, setExpandedRecommendationId] = useState<string | null>(null);
  const [data, setData] = useState<GlowWeatherDashboardResponse | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!authReady || !accessToken) return;
    let cancelled = false;
    setLoading(true);
    setError(null);
    setData(null);

    void fetchGlowWeatherDashboard(accessToken, regionId)
      .then(response => {
        if (cancelled) return;
        setData(response);
        setRegionId(response.selectedRegionId);
      })
      .catch(cause => {
        if (cancelled) return;
        setError(cause instanceof Error ? cause.message : t("weather.loadFailed"));
      })
      .finally(() => {
        if (!cancelled) {
          setLoading(false);
        }
      });

    return () => {
      cancelled = true;
    };
  }, [accessToken, authReady, regionId]);

  const visibleForecast = useMemo(() => {
    const all = data?.forecast ?? [];
    return expandedForecast ? all : all.slice(0, 5);
  }, [data?.forecast, expandedForecast]);

  const stats = data
    ? [
        { label: t("weather.currentTemp"), value: formatTemperature(data.current.temperatureC, unit) },
        { label: t("weather.sky"), value: data.current.skyLabel },
        { label: t("weather.wind"), value: `${data.current.windDirectionLabel}${data.current.windSpeedMps != null ? ` / ${data.current.windSpeedMps.toFixed(1)}m/s` : ''}` },
      ]
    : [];

  const toggleRecommendation = (item: GlowWeatherRecommendation) => {
    setExpandedRecommendationId(current => (current === item.id ? null : item.id));
  };

  return (
    <AdminMarketingShell
      currentPath="/glow-weather"
      title={t("weather.title")}
      description={t("weather.description")}
      stats={stats}
      classNames={{ main: styles.shellMain, toolbarCard: styles.toolbarCard, statCard: styles.statCard }}
    >
      <section className={styles.pageSection}>
        <div className={styles.controlCard}>
          <label className={styles.selectField}>
            <span className={styles.srOnly}>{t("weather.chooseRegion")}</span>
            <select value={regionId} onChange={event => setRegionId(event.target.value)}>
              {GLOW_WEATHER_REGION_OPTIONS.map(item => (
                <option key={item.id} value={item.id}>
                  {item.name}
                </option>
              ))}
            </select>
          </label>
        </div>

        <section className={styles.summaryCard} aria-label={t("weather.monthly")}>
          <div className={styles.summaryHeader}>
            <h2>{data?.monthlySummary.monthLabel ?? '-'}</h2>
            <span>{data?.monthlySummary.basedOn ?? ''}</span>
          </div>
          <ul className={styles.summaryList}>
            <li>
              <span>{t('weather.avgTemp', { region: data?.region.name ?? t('weather.seoul') })}</span>
              <strong>{formatTemperature(data?.monthlySummary.averageTemperatureC ?? null, unit)}</strong>
            </li>
            <li>
              <span>{t("weather.rainyDays")}</span>
              <strong>{t('weather.rainyDaysValue', { count: data?.monthlySummary.rainyDays ?? 0 })}</strong>
            </li>
          </ul>
        </section>

        <section className={styles.forecastSection} aria-label={t("weather.forecast10")}>
          <div className={styles.forecastHeader}>
            <div>
              <h2>{t("weather.forecastTitle")}</h2>
              <p>{data?.current.regionName ?? t('weather.seoul')} · {data?.current.observedAt ?? ''}</p>
            </div>
            <label className={styles.unitToggle}>
              <input
                type="checkbox"
                checked={unit === 'F'}
                onChange={event => setUnit(event.target.checked ? 'F' : 'C')}
              />
              <span>{t("weather.fahrenheit")}</span>
            </label>
          </div>

          {loading ? <p className={styles.infoText}>{t("weather.loading")}</p> : null}
          {error ? <p className={styles.errorText}>{error}</p> : null}

          <div className={styles.forecastList}>
            {visibleForecast.map((item, index) => (
              <div key={`${item.dateLabel}-${item.summary}`} className={styles.forecastRow}>
                <div className={styles.forecastDate}>
                  <strong>{item.dateLabel}</strong>
                  <span>{item.dayLabel}</span>
                </div>
                <div className={styles.forecastMeta}>
                  <span>{item.summary}</span>
                  <small>{item.precipitationChance != null ? t('weather.rainChance', { percent: item.precipitationChance }) : t('weather.noRain')}</small>
                </div>
                <div className={styles.forecastWeather}>
                  <WeatherIcon icon={item.icon} />
                  <strong>{formatTemperature(item.minTempC, unit)} / {formatTemperature(item.maxTempC, unit)}</strong>
                </div>
                {!expandedForecast && index === 4 ? <ForecastBanner /> : null}
              </div>
            ))}

            {expandedForecast ? <ForecastBanner /> : null}
          </div>

          <button
            type="button"
            className={styles.expandButton}
            onClick={() => setExpandedForecast(current => !current)}
          >
            {expandedForecast ? t("weather.close") : t("weather.readMore")}
          </button>
        </section>

        <section className={styles.recommendSection} aria-label={t("weather.recommend")}>
          <h2>{t("weather.planTitle")}</h2>
          <div className={styles.recommendList}>
            {(data?.recommendations ?? []).map(item => {
              const expanded = expandedRecommendationId === item.id;
              return (
                <article
                  key={item.id}
                  className={[styles.recommendCard, toneClassName[item.tone] ?? styles.recommendCardBlue].join(' ')}
                >
                  <div className={styles.recommendHeading}>
                    <RecommendationIcon icon={item.icon} />
                    <div>
                      <strong>{item.title}</strong>
                      <p>{item.subtitle}</p>
                    </div>
                  </div>
                  {expanded ? <p className={styles.recommendDetail}>{item.description}</p> : null}
                  <button type="button" className={styles.recommendButton} onClick={() => toggleRecommendation(item)}>
                    {expanded ? t("weather.collapse") : t("weather.readMore")}
                  </button>
                </article>
              );
            })}
          </div>
        </section>

        <section className={styles.windSection} aria-label={t("weather.windGuide")}>
          <div className={styles.windCopy}>
            <h2>{t("weather.wind")}</h2>
            <p>{data?.windGuide.message ?? t("weather.windPreparing")}</p>
            {data?.windGuide.windFromClimateStatistics && data.windGuide.climateStatisticsMonth != null ? (
              <p className={styles.windClimateCaption}>
                {t('weather.climateCaption', { month: data.windGuide.climateStatisticsMonth })}
              </p>
            ) : null}
            <dl className={styles.windFacts}>
              <div>
                <dt>{data?.windGuide.windFromClimateStatistics ? t("weather.prevailingStat") : t("weather.currentWind")}</dt>
                <dd>{data?.windGuide.directionLabel ?? '-'}</dd>
              </div>
              <div>
                <dt>{data?.windGuide.windFromClimateStatistics ? t("weather.refAngle") : t("weather.angle")}</dt>
                <dd>{data?.windGuide.directionDegrees != null ? `${data.windGuide.directionDegrees}°` : '-'}</dd>
              </div>
              <div>
                <dt>{data?.windGuide.windFromClimateStatistics ? t("weather.avgWind") : t("weather.windSpeed")}</dt>
                <dd>{data?.windGuide.speedMps != null ? `${data.windGuide.speedMps.toFixed(1)}m/s` : '-'}</dd>
              </div>
            </dl>
          </div>
          <WindCompass
            points={data?.windGuide.referencePoints ?? []}
            degrees={data?.windGuide.directionDegrees ?? null}
            direction={data?.windGuide.directionLabel ?? '-'}
          />
        </section>
      </section>
    </AdminMarketingShell>
  );
};

export default GlowWeatherPage;
