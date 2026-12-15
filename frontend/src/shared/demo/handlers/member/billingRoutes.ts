import type { DemoAccount } from "../../demoAccounts";
import { demoLocalDateTime } from "../../demoClock";
import {
  type DemoRequest,
  type DemoRoute,
  demoError,
  demoJson,
  demoNotFound,
  readJsonBody,
} from "../../demoHttp";
import { nextDemoId, readDemoState, writeDemoState } from "../../demoStore";
import { withAccount } from "./memberSupport";

type BillingMethod = {
  readonly id: number;
  readonly customerKey: string;
  readonly cardCompany: string | null;
  readonly cardNumber: string | null;
  readonly cardType: string | null;
  readonly ownerType: string | null;
  readonly active: boolean;
  readonly isDefault: boolean;
  readonly authenticatedAt: string | null;
};

type ChargeStatus = "PENDING" | "DONE" | "FAILED" | "CANCELED";

type BillingCharge = {
  readonly id: number;
  readonly orderId: string;
  readonly orderName: string;
  readonly amount: number;
  readonly billingMethodId: number;
  readonly paymentKey: string | null;
  readonly status: ChargeStatus;
  readonly failMessage: string | null;
  readonly approvedAt: string | null;
  readonly canceledAt?: string | null;
  readonly attempts: readonly {
    readonly id: number;
    readonly billingMethodId: number;
    readonly cardCompany: string | null;
    readonly cardNumber: string | null;
    readonly attemptNo: number;
    readonly tossOrderId: string;
    readonly paymentKey: string | null;
    readonly status: ChargeStatus;
    readonly failMessage: string | null;
    readonly approvedAt: string | null;
  }[];
};

type SubscriptionStatus = "ACTIVE" | "PAUSED" | "CANCEL_SCHEDULED" | "CANCELED";

export type StoredSubscription = {
  readonly id: number;
  readonly planCode: string;
  readonly orderName: string;
  readonly amount: number;
  readonly cycleMonths?: number;
  readonly autoRenew?: boolean;
  readonly creditAmount?: number;
  readonly status: SubscriptionStatus;
  readonly nextBillingAt: string | null;
  readonly lastChargedAt: string | null;
  readonly failCount: number;
  readonly retryAt: string | null;
  readonly endsAt: string | null;
  readonly billingMethodId: number;
  readonly cancelRequestedAt?: string | null;
};

export type BillingState = {
  readonly methods: readonly BillingMethod[];
  readonly subscription: StoredSubscription | null;
  readonly charges: readonly BillingCharge[];
};

const ORDER_NAME = "IdolGlow 월간 구독";
const MONTHLY_AMOUNT = 4900;
const CYCLE_AMOUNTS: Readonly<Record<number, number>> = {
  1: 4900,
  3: 13900,
  6: 25900,
  12: 47000,
};

const customerKeyOf = (account: DemoAccount): string =>
  `cus_ig_${String(account.id).padStart(6, "0")}`;

const DEMO_CARD_COMPANIES = ["궁금카드", "공룡카드", "라라카드"] as const;

const demoMethod = (
  account: DemoAccount,
  id: number,
  last4: string,
  isDefault: boolean,
): BillingMethod => ({
  id,
  customerKey: customerKeyOf(account),
  cardCompany: DEMO_CARD_COMPANIES[id % DEMO_CARD_COMPANIES.length],
  cardNumber: `4330********${last4}`,
  cardType: "신용",
  ownerType: "개인",
  active: true,
  isDefault,
  authenticatedAt: demoLocalDateTime(-40, 11),
});

