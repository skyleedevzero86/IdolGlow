import { readApiError } from './apiClient';
import { getApiBaseUrl } from '../../auth/authConfig';
import { acceptLanguageHeader } from '../../ui/i18n/uiLangStorage';

export interface SubscriptionRequest {
  readonly email: string;
  readonly agreedToPrivacy: boolean;
  readonly subscribeNewsletters: boolean;
  readonly subscribeIssues: boolean;
}

export interface SubscriptionResponse {
  readonly id: number;
  readonly email: string;
  readonly subscribedTargets: readonly string[];
  readonly subscribedAt: string;
  readonly active: boolean;
}

export async function registerIdolGlowSubscription(
  payload: SubscriptionRequest
): Promise<SubscriptionResponse> {
  const response = await fetch(`${getApiBaseUrl()}/subscriptions`, {
    method: 'POST',
    credentials: 'include',
    headers: {
      'Accept-Language': acceptLanguageHeader(),
      'Content-Type': 'application/json',
    },
    body: JSON.stringify(payload),
  });

  if (!response.ok) {
    throw await readApiError(response, response.status >= 500 ? undefined : 'newsletter.failed');
  }

  return (await response.json()) as SubscriptionResponse;
}
