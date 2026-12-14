import { demoLocalDateTime } from "../../demoClock";
import {
  type DemoRequest,
  type DemoRoute,
  demoError,
  demoJson,
  readJsonBody,
} from "../../demoHttp";
import { readDemoState, writeDemoState } from "../../demoStore";
import { adminOnly } from "./adminOpsGuard";

type SubStatus = "ACTIVE" | "PAUSED" | "CANCEL_SCHEDULED" | "CANCELED";
type ChargeStatus = "PENDING" | "DONE" | "FAILED" | "CANCELING" | "CANCELED";

type StoredCharge = {
  readonly chargeId: number;
  readonly orderId: string;
  readonly amount: number;
  readonly creditUsed: number;
  readonly status: ChargeStatus;
  readonly approvedAt: string | null;
  readonly canceledAt: string | null;
  readonly failMessage: string | null;
};

type StoredPlanChange = {
  readonly changeId: number;
  readonly fromCycleMonths: number;
  readonly toCycleMonths: number;
  readonly newAmount: number;
  readonly creditUsed: number;
  readonly creditAdded: number;
  readonly cardAmount: number;
  readonly status: "DONE";
  readonly requestedAt: string;
};

type StoredCard = {
  readonly methodId: number;
  readonly cardCompany: string;
  readonly cardLast4: string;
  readonly isDefault: boolean;
  readonly active: boolean;
};

export type StoredAdminSubscription = {
  readonly subscriptionId: number;
  readonly userId: number;
  readonly nickname: string;
  readonly email: string;
  readonly cycleMonths: number;
  readonly amount: number;
  readonly status: SubStatus;
  readonly autoRenew: boolean;
  readonly failCount: number;
  readonly startedAt: string;
  readonly lastChargedAt: string | null;
  readonly nextBillingAt: string | null;
  readonly endsAt: string | null;
  readonly cancelRequestedAt: string | null;
  readonly creditAmount: number;
  readonly charges: readonly StoredCharge[];
  readonly planChanges: readonly StoredPlanChange[];
  readonly cards: readonly StoredCard[];
};

const STATE = "admin-billing-subscriptions";
const REASON_MAX = 200;
const CANCEL_WINDOW_DAYS = 14;
const DAY_MS = 86_400_000;
const PLAN_PRICES: Readonly<Record<number, number>> = {
  1: 4_900,
  3: 13_900,
  6: 25_900,
  12: 47_000,
};

const card = (
  methodId: number,
  company: string,
  last4: string,
): StoredCard => ({
  methodId,
  cardCompany: company,
  cardLast4: last4,
  isDefault: true,
  active: true,
});

const doneCharge = (
  chargeId: number,
  subscriptionId: number,
  amount: number,
  daysAgo: number,
): StoredCharge => ({
  chargeId,
  orderId: `sub-${subscriptionId}-demo${chargeId}`,
  amount,
  creditUsed: 0,
  status: "DONE",
  approvedAt: demoLocalDateTime(-daysAgo, 9, 0),
  canceledAt: null,
  failMessage: null,
});

type SeedInput = {
  readonly id: number;
  readonly nickname: string;
  readonly cycleMonths: number;
  readonly status: SubStatus;
  readonly paidDaysAgo: number;
  readonly charges?: readonly StoredCharge[];
};

function seedOne(input: SeedInput): StoredAdminSubscription {
  const amount = PLAN_PRICES[input.cycleMonths];
  const periodDays = input.cycleMonths * 30;
  const ended = input.status === "CANCELED";
  const scheduled = input.status === "CANCEL_SCHEDULED";
  const next = demoLocalDateTime(periodDays - input.paidDaysAgo, 9, 0);
  return {
    subscriptionId: input.id,
    userId: 900 + input.id,
    nickname: input.nickname,
    email: `${input.nickname.toLowerCase()}@demo.idolglow.test`,
    cycleMonths: input.cycleMonths,
    amount,
    status: input.status,
    autoRenew: !scheduled && !ended,
    failCount: input.charges?.some((item) => item.status === "FAILED") ? 1 : 0,
    startedAt: demoLocalDateTime(-input.paidDaysAgo - 1, 9, 0),
    lastChargedAt: demoLocalDateTime(-input.paidDaysAgo, 9, 0),
    nextBillingAt: ended || scheduled ? null : next,
    endsAt: scheduled ? next : ended ? demoLocalDateTime(-1, 9, 0) : null,
    cancelRequestedAt: scheduled
      ? demoLocalDateTime(0, 8, 0)
      : ended
        ? demoLocalDateTime(-1, 9, 0)
        : null,
    creditAmount: 0,
    charges: input.charges ?? [
      doneCharge(input.id * 10, input.id, amount, input.paidDaysAgo),
    ],
    planChanges: [],
    cards: [card(input.id * 10, "신한", `${input.id}23*`)],
  };
}

