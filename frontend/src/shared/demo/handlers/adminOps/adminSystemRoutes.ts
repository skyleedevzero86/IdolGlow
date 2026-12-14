import type { AdminAuthVerificationPage } from "../../../data/adminAuthVerificationApi";
import type {
  PartnerIssued,
  PartnerSummary,
} from "../../../data/adminPartnerApi";
import type { AdminProductReviewSummary } from "../../../data/adminReviewApi";
import type { AdminServerStatusResponse } from "../../../data/adminServerStatusApi";
import type {
  AdminUserAccountStatus,
  AdminUserRole,
  AdminUserSummary,
} from "../../../data/adminUserApi";
import type {
  AdminAuditTop,
  OpsChangeItem,
  OpsChangeStatus,
} from "../../../data/opsChangeApi";
import { demoIso } from "../../demoClock";
import {
  type DemoRequest,
  type DemoRoute,
  demoError,
  demoJson,
  demoNotFound,
  queryNumber,
  readJsonBody,
} from "../../demoHttp";
import { nextDemoId } from "../../demoStore";
import { adminOnly, idParam, numberOr, textOr } from "./adminOpsGuard";
import {
  applyModeration,
  isModerationType,
  revertModeration,
} from "./contentModerationDemo";
import {
  ROLE_LABEL,
  STATUS_LABEL,
  authLogStore,
  type DemoOpsChange,
  opsChangeStore,
  partnerStore,
  paymentStore,
  productStore,
  reservationStore,
  reviewStore,
  slotStore,
  userStore,
} from "./adminOpsData";

const pageSlice = <T>(items: readonly T[], page: number, size: number) => {
  const safeSize = Math.max(1, size);
  const safePage = Math.max(1, page);
  const start = (safePage - 1) * safeSize;
  const totalPages = Math.max(1, Math.ceil(items.length / safeSize));
  return {
    slice: items.slice(start, start + safeSize),
    page: safePage,
    size: safeSize,
    totalElements: items.length,
    totalPages,
    hasNext: safePage < totalPages,
  };
};

const listUsers = (request: DemoRequest): Response => {
  const keyword = (request.query.get("keyword") ?? "").trim().toLowerCase();
  const role = request.query.get("role");
  const status = request.query.get("accountStatus");
  const all = userStore.read();
  const matched = all.filter(
    (user) =>
      (!keyword ||
        `${user.email} ${user.nickname}`.toLowerCase().includes(keyword)) &&
      (!role || user.role === role) &&
      (!status || user.accountStatus === status),
  );
  const page = pageSlice(
    matched,
    queryNumber(request, "page", 1),
    queryNumber(request, "size", 10),
  );
  return demoJson({
    users: page.slice,
    page: page.page,
    size: page.size,
    totalElements: page.totalElements,
    totalPages: page.totalPages,
    hasNext: page.hasNext,
    totalUsers: all.length,
    adminCount: all.filter((user) => user.role === "ADMIN").length,
    suspendedCount: all.filter((user) => user.accountStatus === "SUSPENDED")
      .length,
    withdrawnCount: all.filter((user) => user.accountStatus === "WITHDRAWN")
      .length,
  });
};

const patchUser = (
  request: DemoRequest,
  change: (user: AdminUserSummary) => AdminUserSummary,
): Response => {
  const id = idParam(request, "userId");
  const user = userStore.read().find((item) => item.id === id);
  if (!user) return demoNotFound();
  if (user.id === request.account?.id && user.role === "ADMIN") {
    return demoError(
      400,
      "SELF_CHANGE_BLOCKED",
      "본인 관리자 계정의 권한·상태는 바꿀 수 없습니다.",
    );
  }
  const next = change(user);
  userStore.write(
    userStore.read().map((item) => (item.id === id ? next : item)),
  );
  return demoJson(next);
};

const ROLES: readonly AdminUserRole[] = [
  "USER",
  "ADMIN",
  "OPERATOR",
  "APPROVER",
];
const STATUSES: readonly AdminUserAccountStatus[] = [
  "PENDING",
  "APPROVED",
  "REJECTED",
  "SUSPENDED",
  "WITHDRAWN",
];