function demoCharge(
  id: number,
  method: BillingMethod,
  amount: number,
  orderName: string,
  dayOffset: number,
  status: ChargeStatus,
): BillingCharge {
  const approvedAt = status === "DONE" ? demoLocalDateTime(dayOffset, 9) : null;
  const paymentKey = status === "DONE" ? `bk_ig_${id}_a7f3` : null;
  const failMessage =
    status === "FAILED" ? "잔액이 부족해 결제가 거절되었습니다." : null;
  return {
    id,
    orderId: `IGB-${id}`,
    orderName,
    amount,
    billingMethodId: method.id,
    paymentKey,
    status,
    failMessage,
    approvedAt,
    attempts: [
      {
        id: id * 10,
        billingMethodId: method.id,
        cardCompany: method.cardCompany,
        cardNumber: method.cardNumber,
        attemptNo: 1,
        tossOrderId: `IGB-${id}-1`,
        paymentKey,
        status,
        failMessage,
        approvedAt,
      },
    ],
  };
}

function seedState(account: DemoAccount): BillingState {
  const method = demoMethod(account, account.id * 10 + 1, "1234", true);
  return {
    methods: [method],
    subscription: null,
    charges: [],
  };
}

const stateKey = (account: DemoAccount): string =>
  `member-billing-${account.key}`;
export const readState = (account: DemoAccount): BillingState =>
  readDemoState(stateKey(account), () => seedState(account));
export const writeState = (account: DemoAccount, state: BillingState): void =>
  writeDemoState(stateKey(account), state);

export function subscriptionResponse(state: BillingState) {
  const subscription = state.subscription;
  if (!subscription) return null;
  const method =
    state.methods.find((item) => item.id === subscription.billingMethodId) ??
    state.methods[0];
  const { billingMethodId: _unused, ...rest } = subscription;
  return {
    ...rest,
    cycleMonths: subscription.cycleMonths ?? 1,
    autoRenew: subscription.autoRenew ?? true,
    creditAmount: subscription.creditAmount ?? 0,
    billingMethod: method,
  };
}

function overview(state: BillingState) {
  const method =
    state.methods.find((item) => item.isDefault && item.active) ?? null;
  return {
    method,
    methods: state.methods,
    subscription: subscriptionResponse(state),
    charges: [...state.charges]
      .sort((a, b) => b.id - a.id)
      .map((charge) => ({
        ...charge,
        canceledAt: charge.canceledAt ?? null,
        cancelDeadlineAt: cancelDeadlineOf(charge),
        receiptAvailable: RECEIPT_STATUSES.includes(charge.status),
      })),
  };
}

const CANCEL_WINDOW_DAYS = 14;
const DAY_MS = 24 * 60 * 60 * 1000;

function cancelDeadlineOf(charge: BillingCharge): string | null {
  if (!charge.approvedAt) return null;
  const deadline = new Date(
    new Date(charge.approvedAt).getTime() + CANCEL_WINDOW_DAYS * DAY_MS,
  );
  const pad = (value: number) => String(value).padStart(2, "0");
  return `${deadline.getFullYear()}-${pad(deadline.getMonth() + 1)}-${pad(deadline.getDate())}T${pad(deadline.getHours())}:${pad(deadline.getMinutes())}:00`;
}

export function demoDefaultMethod(account: DemoAccount): BillingMethod | null {
  return defaultMethod(readState(account));
}

export function demoIsMember(account: DemoAccount): boolean {
  const subscription = readState(account).subscription;
  if (!subscription) return false;
  if (subscription.status === "ACTIVE") return true;
  return (
    subscription.status === "CANCEL_SCHEDULED" &&
    !!subscription.endsAt &&
    new Date(subscription.endsAt).getTime() > Date.now()
  );
}

const RECEIPT_STATUSES: readonly ChargeStatus[] = ["DONE", "CANCELED"];

function chargeReceipt(request: DemoRequest, account: DemoAccount): Response {
  const charge = readState(account).charges.find(
    (item) => item.id === Number(request.params.chargeId),
  );
  if (!charge) {
    return demoError(404, "BILLING_CHARGE_NOT_FOUND", "결제 회차를 찾을 수 없습니다.");
  }
  if (!RECEIPT_STATUSES.includes(charge.status)) {
    return demoError(404, "BILLING_RECEIPT_NOT_FOUND", "영수증을 찾을 수 없습니다.");
  }
  const query = new URLSearchParams({ chargeId: String(charge.id) });
  return demoJson({
    url: `${window.location.origin}${window.location.pathname}#/demo-receipt?${query.toString()}`,
  });
}

