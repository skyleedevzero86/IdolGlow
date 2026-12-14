import { demoIso, demoLocalDateTime } from "../../demoClock";
import {
  type DemoRequest,
  type DemoRoute,
  demoJson,
  demoNotFound,
  offsetPage,
  queryNumber,
  readJsonBody,
} from "../../demoHttp";
import { readDemoState, writeDemoState } from "../../demoStore";
import { STATE_PREFIX, adminOnly, containsKeyword } from "./adminContentCommon";

type ContentType = "NEWSLETTER" | "IDOLGLOW_ISSUE" | "PRODUCT_RECOMMENDATION";

type Schedule = {
  readonly id: number;
  readonly contentType: ContentType;
  readonly contentTypeLabel: string;
  readonly frequencyType: "DAILY" | "WEEKLY";
  readonly frequencyTypeLabel: string;
  readonly dayOfWeek: string | null;
  readonly dayOfWeekLabel: string | null;
  readonly dispatchTime: string;
  readonly active: boolean;
  readonly nextDispatchAt: string | null;
};

type Dispatch = {
  readonly id: number;
  readonly contentType: ContentType;
  readonly contentTypeLabel: string;
  readonly contentSlug: string;
  readonly contentTitle: string;
  readonly contentSummary: string | null;
  readonly dispatchChannel: string;
  readonly dispatchChannelLabel: string;
  readonly dispatchStatus: string;
  readonly dispatchStatusLabel: string;
  readonly recipientCount: number;
  readonly sentCount: number;
  readonly failedCount: number;
  readonly skippedCount: number;
  readonly dispatchedAt: string;
};

type MailLog = {
  readonly id: number;
  readonly kind: string;
  readonly kindLabel: string;
  readonly recipientEmail: string;
  readonly subject: string;
  readonly status: string;
  readonly statusLabel: string;
  readonly error: string | null;
  readonly dispatchId: number | null;
  readonly sentAt: string | null;
  readonly createdAt: string;
};

const SCHEDULES = `${STATE_PREFIX}subscription-schedules`;

const CONTENT_LABELS: Readonly<Record<ContentType, string>> = {
  NEWSLETTER: "뉴스레터",
  IDOLGLOW_ISSUE: "IdolGlow 이슈",
  PRODUCT_RECOMMENDATION: "상품 추천 메일",
};

const DAY_LABELS: Readonly<Record<string, string>> = {
  MONDAY: "월요일",
  TUESDAY: "화요일",
  WEDNESDAY: "수요일",
  THURSDAY: "목요일",
  FRIDAY: "금요일",
  SATURDAY: "토요일",
  SUNDAY: "일요일",
};

const STATUS_LABELS: Readonly<Record<string, string>> = {
  SENT: "발송 완료",
  PARTIAL_FAILED: "일부 실패",
  FAILED: "실패",
  RECORDED: "기록됨",
  SENDING: "발송 중",
  SKIPPED: "건너뜀",
};

const MAIL_NAMES: readonly string[] = [
  "minji.kim",
  "seoyeon.park",
  "jihoon.lee",
  "haruka.sato",
  "emma.wilson",
  "liwei.chen",
  "yuna.choi",
  "daniel.brown",
  "sora.tanaka",
  "xiaoyu.wang",
  "hyejin.jung",
  "lucas.martin",
];

const MEMBER_NICKNAMES: readonly string[] = [
  "별빛여행자",
  "서울산책러",
  "댄스초보",
  "한복좋아",
  "응원봉수집가",
  "뷰티탐험가",
  "공연덕후",
  "망원맛집러",
  "북촌걷기",
  "K팝입문",
  "야경헌터",
  "주말클래스",
  "포토카드러",
  "축제메이트",
];

const demoEmail = (index: number): string =>
  `${MAIL_NAMES[index % MAIL_NAMES.length]}${index >= MAIL_NAMES.length ? Math.floor(index / MAIL_NAMES.length) + 1 : ""}@example.com`;

const buildSchedule = (
  id: number,
  contentType: ContentType,
  frequencyType: "DAILY" | "WEEKLY",
  dayOfWeek: string | null,
  dispatchTime: string,
  active: boolean,
): Schedule => ({
  id,
  contentType,
  contentTypeLabel: CONTENT_LABELS[contentType],
  frequencyType,
  frequencyTypeLabel: frequencyType === "DAILY" ? "매일" : "매주",
  dayOfWeek,
  dayOfWeekLabel: dayOfWeek ? (DAY_LABELS[dayOfWeek] ?? dayOfWeek) : null,
  dispatchTime,
  active,
  nextDispatchAt: active
    ? demoLocalDateTime(
        frequencyType === "DAILY" ? 1 : 4,
        Number(dispatchTime.slice(0, 2)),
      )
    : null,
});