function seed(): StoredAdminSubscription[] {
  const failed: StoredCharge = {
    ...doneCharge(52, 5, PLAN_PRICES[3], 0),
    status: "FAILED",
    approvedAt: null,
    failMessage: "카드 한도 초과",
  };
  return [
    seedOne({
      id: 1,
      nickname: "Mina",
      cycleMonths: 3,
      status: "ACTIVE",
      paidDaysAgo: 3,
    }),
    seedOne({
      id: 2,
      nickname: "Haru",
      cycleMonths: 6,
      status: "ACTIVE",
      paidDaysAgo: 40,
    }),
    seedOne({
      id: 3,
      nickname: "Seoyeon",
      cycleMonths: 12,
      status: "PAUSED",
      paidDaysAgo: 20,
    }),
    seedOne({
      id: 4,
      nickname: "Lucas",
      cycleMonths: 3,
      status: "CANCEL_SCHEDULED",
      paidDaysAgo: 10,
    }),
    seedOne({
      id: 5,
      nickname: "Jiwoo",
      cycleMonths: 3,
      status: "ACTIVE",
      paidDaysAgo: 90,
      charges: [failed, doneCharge(51, 5, PLAN_PRICES[3], 91)],
    }),
    seedOne({
      id: 6,
      nickname: "Emma",
      cycleMonths: 3,
      status: "CANCELED",
      paidDaysAgo: 100,
    }),
  ];
}

const readAll = (): StoredAdminSubscription[] => readDemoState(STATE, seed);

const writeAll = (items: readonly StoredAdminSubscription[]) =>
  writeDemoState(STATE, items);

export function demoAdminBillingSubscriptions(): readonly StoredAdminSubscription[] {
  return readAll();
}

const nowMs = () => Date.now();

const parseMs = (value: string | null): number | null =>
  value ? new Date(value).getTime() : null;

function isCancelable(charge: StoredCharge): boolean {
  const approved = parseMs(charge.approvedAt);
  return (
    charge.status === "DONE" &&
    approved !== null &&
    nowMs() <= approved + CANCEL_WINDOW_DAYS * DAY_MS
  );
}

function canWithdraw(sub: StoredAdminSubscription): boolean {
  const end = parseMs(sub.endsAt);
  return sub.status === "CANCEL_SCHEDULED" && (end === null || nowMs() <= end);
}

function row(sub: StoredAdminSubscription) {
  const { charges, planChanges, cards, autoRenew, ...rest } = sub;
  return rest;
}

function detail(sub: StoredAdminSubscription) {
  return {
    subscription: row(sub),
    canScheduleCancel: sub.status === "ACTIVE" || sub.status === "PAUSED",
    canWithdrawCancel: canWithdraw(sub),
    charges: sub.charges.map((charge) => ({
      ...charge,
      cancelable: isCancelable(charge),
      retryable: charge.status === "FAILED",
    })),
    planChanges: sub.planChanges,
    cards: sub.cards,
  };
}

const notFound = () =>
  demoError(
    404,
    "ADMIN_BILLING_SUBSCRIPTION_NOT_FOUND",
    "Glow Pass 구독을 찾을 수 없습니다.",
  );
const chargeNotFound = () =>
  demoError(
    404,
    "ADMIN_BILLING_CHARGE_NOT_FOUND",
    "이 구독의 결제 회차를 찾을 수 없습니다.",
  );
