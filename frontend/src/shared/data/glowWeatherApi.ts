import type { MessageKey } from '../../ui/i18n/messages';
import { translateNow } from '../../ui/i18n/I18nProvider';
import { getApiBaseUrl } from '../../auth/authConfig';
import { acceptLanguageHeader } from '../../ui/i18n/uiLangStorage';

export type GlowWeatherRegionSummary = {
  readonly id: string;
  readonly name: string;
  readonly areaLabel: string;
};

const weatherRegion = (id: string, nameKey: MessageKey, areaKey: MessageKey): GlowWeatherRegionSummary => ({
  id,
  get name() {
    return translateNow(nameKey);
  },
  get areaLabel() {
    return translateNow(areaKey);
  },
});

export const GLOW_WEATHER_REGION_OPTIONS: readonly GlowWeatherRegionSummary[] = [
  weatherRegion('seoul', 'weather.region.seoul', 'weather.area.capital'),
  weatherRegion('incheon', 'weather.region.incheon', 'weather.area.capital'),
  weatherRegion('suwon', 'weather.region.suwon', 'weather.area.capital'),
  weatherRegion('chuncheon', 'weather.region.chuncheon', 'weather.area.gangwonWest'),
  weatherRegion('gangneung', 'weather.region.gangneung', 'weather.area.gangwonEast'),
  weatherRegion('daejeon', 'weather.region.daejeon', 'weather.area.chungnam'),
  weatherRegion('cheongju', 'weather.region.cheongju', 'weather.area.chungbuk'),
  weatherRegion('jeonju', 'weather.region.jeonju', 'weather.area.jeonbuk'),
  weatherRegion('gwangju', 'weather.region.gwangju', 'weather.area.jeonnam'),
  weatherRegion('daegu', 'weather.region.daegu', 'weather.area.gyeongbuk'),
  weatherRegion('busan', 'weather.region.busan', 'weather.area.gyeongnam'),
  weatherRegion('ulsan', 'weather.region.ulsan', 'weather.area.gyeongnam'),
  weatherRegion('jeju', 'weather.region.jeju', 'weather.area.jeju'),
  weatherRegion('seogwipo', 'weather.region.seogwipo', 'weather.area.jeju'),
];

export type GlowWeatherSelectedRegion = {
  readonly id: string;
  readonly name: string;
  readonly areaLabel: string;
  readonly latitude: number;
  readonly longitude: number;
};

export type GlowWeatherCurrent = {
  readonly regionName: string;
  readonly observedAt: string;
  readonly temperatureC: number | null;
  readonly humidity: number | null;
  readonly skyLabel: string;
  readonly precipitationLabel: string;
  readonly windDirectionDegrees: number | null;
  readonly windDirectionLabel: string;
  readonly windSpeedMps: number | null;
};

export type GlowWeatherMonthlySummary = {
  readonly monthLabel: string;
  readonly averageTemperatureC: number | null;
  readonly rainyDays: number;
  readonly basedOn: string;
};

export type GlowWeatherForecastDay = {
  readonly regionName: string;
  readonly date: string;
  readonly dateLabel: string;
  readonly dayLabel: string;
  readonly summary: string;
  readonly icon: 'sun' | 'partly' | 'cloud' | 'rain' | 'snow' | string;
  readonly minTempC: number | null;
  readonly maxTempC: number | null;
  readonly precipitationChance: number | null;
  readonly windDirectionDegrees: number | null;
  readonly windDirectionLabel: string | null;
  readonly windSpeedMps: number | null;
  readonly source: string;
};

export type GlowWeatherRecommendation = {
  readonly id: string;
  readonly icon: 'sun' | 'rain' | 'shirt' | string;
  readonly tone: 'sunny' | 'mint' | 'rain' | 'teal' | 'sky' | 'blue' | string;
  readonly title: string;
  readonly subtitle: string;
  readonly description: string;
};

export type GlowWeatherWindPoint = {
  readonly label: string;
  readonly degrees: number;
};

export type GlowWeatherWindGuide = {
  readonly directionDegrees: number | null;
  readonly directionLabel: string;
  readonly speedMps: number | null;
  readonly message: string;
  readonly referencePoints: readonly GlowWeatherWindPoint[];
  readonly windFromClimateStatistics?: boolean;
  readonly climateStatisticsMonth?: number | null;
};

export type GlowWeatherDashboardResponse = {
  readonly selectedRegionId: string;
  readonly regions: readonly GlowWeatherRegionSummary[];
  readonly region: GlowWeatherSelectedRegion;
  readonly current: GlowWeatherCurrent;
  readonly monthlySummary: GlowWeatherMonthlySummary;
  readonly outlookSummary: string;
  readonly forecast: readonly GlowWeatherForecastDay[];
  readonly recommendations: readonly GlowWeatherRecommendation[];
  readonly windGuide: GlowWeatherWindGuide;
  readonly forecastFromApi?: boolean;
  readonly currentFromApi?: boolean;
  readonly generatedAt: string;
};

function withAuthHeaders(accessToken: string): Record<string, string> {
  return {
    Authorization: `Bearer ${accessToken}`,
    'Accept-Language': acceptLanguageHeader(),
  };
}

export async function fetchGlowWeatherDashboard(
  accessToken: string,
  regionId?: string,
): Promise<GlowWeatherDashboardResponse> {
  const params = new URLSearchParams();
  if (regionId) params.set('regionId', regionId);
  const query = params.toString();
  const base = getApiBaseUrl();
  const response = await fetch(`${base}/mypage/glow-weather/dashboard${query ? `?${query}` : ''}`, {
    credentials: 'include',
    cache: 'no-store',
    headers: withAuthHeaders(accessToken),
  });

  if (!response.ok) {
    if (response.status === 401 || response.status === 403) {
      throw new Error(translateNow('weather.err.loginRequired'));
    }
    throw new Error(translateNow('weather.err.loadFailed', { status: response.status }));
  }

  return (await response.json()) as GlowWeatherDashboardResponse;
}
