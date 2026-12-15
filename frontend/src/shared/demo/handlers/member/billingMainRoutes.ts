import { DEMO_ACCOUNTS, type DemoAccount } from "../../demoAccounts";
import { demoDate } from "../../demoClock";
import {
  type DemoRequest,
  type DemoRoute,
  demoError,
  demoJson,
  demoNotFound,
  readJsonBody,
} from "../../demoHttp";
import { nextDemoId, readDemoState, writeDemoState } from "../../demoStore";
import { demoAdminBillingSubscriptions } from "../adminOps/adminBillingRoutes";
import { demoReservationStartPrice, demoSaleClosedResponse } from "../adminOps/adminCatalogRoutes";
import { slotStore } from "../adminOps/adminOpsData";
import { adminOnly } from "../adminOps/adminOpsGuard";
import { demoDefaultMethod, demoIsMember, readState } from "./billingRoutes";
import {
  type DemoBookingChannel,
  demoAutoPickBookedInMonth,
  demoBookingStats,
  demoQuickBook,
  demoMyHeldSlotIds,
  demoQuickCancel,
} from "./bookingRoutes";
import { withAccount } from "./memberSupport";

const HOUR_MS = 60 * 60 * 1000;
const DAY_MS = 24 * HOUR_MS;
const PUBLIC_OPEN_DAYS = 7;
const EARLY_HOURS = 24;
const CHARGE_DELAY_MS = 10 * 60 * 1000;
const MONTHLY_LIMIT = 2;
const MAX_SLOTS = 30;
const MAX_PRODUCTS = 10;
const CYCLES = [1, 3, 6, 12] as const;

const pad = (value: number) => String(value).padStart(2, "0");
const local = (time: number): string => {
  const value = new Date(time);
  return `${value.getFullYear()}-${pad(value.getMonth() + 1)}-${pad(value.getDate())}T${pad(value.getHours())}:${pad(value.getMinutes())}:${pad(value.getSeconds())}`;
};

type DemoSlot = ReturnType<typeof slotStore.read>[number];

const slotStart = (slot: DemoSlot): number =>
  new Date(`${slot.reservationDate}T${slot.startTime}:00`).getTime();
const publicOpen = (slot: DemoSlot): number =>
  slotStart(slot) - PUBLIC_OPEN_DAYS * DAY_MS;
const memberOpen = (slot: DemoSlot): number =>
  publicOpen(slot) - EARLY_HOURS * HOUR_MS;
const isOpen = (slot: DemoSlot, now: number): boolean =>
  !slot.booked &&
  !(
    slot.holdReservationId &&
    slot.holdExpiresAt &&
    new Date(slot.holdExpiresAt).getTime() > now
  );

export function demoPriceFor(
  account: DemoAccount,
  productId: number,
): { readonly price: number; readonly discount: number } {
  const start = demoReservationStartPrice(productId) ?? 0;
  if (!demoIsMember(account)) return { price: start, discount: 0 };
  const price = Math.round(start * 0.9);
  return { price, discount: start - price };
}

function myStats(account: DemoAccount) {
  const done = readState(account).charges.filter(
    (charge) => charge.status === "DONE",
  );
  const approved = done
    .map((charge) => charge.approvedAt)
    .filter((value): value is string => !!value)
    .sort();
  return {
    membershipSince: approved[0]?.slice(0, 10) ?? null,
    totalPaid: done.reduce((sum, charge) => sum + charge.amount, 0),
    paidCount: done.length,
    ...demoBookingStats(account.id),
  };
}

function adminStats() {
  const subscriptions = [
    ...Object.values(DEMO_ACCOUNTS)
      .map((account) => readState(account).subscription)
      .filter((item) => item !== null),
    ...demoAdminBillingSubscriptions(),
  ];
  const subscribers = subscriptions.filter(
    (item) => item.status === "ACTIVE" || item.status === "CANCEL_SCHEDULED",
  );
  const cycleOf = (item: (typeof subscriptions)[number]) =>
    item.cycleMonths ?? 1;
  return {
    activeCount: subscriptions.filter(
      (item) => item.status === "ACTIVE" && item.autoRenew !== false,
    ).length,
    cancelScheduledCount: subscriptions.filter(
      (item) =>
        item.status === "CANCEL_SCHEDULED" ||
        (item.status === "ACTIVE" && item.autoRenew === false),
    ).length,
    pausedCount: subscriptions.filter((item) => item.status === "PAUSED")
      .length,
    retryingCount: subscriptions.filter(
      (item) => item.status === "ACTIVE" && item.failCount > 0,
    ).length,
    canceledThisMonthCount: subscriptions.filter(
      (item) => item.cancelRequestedAt?.slice(0, 7) === demoDate(0).slice(0, 7),
    ).length,
    byCycle: CYCLES.map((months) => ({
      cycleMonths: months,
      count: subscribers.filter((item) => cycleOf(item) === months).length,
    })),
    monthlyRevenue: subscribers.reduce(
      (sum, item) => sum + Math.floor(item.amount / Math.max(cycleOf(item), 1)),
      0,
    ),
    renewalNotice: { sent: 0, continued: 0, stopped: 0, noAnswer: 0 },
  };
}