const changeRole = (request: DemoRequest): Response => {
  const role = ROLES.find(
    (item) => item === readJsonBody<{ role: string }>(request).role,
  );
  if (!role) return demoError(400, "INVALID_ROLE", "알 수 없는 권한입니다.");
  return patchUser(request, (user) => ({
    ...user,
    role,
    roleLabel: ROLE_LABEL[role],
  }));
};

const changeStatus = (request: DemoRequest): Response => {
  const status = STATUSES.find(
    (item) =>
      item === readJsonBody<{ accountStatus: string }>(request).accountStatus,
  );
  if (!status)
    return demoError(
      400,
      "INVALID_ACCOUNT_STATUS",
      "알 수 없는 계정 상태입니다.",
    );
  return patchUser(request, (user) => ({
    ...user,
    accountStatus: status,
    accountStatusLabel: STATUS_LABEL[status],
  }));
};

const unlockUser = (request: DemoRequest): Response =>
  patchUser(request, (user) => ({ ...user, loginFailCount: 0, locked: false }));

const listReviews = (request: DemoRequest): Response => {
  const keyword = (request.query.get("keyword") ?? "").trim().toLowerCase();
  const visibility = request.query.get("visibility") ?? "ALL";
  const matched = reviewStore
    .read()
    .filter(
      (review) =>
        (!keyword ||
          `${review.productName} ${review.content}`
            .toLowerCase()
            .includes(keyword)) &&
        (visibility === "ALL" || (visibility === "HIDDEN") === review.hidden),
    );
  const page = pageSlice(
    matched,
    queryNumber(request, "page", 1),
    queryNumber(request, "size", 10),
  );
  return demoJson({
    reviews: page.slice,
    page: page.page,
    size: page.size,
    totalElements: page.totalElements,
    totalPages: page.totalPages,
    hasNext: page.hasNext,
  });
};

const patchReview = (
  request: DemoRequest,
  change: (review: AdminProductReviewSummary) => AdminProductReviewSummary,
): Response => {
  const id = idParam(request, "reviewId");
  const review = reviewStore.read().find((item) => item.reviewId === id);
  if (!review) return demoNotFound();
  const next = change(review);
  reviewStore.write(
    reviewStore.read().map((item) => (item.reviewId === id ? next : item)),
  );
  return demoJson(next);
};

const GIB = 1024 * 1024 * 1024;

