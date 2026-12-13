import { apiRequest } from "./apiClient";

export type AdminBillingSubscriptionStatus =
  | "ACTIVE"
  | "PAUSED"
  | "CANCEL_SCHEDULED"
  | "CANCELED";

export type AdminBillingChargeStatus =
  | "PENDING"
  | "DONE"
  | "FAILED"
  | "CANCELING"
  | "CANCELED";

export type AdminBillingSubscriptionRow = {
  readonly subscriptionId: number;
  readonly userId: number;
  readonly nickname: string | null;
  readonly email: string | null;
  readonly cycleMonths: number;
  readonly amount: number;
  readonly status: AdminBillingSubscriptionStatus;
  readonly failCount: number;
  readonly startedAt: string | null;
  readonly lastChargedAt: string | null;
  readonly nextBillingAt: string | null;
  readonly endsAt: string | null;
  readonly creditAmount: number;
};

export type AdminBillingSubscriptionPage = {
  readonly items: readonly AdminBillingSubscriptionRow[];
  readonly page: number;
  readonly size: number;
  readonly totalElements: number;
  readonly totalPages: number;
  readonly hasNext: boolean;
};

export type AdminBillingCharge = {
  readonly chargeId: number;
  readonly orderId: string;
  readonly orderName: string;
  readonly amount: number;
  readonly creditUsed: number;
  readonly status: AdminBillingChargeStatus;
  readonly approvedAt: string | null;
  readonly canceledAt: string | null;
  readonly failMessage: string | null;
  readonly cancelable: boolean;
  readonly retryable: boolean;
};

export type AdminBillingPlanChange = {
  readonly changeId: number;
  readonly fromCycleMonths: number;
  readonly toCycleMonths: number;
  readonly newAmount: number;
  readonly creditUsed: number;
  readonly creditAdded: number;
  readonly cardAmount: number;
  readonly status: "PENDING" | "DONE" | "FAILED";
  readonly requestedAt: string | null;
};

export type AdminBillingCard = {
  readonly methodId: number;
  readonly cardCompany: string | null;
  readonly cardLast4: string | null;
  readonly isDefault: boolean;
  readonly active: boolean;
};

export type AdminBillingSubscriptionDetail = {
  readonly subscription: AdminBillingSubscriptionRow;
  readonly canScheduleCancel: boolean;
  readonly canWithdrawCancel: boolean;
  readonly charges: readonly AdminBillingCharge[];
  readonly planChanges: readonly AdminBillingPlanChange[];
  readonly cards: readonly AdminBillingCard[];
};

export type AdminBillingAction = {
  readonly action: string;
  readonly resultStatus: string;
  readonly cardAmount: number | null;
  readonly creditAdded: number | null;
  readonly detail: AdminBillingSubscriptionDetail;
};

export type AdminBillingPlanChangePreview = {
  readonly currentCycleMonths: number;
  readonly newCycleMonths: number;
  readonly remainingDays: number;
  readonly remainingValue: number;
  readonly newAmount: number;
  readonly creditUsed: number;
  readonly cardAmount: number;
  readonly creditAdded: number;
  readonly nextBillingAt: string | null;
};

export type AdminBillingSearch = {
  readonly status: AdminBillingSubscriptionStatus | "";
  readonly keyword: string;
  readonly page: number;
  readonly size: number;
};

const BASE = "/admin/billing/subscriptions";

export function fetchAdminBillingSubscriptions(
  accessToken: string | null,
  search: AdminBillingSearch,
): Promise<AdminBillingSubscriptionPage> {
  return apiRequest<AdminBillingSubscriptionPage>(BASE, {
    accessToken,
    query: {
      status: search.status || undefined,
      keyword: search.keyword.trim() || undefined,
      page: search.page,
      size: search.size,
    },
  });
}

export function fetchAdminBillingSubscription(
  accessToken: string | null,
  subscriptionId: number,
): Promise<AdminBillingSubscriptionDetail> {
  return apiRequest<AdminBillingSubscriptionDetail>(
    `${BASE}/${subscriptionId}`,
    {
      accessToken,
    },
  );
}

export function fetchAdminBillingReceipt(
  accessToken: string | null,
  subscriptionId: number,
  chargeId: number,
): Promise<{ readonly url: string }> {
  return apiRequest<{ readonly url: string }>(
    `${BASE}/${subscriptionId}/charges/${chargeId}/receipt`,
    { accessToken },
  );
}

export function previewAdminBillingPlanChange(
  accessToken: string | null,
  subscriptionId: number,
  cycleMonths: number,
): Promise<AdminBillingPlanChangePreview> {
  return apiRequest<AdminBillingPlanChangePreview>(
    `${BASE}/${subscriptionId}/plan-change/preview`,
    { accessToken, query: { cycleMonths } },
  );
}

function postAction(
  accessToken: string | null,
  path: string,
  json: Record<string, unknown>,
): Promise<AdminBillingAction> {
  return apiRequest<AdminBillingAction>(`${BASE}/${path}`, {
    method: "POST",
    accessToken,
    json,
  });
}

export function adminCancelBillingCharge(
  accessToken: string | null,
  subscriptionId: number,
  chargeId: number,
  reason: string,
): Promise<AdminBillingAction> {
  return postAction(
    accessToken,
    `${subscriptionId}/charges/${chargeId}/cancel`,
    { reason },
  );
}

export function adminScheduleBillingCancel(
  accessToken: string | null,
  subscriptionId: number,
  reason: string,
): Promise<AdminBillingAction> {
  return postAction(accessToken, `${subscriptionId}/cancel`, { reason });
}

export function adminWithdrawBillingCancel(
  accessToken: string | null,
  subscriptionId: number,
  reason: string,
): Promise<AdminBillingAction> {
  return postAction(accessToken, `${subscriptionId}/withdraw-cancel`, {
    reason,
  });
}

export function adminChangeBillingPlan(
  accessToken: string | null,
  subscriptionId: number,
  preview: AdminBillingPlanChangePreview,
  reason: string,
): Promise<AdminBillingAction> {
  return postAction(accessToken, `${subscriptionId}/plan-change`, {
    cycleMonths: preview.newCycleMonths,
    expectedCardAmount: preview.cardAmount,
    expectedCreditAdded: preview.creditAdded,
    reason,
  });
}

export function adminRetryBillingCharge(
  accessToken: string | null,
  subscriptionId: number,
  chargeId: number,
  methodId: number,
  reason: string,
): Promise<AdminBillingAction> {
  return postAction(
    accessToken,
    `${subscriptionId}/charges/${chargeId}/retry`,
    {
      methodId,
      reason,
    },
  );
}

export const ADMIN_BILLING_REASON_MAX = 200;

export function reasonLength(reason: string): number {
  return Array.from(reason.trim()).length;
}
