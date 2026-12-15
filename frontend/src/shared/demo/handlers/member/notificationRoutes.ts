import type { DemoAccount } from "../../demoAccounts";
import { demoIso } from "../../demoClock";
import { DEMO_PRODUCTS } from "../../demoCatalog";
import {
  type DemoLang,
  type DemoRequest,
  type DemoRoute,
  demoError,
  demoJson,
  demoNoContent,
  demoNotFound,
  readJsonBody,
} from "../../demoHttp";
import { readDemoState, writeDemoState } from "../../demoStore";
import { adminDashboardGraphql, myDashboardGraphql } from "./dashboardGraphql";
import { localized, productName, withAccount } from "./memberSupport";

export type StoredNotification = {
  readonly id: number;
  readonly type: string;
  readonly title: {
    readonly ko: string;
    readonly en: string;
    readonly ja: string;
    readonly zh: string;
  };
  readonly message: {
    readonly ko: string;
    readonly en: string;
    readonly ja: string;
    readonly zh: string;
  };
  readonly link: string | null;
  readonly readAt: string | null;
  readonly createdAt: string;
};

const NOTIFICATION_TYPES: readonly string[] = [
  "RESERVATION_CONFIRMED",
  "RESERVATION_CANCELED",
  "PAYMENT_FAILED",
  "PAYMENT_EXPIRED",
  "RESERVATION_SLOT_AVAILABLE",
  "RESERVATION_EXPIRING_SOON",
  "COMMENT_ON_MY_POST",
  "REPLY_TO_MY_COMMENT",
  "ADMIN_POST_REPORTED",
  "ADMIN_POST_AUTO_BLINDED",
  "ADMIN_PAYMENT_COMPLETED",
  "ADMIN_PAYMENT_ISSUE",
  "EVENT_INTEREST_CHANGED",
  "LUCKY_DRAW_WON",
];

function seedNotifications(account: DemoAccount): StoredNotification[] {
  const base: StoredNotification[] = [
    {
      id: account.id * 100 + 1,
      type: "RESERVATION_CONFIRMED",
      title: {
        ko: "예약이 확정되었어요",
        en: "Booking confirmed",
        ja: "予約が確定しました",
        zh: "预约已确认",
      },
      message: {
        ko: `${DEMO_PRODUCTS[0].name.ko} 예약이 확정되었습니다.`,
        en: `${DEMO_PRODUCTS[0].name.en} has been confirmed.`,
        ja: `${DEMO_PRODUCTS[0].name.ja} の予約が確定しました。`,
        zh: `${DEMO_PRODUCTS[0].name.zh} 预约已确认。`,
      },
      link: "/mypage#recent-bookings",
      readAt: null,
      createdAt: demoIso(0, 9, 12),
    },
    {
      id: account.id * 100 + 2,
      type: "EVENT_INTEREST_CHANGED",
      title: {
        ko: "관심 행사 일정이 바뀌었어요",
        en: "An event you follow changed",
        ja: "気になるイベントの日程が変わりました",
        zh: "关注的活动日程有变",
      },
      message: {
        ko: "한강 라이트 페스티벌 일정이 하루 연장되었습니다.",
        en: "The Han River Light Festival has been extended by one day.",
        ja: "漢江ライトフェスティバルの日程が1日延長されました。",
        zh: "汉江灯光节延长了一天。",
      },
      link: "/event-info",
      readAt: null,
      createdAt: demoIso(-1, 18, 40),
    },
    {
      id: account.id * 100 + 3,
      type: "REPLY_TO_MY_COMMENT",
      title: {
        ko: "내 댓글에 답글이 달렸어요",
        en: "New reply to your comment",
        ja: "コメントに返信がありました",
        zh: "您的评论有新回复",
      },
      message: {
        ko: "다른 회원이 회원님의 글에 답글을 남겼습니다.",
        en: "Another member replied to your post.",
        ja: "他の会員があなたの投稿に返信しました。",
        zh: "有会员回复了您的帖子。",
      },
      link: "/glow",
      readAt: demoIso(-2, 21),
      createdAt: demoIso(-2, 20, 5),
    },
    {
      id: account.id * 100 + 4,
      type: "PAYMENT_FAILED",
      title: {
        ko: "정기 결제에 실패했어요",
        en: "Recurring payment failed",
        ja: "定期決済に失敗しました",
        zh: "定期付款失败",
      },
      message: {
        ko: "카드 한도 또는 잔액을 확인한 뒤 결제 수단을 다시 확인해 주세요.",
        en: "Please check your card limit or balance and verify your payment method.",
        ja: "カードの限度額または残高をご確認のうえ、決済手段を確認してください。",
        zh: "请确认卡片额度或余额后，检查付款方式。",
      },
      link: "/billing",
      readAt: demoIso(-5, 10),
      createdAt: demoIso(-5, 9),
    },
  ];
  if (account.role !== "ADMIN") return base;
  return [
    {
      id: account.id * 100 + 9,
      type: "ADMIN_POST_REPORTED",
      title: {
        ko: "신고된 게시글이 있어요",
        en: "A post was reported",
        ja: "通報された投稿があります",
        zh: "有被举报的帖子",
      },
      message: {
        ko: "커뮤니티 글이 신고되어 검토 중입니다.",
        en: "A community post was reported and is under review.",
        ja: "コミュニティ投稿が通報され、確認中です。",
        zh: "一条社区帖子被举报，正在审核中。",
      },
      link: "/admin/glow-community/reports",
      readAt: null,
      createdAt: demoIso(0, 8, 30),
    },
    ...base,
  ];
}