const serverStatus = (): Response => {
  const wobble = (base: number): number =>
    Math.round((base + Math.random() * 6) * 10) / 10;
  const memoryUsage = wobble(58);
  const heapUsage = wobble(41);
  const body: AdminServerStatusResponse = {
    generatedAt: new Date().toISOString(),
    overallStatus: "UP",
    summary: {
      cpuUsagePercent: wobble(18),
      memoryUsagePercent: memoryUsage,
      diskUsagePercent: 47.3,
      jvmHeapUsagePercent: heapUsage,
      uptimeSeconds: 3 * 24 * 3600 + 4210,
    },
    system: {
      cpu: {
        systemUsagePercent: wobble(18),
        processUsagePercent: wobble(6),
        systemLoadAverage: 0.82,
        availableProcessors: 4,
      },
      memory: {
        totalBytes: 16 * GIB,
        freeBytes: Math.round(16 * GIB * (1 - memoryUsage / 100)),
        usedBytes: Math.round(16 * GIB * (memoryUsage / 100)),
        maxBytes: 16 * GIB,
        usagePercent: memoryUsage,
      },
      disk: {
        mountPath: "/",
        fileStoreName: "/dev/nvme0n1p1",
        totalBytes: 100 * GIB,
        freeBytes: Math.round(52.7 * GIB),
        usedBytes: Math.round(47.3 * GIB),
        usagePercent: 47.3,
      },
      jvm: {
        heapUsedBytes: Math.round(2 * GIB * (heapUsage / 100)),
        heapCommittedBytes: Math.round(1.2 * GIB),
        heapMaxBytes: 2 * GIB,
        heapUsagePercent: heapUsage,
        nonHeapUsedBytes: 180 * 1024 * 1024,
        nonHeapCommittedBytes: 200 * 1024 * 1024,
        liveThreadCount: 64,
        daemonThreadCount: 48,
        peakThreadCount: 77,
        uptimeSeconds: 3 * 24 * 3600 + 4210,
        startTime: demoIso(-3, 6),
      },
    },
    infrastructure: [
      {
        type: "DATABASE",
        label: "데이터베이스",
        status: "UP",
        message: "데이터베이스 연결이 정상입니다.",
        responseTimeMs: 4,
        details: { product: "PostgreSQL", version: "17.2" },
      },
      {
        type: "MINIO",
        label: "MinIO",
        status: "UP",
        message: "MinIO 버킷 연결이 정상입니다.",
        responseTimeMs: 11,
        details: { bucket: "idolglow" },
      },
      {
        type: "REDIS",
        label: "Redis",
        status: "NOT_CONFIGURED",
        message: "Redis가 구성되어 있지 않습니다.",
        responseTimeMs: null,
        details: { configuredHost: "-", configuredPort: "-", starterPresent: "false" },
      },
      {
        type: "MQ",
        label: "메시지 큐",
        status: "NOT_CONFIGURED",
        message: "RabbitMQ, Kafka, ActiveMQ가 구성되어 있지 않습니다.",
        responseTimeMs: null,
        details: { rabbitmqHost: "-", kafkaBootstrapServers: "-", activeMqBrokerUrl: "-", starterPresent: "false" },
      },
    ],
    actuator: {
      enabled: true,
      healthEndpoint: "/actuator/health",
      metricsEndpoint: "/actuator/metrics",
      metrics: [
        { name: "http.server.requests.count", value: 18234 },
        { name: "jvm.gc.pause.max.ms", value: 23 },
        { name: "hikaricp.connections.active", value: 3 },
        { name: "process.files.open", value: 212 },
      ],
    },
  };
  return demoJson(body);
};

const authVerifications = (request: DemoRequest): Response => {
  const keyword = (request.query.get("keyword") ?? "").trim().toLowerCase();
  const type = request.query.get("verificationType");
  const matched = authLogStore
    .read()
    .filter(
      (log) =>
        (!type || log.verificationType === type) &&
        (!keyword ||
          `${log.email ?? ""} ${log.username ?? ""} ${log.ipAddress}`
            .toLowerCase()
            .includes(keyword)),
    );
  const page = pageSlice(
    matched,
    queryNumber(request, "page", 1),
    queryNumber(request, "size", 20),
  );
  const body: AdminAuthVerificationPage = {
    logs: page.slice,
    page: page.page,
    size: page.size,
    totalElements: page.totalElements,
    totalPages: page.totalPages,
  };
  return demoJson(body);
};

const issuePartner = (request: DemoRequest): Response => {
  const body = readJsonBody<{
    name: string;
    locales: string[];
    rateLimitPerMinute: number;
  }>(request);
  const id = nextDemoId("adminops-partner", 10);
  const partner: PartnerSummary = {
    id,
    name: textOr(body.name, `파트너 ${id}`),
    locales: Array.isArray(body.locales) ? body.locales : ["en"],
    rateLimitPerMinute: numberOr(body.rateLimitPerMinute, 60),
    enabled: true,
  };
  partnerStore.write([...partnerStore.read(), partner]);
  const issued: PartnerIssued = {
    id,
    name: partner.name,
    apiKey: `pk_live_${id}_${Math.random().toString(36).slice(2, 14)}`,
    locales: partner.locales,
    rateLimitPerMinute: partner.rateLimitPerMinute,
  };
  return demoJson(issued, 201);
};

