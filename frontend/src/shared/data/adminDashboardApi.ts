import { acceptLanguageHeader } from "../../ui/i18n/uiLangStorage";
import { requestGraphql } from "../infrastructure/graphql/gqlRequest";
import type {
  AdminPaymentCharts,
  AdminPaymentOverview,
} from "./adminBookingApi";
import type {
  AdminDashboardRecentMember,
  AdminDashboardSummary,
  AdminServerMetrics,
} from "./dashboardApi";
import type {
  SurveyFormPrimaryCategory,
  SurveyFormStatus,
} from "./surveyFormAdminApi";

const ADMIN_DASHBOARD_QUERY = `
  query AdminDashboard {
    adminDashboard {
      summary {
        members { total joinedToday joinedLast7Days }
        visitors { today newToday daily { date visitors newVisitors } }
        revenue { thisMonthNetAmount billingMonthlyAmount expectedMonthlyAmount activeBillingCount }
      }
      serverMetrics(hours: 24) {
        hours availabilityPercent successRatePercent averageResponseMs
        points { measuredAt overallStatus dbResponseMs }
      }
      paymentOverview {
        totalCount pendingCount succeededCount failedCount canceledCount expiredCount refundedCount
        partialCanceledCount cancelableCount processingCount processingStaleCount
        grossAmount refundedAmount netAmount
      }
      paymentCharts {
        byStatus { status count }
        byMonth { month totalCount succeededCount failedCount canceledCount }
      }
      subscriptions {
        totalSubscribers totalActive totalDispatches activeScheduleCount
        newsletterSubscriberCount issueSubscriberCount
      }
      recentMembers(limit: 8) { userId nickname profileImageUrl joinedAt }
      surveyForms(size: 3) { id title status primaryCategory primaryCategoryLabel questionCount createdAt updatedAt }
      reportedPosts(size: 20) { postId title authorName reportCount blinded lastReportedAt }
    }
  }
`;

export type AdminDashboardSubscriptions = {
  readonly totalSubscribers: number;
  readonly totalActive: number;
  readonly totalDispatches: number;
  readonly activeScheduleCount: number;
  readonly newsletterSubscriberCount: number;
  readonly issueSubscriberCount: number;
};

export type AdminDashboardSurveyForm = {
  readonly id: number;
  readonly title: string;
  readonly status: SurveyFormStatus;
  readonly primaryCategory: SurveyFormPrimaryCategory;
  readonly primaryCategoryLabel: string;
  readonly questionCount: number;
  readonly createdAt: string | null;
  readonly updatedAt: string | null;
};

export type AdminDashboardReportedPost = {
  readonly postId: number;
  readonly title: string;
  readonly authorName: string;
  readonly reportCount: number;
  readonly blinded: boolean;
  readonly lastReportedAt: string | null;
};

export type AdminDashboardData = {
  readonly summary: AdminDashboardSummary;
  readonly serverMetrics: AdminServerMetrics;
  readonly paymentOverview: AdminPaymentOverview;
  readonly paymentCharts: AdminPaymentCharts;
  readonly subscriptions: AdminDashboardSubscriptions;
  readonly recentMembers: readonly AdminDashboardRecentMember[];
  readonly surveyForms: readonly AdminDashboardSurveyForm[];
  readonly reportedPosts: readonly AdminDashboardReportedPost[];
};

type WithStringIds<T, K extends keyof T> = Omit<T, K> & {
  readonly [P in K]: string;
};

type RawAdminDashboard = {
  readonly summary: Omit<AdminDashboardSummary, "revenue"> & {
    readonly revenue: Record<
      keyof AdminDashboardSummary["revenue"],
      string | number
    >;
  };
  readonly serverMetrics: Omit<AdminServerMetrics, "points"> & {
    readonly points: readonly Pick<
      AdminServerMetrics["points"][number],
      "measuredAt" | "overallStatus" | "dbResponseMs"
    >[];
  };
  readonly paymentOverview: Omit<
    AdminPaymentOverview,
    "grossAmount" | "refundedAmount" | "netAmount"
  > & {
    readonly grossAmount: string;
    readonly refundedAmount: string;
    readonly netAmount: string;
  };
  readonly paymentCharts: AdminPaymentCharts;
  readonly subscriptions: AdminDashboardSubscriptions;
  readonly recentMembers: readonly WithStringIds<
    AdminDashboardRecentMember,
    "userId"
  >[];
  readonly surveyForms: readonly WithStringIds<
    AdminDashboardSurveyForm,
    "id"
  >[];
  readonly reportedPosts: readonly WithStringIds<
    AdminDashboardReportedPost,
    "postId"
  >[];
};

export async function fetchAdminDashboard(
  accessToken: string,
): Promise<AdminDashboardData> {
  const { adminDashboard: raw } = await requestGraphql<{
    readonly adminDashboard: RawAdminDashboard;
  }>(ADMIN_DASHBOARD_QUERY, undefined, {
    headers: {
      Authorization: `Bearer ${accessToken}`,
      "Accept-Language": acceptLanguageHeader(),
    },
  });
  const revenue = raw.summary.revenue;
  return {
    summary: {
      ...raw.summary,
      revenue: {
        thisMonthNetAmount: Number(revenue.thisMonthNetAmount),
        billingMonthlyAmount: Number(revenue.billingMonthlyAmount),
        expectedMonthlyAmount: Number(revenue.expectedMonthlyAmount),
        activeBillingCount: Number(revenue.activeBillingCount),
      },
    },
    serverMetrics: {
      ...raw.serverMetrics,
      points: raw.serverMetrics.points.map((point) => ({
        ...point,
        minioResponseMs: null,
        httpRequestCount: 0,
        httpErrorCount: 0,
      })),
    },
    paymentOverview: {
      ...raw.paymentOverview,
      grossAmount: Number(raw.paymentOverview.grossAmount),
      refundedAmount: Number(raw.paymentOverview.refundedAmount),
      netAmount: Number(raw.paymentOverview.netAmount),
    },
    paymentCharts: raw.paymentCharts,
    subscriptions: raw.subscriptions,
    recentMembers: raw.recentMembers.map((member) => ({
      ...member,
      userId: Number(member.userId),
    })),
    surveyForms: raw.surveyForms.map((form) => ({
      ...form,
      id: Number(form.id),
    })),
    reportedPosts: raw.reportedPosts.map((post) => ({
      ...post,
      postId: Number(post.postId),
    })),
  };
}
