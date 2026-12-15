import {
  addMonthsToLocalDateTime,
  type PlanChangeQuote,
  quotePlanChange,
  remainingDays,
} from "../../../data/tossBilling/planChangeQuote";
import type { DemoAccount } from "../../demoAccounts";
import { demoLocalDateTime } from "../../demoClock";
import {
  type DemoRequest,
  type DemoRoute,
  demoError,
  demoJson,
  readJsonBody,
} from "../../demoHttp";
import {
  addCharge,
  readState,
  type StoredSubscription,
  subscriptionResponse,
  writeState,
} from "./billingRoutes";
import { withAccount } from "./memberSupport";

const PATH = "/payments/toss/billing/subscriptions/plan-change";

const CYCLES: Readonly<Record<number, { readonly amount: number; readonly label: string }>> = {
  3: { amount: 13900, label: "3개월" },
  6: { amount: 25900, label: "6개월" },
  12: { amount: 47000, label: "1년" },
};

type PlanChangeError = {
  readonly status: number;
  readonly code: string;
  readonly message: string;
};

const ERRORS = {
  notFound: { status: 404, code: "PLAN_CHANGE_SUBSCRIPTION_NOT_FOUND", message: "이용 중인 Glow Pass 구독이 없습니다." },
  invalidCycle: { status: 400, code: "PLAN_CHANGE_INVALID_CYCLE", message: "바꿀 수 있는 이용권은 3개월, 6개월, 1년입니다." },
  sameCycle: { status: 400, code: "PLAN_CHANGE_SAME_CYCLE", message: "지금 이용 중인 이용권과 같은 이용권입니다." },
  notAllowed: {
    status: 409,
    code: "PLAN_CHANGE_NOT_ALLOWED",
    message: "자동 연장 중이고 결제 실패가 없는 구독만 이용권을 바꿀 수 있습니다.",
  },
  notCharged: { status: 409, code: "PLAN_CHANGE_NOT_CHARGED_YET", message: "첫 결제 전에는 이용권을 바꿀 수 없습니다." },
  tooClose: {
    status: 409,
    code: "PLAN_CHANGE_TOO_CLOSE",
    message: "다음 결제일 하루 전과 당일에는 이용권을 바꿀 수 없습니다.",
  },
  amountChanged: { status: 409, code: "PLAN_CHANGE_AMOUNT_CHANGED", message: "변경 금액이 바뀌었습니다. 금액을 다시 확인해 주세요." },
} as const satisfies Record<string, PlanChangeError>;

const nowLocal = (): string => {
  const now = new Date();
  return demoLocalDateTime(0, now.getHours(), now.getMinutes());
};

function blockOf(subscription: StoredSubscription | null, cycleMonths: number, today: string): PlanChangeError | null {
  if (!subscription) return ERRORS.notFound;
  if (!CYCLES[cycleMonths]) return ERRORS.invalidCycle;
  if (subscription.status !== "ACTIVE" || subscription.autoRenew === false || subscription.failCount > 0) {
    return ERRORS.notAllowed;
  }
  if (!subscription.lastChargedAt || !subscription.nextBillingAt) return ERRORS.notCharged;
  if ((subscription.cycleMonths ?? 1) === cycleMonths) return ERRORS.sameCycle;
  if (remainingDays(today, subscription.nextBillingAt) < 1) return ERRORS.tooClose;
  return null;
}

function quoteOf(subscription: StoredSubscription, cycleMonths: number, today: string): PlanChangeQuote {
  const end = subscription.nextBillingAt ?? today;
  return quotePlanChange({
    periodStart: addMonthsToLocalDateTime(end, -(subscription.cycleMonths ?? 1)),
    periodEnd: end,
    today,
    periodValue: subscription.amount,
    newAmount: CYCLES[cycleMonths].amount,
    creditBalance: subscription.creditAmount ?? 0,
  });
}

const errorResponse = (error: PlanChangeError): Response => demoError(error.status, error.code, error.message);

function preview(request: DemoRequest, account: DemoAccount): Response {
  const cycleMonths = Number(request.query.get("cycleMonths"));
  const subscription = readState(account).subscription;
  const now = nowLocal();
  const block = blockOf(subscription, cycleMonths, now);
  if (block || !subscription) return errorResponse(block ?? ERRORS.notFound);
  const quote = quoteOf(subscription, cycleMonths, now);
  return demoJson({
    currentCycleMonths: subscription.cycleMonths ?? 1,
    newCycleMonths: cycleMonths,
    ...quote,
    creditBalance: subscription.creditAmount ?? 0,
    nextBillingAt: addMonthsToLocalDateTime(now, cycleMonths),
  });
}

function change(request: DemoRequest, account: DemoAccount): Response {
  const body = readJsonBody<{ cycleMonths: number; expectedCardAmount: number; expectedCreditAdded: number }>(request);
  const cycleMonths = Number(body.cycleMonths);
  const subscription = readState(account).subscription;
  const now = nowLocal();
  const block = blockOf(subscription, cycleMonths, now);
  if (block || !subscription) return errorResponse(block ?? ERRORS.notFound);
  const quote = quoteOf(subscription, cycleMonths, now);
  if (quote.cardAmount !== Number(body.expectedCardAmount) || quote.creditAdded !== Number(body.expectedCreditAdded)) {
    return errorResponse(ERRORS.amountChanged);
  }
  const cycle = CYCLES[cycleMonths];
  if (quote.cardAmount > 0) addCharge(account, quote.cardAmount, `IdolGlow Glow Pass ${cycle.label} 변경 차액`);
  const state = readState(account);
  writeState(account, {
    ...state,
    subscription: {
      ...subscription,
      cycleMonths,
      amount: cycle.amount,
      orderName: `IdolGlow Glow Pass ${cycle.label}`,
      nextBillingAt: addMonthsToLocalDateTime(now, cycleMonths),
      lastChargedAt: quote.cardAmount > 0 ? now : subscription.lastChargedAt,
      creditAmount: (subscription.creditAmount ?? 0) - quote.creditUsed + quote.creditAdded,
    },
  });
  return demoJson({
    status: "DONE",
    cardAmount: quote.cardAmount,
    creditAdded: quote.creditAdded,
    subscription: subscriptionResponse(readState(account)),
  });
}

export const billingPlanChangeRoutes: readonly DemoRoute[] = [
  { method: "GET", path: `${PATH}/preview`, handle: request => withAccount(request, account => preview(request, account)) },
  { method: "POST", path: PATH, handle: request => withAccount(request, account => change(request, account)) },
];