const togglePartner = (request: DemoRequest): Response => {
  const id = idParam(request, "partnerId");
  const partner = partnerStore.read().find((item) => item.id === id);
  if (!partner) return demoNotFound();
  const next: PartnerSummary = {
    ...partner,
    enabled: Boolean(readJsonBody<{ enabled: boolean }>(request).enabled),
  };
  partnerStore.write(
    partnerStore.read().map((item) => (item.id === id ? next : item)),
  );
  return demoJson(next);
};

type OpsChangeBody = {
  readonly type?: string;
  readonly target?: string;
  readonly payload?: string;
  readonly requestedByKind?: string;
  readonly requestedBy?: string;
};

type OpsRequester = {
  readonly kind: string;
  readonly requestedBy: string;
};

const OPS_ACTOR_KINDS: readonly string[] = ["USER", "AGENT"];

const opsRequesterOrError = (
  body: OpsChangeBody,
  email: string,
): OpsRequester | Response => {
  const kind = body.requestedByKind?.trim() || "USER";
  if (!OPS_ACTOR_KINDS.includes(kind)) {
    return demoError(
      400,
      "BAD_REQUEST",
      `요청자 종류는 USER 또는 AGENT 여야 합니다. requestedByKind=${body.requestedByKind}`,
    );
  }
  if (kind === "USER") return { kind, requestedBy: email };
  const agentName = body.requestedBy?.trim() ?? "";
  if (!agentName) {
    return demoError(
      400,
      "BAD_REQUEST",
      `에이전트 이름은 비울 수 없습니다. type=${body.type}`,
    );
  }
  return { kind, requestedBy: agentName };
};

const createOpsChange = (request: DemoRequest): Response => {
  const body = readJsonBody<OpsChangeBody>(request);
  const email = request.account?.email ?? "unknown";
  const requester = opsRequesterOrError(body, email);
  if (requester instanceof Response) return requester;
  const item: DemoOpsChange = {
    id: nextDemoId("adminops-ops-change", 100),
    type: textOr(body.type, "EVENT_MATCH_MERGE"),
    target: textOr(body.target, "-"),
    payload: textOr(body.payload, "{}"),
    requestedBy: requester.requestedBy,
    requestedByKind: requester.kind,
    status: "REQUESTED",
    beforeSnapshot: null,
    approvedBy: null,
    appliedAt: null,
    requestedVia: email,
  };
  opsChangeStore.write([item, ...opsChangeStore.read()]);
  return demoJson(publicOpsChange(item));
};

const OPS_ACTIONS: Readonly<Record<string, OpsChangeStatus>> = {
  approve: "APPROVED",
  reject: "REJECTED",
  apply: "APPLIED",
  revert: "REVERTED",
};

const OPS_ALLOWED_FROM: Readonly<
  Record<OpsChangeStatus, readonly OpsChangeStatus[]>
> = {
  REQUESTED: [],
  APPROVED: ["REQUESTED"],
  REJECTED: ["REQUESTED", "APPROVED"],
  APPLIED: ["APPROVED"],
  REVERTED: ["APPLIED"],
};

const OPS_BLOCKED_LABELS: Readonly<Record<OpsChangeStatus, string>> = {
  REQUESTED: "요청할",
  APPROVED: "승인할",
  REJECTED: "거절할",
  APPLIED: "적용할",
  REVERTED: "되돌릴",
};

const publicOpsChange = ({
  requestedVia: _requestedVia,
  ...item
}: DemoOpsChange): OpsChangeItem => item;

const opsTransitionError = (
  item: DemoOpsChange,
  status: OpsChangeStatus,
  actor: string,
): Response | null => {
  if (!OPS_ALLOWED_FROM[status].includes(item.status)) {
    return demoError(
      400,
      "BAD_REQUEST",
      `${OPS_BLOCKED_LABELS[status]} 수 없는 상태입니다. status=${item.status} requestId=${item.id}`,
    );
  }
  if (
    status === "APPROVED" &&
    item.requestedByKind === "USER" &&
    item.requestedBy === actor
  ) {
    return demoError(
      400,
      "BAD_REQUEST",
      `자기가 만든 요청은 승인할 수 없습니다. requestId=${item.id}`,
    );
  }
  if (status === "APPROVED" && item.requestedVia === actor) {
    return demoError(
      400,
      "BAD_REQUEST",
      `자기가 부른 에이전트의 요청은 다른 승인자가 승인해야 합니다. requestId=${item.id}`,
    );
  }
  return null;
};