function cancelBlockOf(charge: BillingCharge): Response | null {
  if (charge.status === "CANCELED") {
    return demoError(
      409,
      "BILLING_CHARGE_ALREADY_CANCELED",
      "이미 취소된 회차입니다.",
    );
  }
  if (charge.status !== "DONE") {
    return demoError(
      409,
      "BILLING_CHARGE_NOT_CANCELABLE",
      "결제 완료된 회차만 취소할 수 있습니다.",
    );
  }
  const deadline = cancelDeadlineOf(charge);
  if (!deadline || Date.now() > new Date(deadline).getTime()) {
    return demoError(
      409,
      "BILLING_CHARGE_CANCEL_EXPIRED",
      "결제일로부터 14일이 지나 취소할 수 없습니다.",
    );
  }
  return null;
}

function cancelCharge(request: DemoRequest, account: DemoAccount): Response {
  const state = readState(account);
  const charge = state.charges.find(
    (item) => item.id === Number(request.params.chargeId),
  );
  if (!charge) {
    return demoError(
      404,
      "BILLING_CHARGE_NOT_FOUND",
      "결제 회차를 찾을 수 없습니다.",
    );
  }
  const blocked = cancelBlockOf(charge);
  if (blocked) return blocked;
  const deadline = cancelDeadlineOf(charge);
  const canceled: BillingCharge = {
    ...charge,
    status: "CANCELED",
    canceledAt: demoLocalDateTime(
      0,
      new Date().getHours(),
      new Date().getMinutes(),
    ),
  };
  const subscription = state.subscription
    ? {
        ...state.subscription,
        status: "CANCELED" as const,
        autoRenew: false,
        nextBillingAt: null,
        endsAt: canceled.canceledAt ?? null,
        cancelRequestedAt:
          state.subscription.status === "CANCEL_SCHEDULED" &&
          state.subscription.cancelRequestedAt
            ? state.subscription.cancelRequestedAt
            : canceled.canceledAt,
      }
    : null;
  writeState(account, {
    ...state,
    subscription,
    charges: state.charges.map((item) =>
      item.id === charge.id ? canceled : item,
    ),
  });
  return demoJson({ ...canceled, cancelDeadlineAt: deadline });
}

const defaultMethod = (state: BillingState): BillingMethod | null =>
  state.methods.find((item) => item.isDefault && item.active) ??
  state.methods.find((item) => item.active) ??
  null;

export function addCharge(
  account: DemoAccount,
  amount: number,
  orderName: string,
): BillingCharge | null {
  const state = readState(account);
  const method = defaultMethod(state);
  if (!method) return null;
  const charge = demoCharge(
    nextDemoId("member-billing-charge", 9000),
    method,
    amount,
    orderName,
    0,
    "DONE",
  );
  writeState(account, { ...state, charges: [...state.charges, charge] });
  return charge;
}

const noMethod = (): Response =>
  demoError(400, "BILLING_METHOD_REQUIRED", "등록된 카드가 없습니다.");

function issueKey(request: DemoRequest, account: DemoAccount): Response {
  const body = readJsonBody<{ setAsDefault: boolean }>(request);
  const state = readState(account);
  const setAsDefault = body.setAsDefault ?? true;
  const id = nextDemoId("member-billing-method", account.id * 10 + 2);
  const last4 = String(1000 + (id % 9000)).slice(-4);
  const created = demoMethod(account, id, last4, setAsDefault);
  const methods = state.methods.map((item) =>
    setAsDefault ? { ...item, isDefault: false } : item,
  );
  writeState(account, { ...state, methods: [...methods, created] });
  return demoJson(created);
}

