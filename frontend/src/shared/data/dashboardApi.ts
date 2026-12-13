import { apiRequest } from "./apiClient";

export type AdminDashboardDailyVisitors = {
  readonly date: string;
  readonly visitors: number;
  readonly newVisitors: number;
};

export type AdminDashboardSummary = {
  readonly members: {
    readonly total: number;
    readonly joinedToday: number;
    readonly joinedLast7Days: number;
  };
  readonly visitors: {
    readonly today: number;
    readonly newToday: number;
    readonly daily: readonly AdminDashboardDailyVisitors[];
  };
  readonly revenue: {
    readonly thisMonthNetAmount: number;
    readonly billingMonthlyAmount: number;
    readonly expectedMonthlyAmount: number;
    readonly activeBillingCount: number;
  };
};

export type AdminDashboardRecentMember = {
  readonly userId: number;
  readonly nickname: string;
  readonly profileImageUrl: string | null;
  readonly joinedAt: string;
};

export type ServerMetricStatus = "UP" | "DOWN" | string;

export type AdminServerMetricPoint = {
  readonly measuredAt: string;
  readonly overallStatus: ServerMetricStatus;
  readonly dbResponseMs: number | null;
  readonly minioResponseMs: number | null;
  readonly httpRequestCount: number;
  readonly httpErrorCount: number;
};

export type AdminServerMetrics = {
  readonly hours: number;
  readonly availabilityPercent: number | null;
  readonly successRatePercent: number | null;
  readonly averageResponseMs: number | null;
  readonly points: readonly AdminServerMetricPoint[];
};

export type MemberDashboard = {
  readonly reportCount: number;
  readonly visitDays: number;
};

export async function recordVisit(accessToken?: string | null): Promise<void> {
  try {
    await apiRequest<void>("/visits", { method: "POST", accessToken });
  } catch (error) {
    console.warn("방문 기록을 남기지 못했습니다.", error);
  }
}

export function fetchAdminDashboardSummary(
  accessToken: string,
): Promise<AdminDashboardSummary> {
  return apiRequest<AdminDashboardSummary>("/admin/dashboard/summary", {
    accessToken,
  });
}

export function fetchAdminRecentMembers(
  accessToken: string,
  limit = 8,
): Promise<readonly AdminDashboardRecentMember[]> {
  return apiRequest<readonly AdminDashboardRecentMember[]>(
    "/admin/dashboard/recent-members",
    { accessToken, query: { limit } },
  );
}

export function fetchAdminServerMetrics(
  accessToken: string,
  hours = 24,
): Promise<AdminServerMetrics> {
  return apiRequest<AdminServerMetrics>("/admin/dashboard/server-metrics", {
    accessToken,
    query: { hours },
  });
}

export function fetchMemberDashboard(
  accessToken: string,
): Promise<MemberDashboard> {
  return apiRequest<MemberDashboard>("/me/dashboard", { accessToken });
}