const seedSchedules = (): Schedule[] => [
  buildSchedule(1, "NEWSLETTER", "WEEKLY", "MONDAY", "10:00", true),
  buildSchedule(2, "IDOLGLOW_ISSUE", "WEEKLY", "FRIDAY", "09:00", true),
  buildSchedule(3, "PRODUCT_RECOMMENDATION", "DAILY", null, "11:00", false),
];

const DISPATCH_TITLES: readonly (readonly [ContentType, string, string])[] = [
  ["NEWSLETTER", "newsletter-autumn", "가을 K-컬처 뉴스레터"],
  ["IDOLGLOW_ISSUE", "issue-vol-12", "IdolGlow Vol.12 발행 안내"],
  ["PRODUCT_RECOMMENDATION", "recommendation-weekly", "이번 주 추천 체험"],
  ["NEWSLETTER", "newsletter-concert", "연말 공연 특집 뉴스레터"],
  ["IDOLGLOW_ISSUE", "issue-vol-11", "IdolGlow Vol.11 발행 안내"],
  ["PRODUCT_RECOMMENDATION", "recommendation-beauty", "뷰티 체험 추천"],
];

const DISPATCHES: readonly Dispatch[] = Array.from(
  { length: 18 },
  (_, index) => {
    const [contentType, slug, title] =
      DISPATCH_TITLES[index % DISPATCH_TITLES.length];
    const recipientCount = 40 + ((index * 13) % 60);
    const failedCount = index % 5 === 2 ? 3 : 0;
    const skippedCount = index % 4 === 1 ? 2 : 0;
    const status = failedCount > 0 ? "PARTIAL_FAILED" : "SENT";
    return {
      id: 300 - index,
      contentType,
      contentTypeLabel: CONTENT_LABELS[contentType],
      contentSlug: slug,
      contentTitle: title,
      contentSummary: "구독자에게 정기 발송된 콘텐츠입니다.",
      dispatchChannel: "EMAIL",
      dispatchChannelLabel: "이메일",
      dispatchStatus: status,
      dispatchStatusLabel: STATUS_LABELS[status],
      recipientCount,
      sentCount: recipientCount - failedCount - skippedCount,
      failedCount,
      skippedCount,
      dispatchedAt: demoIso(-index * 2, 10),
    };
  },
);

const MAIL_KINDS: readonly (readonly [string, string])[] = [
  ["NEWSLETTER", "뉴스레터"],
  ["IDOLGLOW", "IdolGlow 이슈"],
  ["PRODUCT_RECOMMENDATION", "상품 추천"],
  ["AUTH", "인증 메일"],
  ["PAYMENT", "결제 안내"],
];

const MAIL_LOGS: readonly MailLog[] = Array.from({ length: 36 }, (_, index) => {
  const [kind, kindLabel] = MAIL_KINDS[index % MAIL_KINDS.length];
  const status =
    index % 9 === 4 ? "FAILED" : index % 11 === 7 ? "SKIPPED" : "SENT";
  return {
    id: 900 - index,
    kind,
    kindLabel,
    recipientEmail: demoEmail((index % 24) + 1),
    subject: `[IdolGlow] ${kindLabel} 안내 #${900 - index}`,
    status,
    statusLabel: STATUS_LABELS[status],
    error: status === "FAILED" ? "수신 서버가 응답하지 않았습니다." : null,
    dispatchId:
      kind === "AUTH" || kind === "PAYMENT"
        ? null
        : DISPATCHES[index % DISPATCHES.length].id,
    sentAt:
      status === "SENT"
        ? demoIso(-Math.floor(index / 3), 10, index % 60)
        : null,
    createdAt: demoIso(-Math.floor(index / 3), 10, index % 60),
  };
});

const EMAIL_SUBSCRIBERS = Array.from({ length: 24 }, (_, index) => {
  const newsletter = index % 3 !== 2;
  const idolglowIssue = index % 2 === 0;
  const active = index % 7 !== 6;
  const targets = [
    newsletter ? "NEWSLETTER" : null,
    idolglowIssue ? "IDOLGLOW_ISSUE" : null,
  ].filter((item): item is string => item !== null);
  return {
    id: 500 + index,
    email: demoEmail(index + 1),
    newsletter,
    idolglowIssue,
    subscribedTargets: targets,
    subscribedTargetLabels: targets.map((item) =>
      item === "NEWSLETTER" ? "뉴스레터" : "IdolGlow 이슈",
    ),
    active,
    statusLabel: active ? "구독 중" : "구독 해지",
    source: index % 2 === 0 ? "FOOTER" : "SIGNUP",
    consentedAt: demoIso(-60 + index),
    subscribedAt: demoIso(-60 + index),
  };
});