function updateMethod(
  request: DemoRequest,
  account: DemoAccount,
  change: (method: BillingMethod, target: number) => BillingMethod,
): Response {
  const target = Number(request.params.methodId);
  const state = readState(account);
  if (!state.methods.some((item) => item.id === target)) return demoNotFound();
  const methods = state.methods.map((item) => change(item, target));
  writeState(account, { ...state, methods });
  return demoJson(methods.find((item) => item.id === target));
}

function daysUntilMonthsLater(months: number): number {
  const now = new Date();
  const later = new Date(now);
  later.setMonth(later.getMonth() + months);
  return Math.round((later.getTime() - now.getTime()) / 86_400_000);
}

function startSubscription(
  request: DemoRequest,
  account: DemoAccount,
): Response {
  const body = readJsonBody<{
    orderName: string;
    chargeImmediately: boolean;
    cycleMonths: number;
    autoRenew: boolean;
  }>(request);
  const state = readState(account);
  const method = defaultMethod(state);
  if (!method) return noMethod();
  const cycleMonths = Number(body.cycleMonths ?? 1);
  const amount = CYCLE_AMOUNTS[cycleMonths];
  if (!amount) {
    return demoError(400, "INVALID_INPUT", "지원하지 않는 결제 주기입니다.");
  }
  const autoRenew = body.autoRenew !== false;
  const chargeNow = body.chargeImmediately !== false;
  if (!autoRenew && !chargeNow) {
    return demoError(
      400,
      "INVALID_INPUT",
      "이번 기간만 이용은 즉시 결제와 함께만 고를 수 있습니다.",
    );
  }
  const orderName = body.orderName ?? ORDER_NAME;
  const nextBillingAt = demoLocalDateTime(
    daysUntilMonthsLater(chargeNow ? cycleMonths : 1),
    9,
  );
  writeState(account, {
    ...state,
    subscription: {
      id:
        state.subscription?.id ?? nextDemoId("member-billing-subscription", 70),
      planCode: "MONTHLY_BASIC",
      orderName,
      amount,
      cycleMonths,
      autoRenew,
      status: autoRenew ? "ACTIVE" : "CANCEL_SCHEDULED",
      nextBillingAt,
      lastChargedAt: chargeNow ? demoLocalDateTime(0, 9) : null,
      failCount: 0,
      retryAt: null,
      endsAt: autoRenew ? null : nextBillingAt,
      billingMethodId: method.id,
    },
  });
  if (chargeNow) addCharge(account, amount, orderName);
  return demoJson(subscriptionResponse(readState(account)));
}

function changeSubscription(
  account: DemoAccount,
  status: SubscriptionStatus,
): Response {
  const state = readState(account);
  if (!state.subscription) {
    return demoError(404, "SUBSCRIPTION_NOT_FOUND", "구독 정보가 없습니다.");
  }
  const endsAt =
    status === "CANCEL_SCHEDULED" ? state.subscription.nextBillingAt : null;
  writeState(account, {
    ...state,
    subscription: {
      ...state.subscription,
      status,
      endsAt,
      autoRenew: status !== "CANCEL_SCHEDULED",
      cancelRequestedAt:
        status === "CANCEL_SCHEDULED"
          ? demoLocalDateTime(0, new Date().getHours(), new Date().getMinutes())
          : (state.subscription.cancelRequestedAt ?? null),
    },
  });
  return demoJson(subscriptionResponse(readState(account)));
}

function retryCharge(request: DemoRequest, account: DemoAccount): Response {
  const chargeId = Number(request.params.chargeId);
  const body = readJsonBody<{ methodId: number }>(request);
  const state = readState(account);
  const charge = state.charges.find((item) => item.id === chargeId);
  const method =
    state.methods.find((item) => item.id === Number(body.methodId)) ??
    defaultMethod(state);
  if (!charge) return demoNotFound();
  if (!method) return noMethod();
  const retried: BillingCharge = {
    ...demoCharge(
      charge.id,
      method,
      charge.amount,
      charge.orderName,
      0,
      "DONE",
    ),
    attempts: [
      ...charge.attempts,
      {
        ...demoCharge(
          charge.id,
          method,
          charge.amount,
          charge.orderName,
          0,
          "DONE",
        ).attempts[0],
        id: charge.id * 10 + charge.attempts.length + 1,
        attemptNo: charge.attempts.length + 1,
      },
    ],
  };
  writeState(account, {
    ...state,
    charges: state.charges.map((item) =>
      item.id === chargeId ? retried : item,
    ),
  });
  return demoJson(retried);
}