const conflict = () =>
  demoError(
    409,
    "ADMIN_BILLING_STATE_CONFLICT",
    "지금 상태에서는 할 수 없는 작업입니다.",
  );

function validReason(request: DemoRequest): string | null {
  const raw = readJsonBody<{ reason: string }>(request).reason;
  const trimmed = typeof raw === "string" ? raw.trim() : "";
  const length = Array.from(trimmed).length;
  return length >= 1 && length <= REASON_MAX ? trimmed : null;
}

function list(request: DemoRequest): Response {
  const status = request.query.get("status") ?? "";
  const keyword = (request.query.get("keyword") ?? "").trim().toLowerCase();
  const page = Math.max(Number(request.query.get("page") ?? 0) || 0, 0);
  const size = Math.min(
    Math.max(Number(request.query.get("size") ?? 20) || 1, 1),
    50,
  );
  const matched = readAll()
    .filter((sub) => !status || sub.status === status)
    .filter(
      (sub) =>
        !keyword ||
        sub.nickname.toLowerCase().includes(keyword) ||
        sub.email.includes(keyword),
    )
    .sort((a, b) => b.subscriptionId - a.subscriptionId);
  const totalPages = Math.max(Math.ceil(matched.length / size), 1);
  return demoJson({
    items: matched.slice(page * size, page * size + size).map(row),
    page,
    size,
    totalElements: matched.length,
    totalPages,
    hasNext: (page + 1) * size < matched.length,
  });
}

type Mutation = (
  sub: StoredAdminSubscription,
  request: DemoRequest,
) => StoredAdminSubscription | Response;

function act(
  action: string,
  resultOf: (sub: StoredAdminSubscription) => string,
  mutate: Mutation,
) {
  return adminOnly((request) => {
    const all = readAll();
    const sub = all.find(
      (item) => item.subscriptionId === Number(request.params.subscriptionId),
    );
    if (!sub) return notFound();
    if (validReason(request) === null) {
      return demoError(
        400,
        "ADMIN_BILLING_REASON_INVALID",
        "관리자 사유는 1자 이상 200자 이하로 적어 주세요.",
      );
    }
    const next = mutate(sub, request);
    if (next instanceof Response) return next;
    writeAll(
      all.map((item) =>
        item.subscriptionId === next.subscriptionId ? next : item,
      ),
    );
    const change =
      action === "BILLING_PLAN_CHANGE" ? next.planChanges[0] : null;
    return demoJson({
      action,
      resultStatus: resultOf(next),
      cardAmount: change?.cardAmount ?? null,
      creditAdded: change?.creditAdded ?? null,
      detail: detail(next),
    });
  });
}

function findCharge(
  sub: StoredAdminSubscription,
  request: DemoRequest,
): StoredCharge | null {
  return (
    sub.charges.find(
      (charge) => charge.chargeId === Number(request.params.chargeId),
    ) ?? null
  );
}

const replaceCharge = (
  sub: StoredAdminSubscription,
  next: StoredCharge,
): StoredAdminSubscription => ({
  ...sub,
  charges: sub.charges.map((charge) =>
    charge.chargeId === next.chargeId ? next : charge,
  ),
});

const demoNowLocal = () =>
  demoLocalDateTime(0, new Date().getHours(), new Date().getMinutes());

const keepScheduledRequest = (sub: StoredAdminSubscription): string =>
  sub.status === "CANCEL_SCHEDULED" && sub.cancelRequestedAt
    ? sub.cancelRequestedAt
    : demoNowLocal();

const cancelCharge: Mutation = (sub, request) => {
  const charge = findCharge(sub, request);
  if (!charge) return chargeNotFound();
  if (!isCancelable(charge)) return conflict();
  const canceled = replaceCharge(sub, {
    ...charge,
    status: "CANCELED",
    canceledAt: demoLocalDateTime(0, new Date().getHours()),
  });
  return {
    ...canceled,
    status: "CANCELED",
    nextBillingAt: null,
    endsAt: null,
    autoRenew: false,
    cancelRequestedAt: keepScheduledRequest(sub),
  };
};

