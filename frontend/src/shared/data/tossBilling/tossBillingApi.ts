import { readApiError } from '../apiClient';
import { getApiBaseUrl } from '../../../auth/authConfig';
import { acceptLanguageHeader } from '../../../ui/i18n/uiLangStorage';
import type { TossBillingCharge } from './types/TossBillingCharge';
import type { TossBillingClientConfig } from './types/TossBillingClientConfig';
import type { TossBillingMethod } from './types/TossBillingMethod';
import type { TossBillingOverview } from './types/TossBillingOverview';
import type {
  TossBillingPlanChangePreview,
  TossBillingPlanChangeResult,
} from './types/TossBillingPlanChange';
import type {
  TossBillingRenewalDecision,
  TossBillingRenewalNotice,
} from './types/TossBillingRenewalNotice';
import type { TossBillingSubscription } from './types/TossBillingSubscription';

type RawTossBillingOverview = {
  readonly method?: TossBillingMethod | null;
  readonly methods?: readonly TossBillingMethod[] | null;
  readonly subscription?: (Omit<TossBillingSubscription, 'creditAmount'> & { readonly creditAmount?: number }) | null;
  readonly charges?: readonly Partial<TossBillingCharge>[] | null;
};

function normalizeOverview(raw: RawTossBillingOverview): TossBillingOverview {
  const method = raw.method ?? null;
  const methods = raw.methods?.length ? raw.methods : method ? [method] : [];
  const charges = (raw.charges ?? []).map(charge => ({
    id: charge.id ?? 0,
    orderId: charge.orderId ?? '',
    orderName: charge.orderName ?? '',
    amount: charge.amount ?? 0,
    billingMethodId: charge.billingMethodId ?? method?.id ?? 0,
    paymentKey: charge.paymentKey ?? null,
    status: charge.status ?? 'FAILED',
    failMessage: charge.failMessage ?? null,
    approvedAt: charge.approvedAt ?? null,
    attempts: charge.attempts ?? [],
    creditUsed: charge.creditUsed ?? 0,
    canceledAt: charge.canceledAt ?? null,
    cancelDeadlineAt: charge.cancelDeadlineAt ?? null,
    receiptAvailable: charge.receiptAvailable ?? false,
  }));
  return {
    method,
    methods,
    subscription: raw.subscription ? { ...raw.subscription, creditAmount: raw.subscription.creditAmount ?? 0 } : null,
    charges,
  };
}

function withAuth(accessToken: string, headers?: HeadersInit): HeadersInit {
  return {
    Authorization: `Bearer ${accessToken}`,
    'Accept-Language': acceptLanguageHeader(),
    ...headers,
  };
}

export async function fetchTossBillingClientConfig(accessToken: string): Promise<TossBillingClientConfig> {
  const response = await fetch(`${getApiBaseUrl()}/payments/toss/billing/client-config`, {
    method: 'GET',
    credentials: 'include',
    cache: 'no-store',
    headers: withAuth(accessToken),
  });
  if (!response.ok) {
    throw await readApiError(response);
  }
  return (await response.json()) as TossBillingClientConfig;
}

export async function fetchTossBillingChargeReceipt(
  accessToken: string,
  chargeId: number,
): Promise<{ readonly url: string }> {
  const response = await fetch(`${getApiBaseUrl()}/payments/toss/billing/charges/${chargeId}/receipt`, {
    method: 'GET',
    credentials: 'include',
    cache: 'no-store',
    headers: withAuth(accessToken),
  });
  if (!response.ok) {
    throw await readApiError(response);
  }
  return (await response.json()) as { readonly url: string };
}

export async function fetchTossBillingOverview(accessToken: string): Promise<TossBillingOverview> {
  const response = await fetch(`${getApiBaseUrl()}/payments/toss/billing/overview`, {
    method: 'GET',
    credentials: 'include',
    cache: 'no-store',
    headers: withAuth(accessToken),
  });
  if (!response.ok) {
    throw await readApiError(response);
  }
  return normalizeOverview((await response.json()) as RawTossBillingOverview);
}

export async function issueTossBillingKey(
  accessToken: string,
  input: {
    readonly authKey: string;
    readonly customerKey: string;
    readonly setAsDefault?: boolean;
  },
): Promise<TossBillingMethod> {
  const response = await fetch(`${getApiBaseUrl()}/payments/toss/billing/issue`, {
    method: 'POST',
    credentials: 'include',
    headers: withAuth(accessToken, { 'Content-Type': 'application/json' }),
    body: JSON.stringify({
      authKey: input.authKey,
      customerKey: input.customerKey,
      setAsDefault: input.setAsDefault ?? true,
    }),
  });
  if (!response.ok) {
    throw await readApiError(response);
  }
  return (await response.json()) as TossBillingMethod;
}

export async function setTossBillingDefaultMethod(
  accessToken: string,
  methodId: number,
): Promise<TossBillingMethod> {
  const response = await fetch(`${getApiBaseUrl()}/payments/toss/billing/methods/${methodId}/default`, {
    method: 'POST',
    credentials: 'include',
    headers: withAuth(accessToken),
  });
  if (!response.ok) {
    throw await readApiError(response);
  }
  return (await response.json()) as TossBillingMethod;
}

