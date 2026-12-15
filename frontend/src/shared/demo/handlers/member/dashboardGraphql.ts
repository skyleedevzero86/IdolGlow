import { type DemoRequest, demoJson, matchDemoPath } from "../../demoHttp";

const DEFAULT_PAYMENTS = 100;
const MAX_PAYMENTS = 200;
const DEFAULT_NOTIFICATIONS = 3;
const MAX_NOTIFICATIONS = 20;

type Page = { readonly totalElements?: number };
type Notification = {
  readonly id: number;
  readonly type: string;
  readonly title: string;
  readonly message: string;
  readonly link: string | null;
  readonly readAt: string | null;
  readonly createdAt: string | null;
};
type Payment = Readonly<Record<string, unknown>> & {
  readonly paymentId: number;
  readonly reservationId: number;
  readonly productId: number;
  readonly amount: number;
  readonly cancelAmount: number;
};
type Overview = {
  readonly subscription: {
    readonly status: string;
    readonly orderName: string;
    readonly amount: number;
    readonly nextBillingAt: string | null;
  } | null;
};

const clamp = (value: unknown, fallback: number, max: number): number => {
  const parsed = Number(value ?? fallback);
  return Math.min(
    Math.max(Number.isFinite(parsed) ? Math.trunc(parsed) : fallback, 1),
    max,
  );
};

const argument = (query: string, field: string): string | undefined =>
  new RegExp(`${field}\\s*\\(\\s*size\\s*:\\s*(\\d+)`).exec(query)?.[1];

async function internalGet<T>(request: DemoRequest, path: string): Promise<T> {
  const { DEMO_ROUTES } = await import("../../demoRoutes");
  const [pathname, search = ""] = path.split("?");
  for (const route of DEMO_ROUTES) {
    if (route.method !== "GET") continue;
    const params = matchDemoPath(route.path, pathname);
    if (!params) continue;
    const response = await route.handle({
      ...request,
      method: "GET",
      path: pathname,
      params,
      query: new URLSearchParams(search),
      body: null,
    });
    return (await response.json()) as T;
  }
  throw new Error(`데모 경로를 찾지 못했습니다: ${path}`);
}

const paymentNode = (payment: Payment) => ({
  ...payment,
  paymentId: String(payment.paymentId),
  reservationId: String(payment.reservationId),
  productId: String(payment.productId),
  amount: String(payment.amount),
  cancelAmount: String(payment.cancelAmount),
});

export async function myDashboardGraphql(
  request: DemoRequest,
  query: string,
): Promise<Response> {
  if (!request.account) {
    return demoJson({
      errors: [
        {
          message: "로그인이 필요합니다.",
          extensions: {
            classification: "UNAUTHORIZED",
            errorCode: "UNAUTHENTICATED",
            status: 401,
          },
        },
      ],
    });
  }
  const [unread, mine, posts, reviews, overview, payments, notifications] =
    await Promise.all([
      internalGet<{ readonly count: number }>(
        request,
        "/notifications/unread-count",
      ),
      internalGet<{ readonly reportCount: number; readonly visitDays: number }>(
        request,
        "/me/dashboard",
      ),
      internalGet<Page>(request, "/api/glow-community/me/posts?page=0&size=1"),
      internalGet<Page>(request, "/me/reviews?page=0&size=1"),
      internalGet<Overview>(request, "/payments/toss/billing/overview"),
      internalGet<readonly Payment[]>(request, "/mypage/payments"),
      internalGet<readonly Notification[]>(request, "/notifications"),
    ]);
  const subscription = overview.subscription;
  return demoJson({
    data: {
      myDashboard: {
        unreadNotificationCount: unread.count,
        reportCount: mine.reportCount,
        visitDays: mine.visitDays,
        postCount: posts.totalElements ?? 0,
        reviewCount: reviews.totalElements ?? 0,
        subscription: subscription
          ? {
              status: subscription.status,
              orderName: subscription.orderName,
              amount: String(subscription.amount),
              nextBillingAt: subscription.nextBillingAt,
            }
          : null,
        payments: payments
          .slice(
            0,
            clamp(argument(query, "payments"), DEFAULT_PAYMENTS, MAX_PAYMENTS),
          )
          .map(paymentNode),
        recentNotifications: notifications
          .slice(
            0,
            clamp(
              argument(query, "recentNotifications"),
              DEFAULT_NOTIFICATIONS,
              MAX_NOTIFICATIONS,
            ),
          )
          .map((item) => ({ ...item, id: String(item.id) })),
      },
    },
  });
}