function openSlots(account: DemoAccount, productId: number) {
  const now = Date.now();
  const { price } = demoPriceFor(account, productId);
  const memberPrice = Math.round(
    (demoReservationStartPrice(productId) ?? 0) * 0.9,
  );
  const membershipApplied = demoIsMember(account);
  const mine = demoMyHeldSlotIds(account.id, productId);
  return slotStore
    .read()
    .filter((slot) => slot.productId === productId && slotStart(slot) > now)
    .sort((a, b) => slotStart(a) - slotStart(b))
    .slice(0, MAX_SLOTS)
    .map((slot) => ({
      reservationSlotId: slot.id,
      reservationDate: slot.reservationDate,
      startTime: `${slot.startTime}:00`,
      endTime: `${slot.endTime}:00`,
      available: mine.has(slot.id) || isOpen(slot, now),
      heldByMe: mine.has(slot.id),
      memberOpenAt: local(memberOpen(slot)),
      publicOpenAt: local(publicOpen(slot)),
      totalPrice: price,
      memberPrice,
      membershipApplied,
    }));
}

type BookOutcome =
  | {
      readonly ok: true;
      readonly reservationId: number;
      readonly body: unknown;
    }
  | { readonly ok: false; readonly response: Response };

const fail = (response: Response): BookOutcome => ({ ok: false, response });

const slotStartMillis = (slot: { readonly reservationDate: string; readonly startTime: string }): number =>
  new Date(`${slot.reservationDate}T${slot.startTime.slice(0, 5)}:00+09:00`).getTime();

function book(
  account: DemoAccount,
  productId: number,
  slotId: number,
  totalPrice: number,
  channel: DemoBookingChannel,
): BookOutcome {
  if (!demoDefaultMethod(account)) {
    return fail(
      demoError(
        400,
        "BILLING_METHOD_REQUIRED",
        "기본 카드가 없습니다. 카드를 먼저 등록해 주세요.",
      ),
    );
  }
  const slot = slotStore
    .read()
    .find((item) => item.id === slotId && item.productId === productId);
  if (!slot) return fail(demoNotFound());
  const now = Date.now();
  if (slotStartMillis(slot) <= now) {
    return fail(demoError(409, "SLOT_ALREADY_STARTED", "이미 시작 시각이 지난 체험 시간입니다."));
  }
  const saleClosed = demoSaleClosedResponse(productId);
  if (saleClosed) return fail(saleClosed);
  if (!isOpen(slot, now)) {
    return fail(
      demoError(
        409,
        "RESERVATION_SLOT_ALREADY_BOOKED",
        "이미 예약된 슬롯입니다.",
      ),
    );
  }
  if (now < memberOpen(slot)) {
    return fail(demoError(400, "BAD_REQUEST", "아직 예약 오픈 전입니다."));
  }
  if (now < publicOpen(slot) && !demoIsMember(account)) {
    return fail(
      demoError(
        400,
        "BAD_REQUEST",
        "일반 예약 오픈 전입니다. Glow Pass 회원은 24시간 전부터 예약할 수 있습니다.",
      ),
    );
  }
  const { price, discount } = demoPriceFor(account, productId);
  if (price !== totalPrice) {
    return fail(
      demoError(
        400,
        "BAD_REQUEST",
        `상품 ${productId}의 총금액이 일치하지 않습니다.`,
      ),
    );
  }
  const booked = demoQuickBook(
    account.id,
    productId,
    slotId,
    price,
    discount,
    channel,
  );
  if (!booked) return fail(demoNotFound());
  return {
    ok: true,
    reservationId: booked.reservationId,
    body: booked.payment,
  };
}

