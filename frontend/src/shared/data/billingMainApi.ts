import { apiRequest } from "./apiClient";
import type { TossBillingCharge } from "./tossBilling/types/TossBillingCharge";

export type BillingCycleCount = {
  readonly cycleMonths: number;
  readonly count: number;
};

export type AdminBillingStats = {
  readonly activeCount: number;
  readonly cancelScheduledCount: number;
  readonly pausedCount: number;
  readonly retryingCount: number;
  readonly canceledThisMonthCount: number;
  readonly byCycle: readonly BillingCycleCount[];
  readonly monthlyRevenue: number;
  readonly renewalNotice: {
    readonly sent: number;
    readonly continued: number;
    readonly stopped: number;
    readonly noAnswer: number;
  };
};

export type MyGlowPassStats = {
  readonly membershipSince: string | null;
  readonly totalPaid: number;
  readonly paidCount: number;
  readonly savedByDiscount: number;
  readonly earlyBookings: number;
  readonly freeCancels: number;
};

export type QuickBookRequest = {
  readonly productId: number;
  readonly reservationSlotId: number;
  readonly totalPrice: number;
};

export type QuickBookResult = {
  readonly paymentId: number;
  readonly reservationId: number;
  readonly amount: number;
  readonly status: string;
  readonly approvedAt: string | null;
};

export type AutoPickStatus =
  | "SCHEDULED"
  | "PROCESSING"
  | "SKIPPED"
  | "BOOKED"
  | "FAILED";

export type AutoPickFailReason =
  | "DISABLED"
  | "NOT_MEMBER"
  | "NO_BILLING_METHOD"
  | "OVER_BUDGET"
  | "MONTHLY_LIMIT"
  | "SLOT_UNAVAILABLE"
  | "PAYMENT_FAILED";

export type AutoPickCandidate = {
  readonly id: number;
  readonly productId: number;
  readonly reservationSlotId: number;
  readonly status: AutoPickStatus;
  readonly memberOpenAt: string;
  readonly scheduledChargeAt: string;
  readonly failReason: AutoPickFailReason | null;
  readonly reservationId: number | null;
};

export type AutoPickSetting = {
  readonly enabled: boolean;
  readonly productIds: readonly number[];
  readonly maxPrice: number | null;
  readonly monthlyLimit: number;
  readonly bookedThisMonth: number;
  readonly candidates: readonly AutoPickCandidate[];
};

export type AutoPickSaveRequest = {
  readonly enabled: boolean;
  readonly productIds: readonly number[];
  readonly maxPrice: number;
};

export function fetchAdminBillingStats(
  accessToken: string | null,
): Promise<AdminBillingStats> {
  return apiRequest<AdminBillingStats>("/admin/billing/stats", { accessToken });
}

export function fetchMyGlowPassStats(
  accessToken: string | null,
): Promise<MyGlowPassStats> {
  return apiRequest<MyGlowPassStats>("/payments/toss/billing/my-stats", {
    accessToken,
  });
}

export function cancelTossBillingCharge(
  accessToken: string | null,
  chargeId: number,
): Promise<TossBillingCharge> {
  return apiRequest<TossBillingCharge>(
    `/payments/toss/billing/charges/${chargeId}/cancel`,
    {
      method: "POST",
      accessToken,
    },
  );
}

export function quickBookReservation(
  accessToken: string | null,
  request: QuickBookRequest,
): Promise<QuickBookResult> {
  return apiRequest<QuickBookResult>("/reservations/quick-book", {
    method: "POST",
    accessToken,
    json: request,
  });
}

export function quickCancelReservation(
  accessToken: string | null,
  reservationId: number,
): Promise<{ readonly reservationId: number }> {
  return apiRequest<{ readonly reservationId: number }>(
    `/reservations/${reservationId}/quick-cancel`,
    {
      method: "POST",
      accessToken,
    },
  );
}

export function fetchAutoPick(
  accessToken: string | null,
): Promise<AutoPickSetting> {
  return apiRequest<AutoPickSetting>("/survey-auto-pick", { accessToken });
}

export function saveAutoPick(
  accessToken: string | null,
  request: AutoPickSaveRequest,
): Promise<AutoPickSetting> {
  return apiRequest<AutoPickSetting>("/survey-auto-pick", {
    method: "PUT",
    accessToken,
    json: request,
  });
}

export function skipAutoPickCandidate(
  accessToken: string | null,
  candidateId: number,
): Promise<AutoPickCandidate> {
  return apiRequest<AutoPickCandidate>(
    `/survey-auto-pick/candidates/${candidateId}/skip`,
    {
      method: "POST",
      accessToken,
    },
  );
}

export type OpenReservationSlot = {
  readonly reservationSlotId: number;
  readonly reservationDate: string;
  readonly startTime: string;
  readonly endTime: string;
  readonly available: boolean;
  readonly heldByMe?: boolean;
  readonly memberOpenAt: string;
  readonly publicOpenAt: string;
  readonly totalPrice: number;
  readonly memberPrice?: number;
  readonly membershipApplied?: boolean;
};

export function fetchOpenReservationSlots(
  accessToken: string | null,
  productId: number,
): Promise<readonly OpenReservationSlot[]> {
  return apiRequest<readonly OpenReservationSlot[]>(
    `/products/${productId}/reservation-slots`,
    { accessToken },
  );
}