const notificationKey = (account: DemoAccount): string =>
  `member-notifications-${account.key}`;
export const readNotifications = (account: DemoAccount): StoredNotification[] =>
  readDemoState(notificationKey(account), () => seedNotifications(account));

export function pushNotification(
  account: DemoAccount,
  item: StoredNotification,
): void {
  const current = readNotifications(account);
  if (current.some((existing) => existing.id === item.id)) return;
  writeDemoState(notificationKey(account), [item, ...current]);
}

export function markNotificationRead(
  account: DemoAccount,
  id: number,
): StoredNotification | null {
  const items = readNotifications(account).map((item) =>
    item.id === id
      ? { ...item, readAt: item.readAt ?? new Date().toISOString() }
      : item,
  );
  const found = items.find((item) => item.id === id) ?? null;
  if (found) writeDemoState(notificationKey(account), items);
  return found;
}

export const toSiteNotification = (
  item: StoredNotification,
  lang: DemoLang,
) => ({
  id: item.id,
  type: item.type,
  title: localized(item.title, lang),
  message: localized(item.message, lang),
  link: item.link,
  readAt: item.readAt,
  createdAt: item.createdAt,
});

const preferenceKey = (account: DemoAccount): string =>
  `member-notification-prefs-${account.key}`;

function preferences(
  account: DemoAccount,
): { readonly type: string; readonly enabled: boolean }[] {
  const disabled = readDemoState<string[]>(preferenceKey(account), () => []);
  return NOTIFICATION_TYPES.map((type) => ({
    type,
    enabled: !disabled.includes(type),
  }));
}

const STREAM_OPEN_MS = 25_000;

function notificationStream(request: DemoRequest): Response {
  if (!request.account)
    return demoError(401, "UNAUTHORIZED", "로그인이 필요합니다.");
  const encoder = new TextEncoder();
  let timer: number | null = null;
  const stream = new ReadableStream<Uint8Array>({
    start(controller) {
      controller.enqueue(encoder.encode(": stream connected\n\n"));
      timer = window.setTimeout(() => controller.close(), STREAM_OPEN_MS);
    },
    cancel() {
      if (timer !== null) window.clearTimeout(timer);
    },
  });
  return new Response(stream, {
    status: 200,
    headers: { "Content-Type": "text/event-stream;charset=UTF-8" },
  });
}

function graphql(request: DemoRequest): Response | Promise<Response> {
  const body = readJsonBody<{ query: string; variables: { size?: number } }>(
    request,
  );
  const query = body.query ?? "";
  if (query.includes("adminDashboard")) {
    return adminDashboardGraphql(request, query);
  }
  if (query.includes("myDashboard")) {
    return myDashboardGraphql(request, query);
  }
  if (query.includes("popularProducts")) {
    const size = Number(body.variables?.size ?? 5);
    return demoJson({
      data: {
        popularProducts: [...DEMO_PRODUCTS]
          .sort(
            (a, b) =>
              b.wishCount - a.wishCount ||
              b.rating - a.rating ||
              b.reviewCount - a.reviewCount ||
              b.id - a.id,
          )
          .slice(0, size)
          .map((product) => ({
            id: String(product.id),
            name: productName(product, request.lang),
            minPrice: String(product.price),
            wishCount: product.wishCount,
            tagNames: product.tags,
            averageRating: product.rating.toFixed(1),
            reviewCount: product.reviewCount,
            thumbnailUrl: product.imageUrl,
          })),
      },
    });
  }
  if (query.includes("health")) {
    return demoJson({ data: { health: "OK" } });
  }
  return demoJson({
    errors: [
      {
        message: "지원하지 않는 GraphQL 쿼리입니다.",
        extensions: { classification: "ValidationError" },
      },
    ],
  });
}