const opsSnapshotOrError = (
  item: OpsChangeItem,
  status: OpsChangeStatus,
): string | null | Response => {
  if (status === "APPLIED") {
    return isModerationType(item.type)
      ? applyModeration(item.type, item.target, item.payload)
      : (item.beforeSnapshot ?? JSON.stringify({ status: "BEFORE_APPLY" }));
  }
  if (status === "REVERTED" && isModerationType(item.type)) {
    return (
      revertModeration(item.type, item.target, item.beforeSnapshot ?? "{}") ??
      item.beforeSnapshot
    );
  }
  return item.beforeSnapshot;
};

const opsAction = (request: DemoRequest): Response => {
  const id = idParam(request, "requestId");
  const status = OPS_ACTIONS[request.params.action ?? ""];
  const item = opsChangeStore.read().find((change) => change.id === id);
  if (!item || !status) return demoNotFound();
  const actor = request.account?.email ?? "admin";
  const blocked = opsTransitionError(item, status, actor);
  if (blocked) return blocked;
  const snapshot = opsSnapshotOrError(item, status);
  if (snapshot instanceof Response) return snapshot;
  const next: DemoOpsChange = {
    ...item,
    status,
    approvedBy:
      status === "APPROVED" || status === "REJECTED" ? actor : item.approvedBy,
    appliedAt: status === "APPLIED" ? new Date().toISOString() : item.appliedAt,
    beforeSnapshot: snapshot,
  };
  opsChangeStore.write(
    opsChangeStore.read().map((change) => (change.id === id ? next : change)),
  );
  return demoJson(publicOpsChange(next));
};

const auditTop = (): Response => {
  const body: AdminAuditTop = {
    basis: "최근 30일",
    actions: [
      { rank: 1, actionCode: "RESERVATION_CANCEL", count: 42 },
      { rank: 2, actionCode: "PAYMENT_REFUND", count: 27 },
      { rank: 3, actionCode: "SLOT_CREATE", count: 19 },
      { rank: 4, actionCode: "PRODUCT_UPDATE", count: 12 },
      { rank: 5, actionCode: "USER_ROLE_CHANGE", count: 4 },
    ],
    automationActionCode: "RESERVATION_CANCEL",
    automationReason: "가장 자주 반복되는 작업이라 자동화 후보로 제안합니다.",
  };
  return demoJson(body);
};

const rate = (part: number, total: number): number | null =>
  total > 0 ? Math.round((part / total) * 10000) / 10000 : null;

const isoDay = (offset: number): string => demoIso(offset).slice(0, 10);

const countBy = (values: readonly string[]): Record<string, number> => {
  const counts: Record<string, number> = {};
  for (const value of values) counts[value] = (counts[value] ?? 0) + 1;
  return counts;
};

const analyticsSummary = (): Response => {
  const reservations = reservationStore.read();
  const canceled = reservations.filter(
    (item) => item.status === "CANCELED",
  ).length;
  const booked = reservations.filter(
    (item) => item.status === "BOOKED" || item.status === "COMPLETED",
  ).length;
  return demoJson({
    visitDateFrom: isoDay(-30),
    visitDateTo: isoDay(0),
    reservationCanceled: canceled,
    reservationBooked: booked,
    cancelRate: rate(canceled, canceled + booked),
    paymentStatusCounts: countBy(
      paymentStore.read().map((item) => item.status),
    ),
  });
};

const periodMetrics = (
  fromOffset: number,
  toOffset: number,
  canceled: number,
  booked: number,
) => ({
  fromDate: isoDay(fromOffset),
  toDate: isoDay(toOffset),
  canceled,
  booked,
  cancelRate: rate(canceled, canceled + booked),
});