export async function deactivateTossBillingMethod(
  accessToken: string,
  methodId: number,
): Promise<TossBillingMethod> {
  const response = await fetch(`${getApiBaseUrl()}/payments/toss/billing/methods/${methodId}/deactivate`, {
    method: 'POST',
    credentials: 'include',
    headers: withAuth(accessToken),
  });
  if (!response.ok) {
    throw await readApiError(response);
  }
  return (await response.json()) as TossBillingMethod;
}

export async function retryTossBillingCharge(
  accessToken: string,
  chargeId: number,
  input: { readonly methodId: number; readonly setAsDefault?: boolean },
): Promise<TossBillingCharge> {
  const response = await fetch(`${getApiBaseUrl()}/payments/toss/billing/charges/${chargeId}/retry`, {
    method: 'POST',
    credentials: 'include',
    headers: withAuth(accessToken, { 'Content-Type': 'application/json' }),
    body: JSON.stringify({
      methodId: input.methodId,
      setAsDefault: input.setAsDefault ?? false,
    }),
  });
  if (!response.ok) {
    throw await readApiError(response);
  }
  return (await response.json()) as TossBillingCharge;
}

export async function startTossBillingSubscription(
  accessToken: string,
  input: {
    readonly cycleMonths: number;
    readonly autoRenew: boolean;
    readonly chargeImmediately: boolean;
    readonly orderName: string;
  },
): Promise<TossBillingSubscription> {
  const response = await fetch(`${getApiBaseUrl()}/payments/toss/billing/subscriptions/start`, {
    method: 'POST',
    credentials: 'include',
    headers: withAuth(accessToken, { 'Content-Type': 'application/json' }),
    body: JSON.stringify({
      cycleMonths: input.cycleMonths,
      autoRenew: input.autoRenew,
      chargeImmediately: input.chargeImmediately,
      orderName: input.orderName,
    }),
  });
  if (!response.ok) {
    throw await readApiError(response);
  }
  return (await response.json()) as TossBillingSubscription;
}

export async function cancelTossBillingSubscription(accessToken: string): Promise<TossBillingSubscription> {
  const response = await fetch(`${getApiBaseUrl()}/payments/toss/billing/subscriptions/cancel`, {
    method: 'POST',
    credentials: 'include',
    headers: withAuth(accessToken),
  });
  if (!response.ok) {
    throw await readApiError(response);
  }
  return (await response.json()) as TossBillingSubscription;
}

export async function withdrawTossBillingCancel(accessToken: string): Promise<TossBillingSubscription> {
  const response = await fetch(`${getApiBaseUrl()}/payments/toss/billing/subscriptions/withdraw-cancel`, {
    method: 'POST',
    credentials: 'include',
    headers: withAuth(accessToken),
  });
  if (!response.ok) {
    throw await readApiError(response);
  }
  return (await response.json()) as TossBillingSubscription;
}

function renewalNoticeUrl(token: string): string {
  return `${getApiBaseUrl()}/payments/toss/billing/renewal-notices/${encodeURIComponent(token)}`;
}

export async function fetchTossBillingRenewalNotice(token: string): Promise<TossBillingRenewalNotice> {
  const response = await fetch(renewalNoticeUrl(token), {
    method: 'GET',
    cache: 'no-store',
    headers: { 'Accept-Language': acceptLanguageHeader() },
  });
  if (!response.ok) {
    throw await readApiError(response);
  }
  return (await response.json()) as TossBillingRenewalNotice;
}

export async function decideTossBillingRenewal(
  token: string,
  decision: TossBillingRenewalDecision,
): Promise<TossBillingRenewalNotice> {
  const response = await fetch(`${renewalNoticeUrl(token)}/decision`, {
    method: 'POST',
    headers: { 'Accept-Language': acceptLanguageHeader(), 'Content-Type': 'application/json' },
    body: JSON.stringify({ decision }),
  });
  if (!response.ok) {
    throw await readApiError(response);
  }
  return (await response.json()) as TossBillingRenewalNotice;
}

const PLAN_CHANGE_PATH = '/payments/toss/billing/subscriptions/plan-change';

export async function previewTossBillingPlanChange(
  accessToken: string,
  cycleMonths: number,
): Promise<TossBillingPlanChangePreview> {
  const response = await fetch(`${getApiBaseUrl()}${PLAN_CHANGE_PATH}/preview?cycleMonths=${cycleMonths}`, {
    method: 'GET',
    credentials: 'include',
    cache: 'no-store',
    headers: withAuth(accessToken),
  });
  if (!response.ok) {
    throw await readApiError(response);
  }
  return (await response.json()) as TossBillingPlanChangePreview;
}

export async function changeTossBillingPlan(
  accessToken: string,
  input: {
    readonly cycleMonths: number;
    readonly expectedCardAmount: number;
    readonly expectedCreditAdded: number;
  },
): Promise<TossBillingPlanChangeResult> {
  const response = await fetch(`${getApiBaseUrl()}${PLAN_CHANGE_PATH}`, {
    method: 'POST',
    credentials: 'include',
    headers: withAuth(accessToken, { 'Content-Type': 'application/json' }),
    body: JSON.stringify(input),
  });
  if (!response.ok) {
    throw await readApiError(response);
  }
  return (await response.json()) as TossBillingPlanChangeResult;
}