const RECOMMENDATION_SUBSCRIBERS = Array.from({ length: 14 }, (_, index) => {
  const active = index % 5 !== 4;
  const basis = index % 2 === 0 ? "AUTO" : "POPULAR";
  return {
    id: 700 + index,
    userId: 2000 + index,
    email: demoEmail(index + 30),
    nickname: MEMBER_NICKNAMES[index % MEMBER_NICKNAMES.length],
    active,
    statusLabel: active ? "수신 동의" : "수신 거부",
    preferredBasis: basis,
    preferredBasisLabel: basis === "AUTO" ? "설문 기반 자동" : "인기 상품",
    consentSource: "MYPAGE",
    consentSourceLabel: "마이페이지",
    consentedAt: demoIso(-40 + index),
    unsubscribedAt: active ? null : demoIso(-2),
    lastSentAt: active ? demoIso(-1, 11) : null,
    consentRemindedAt: null,
  };
});

const readSchedules = (): Schedule[] => readDemoState(SCHEDULES, seedSchedules);

const pageOf = <T>(request: DemoRequest, items: readonly T[]): Response =>
  demoJson(
    offsetPage(
      items,
      queryNumber(request, "page", 0),
      queryNumber(request, "size", 20),
    ),
  );

const inDateRange = (request: DemoRequest, iso: string): boolean => {
  const from = request.query.get("from");
  const to = request.query.get("to");
  const day = iso.slice(0, 10);
  if (from && day < from) return false;
  return !(to && day > to);
};

const overview = (): Response => {
  const schedules = readSchedules();
  return demoJson({
    totalActive: EMAIL_SUBSCRIBERS.filter((item) => item.active).length,
    totalSubscribers: EMAIL_SUBSCRIBERS.length,
    newsletterSubscriberCount: EMAIL_SUBSCRIBERS.filter(
      (item) => item.newsletter,
    ).length,
    issueSubscriberCount: EMAIL_SUBSCRIBERS.filter((item) => item.idolglowIssue)
      .length,
    totalDispatches: DISPATCHES.length,
    schedules,
    latestContents: DISPATCH_TITLES.slice(0, 3).map(
      ([contentType, slug, title], index) => ({
        contentType,
        contentTypeLabel: CONTENT_LABELS[contentType],
        title,
        slug,
        summary: "이번 주 IdolGlow 에디터가 고른 콘텐츠입니다.",
        publishedAt: demoIso(-index * 3),
      }),
    ),
  });
};

const upsertSchedule = (request: DemoRequest): Response => {
  const raw = request.params.contentType;
  const contentType: ContentType =
    raw === "IDOLGLOW_ISSUE" || raw === "PRODUCT_RECOMMENDATION"
      ? raw
      : "NEWSLETTER";
  const body = readJsonBody<{
    frequencyType: "DAILY" | "WEEKLY";
    dayOfWeek: string | null;
    dispatchTime: string;
    active: boolean;
  }>(request);
  const current = readSchedules();
  const previous = current.find((item) => item.contentType === contentType);
  const frequencyType = body.frequencyType === "DAILY" ? "DAILY" : "WEEKLY";
  const next = buildSchedule(
    previous?.id ?? current.length + 1,
    contentType,
    frequencyType,
    frequencyType === "WEEKLY" ? (body.dayOfWeek ?? "MONDAY") : null,
    body.dispatchTime ?? previous?.dispatchTime ?? "10:00",
    body.active ?? previous?.active ?? true,
  );
  writeDemoState(
    SCHEDULES,
    previous
      ? current.map((item) => (item.contentType === contentType ? next : item))
      : [...current, next],
  );
  return demoJson(next);
};

const emailSubscribers = (request: DemoRequest): Response => {
  const audience = request.query.get("audience");
  const status = request.query.get("status");
  const rows = EMAIL_SUBSCRIBERS.filter(
    (item) =>
      containsKeyword(request.query.get("keyword"), [item.email]) &&
      (!audience || item.subscribedTargets.includes(audience)) &&
      (!status || (status === "ACTIVE") === item.active),
  );
  return pageOf(request, rows);
};

const recommendationSubscribers = (request: DemoRequest): Response => {
  const status = request.query.get("status");
  const basis = request.query.get("basis");
  const rows = RECOMMENDATION_SUBSCRIBERS.filter(
    (item) =>
      containsKeyword(request.query.get("keyword"), [
        item.email,
        item.nickname,
      ]) &&
      (!status || (status === "ACTIVE") === item.active) &&
      (!basis || item.preferredBasis === basis),
  );
  return pageOf(request, rows);
};