type StoredCandidate = {
  readonly id: number;
  readonly productId: number;
  readonly reservationSlotId: number;
  readonly status: "SCHEDULED" | "PROCESSING" | "SKIPPED" | "BOOKED" | "FAILED";
  readonly memberOpenAt: string;
  readonly scheduledChargeAt: string;
  readonly failReason: string | null;
  readonly reservationId: number | null;
};

type StoredAutoPick = {
  readonly enabled: boolean;
  readonly productIds: readonly number[];
  readonly maxPrice: number | null;
  readonly candidates: readonly StoredCandidate[];
};

const autoPickKey = (account: DemoAccount) => `member-auto-pick-${account.key}`;
const readAutoPick = (account: DemoAccount): StoredAutoPick =>
  readDemoState(autoPickKey(account), () => ({
    enabled: false,
    productIds: [],
    maxPrice: null,
    candidates: [],
  }));
const writeAutoPick = (account: DemoAccount, value: StoredAutoPick) =>
  writeDemoState(autoPickKey(account), value);

function scheduleCandidate(setting: StoredAutoPick): StoredAutoPick {
  const now = Date.now();
  const taken = new Set(
    setting.candidates.map((item) => item.reservationSlotId),
  );
  const slot = slotStore
    .read()
    .filter(
      (item) =>
        setting.productIds.includes(item.productId) && !taken.has(item.id),
    )
    .filter(
      (item) =>
        isOpen(item, now) && memberOpen(item) <= now && slotStart(item) > now,
    )
    .sort((a, b) => slotStart(a) - slotStart(b))[0];
  if (!slot) return setting;
  const candidate: StoredCandidate = {
    id: nextDemoId("member-auto-pick", 300),
    productId: slot.productId,
    reservationSlotId: slot.id,
    status: "SCHEDULED",
    memberOpenAt: local(now),
    scheduledChargeAt: local(now + CHARGE_DELAY_MS),
    failReason: null,
    reservationId: null,
  };
  return { ...setting, candidates: [candidate, ...setting.candidates] };
}

function blockReason(
  account: DemoAccount,
  setting: StoredAutoPick,
  candidate: StoredCandidate,
): string | null {
  if (!setting.enabled || !setting.productIds.includes(candidate.productId))
    return "DISABLED";
  if (!demoIsMember(account)) return "NOT_MEMBER";
  if (!demoDefaultMethod(account)) return "NO_BILLING_METHOD";
  if (demoAutoPickBookedInMonth(account.id) >= MONTHLY_LIMIT)
    return "MONTHLY_LIMIT";
  if (demoPriceFor(account, candidate.productId).price > (setting.maxPrice ?? 0))
    return "OVER_BUDGET";
  return null;
}

function runDue(account: DemoAccount, setting: StoredAutoPick): StoredAutoPick {
  const now = Date.now();
  const candidates = setting.candidates.map((candidate): StoredCandidate => {
    if (
      candidate.status !== "SCHEDULED" ||
      new Date(candidate.scheduledChargeAt).getTime() > now
    )
      return candidate;
    const blocked = blockReason(account, setting, candidate);
    if (blocked) return { ...candidate, status: "FAILED", failReason: blocked };
    const { price } = demoPriceFor(account, candidate.productId);
    const outcome = book(
      account,
      candidate.productId,
      candidate.reservationSlotId,
      price,
      "AUTO_PICK",
    );
    return outcome.ok
      ? { ...candidate, status: "BOOKED", reservationId: outcome.reservationId }
      : { ...candidate, status: "FAILED", failReason: "SLOT_UNAVAILABLE" };
  });
  return { ...setting, candidates };
}

function autoPickResponse(account: DemoAccount) {
  const setting = runDue(account, readAutoPick(account));
  writeAutoPick(account, setting);
  return {
    enabled: setting.enabled,
    productIds: [...setting.productIds].sort((a, b) => a - b),
    maxPrice: setting.maxPrice,
    monthlyLimit: MONTHLY_LIMIT,
    bookedThisMonth: demoAutoPickBookedInMonth(account.id),
    candidates: setting.candidates.slice(0, 20),
  };
}

