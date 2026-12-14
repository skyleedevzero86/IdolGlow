import { readApiError } from './apiClient';
import { getApiBaseUrl } from '../../auth/authConfig';
import { acceptLanguageHeader } from '../../ui/i18n/uiLangStorage';
import {
  sanitizeProductRecommendationItem,
  type ProductRecommendationItem,
} from './productRecommendationApi';

export async function fetchEventProducts(
  size: number,
  tag?: string | null,
): Promise<readonly ProductRecommendationItem[]> {
  const query = new URLSearchParams();
  query.set('size', String(size));
  if (tag?.trim()) {
    query.set('tag', tag.trim());
  }
  const response = await fetch(`${getApiBaseUrl()}/products/events?${query}`, {
    method: 'GET',
    credentials: 'include',
    cache: 'no-store',
    headers: { 'Accept-Language': acceptLanguageHeader() },
  });
  if (!response.ok) {
    throw await readApiError(response);
  }
  return ((await response.json()) as ProductRecommendationItem[]).map(sanitizeProductRecommendationItem);
}

export async function fetchUpcomingEventProducts(size: number): Promise<readonly ProductRecommendationItem[]> {
  const response = await fetch(`${getApiBaseUrl()}/products/events/upcoming?size=${size}`, {
    method: 'GET',
    credentials: 'include',
    cache: 'no-store',
    headers: { 'Accept-Language': acceptLanguageHeader() },
  });
  if (!response.ok) {
    throw await readApiError(response);
  }
  return ((await response.json()) as ProductRecommendationItem[]).map(sanitizeProductRecommendationItem);
}
