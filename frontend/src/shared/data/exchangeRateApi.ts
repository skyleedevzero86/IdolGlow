import { translateNow } from '../../ui/i18n/I18nProvider';
import { getApiBaseUrl } from '../../auth/authConfig';
import { acceptLanguageHeader } from '../../ui/i18n/uiLangStorage';

export type ExchangeRateItem = {
  readonly curUnit: string;
  readonly curNm: string;
  readonly ttb: string;
  readonly tts: string;
  readonly dealBasR: string;
  readonly bkpr: string;
};

function withAuthHeaders(accessToken: string): Record<string, string> {
  return {
    Authorization: `Bearer ${accessToken}`,
    'Accept-Language': acceptLanguageHeader(),
  };
}

export async function fetchDailyExchangeRates(
  accessToken: string,
  searchDate?: string,
): Promise<readonly ExchangeRateItem[]> {
  const params = new URLSearchParams();
  if (searchDate) params.set('searchDate', searchDate);
  const q = params.toString();
  const base = getApiBaseUrl();
  const response = await fetch(`${base}/mypage/exchange-rates/daily${q ? `?${q}` : ''}`, {
    credentials: 'include',
    cache: 'no-store',
    headers: withAuthHeaders(accessToken),
  });
  if (!response.ok) {
    const text = response.statusText || translateNow('apiError.requestFailed');
    if (response.status === 404) {
      throw new Error(
        translateNow('exchange.err.apiNotFound', { path: `${base}/mypage/exchange-rates/daily` }),
      );
    }
    if (response.status === 401 || response.status === 403) {
      throw new Error(translateNow('exchange.err.authRequired'));
    }
    throw new Error(translateNow('exchange.err.rates', { status: response.status, text }));
  }
  return (await response.json()) as ExchangeRateItem[];
}