const platformResponse = (data: unknown, message: string) => ({
  success: true,
  message,
  data,
  errors: null,
  timestamp: new Date().toISOString().slice(0, 19).replace("T", " "),
  requestId: `req-${Date.now()}`,
  statusCode: 200,
});

const demoJwt = () => ({
  grantType: "Bearer",
  accessToken: "ig.platform.access-token",
  refreshToken: "ig.platform.refresh-token",
  accessTokenExpiresIn: 3600,
});

export const notificationRoutes: readonly DemoRoute[] = [
  {
    method: "GET",
    path: "/notifications",
    handle: (request) =>
      withAccount(request, (account) =>
        demoJson(
          readNotifications(account).map((item) =>
            toSiteNotification(item, request.lang),
          ),
        ),
      ),
  },
  {
    method: "GET",
    path: "/notifications/unread-count",
    handle: (request) =>
      withAccount(request, (account) =>
        demoJson({
          count: readNotifications(account).filter((item) => !item.readAt)
            .length,
        }),
      ),
  },
  { method: "GET", path: "/notifications/stream", handle: notificationStream },
  {
    method: "POST",
    path: "/notifications/read-all",
    handle: (request) =>
      withAccount(request, (account) => {
        const now = new Date().toISOString();
        writeDemoState(
          notificationKey(account),
          readNotifications(account).map((item) => ({
            ...item,
            readAt: item.readAt ?? now,
          })),
        );
        return demoNoContent();
      }),
  },
  {
    method: "POST",
    path: "/notifications/:notificationId/read",
    handle: (request) =>
      withAccount(request, (account) => {
        const found = markNotificationRead(
          account,
          Number(request.params.notificationId),
        );
        if (!found) return demoNotFound();
        return demoJson(toSiteNotification(found, request.lang));
      }),
  },
  {
    method: "GET",
    path: "/notification-preferences",
    handle: (request) =>
      withAccount(request, (account) => demoJson(preferences(account))),
  },
  {
    method: "PUT",
    path: "/notification-preferences/:type",
    handle: (request) =>
      withAccount(request, (account) => {
        const type = request.params.type;
        const enabled =
          readJsonBody<{ enabled: boolean }>(request).enabled !== false;
        const disabled = readDemoState<string[]>(
          preferenceKey(account),
          () => [],
        ).filter((item) => item !== type);
        writeDemoState(
          preferenceKey(account),
          enabled ? disabled : [...disabled, type],
        );
        return demoJson({ type, enabled });
      }),
  },
  { method: "POST", path: "/graphql", handle: graphql },
  {
    method: "POST",
    path: "/platform/auth/login",
    handle: () => demoJson(platformResponse(demoJwt(), "로그인 성공")),
  },
  {
    method: "POST",
    path: "/platform/auth/refresh",
    handle: () => demoJson(platformResponse(demoJwt(), "토큰 재발급")),
  },
  {
    method: "POST",
    path: "/platform/auth/register",
    handle: (request) => {
      const body = readJsonBody<{ email: string; username: string }>(request);
      return demoJson(
        platformResponse(
          {
            id: 77,
            email: body.email ?? "partner.ops@example.com",
            username: body.username ?? "ig-platform",
          },
          "가입 완료",
        ),
      );
    },
  },
  {
    method: "POST",
    path: "/platform/auth/recovery/initiate",
    handle: () =>
      demoJson(
        platformResponse(
          { requested: true, message: "복구 메일을 보냈습니다." },
          "복구 요청 완료",
        ),
      ),
  },
  {
    method: "POST",
    path: "/platform/auth/recovery/reset",
    handle: () =>
      demoJson(
        platformResponse(
          {
            requested: true,
            message: "비밀번호를 변경했습니다.",
          },
          "재설정 완료",
        ),
      ),
  },
];