const retryCharge: Mutation = (sub, request) => {
  const charge = findCharge(sub, request);
  if (!charge) return chargeNotFound();
  if (charge.status !== "FAILED") return conflict();
  const methodId = Number(readJsonBody<{ methodId: number }>(request).methodId);
  if (!sub.cards.some((item) => item.methodId === methodId && item.active)) {
    return demoError(
      400,
      "ADMIN_BILLING_METHOD_INVALID",
      "이 회원의 사용 가능한 카드가 아닙니다.",
    );
  }
  const paid = replaceCharge(sub, {
    ...charge,
    status: "DONE",
    failMessage: null,
    approvedAt: demoLocalDateTime(0, new Date().getHours()),
  });
  return {
    ...paid,
    failCount: 0,
    lastChargedAt: demoLocalDateTime(0, new Date().getHours()),
  };
};

const scheduleCancel: Mutation = (sub) =>
  sub.status === "ACTIVE" || sub.status === "PAUSED"
    ? {
        ...sub,
        status: "CANCEL_SCHEDULED",
        endsAt: sub.nextBillingAt,
        nextBillingAt: null,
        autoRenew: false,
        cancelRequestedAt: demoNowLocal(),
      }
    : conflict();

const withdrawCancel: Mutation = (sub) =>
  canWithdraw(sub)
    ? {
        ...sub,
        status: "ACTIVE",
        nextBillingAt: sub.endsAt,
        endsAt: null,
        autoRenew: true,
      }
    : conflict();

function planPreview(sub: StoredAdminSubscription, cycleMonths: number) {
  const periodDays = sub.cycleMonths * 30;
  const next = parseMs(sub.nextBillingAt) ?? nowMs();
  const remainingDays = Math.max(Math.floor((next - nowMs()) / DAY_MS), 0);
  const remainingValue = Math.floor((sub.amount * remainingDays) / periodDays);
  const newAmount = PLAN_PRICES[cycleMonths];
  const diff = newAmount - remainingValue;
  const creditUsed = diff > 0 ? Math.min(sub.creditAmount, diff) : 0;
  const rawCard = Math.max(diff - creditUsed, 0);
  return {
    currentCycleMonths: sub.cycleMonths,
    newCycleMonths: cycleMonths,
    remainingDays,
    remainingValue,
    newAmount,
    creditUsed,
    cardAmount: rawCard < 100 ? 0 : rawCard,
    creditAdded: diff < 0 ? -diff : 0,
    nextBillingAt: demoLocalDateTime(cycleMonths * 30, 9, 0),
  };
}

const planChangeBlocked = (
  sub: StoredAdminSubscription,
  cycleMonths: number,
): Response | null => {
  if (!PLAN_PRICES[cycleMonths] || cycleMonths === 1) {
    return demoError(
      400,
      "PLAN_CHANGE_INVALID_CYCLE",
      "바꿀 수 있는 이용권은 3개월, 6개월, 1년입니다.",
    );
  }
  if (cycleMonths === sub.cycleMonths) {
    return demoError(
      400,
      "PLAN_CHANGE_SAME_CYCLE",
      "지금 이용 중인 이용권과 같은 이용권입니다.",
    );
  }
  if (sub.status !== "ACTIVE" || sub.failCount > 0) {
    return demoError(
      409,
      "PLAN_CHANGE_NOT_ALLOWED",
      "지금은 이용권을 바꿀 수 없습니다.",
    );
  }
  return null;
};