const dispatches = (request: DemoRequest): Response => {
  const contentType = request.query.get("contentType");
  const status = request.query.get("status");
  const rows = DISPATCHES.filter(
    (item) =>
      containsKeyword(request.query.get("keyword"), [
        item.contentTitle,
        item.contentSlug,
      ]) &&
      (!contentType || item.contentType === contentType) &&
      (!status || item.dispatchStatus === status) &&
      inDateRange(request, item.dispatchedAt),
  );
  return pageOf(request, rows);
};

const mailHtml = (subject: string): string =>
  `<div style="font-family:sans-serif;padding:24px"><h2>${subject}</h2><p>IdolGlow 에서 보내 드리는 소식입니다. 이번 주 추천 콘텐츠를 확인해 보세요.</p><p><a href="#">더 보기</a></p></div>`;

const dispatchDetail = (request: DemoRequest): Response => {
  const dispatch = DISPATCHES.find(
    (item) => item.id === Number(request.params.dispatchId),
  );
  if (!dispatch) return demoNotFound();
  const status = request.query.get("status");
  const recipients = Array.from(
    { length: dispatch.recipientCount },
    (_, index) => {
      const recipientStatus =
        index < dispatch.failedCount
          ? "FAILED"
          : index < dispatch.failedCount + dispatch.skippedCount
            ? "SKIPPED"
            : "SENT";
      return {
        id: dispatch.id * 1000 + index,
        email: demoEmail((index % 40) + 1),
        status: recipientStatus,
        statusLabel: STATUS_LABELS[recipientStatus],
        sentAt: recipientStatus === "SENT" ? dispatch.dispatchedAt : null,
        error: recipientStatus === "FAILED" ? "수신 거부된 주소" : null,
        skipReason: recipientStatus === "SKIPPED" ? "UNSUBSCRIBED" : null,
        skipReasonLabel: recipientStatus === "SKIPPED" ? "구독 해지" : null,
      };
    },
  ).filter(
    (item) =>
      containsKeyword(request.query.get("keyword"), [item.email]) &&
      (!status || item.status === status),
  );
  return demoJson({
    dispatch,
    lastAttemptAt: dispatch.dispatchedAt,
    recipients: offsetPage(
      recipients,
      queryNumber(request, "page", 0),
      queryNumber(request, "size", 20),
    ),
    mailContent: {
      mailLogId: MAIL_LOGS[0].id,
      subject: dispatch.contentTitle,
      htmlBody: mailHtml(dispatch.contentTitle),
      textBody: `${dispatch.contentTitle}\nIdolGlow 에서 보내 드리는 소식입니다.`,
      status: "SENT",
      statusLabel: STATUS_LABELS.SENT,
      sentAt: dispatch.dispatchedAt,
      createdAt: dispatch.dispatchedAt,
    },
  });
};

const mailLogs = (request: DemoRequest): Response => {
  const kind = request.query.get("kind");
  const status = request.query.get("status");
  const rows = MAIL_LOGS.filter(
    (item) =>
      containsKeyword(request.query.get("keyword"), [
        item.recipientEmail,
        item.subject,
      ]) &&
      (!kind || item.kind === kind) &&
      (!status || item.status === status) &&
      inDateRange(request, item.createdAt),
  );
  return pageOf(request, rows);
};

const mailLogDetail = (request: DemoRequest): Response => {
  const log = MAIL_LOGS.find(
    (item) => item.id === Number(request.params.mailLogId),
  );
  if (!log) return demoNotFound();
  return demoJson({
    ...log,
    htmlBody: mailHtml(log.subject),
    textBody: `${log.subject}\nIdolGlow 에서 보내 드리는 소식입니다.`,
  });
};

export const subscriptionRoutes: readonly DemoRoute[] = [
  { method: "GET", path: "/admin/subscriptions", handle: adminOnly(overview) },
  {
    method: "PUT",
    path: "/admin/subscriptions/schedules/:contentType",
    handle: adminOnly(upsertSchedule),
  },
  {
    method: "GET",
    path: "/admin/subscriptions/email-subscribers",
    handle: adminOnly(emailSubscribers),
  },
  {
    method: "GET",
    path: "/admin/subscriptions/recommendation-subscribers",
    handle: adminOnly(recommendationSubscribers),
  },
  {
    method: "GET",
    path: "/admin/subscriptions/dispatches",
    handle: adminOnly(dispatches),
  },
  {
    method: "GET",
    path: "/admin/subscriptions/dispatches/:dispatchId",
    handle: adminOnly(dispatchDetail),
  },
  {
    method: "GET",
    path: "/admin/subscriptions/mail-logs",
    handle: adminOnly(mailLogs),
  },
  {
    method: "GET",
    path: "/admin/subscriptions/mail-logs/:mailLogId",
    handle: adminOnly(mailLogDetail),
  },
];