const HOURS: readonly number[] = [10, 11, 12, 13, 14, 15, 16, 17];

const AUDIT_ACTIONS: readonly (readonly [string, string, string])[] = [
  ["RESERVATION_CANCEL", "RESERVATION", "고객 요청으로 예약 취소"],
  ["PAYMENT_REFUND", "PAYMENT", "전액 환불 처리"],
  ["SLOT_CREATE", "SLOT", "주말 오후 슬롯 추가"],
  ["PRODUCT_UPDATE", "PRODUCT", "상품 설명 수정"],
];

const gemmaAnswer = (prompt: string): string => {
  const topic = prompt.trim().slice(0, 60) || "요청";
  return `"${topic}"에 대한 답변입니다. 최근 예약 데이터를 보면 주말 오후 체험 상품의 예약률이 가장 높고, 취소 사유는 고객 일정 변경이 가장 많습니다. 주말 슬롯을 늘리고 일정 변경 안내 메일을 미리 보내는 것을 권장합니다.`;
};

const toolRoutes: readonly DemoRoute[] = [
  {
    method: "GET",
    path: "/admin/operations/analytics/summary",
    handle: adminOnly(analyticsSummary),
  },
  {
    method: "GET",
    path: "/admin/operations/analytics/cancellation-comparison",
    handle: adminOnly(() =>
      demoJson({
        current: periodMetrics(-30, 0, 6, 44),
        previous: periodMetrics(-60, -31, 9, 51),
        cancelRateDelta: -0.0302,
      }),
    ),
  },
  {
    method: "GET",
    path: "/admin/operations/analytics/cancel-reasons",
    handle: adminOnly(() =>
      demoJson([
        { reason: "고객 일정 변경", count: 9 },
        { reason: "날씨", count: 4 },
        { reason: "중복 예약", count: 2 },
      ]),
    ),
  },
  {
    method: "GET",
    path: "/admin/operations/analytics/product-conversion",
    handle: adminOnly(() =>
      demoJson(
        productStore.read().map((product, index) => {
          const bookedCount = 30 - index * 2;
          const canceledCount = 2 + (index % 3);
          return {
            productId: product.id,
            productName: product.name,
            booked: bookedCount,
            canceled: canceledCount,
            conversionRate: rate(bookedCount, bookedCount + canceledCount),
          };
        }),
      ),
    ),
  },
  {
    method: "GET",
    path: "/admin/operations/analytics/slot-occupancy-by-hour",
    handle: adminOnly(() => {
      const slots = slotStore.read();
      return demoJson(
        HOURS.map((hour) => {
          const inHour = slots.filter(
            (slot) => Number(slot.startTime.slice(0, 2)) === hour,
          );
          const bookedSlots = inHour.filter((slot) => slot.booked).length;
          return {
            hourOfDay: hour,
            totalSlots: inHour.length,
            bookedSlots,
            occupancyRate: rate(bookedSlots, inHour.length),
          };
        }),
      );
    }),
  },
  {
    method: "GET",
    path: "/admin/operations/analytics/payment-failures-by-hour",
    handle: adminOnly(() =>
      demoJson(
        HOURS.map((hour, index) => ({
          hourOfDay: hour,
          failureCount: (index * 3) % 5,
        })),
      ),
    ),
  },
  {
    method: "GET",
    path: "/admin/operations/audit-logs",
    handle: adminOnly(() =>
      demoJson(
        Array.from({ length: 8 }, (_, index) => ({
          id: 400 + index,
          adminUserId: index % 2 === 0 ? 1 : 2,
          actionCode: AUDIT_ACTIONS[index % AUDIT_ACTIONS.length][0],
          targetType: AUDIT_ACTIONS[index % AUDIT_ACTIONS.length][1],
          targetId: 3001 + index,
          detail: AUDIT_ACTIONS[index % AUDIT_ACTIONS.length][2],
          createdAt: demoIso(-index, 10 + index),
        })),
      ),
    ),
  },
  {
    method: "GET",
    path: "/admin/operations/audit-logs/top",
    handle: adminOnly(auditTop),
  },
  {
    method: "POST",
    path: "/admin/ai/gemma/chat",
    handle: adminOnly((request) => {
      const prompt = textOr(
        readJsonBody<{ prompt: string }>(request).prompt,
        "",
      );
      return demoJson({
        model: "gemma-3-4b-it",
        answer: gemmaAnswer(prompt),
        finishReason: "stop",
        promptTokens: Math.max(8, Math.ceil(prompt.length / 2)),
        completionTokens: 96,
        totalTokens: Math.max(8, Math.ceil(prompt.length / 2)) + 96,
        thinkingEnabled: false,
      });
    }),
  },
  {
    method: "POST",
    path: "/admin/grounded-search/reindex",
    handle: adminOnly(() =>
      demoJson({ embedded: productStore.read().length + 24, skipped: 3 }),
    ),
  },
  {
    method: "GET",
    path: "/admin/sdom",
    handle: adminOnly(() =>
      demoJson([
        {
          domainId: "DOM_IDOLGLOW",
          domainName: "IdolGlow",
          domainPath: "/",
          description: "IdolGlow 서비스 메인 도메인",
          useYn: "Y",
          sortOrder: 1,
        },
        {
          domainId: "DOM_GLOW",
          domainName: "GLOW",
          domainPath: "/glow",
          description: "GLOW 콘텐츠 도메인",
          useYn: "Y",
          sortOrder: 2,
        },
        {
          domainId: "DOM_EVENT",
          domainName: "공연·축제",
          domainPath: "/events",
          description: "공연·축제 정보 도메인",
          useYn: "Y",
          sortOrder: 3,
        },
      ]),
    ),
  },
];