const changePlan: Mutation = (sub, request) => {
  const body = readJsonBody<{
    cycleMonths: number;
    expectedCardAmount: number;
    expectedCreditAdded: number;
  }>(request);
  const cycleMonths = Number(body.cycleMonths);
  const blocked = planChangeBlocked(sub, cycleMonths);
  if (blocked) return blocked;
  const preview = planPreview(sub, cycleMonths);
  if (
    preview.cardAmount !== Number(body.expectedCardAmount) ||
    preview.creditAdded !== Number(body.expectedCreditAdded)
  ) {
    return demoError(
      409,
      "PLAN_CHANGE_AMOUNT_CHANGED",
      "변경 금액이 바뀌었습니다. 금액을 다시 확인해 주세요.",
    );
  }
  const change: StoredPlanChange = {
    changeId: sub.subscriptionId * 100 + sub.planChanges.length + 1,
    fromCycleMonths: sub.cycleMonths,
    toCycleMonths: cycleMonths,
    newAmount: preview.newAmount,
    creditUsed: preview.creditUsed,
    creditAdded: preview.creditAdded,
    cardAmount: preview.cardAmount,
    status: "DONE",
    requestedAt: demoLocalDateTime(0, new Date().getHours()),
  };
  return {
    ...sub,
    cycleMonths,
    amount: preview.newAmount,
    nextBillingAt: preview.nextBillingAt,
    creditAmount: sub.creditAmount - preview.creditUsed + preview.creditAdded,
    planChanges: [change, ...sub.planChanges],
  };
};

function receipt(request: DemoRequest): Response {
  const sub = readAll().find(
    (item) => item.subscriptionId === Number(request.params.subscriptionId),
  );
  if (!sub) return notFound();
  const charge = findCharge(sub, request);
  if (!charge) return chargeNotFound();
  if (!["DONE", "CANCELING", "CANCELED"].includes(charge.status)) {
    return demoError(
      404,
      "ADMIN_BILLING_RECEIPT_NOT_FOUND",
      "이 회차의 영수증 주소가 없습니다.",
    );
  }
  const query = new URLSearchParams({
    subscriptionId: String(sub.subscriptionId),
    chargeId: String(request.params.chargeId),
  });
  return demoJson({
    url: `${window.location.origin}${window.location.pathname}#/demo-receipt?${query.toString()}`,
  });
}

function preview(request: DemoRequest): Response {
  const sub = readAll().find(
    (item) => item.subscriptionId === Number(request.params.subscriptionId),
  );
  if (!sub) return notFound();
  const cycleMonths = Number(request.query.get("cycleMonths"));
  return (
    planChangeBlocked(sub, cycleMonths) ??
    demoJson(planPreview(sub, cycleMonths))
  );
}

const BASE = "/admin/billing/subscriptions";

export const adminBillingRoutes: readonly DemoRoute[] = [
  { method: "GET", path: BASE, handle: adminOnly(list) },
  {
    method: "GET",
    path: `${BASE}/:subscriptionId`,
    handle: adminOnly((request) => {
      const sub = readAll().find(
        (item) => item.subscriptionId === Number(request.params.subscriptionId),
      );
      return sub ? demoJson(detail(sub)) : notFound();
    }),
  },
  {
    method: "GET",
    path: `${BASE}/:subscriptionId/charges/:chargeId/receipt`,
    handle: adminOnly(receipt),
  },
  {
    method: "GET",
    path: `${BASE}/:subscriptionId/plan-change/preview`,
    handle: adminOnly(preview),
  },
  {
    method: "POST",
    path: `${BASE}/:subscriptionId/charges/:chargeId/cancel`,
    handle: act("BILLING_CHARGE_CANCEL", () => "CANCELED", cancelCharge),
  },
  {
    method: "POST",
    path: `${BASE}/:subscriptionId/charges/:chargeId/retry`,
    handle: act("BILLING_CHARGE_RETRY", () => "DONE", retryCharge),
  },
  {
    method: "POST",
    path: `${BASE}/:subscriptionId/cancel`,
    handle: act(
      "BILLING_SUBSCRIPTION_CANCEL",
      (sub) => sub.status,
      scheduleCancel,
    ),
  },
  {
    method: "POST",
    path: `${BASE}/:subscriptionId/withdraw-cancel`,
    handle: act(
      "BILLING_SUBSCRIPTION_WITHDRAW",
      (sub) => sub.status,
      withdrawCancel,
    ),
  },
  {
    method: "POST",
    path: `${BASE}/:subscriptionId/plan-change`,
    handle: act("BILLING_PLAN_CHANGE", () => "DONE", changePlan),
  },
];
