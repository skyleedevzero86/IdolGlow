import { acceptLanguageHeader } from "../../ui/i18n/uiLangStorage";
import { requestGraphql } from "../infrastructure/graphql/gqlRequest";
import type { SiteNotification } from "./notificationApi";
import type { TossBillingSubscriptionStatus } from "./tossBilling/types/TossBillingSubscription";

const MY_DASHBOARD_QUERY = `
  query MyDashboard {
    myDashboard {
      unreadNotificationCount
      reportCount
      visitDays
      postCount
      reviewCount
      subscription { status orderName amount nextBillingAt }
      payments { amount approvedAt }
      recentNotifications(size: 3) { id type title message link readAt createdAt }
    }
  }
`;

type RawMyDashboard = {
  readonly unreadNotificationCount: number;
  readonly reportCount: number;
  readonly visitDays: number;
  readonly postCount: number;
  readonly reviewCount: number;
  readonly subscription: {
    readonly status: TossBillingSubscriptionStatus;
    readonly orderName: string;
    readonly amount: string;
    readonly nextBillingAt: string | null;
  } | null;
  readonly payments: readonly {
    readonly amount: string;
    readonly approvedAt: string | null;
  }[];
  readonly recentNotifications: readonly (Omit<SiteNotification, "id"> & {
    readonly id: string;
  })[];
};

export type MyDashboardSubscription = {
  readonly status: TossBillingSubscriptionStatus;
  readonly orderName: string;
  readonly amount: number;
  readonly nextBillingAt: string | null;
};

export type MyDashboardPayment = {
  readonly amount: number;
  readonly approvedAt: string | null;
};

export type MyDashboard = {
  readonly unreadNotificationCount: number;
  readonly reportCount: number;
  readonly visitDays: number;
  readonly postCount: number;
  readonly reviewCount: number;
  readonly subscription: MyDashboardSubscription | null;
  readonly payments: readonly MyDashboardPayment[];
  readonly recentNotifications: readonly SiteNotification[];
};

export async function fetchMyDashboard(
  accessToken: string,
): Promise<MyDashboard> {
  const { myDashboard: raw } = await requestGraphql<{
    readonly myDashboard: RawMyDashboard;
  }>(MY_DASHBOARD_QUERY, undefined, {
    headers: {
      Authorization: `Bearer ${accessToken}`,
      "Accept-Language": acceptLanguageHeader(),
    },
  });
  return {
    ...raw,
    subscription: raw.subscription
      ? { ...raw.subscription, amount: Number(raw.subscription.amount) }
      : null,
    payments: raw.payments.map((payment) => ({
      amount: Number(payment.amount),
      approvedAt: payment.approvedAt,
    })),
    recentNotifications: raw.recentNotifications.map((item) => ({
      ...item,
      id: Number(item.id),
    })),
  };
}