function saveAutoPick(request: DemoRequest, account: DemoAccount): Response {
  const body = readJsonBody<{
    enabled: boolean;
    productIds: number[];
    maxPrice: number;
  }>(request);
  const productIds = [...new Set(body.productIds ?? [])];
  const maxPrice = Number(body.maxPrice ?? 0);
  if (productIds.length < 1 || productIds.length > MAX_PRODUCTS) {
    return demoError(
      400,
      "AUTO_PICK_INVALID_PRODUCTS",
      "자동 담기 상품은 1개 이상 10개 이하로 골라 주세요.",
    );
  }
  if (maxPrice < 0) {
    return demoError(
      400,
      "AUTO_PICK_INVALID_MAX_PRICE",
      "예산 상한은 0원 이상이어야 합니다.",
    );
  }
  if (productIds.some((id) => demoReservationStartPrice(id) === null)) {
    return demoError(
      404,
      "AUTO_PICK_PRODUCT_NOT_FOUND",
      "자동 담기 상품을 찾을 수 없습니다.",
    );
  }
  const enabled = body.enabled === true;
  if (enabled && !demoIsMember(account)) {
    return demoError(
      403,
      "AUTO_PICK_MEMBERSHIP_REQUIRED",
      "자동 담기는 Glow Pass 회원만 켤 수 있습니다.",
    );
  }
  if (enabled && !demoDefaultMethod(account)) {
    return demoError(
      400,
      "BILLING_METHOD_REQUIRED",
      "기본 카드가 없습니다. 카드를 먼저 등록해 주세요.",
    );
  }
  const saved: StoredAutoPick = {
    ...readAutoPick(account),
    enabled,
    productIds,
    maxPrice,
  };
  writeAutoPick(account, enabled ? scheduleCandidate(saved) : saved);
  return demoJson(autoPickResponse(account));
}

function skipCandidate(request: DemoRequest, account: DemoAccount): Response {
  const id = Number(request.params.candidateId);
  const setting = readAutoPick(account);
  const candidate = setting.candidates.find((item) => item.id === id);
  if (!candidate) {
    return demoError(
      404,
      "AUTO_PICK_CANDIDATE_NOT_FOUND",
      "자동 담기 예정 내역을 찾을 수 없습니다.",
    );
  }
  if (
    candidate.status !== "SCHEDULED" ||
    Date.now() >= new Date(candidate.scheduledChargeAt).getTime()
  ) {
    return demoError(
      409,
      "AUTO_PICK_SKIP_CLOSED",
      "결제 예정 시각이 지나 건너뛸 수 없습니다.",
    );
  }
  const skipped: StoredCandidate = { ...candidate, status: "SKIPPED" };
  writeAutoPick(account, {
    ...setting,
    candidates: setting.candidates.map((item) =>
      item.id === id ? skipped : item,
    ),
  });
  return demoJson(skipped);
}

const member = (
  method: DemoRoute["method"],
  path: string,
  handle: (request: DemoRequest, account: DemoAccount) => Response,
): DemoRoute => ({
  method,
  path,
  handle: (request) =>
    withAccount(request, (account) => handle(request, account)),
});

export const billingMainRoutes: readonly DemoRoute[] = [
  member("GET", "/payments/toss/billing/my-stats", (_request, account) =>
    demoJson(myStats(account)),
  ),
  {
    method: "GET",
    path: "/admin/billing/stats",
    handle: adminOnly(() => demoJson(adminStats())),
  },
  member("GET", "/products/:productId/reservation-slots", (request, account) =>
    demoJson(openSlots(account, Number(request.params.productId))),
  ),
  member("POST", "/reservations/quick-book", (request, account) => {
    const body = readJsonBody<{
      productId: number;
      reservationSlotId: number;
      totalPrice: number;
    }>(request);
    const outcome = book(
      account,
      Number(body.productId),
      Number(body.reservationSlotId),
      Number(body.totalPrice),
      "QUICK_BOOK",
    );
    return outcome.ok ? demoJson(outcome.body) : outcome.response;
  }),
  member(
    "POST",
    "/reservations/:reservationId/quick-cancel",
    (request, account) => {
      const reservationId = Number(request.params.reservationId);
      const result = demoQuickCancel(account.id, reservationId);
      if (result === "notFound")
        return demoError(400, "BAD_REQUEST", "본인 예약만 처리할 수 있습니다.");
      if (result === "expired")
        return demoError(
          409,
          "QUICK_CANCEL_EXPIRED",
          "바로 취소할 수 있는 시간이 지났습니다.",
        );
      return demoJson({ reservationId });
    },
  ),
  member("GET", "/survey-auto-pick", (_request, account) =>
    demoJson(autoPickResponse(account)),
  ),
  member("PUT", "/survey-auto-pick", saveAutoPick),
  member(
    "POST",
    "/survey-auto-pick/candidates/:candidateId/skip",
    skipCandidate,
  ),
];
