import type { DemoAccount } from "../../demoAccounts";
import {
  type DemoRequest,
  type DemoRoute,
  demoJson,
  queryNumber,
} from "../../demoHttp";
import { localized, withAccount } from "../member/memberSupport";
import {
  type StoredNotification,
  markNotificationRead,
  readNotifications,
} from "../member/notificationRoutes";

type AlertCategory = "verification" | "activity" | "finance";

const CATEGORY_LABELS: Readonly<Record<AlertCategory | "all", string>> = {
  all: "전체",
  verification: "회원인증",
  activity: "활동소식",
  finance: "금융·자산",
};

const FINANCE_TYPES: ReadonlySet<string> = new Set([
  "PAYMENT_FAILED",
  "PAYMENT_EXPIRED",
  "ADMIN_PAYMENT_COMPLETED",
  "ADMIN_PAYMENT_ISSUE",
]);

const CHANNEL_LABELS: Readonly<Record<string, string>> = {
  PAYMENT_FAILED: "결제",
  PAYMENT_EXPIRED: "결제",
  RESERVATION_CONFIRMED: "예약",
  RESERVATION_CANCELED: "예약",
  RESERVATION_SLOT_AVAILABLE: "예약",
  RESERVATION_EXPIRING_SOON: "예약",
  COMMENT_ON_MY_POST: "커뮤니티",
  REPLY_TO_MY_COMMENT: "커뮤니티",
  EVENT_INTEREST_CHANGED: "관심 공연",
};

const VISIBLE_DAYS = 31;

const categoryOf = (item: StoredNotification): AlertCategory =>
  FINANCE_TYPES.has(item.type) ? "finance" : "activity";

const isVisible = (item: StoredNotification): boolean =>
  Date.now() - new Date(item.createdAt).getTime() <=
  VISIBLE_DAYS * 86_400_000;

const relativeLabel = (iso: string): string => {
  const minutes = Math.max(
    0,
    Math.floor((Date.now() - new Date(iso).getTime()) / 60000),
  );
  if (minutes < 60) return `${minutes}분전`;
  if (minutes < 1440) return `${Math.floor(minutes / 60)}시간전`;
  return `${Math.floor(minutes / 1440)}일전`;
};

const toAlert = (item: StoredNotification, request: DemoRequest) => {
  const category = categoryOf(item);
  return {
    id: item.id,
    tab: "alert",
    category,
    categoryLabel: CATEGORY_LABELS[category],
    senderName: localized(item.title, request.lang),
    channelLabel: CHANNEL_LABELS[item.type] ?? "관리자",
    message: localized(item.message, request.lang),
    receivedAt: item.createdAt,
    receivedAtLabel: relativeLabel(item.createdAt),
    iconText: category === "finance" ? "₩" : "G",
    iconTone: category === "finance" ? "#dcfce7" : "#fef3c7",
    unread: item.readAt === null,
  };
};

const matchesKeyword = (
  item: StoredNotification,
  keyword: string,
  request: DemoRequest,
): boolean =>
  !keyword ||
  [localized(item.title, request.lang), localized(item.message, request.lang)]
    .join(" ")
    .toLowerCase()
    .includes(keyword.toLowerCase());

const unreadCount = (account: DemoAccount): number =>
  readNotifications(account).filter(
    (item) => isVisible(item) && item.readAt === null,
  ).length;

const listAlerts = (request: DemoRequest, account: DemoAccount): Response => {
  const status = request.query.get("status") === "read" ? "read" : "unread";
  const category = request.query.get("category") ?? "all";
  const keyword = (request.query.get("q") ?? "").trim();
  const page = Math.max(1, queryNumber(request, "page", 1));
  const size = Math.min(Math.max(1, queryNumber(request, "size", 10)), 20);
  const statusItems = readNotifications(account)
    .filter(isVisible)
    .filter((item) => matchesKeyword(item, keyword, request))
    .filter((item) => (status === "unread") === (item.readAt === null))
    .sort((a, b) => b.createdAt.localeCompare(a.createdAt));
  const filtered = statusItems.filter(
    (item) => category === "all" || categoryOf(item) === category,
  );
  const start = (page - 1) * size;
  const categoryCount = (id: string): number =>
    id === "all"
      ? statusItems.length
      : statusItems.filter((item) => categoryOf(item) === id).length;
  return demoJson({
    items: filtered
      .slice(start, start + size)
      .map((item) => toAlert(item, request)),
    categories: (["all", "verification", "activity", "finance"] as const).map(
      (id) => ({
        id,
        label: CATEGORY_LABELS[id],
        count: categoryCount(id),
      }),
    ),
    page,
    size,
    totalElements: filtered.length,
    totalPages: filtered.length === 0 ? 0 : Math.ceil(filtered.length / size),
    hasNext: start + size < filtered.length,
    tab: status,
    activeCategory: category,
  });
};

const markRead = (request: DemoRequest, account: DemoAccount): Response => {
  markNotificationRead(account, Number(request.params.alertId));
  return demoJson({ count: unreadCount(account) });
};

export const glowAlertRoutes: readonly DemoRoute[] = [
  {
    method: "GET",
    path: "/api/glow-alerts",
    handle: (request) =>
      withAccount(request, (account) => listAlerts(request, account)),
  },
  {
    method: "GET",
    path: "/api/glow-alerts/unread-count",
    handle: (request) =>
      withAccount(request, (account) =>
        demoJson({ count: unreadCount(account) }),
      ),
  },
  {
    method: "POST",
    path: "/api/glow-alerts/:alertId/read",
    handle: (request) =>
      withAccount(request, (account) => markRead(request, account)),
  },
];