function chargeNow(request: DemoRequest, account: DemoAccount): Response {
  const body = readJsonBody<{ amount: number; orderName: string }>(request);
  const charge = addCharge(
    account,
    Number(body.amount ?? MONTHLY_AMOUNT),
    body.orderName ?? ORDER_NAME,
  );
  return charge ? demoJson(charge) : noMethod();
}

function renewalNotice(token: string, decision: string | null) {
  return {
    periodEnd: demoLocalDateTime(7, 0),
    status: decision === "STOP" ? "CANCEL_SCHEDULED" : "ACTIVE",
    autoRenew: decision !== "STOP",
    cycleMonths: 1,
    cycleLabel: "1개월",
    amount: MONTHLY_AMOUNT,
    orderName: ORDER_NAME,
    decision,
    expired: token.toLowerCase().includes("expired"),
  };
}

const billingRoute = (
  method: DemoRoute["method"],
  path: string,
  handle: (request: DemoRequest, account: DemoAccount) => Response,
): DemoRoute => ({
  method,
  path,
  handle: (request) =>
    withAccount(request, (account) => handle(request, account)),
});

const BASE = "/payments/toss/billing";

export const billingRoutes: readonly DemoRoute[] = [
  billingRoute("GET", `${BASE}/client-config`, (_request, account) =>
    demoJson({
      clientKey: "test_ck_ig0000000000000000",
      customerKey: customerKeyOf(account),
      successUrl: `${window.location.origin}${window.location.pathname}#/billing/success`,
      failUrl: `${window.location.origin}${window.location.pathname}#/billing/fail`,
    }),
  ),
  billingRoute("GET", `${BASE}/overview`, (_request, account) =>
    demoJson(overview(readState(account))),
  ),
  billingRoute("POST", `${BASE}/issue`, issueKey),
  billingRoute(
    "POST",
    `${BASE}/methods/:methodId/default`,
    (request, account) =>
      updateMethod(request, account, (item, target) => ({
        ...item,
        isDefault: item.id === target,
      })),
  ),
  billingRoute(
    "POST",
    `${BASE}/methods/:methodId/deactivate`,
    (request, account) =>
      updateMethod(request, account, (item, target) =>
        item.id === target
          ? { ...item, active: false, isDefault: false }
          : item,
      ),
  ),
  billingRoute("POST", `${BASE}/charges/:chargeId/retry`, retryCharge),
  billingRoute("POST", `${BASE}/charges/:chargeId/cancel`, cancelCharge),
  billingRoute("GET", `${BASE}/charges/:chargeId/receipt`, chargeReceipt),
  billingRoute("POST", `${BASE}/subscriptions/start`, startSubscription),
  billingRoute("POST", `${BASE}/subscriptions/cancel`, (_request, account) =>
    changeSubscription(account, "CANCEL_SCHEDULED"),
  ),
  billingRoute(
    "POST",
    `${BASE}/subscriptions/withdraw-cancel`,
    (_request, account) => changeSubscription(account, "ACTIVE"),
  ),
  billingRoute("POST", `${BASE}/charge`, chargeNow),
  {
    method: "GET",
    path: `${BASE}/renewal-notices/:token`,
    handle: (request) => demoJson(renewalNotice(request.params.token, null)),
  },
  {
    method: "POST",
    path: `${BASE}/renewal-notices/:token/decision`,
    handle: (request) => {
      const decision =
        readJsonBody<{ decision: string }>(request).decision ?? "CONTINUE";
      return demoJson(
        renewalNotice(
          request.params.token,
          decision === "STOP" ? "STOP" : "CONTINUE",
        ),
      );
    },
  },
];