type Row = Readonly<Record<string, unknown>>;
type Paged = {
  readonly items?: readonly Row[];
  readonly content?: readonly Row[];
};

const withStringId = (row: Row, key: string): Row => ({
  ...row,
  [key]: String(row[key]),
});

const asText = (row: Row, keys: readonly string[]): Row => ({
  ...row,
  ...Object.fromEntries(keys.map((key) => [key, String(row[key] ?? 0)])),
});

export async function adminDashboardGraphql(
  request: DemoRequest,
  query: string,
): Promise<Response> {
  if (request.account?.role !== "ADMIN") {
    const classification = request.account ? "FORBIDDEN" : "UNAUTHORIZED";
    const message = request.account ? "Forbidden" : "Unauthorized";
    return demoJson({ errors: [{ message, extensions: { classification } }] });
  }
  const hours = clamp(
    /serverMetrics\s*\(\s*hours\s*:\s*(\d+)/.exec(query)?.[1],
    24,
    168,
  );
  const limit = clamp(
    /recentMembers\s*\(\s*limit\s*:\s*(\d+)/.exec(query)?.[1],
    8,
    20,
  );
  const surveySize = clamp(argument(query, "surveyForms"), 3, 50);
  const reportSize = clamp(argument(query, "reportedPosts"), 20, 50);
  const [
    summary,
    metrics,
    overview,
    charts,
    subscriptions,
    members,
    surveys,
    reports,
  ] = await Promise.all([
    internalGet<Row & { readonly revenue: Row }>(
      request,
      "/admin/dashboard/summary",
    ),
    internalGet<Row>(request, `/admin/dashboard/server-metrics?hours=${hours}`),
    internalGet<Row>(request, "/admin/payments/overview"),
    internalGet<Row>(request, "/admin/payments/charts"),
    internalGet<
      Row & { readonly schedules?: readonly { readonly active: boolean }[] }
    >(request, "/admin/subscriptions"),
    internalGet<readonly Row[]>(
      request,
      `/admin/dashboard/recent-members?limit=${limit}`,
    ),
    internalGet<Paged>(
      request,
      `/admin/survey-forms/page?page=1&size=${surveySize}`,
    ),
    internalGet<Paged>(
      request,
      `/api/admin/glow-community/reports?page=0&size=${reportSize}`,
    ),
  ]);
  return demoJson({
    data: {
      adminDashboard: {
        summary: {
          ...summary,
          revenue: asText(summary.revenue, [
            "thisMonthNetAmount",
            "billingMonthlyAmount",
            "expectedMonthlyAmount",
          ]),
        },
        serverMetrics: metrics,
        paymentOverview: asText(overview, [
          "grossAmount",
          "refundedAmount",
          "netAmount",
        ]),
        paymentCharts: charts,
        subscriptions: {
          ...subscriptions,
          activeScheduleCount: (subscriptions.schedules ?? []).filter(
            (schedule) => schedule.active,
          ).length,
        },
        recentMembers: members.map((row) => withStringId(row, "userId")),
        surveyForms: (surveys.content ?? []).map((row) =>
          withStringId(row, "id"),
        ),
        reportedPosts: (reports.items ?? []).map((row) =>
          withStringId(row, "postId"),
        ),
      },
    },
  });
}