export const adminSystemRoutes: readonly DemoRoute[] = [
  { method: "GET", path: "/admin/users", handle: adminOnly(listUsers) },
  {
    method: "PATCH",
    path: "/admin/users/:userId/role",
    handle: adminOnly(changeRole),
  },
  {
    method: "PATCH",
    path: "/admin/users/:userId/status",
    handle: adminOnly(changeStatus),
  },
  {
    method: "POST",
    path: "/admin/users/:userId/unlock",
    handle: adminOnly(unlockUser),
  },
  { method: "GET", path: "/admin/reviews", handle: adminOnly(listReviews) },
  {
    method: "PATCH",
    path: "/admin/reviews/:reviewId/hide",
    handle: adminOnly((request) =>
      patchReview(request, (review) => ({
        ...review,
        hidden: true,
        hiddenReason: readJsonBody<{ reason: string }>(request).reason ?? null,
      })),
    ),
  },
  {
    method: "POST",
    path: "/admin/reviews/:reviewId/unhide",
    handle: adminOnly((request) =>
      patchReview(request, (review) => ({
        ...review,
        hidden: false,
        hiddenReason: null,
      })),
    ),
  },
  {
    method: "GET",
    path: "/admin/server-status",
    handle: adminOnly(serverStatus),
  },
  {
    method: "GET",
    path: "/admin/auth-verifications",
    handle: adminOnly(authVerifications),
  },
  {
    method: "GET",
    path: "/api/admin/partners",
    handle: adminOnly(() => demoJson(partnerStore.read())),
  },
  {
    method: "POST",
    path: "/api/admin/partners",
    handle: adminOnly(issuePartner),
  },
  {
    method: "PATCH",
    path: "/api/admin/partners/:partnerId/enabled",
    handle: adminOnly(togglePartner),
  },
  {
    method: "GET",
    path: "/admin/ops-changes",
    handle: adminOnly(() => demoJson(opsChangeStore.read().map(publicOpsChange))),
  },
  {
    method: "POST",
    path: "/admin/ops-changes",
    handle: adminOnly(createOpsChange),
  },
  {
    method: "POST",
    path: "/admin/ops-changes/:requestId/:action",
    handle: adminOnly(opsAction),
  },
  ...toolRoutes,
];
