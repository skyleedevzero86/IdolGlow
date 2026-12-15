import { DEMO_ACCOUNTS } from "../../demoAccounts";
import { DEMO_PRODUCTS } from "../../demoCatalog";
import { demoDate, demoLocalDateTime, demoLocalDateTimeAfterMinutes } from "../../demoClock";
import {
  type DemoLang,
  type DemoRequest,
  type DemoRoute,
  demoError,
  demoJson,
  demoNotFound,
  demoPdf,
  demoXlsx,
  queryNumber,
  readJsonBody,
} from "../../demoHttp";
import { nextDemoId, readDemoState, writeDemoState } from "../../demoStore";
import { demoReservationStartPrice, demoSaleClosedResponse } from "../adminOps/adminCatalogRoutes";
import { findSlotTime, markSlotBooked, mirrorToAdmin } from "./adminMirror";
import { demoPriceFor } from "./billingMainRoutes";
import { demoIsMember } from "./billingRoutes";
import {
  MEMBER_DEMO_USER_IDS,
  findProduct,
  productDescription,
  productIdParam,
  productName,
  withAccount,
} from "./memberSupport";

type ReservationStatus =
  | "PREBOOK"
  | "PENDING"
  | "BOOKED"
  | "COMPLETED"
  | "CANCELED";

type PaymentStatus =
  | "PENDING"
  | "SUCCEEDED"
  | "FAILED"
  | "CANCELED"
  | "EXPIRED"
  | "REFUNDED"
  | "PARTIAL_CANCELED";

type StoredReservation = {
  readonly reservationId: number;
  readonly userId: number;
  readonly productId: number;
  readonly slotId: number;
  readonly status: ReservationStatus;
  readonly totalPrice: number;
  readonly visitDate: string;
  readonly visitStartTime: string;
  readonly visitEndTime: string;
  readonly expiresAt: string | null;
  readonly confirmedAt: string | null;
  readonly canceledAt: string | null;
  readonly cancelReason: string | null;
  readonly bookingChannel?: DemoBookingChannel;
  readonly membershipDiscount?: number;
};

export type DemoBookingChannel = "NORMAL" | "QUICK_BOOK" | "AUTO_PICK";

type StoredPayment = {
  readonly paymentId: number;
  readonly reservationId: number;
  readonly userId: number;
  readonly productId: number;
  readonly orderId: string;
  readonly paymentReference: string;
  readonly amount: number;
  readonly cancelAmount: number;
  readonly status: PaymentStatus;
  readonly failureReason: string | null;
  readonly approvedAt: string | null;
  readonly failedAt: string | null;
  readonly canceledAt: string | null;
};

type StoredWaitlist = {
  readonly id: number;
  readonly userId: number;
  readonly productId: number;
  readonly reservationSlotId: number;
  readonly dayOffset: number;
};

const RESERVATIONS = "member-reservations";
const PAYMENTS = "member-payments";
const WAITLIST = "member-waitlist";
const DEMO_HOLD_MINUTES = 15;

const SEED_PLAN: readonly {
  readonly productId: number;
  readonly dayOffset: number;
  readonly hour: number;
  readonly status: ReservationStatus;
  readonly payment: PaymentStatus;
}[] = [
  {
    productId: 1,
    dayOffset: 6,
    hour: 14,
    status: "BOOKED",
    payment: "SUCCEEDED",
  },
  {
    productId: 4,
    dayOffset: 12,
    hour: 10,
    status: "BOOKED",
    payment: "SUCCEEDED",
  },
  {
    productId: 2,
    dayOffset: -9,
    hour: 15,
    status: "COMPLETED",
    payment: "SUCCEEDED",
  },
  {
    productId: 6,
    dayOffset: -20,
    hour: 11,
    status: "CANCELED",
    payment: "REFUNDED",
  },
  {
    productId: 7,
    dayOffset: 3,
    hour: 16,
    status: "PENDING",
    payment: "PENDING",
  },
  {
    productId: 3,
    dayOffset: -33,
    hour: 13,
    status: "COMPLETED",
    payment: "SUCCEEDED",
  },
  {
    productId: 5,
    dayOffset: -41,
    hour: 10,
    status: "COMPLETED",
    payment: "SUCCEEDED",
  },
  {
    productId: 8,
    dayOffset: 18,
    hour: 17,
    status: "BOOKED",
    payment: "SUCCEEDED",
  },
  {
    productId: 1,
    dayOffset: -55,
    hour: 15,
    status: "CANCELED",
    payment: "REFUNDED",
  },
  {
    productId: 2,
    dayOffset: -63,
    hour: 11,
    status: "COMPLETED",
    payment: "SUCCEEDED",
  },
  {
    productId: 6,
    dayOffset: 25,
    hour: 13,
    status: "BOOKED",
    payment: "SUCCEEDED",
  },
  {
    productId: 4,
    dayOffset: -78,
    hour: 16,
    status: "COMPLETED",
    payment: "SUCCEEDED",
  },
];

const timeOf = (hour: number): string =>
  `${String(hour).padStart(2, "0")}:00:00`;

const paidDayOffset = (visitDayOffset: number): number =>
  Math.min(visitDayOffset - 14, -1);

function seedReservations(): StoredReservation[] {
  return MEMBER_DEMO_USER_IDS.flatMap((userId, userIndex) =>
    SEED_PLAN.map((plan, index) => {
      const product = findProduct(plan.productId) ?? DEMO_PRODUCTS[0];
      const canceled = plan.status === "CANCELED";
      return {
        reservationId: 500 + userIndex * 20 + index,
        userId,
        productId: product.id,
        slotId: 9000 + product.id * 100 + index,
        status: plan.status,
        totalPrice: product.price,
        visitDate: demoDate(plan.dayOffset),
        visitStartTime: timeOf(plan.hour),
        visitEndTime: timeOf(plan.hour + 1),
        expiresAt:
          plan.status === "PENDING" ? demoLocalDateTime(0, 23, 50) : null,
        confirmedAt:
          plan.status === "BOOKED" || plan.status === "COMPLETED"
            ? demoLocalDateTime(paidDayOffset(plan.dayOffset), 9, 30)
            : null,
        canceledAt: canceled ? demoLocalDateTime(plan.dayOffset - 3, 18) : null,
        cancelReason: canceled ? "USER_REQUESTED" : null,
      };
    }),
  );
}

function seedPayments(): StoredPayment[] {
  return seedReservations().map((reservation, index) => {
    const plan = SEED_PLAN[index % SEED_PLAN.length];
    const succeeded = plan.payment !== "PENDING";
    const refunded = plan.payment === "REFUNDED";
    return {
      paymentId: 700 + index,
      reservationId: reservation.reservationId,
      userId: reservation.userId,
      productId: reservation.productId,
      orderId: `IG-ORDER-${reservation.reservationId}`,
      paymentReference: `ig_pay_${reservation.reservationId}`,
      amount: reservation.totalPrice,
      cancelAmount: refunded ? reservation.totalPrice : 0,
      status: plan.payment,
      failureReason: null,
      approvedAt: succeeded
        ? demoLocalDateTime(paidDayOffset(plan.dayOffset), 9, 31)
        : null,
      failedAt: null,
      canceledAt: refunded ? reservation.canceledAt : null,
    };
  });
}

const readReservations = (): StoredReservation[] =>
  readDemoState(RESERVATIONS, seedReservations);
const writeReservations = (items: StoredReservation[]): void =>
  writeDemoState(RESERVATIONS, items);
const readPayments = (): StoredPayment[] =>
  readDemoState(PAYMENTS, seedPayments);
const writePayments = (items: StoredPayment[]): void =>
  writeDemoState(PAYMENTS, items);

function syncAdmin(reservationId: number): void {
  const reservation = readReservations().find(
    (item) => item.reservationId === reservationId,
  );
  if (!reservation) return;
  const payment =
    readPayments().find((item) => item.reservationId === reservationId) ?? null;
  mirrorToAdmin(reservation, payment);
  if (reservation.status === "CANCELED")
    markSlotBooked(reservation.slotId, false);
}

export type DemoSucceededPayment = {
  readonly userId: number;
  readonly productId: number;
  readonly approvedAt: string;
};

export function memberSucceededPayments(): DemoSucceededPayment[] {
  return readPayments().flatMap((item) =>
    item.status === "SUCCEEDED" && item.approvedAt
      ? [
          {
            userId: item.userId,
            productId: item.productId,
            approvedAt: item.approvedAt,
          },
        ]
      : [],
  );
}

export function memberReservationCount(userId: number): number {
  return readReservations().filter(
    (item) => item.userId === userId && item.status === "BOOKED",
  ).length;
}

function reservationSummary(reservation: StoredReservation, lang: DemoLang) {
  const product = findProduct(reservation.productId) ?? DEMO_PRODUCTS[0];
  return {
    reservationId: reservation.reservationId,
    status: reservation.status,
    productId: product.id,
    productName: productName(product, lang),
    productDescription: productDescription(product, lang),
    totalPrice: reservation.totalPrice,
    visitDate: reservation.visitDate,
    visitStartTime: reservation.visitStartTime,
    visitEndTime: reservation.visitEndTime,
    attractions: [product.location],
    expiresAt: reservation.expiresAt,
    confirmedAt: reservation.confirmedAt,
    canceledAt: reservation.canceledAt,
    cancelReason: reservation.cancelReason,
  };
}

const isFuture = (date: string): boolean => date >= demoDate(0);

const FREE_CANCEL_DAYS_MEMBER = 1;
const FREE_CANCEL_DAYS_NORMAL = 3;
const SHORT_NOTICE_CANCEL_HOURS = 24;

const pad2 = (value: number): string => String(value).padStart(2, "0");

const toLocalDateTime = (date: Date): string =>
  `${date.getFullYear()}-${pad2(date.getMonth() + 1)}-${pad2(date.getDate())}T${pad2(date.getHours())}:${pad2(date.getMinutes())}:${pad2(date.getSeconds())}`;

const isPaymentOwnerMember = (userId: number): boolean => {
  const owner = Object.values(DEMO_ACCOUNTS).find((account) => account.id === userId);
  return owner ? demoIsMember(owner) : false;
};

function freeCancelDeadline(
  payment: StoredPayment,
  visitDate: string,
  visitStartTime: string,
): string {
  const visitAt = new Date(`${visitDate}T${visitStartTime}`);
  const regular = new Date(visitAt);
  regular.setDate(
    regular.getDate() -
      (isPaymentOwnerMember(payment.userId) ? FREE_CANCEL_DAYS_MEMBER : FREE_CANCEL_DAYS_NORMAL),
  );
  const paidAt = payment.approvedAt ? new Date(payment.approvedAt) : null;
  if (!paidAt || paidAt.getTime() <= regular.getTime()) return toLocalDateTime(regular);
  const shortNotice = new Date(paidAt);
  shortNotice.setHours(shortNotice.getHours() + SHORT_NOTICE_CANCEL_HOURS);
  return toLocalDateTime(shortNotice < visitAt ? shortNotice : visitAt);
}

const isNotPast = (deadline: string): boolean =>
  new Date(deadline).getTime() >= Date.now();

function paymentSummary(payment: StoredPayment, lang: DemoLang) {
  const reservation = readReservations().find(
    (item) => item.reservationId === payment.reservationId,
  );
  const product = findProduct(payment.productId) ?? DEMO_PRODUCTS[0];
  const visitDate = reservation?.visitDate ?? demoDate(0);
  const visitStartTime = reservation?.visitStartTime ?? "10:00:00";
  const cancelDeadlineAt =
    payment.status === "SUCCEEDED"
      ? freeCancelDeadline(payment, visitDate, visitStartTime)
      : null;
  return {
    paymentId: payment.paymentId,
    reservationId: payment.reservationId,
    productId: product.id,
    productName: productName(product, lang),
    provider: "TOSS",
    paymentReference: payment.paymentReference,
    amount: payment.amount,
    cancelAmount: payment.cancelAmount,
    status: payment.status,
    failureReason: payment.failureReason,
    approvedAt: payment.approvedAt,
    failedAt: payment.failedAt,
    canceledAt: payment.canceledAt,
    visitDate,
    visitStartTime,
    visitEndTime: reservation?.visitEndTime ?? "11:00:00",
    canCancel:
      cancelDeadlineAt !== null &&
      reservation?.status !== "CANCELED" &&
      isNotPast(cancelDeadlineAt),
    cancelDeadlineAt,
    receiptAvailable:
      payment.status === "SUCCEEDED" ||
      payment.status === "REFUNDED" ||
      payment.status === "CANCELED",
  };
}

function paymentResponse(payment: StoredPayment) {
  return {
    paymentId: payment.paymentId,
    reservationId: payment.reservationId,
    provider: "TOSS",
    paymentReference: payment.paymentReference,
    amount: payment.amount,
    status: payment.status,
    approvedAt: payment.approvedAt,
    failedAt: payment.failedAt,
    expiredAt: null,
    failureReason: payment.failureReason,
    paymentNo: `IG-PAY-${payment.paymentId}`,
    orderId: payment.orderId,
    paymentKey: payment.approvedAt ? `tpk_ig_${payment.paymentId}` : null,
    externalStatus: payment.status === "SUCCEEDED" ? "DONE" : null,
    failCode: null,
    cancelAmount: payment.cancelAmount,
  };
}

const userReservations = (userId: number): StoredReservation[] =>
  readReservations()
    .filter((item) => item.userId === userId)
    .sort((a, b) => b.visitDate.localeCompare(a.visitDate));

export function demoReviewReservationProblem(
  userId: number,
  productId: number,
  reservationId: number,
): {
  readonly status: number;
  readonly errorCode: string;
  readonly message: string;
} | null {
  const found = userReservations(userId).find(
    (item) => item.reservationId === reservationId,
  );
  if (!found)
    return {
      status: 404,
      errorCode: "NOT_FOUND",
      message: `예약을 찾을 수 없습니다: ${reservationId}`,
    };
  if (found.productId !== productId)
    return {
      status: 400,
      errorCode: "PRODUCT_REVIEW_RESERVATION_MISMATCH",
      message: "예약이 해당 상품과 일치하지 않습니다.",
    };
  if (found.status !== "BOOKED" && found.status !== "COMPLETED")
    return {
      status: 400,
      errorCode: "PRODUCT_REVIEW_RESERVATION_NOT_BOOKED",
      message: "확정된 예약만 리뷰를 작성할 수 있습니다.",
    };
  if (isFuture(found.visitDate))
    return {
      status: 400,
      errorCode: "PRODUCT_REVIEW_BEFORE_VISIT",
      message: "방문일 이후에만 리뷰를 작성할 수 있습니다.",
    };
  return null;
}

const userPayments = (userId: number): StoredPayment[] =>
  readPayments()
    .filter((item) => item.userId === userId)
    .sort((a, b) => b.paymentId - a.paymentId);

function cancelReservationState(reservationId: number, reason: string): void {
  writeReservations(
    readReservations().map((item) =>
      item.reservationId === reservationId
        ? {
            ...item,
            status: "CANCELED",
            canceledAt: demoLocalDateTimeAfterMinutes(0),
            cancelReason: reason,
          }
        : item,
    ),
  );
}

function cancelMyPayment(request: DemoRequest): Response | Promise<Response> {
  return withAccount(request, (account) => {
    const paymentId = Number(request.params.paymentId);
    const payment = readPayments().find(
      (item) => item.paymentId === paymentId && item.userId === account.id,
    );
    if (!payment) return demoNotFound();
    if (payment.status !== "SUCCEEDED") {
      return demoError(
        409,
        "PAYMENT_NOT_CANCELABLE",
        "취소할 수 없는 결제 상태입니다.",
      );
    }
    if (!paymentSummary(payment, request.lang).canCancel) {
      return demoError(
        409,
        "RESERVATION_FREE_CANCEL_EXPIRED",
        "무료 취소 기한이 지나 취소할 수 없습니다.",
      );
    }
    const updated: StoredPayment = {
      ...payment,
      status: "REFUNDED",
      cancelAmount: payment.amount,
      canceledAt: demoLocalDateTimeAfterMinutes(0),
    };
    writePayments(
      readPayments().map((item) =>
        item.paymentId === paymentId ? updated : item,
      ),
    );
    cancelReservationState(payment.reservationId, "USER_REQUESTED");
    syncAdmin(payment.reservationId);
    return demoJson(paymentSummary(updated, request.lang));
  });
}

const isLivePending = (item: StoredReservation): boolean =>
  item.status === "PENDING" &&
  !!item.expiresAt &&
  new Date(item.expiresAt).getTime() > Date.now();

const pendingPaymentOf = (reservationId: number): StoredPayment | undefined =>
  readPayments().find(
    (item) => item.reservationId === reservationId && item.status === "PENDING",
  );

export function demoMyHeldSlotIds(userId: number, productId: number): Set<number> {
  return new Set(
    readReservations()
      .filter(
        (item) =>
          item.userId === userId &&
          item.productId === productId &&
          isLivePending(item) &&
          pendingPaymentOf(item.reservationId),
      )
      .map((item) => item.slotId),
  );
}

function expireReplacedHold(reservation: StoredReservation): void {
  cancelReservationState(reservation.reservationId, "PAYMENT_EXPIRED");
  writePayments(
    readPayments().map((item) =>
      item.reservationId === reservation.reservationId && item.status === "PENDING"
        ? { ...item, status: "EXPIRED" }
        : item,
    ),
  );
  markSlotBooked(reservation.slotId, false);
  syncAdmin(reservation.reservationId);
}

function createdBody(
  reservation: StoredReservation,
  payment: StoredPayment,
  previousTotalPrice: number | null,
  resumed: boolean,
) {
  return {
    id: reservation.reservationId,
    status: reservation.status,
    expiresAt: reservation.expiresAt,
    payment: paymentResponse(payment),
    resumed,
    previousTotalPrice,
  };
}

function createReservation(request: DemoRequest): Response | Promise<Response> {
  return withAccount(request, (account) => {
    const product = findProduct(productIdParam(request));
    if (!product) return demoNotFound();
    const saleClosed = demoSaleClosedResponse(product.id);
    if (saleClosed) return saleClosed;
    const body = readJsonBody<{
      reservationSlotId: number;
      totalPrice: number;
    }>(request);
    const slotId = Number(body.reservationSlotId ?? 0);
    const requestedPrice = Number(
      body.totalPrice ?? demoReservationStartPrice(product.id) ?? product.price,
    );
    if (requestedPrice !== demoPriceFor(account, product.id).price) {
      return demoError(400, "BAD_REQUEST", `상품 ${product.id}의 총금액이 일치하지 않습니다.`);
    }
    const mine = readReservations().filter(
      (item) =>
        item.userId === account.id &&
        item.productId === product.id &&
        isLivePending(item) &&
        pendingPaymentOf(item.reservationId),
    );
    const held = mine.find((item) => item.slotId === slotId);
    const heldPayment = held ? pendingPaymentOf(held.reservationId) : undefined;
    if (held && heldPayment && held.totalPrice === requestedPrice) {
      return demoJson(createdBody(held, heldPayment, null, true), 201);
    }
    for (const other of mine) expireReplacedHold(other);
    const reservationId = nextDemoId("member-reservation", 3100);
    const slotTime = findSlotTime(slotId, product.id) ?? {
      visitDate: demoDate(7),
      visitStartTime: timeOf(13),
      visitEndTime: timeOf(14),
    };
    const reservation: StoredReservation = {
      reservationId,
      userId: account.id,
      productId: product.id,
      slotId,
      status: "PENDING",
      totalPrice: requestedPrice,
      ...slotTime,
      expiresAt: held?.expiresAt ?? demoLocalDateTimeAfterMinutes(DEMO_HOLD_MINUTES),
      confirmedAt: null,
      canceledAt: null,
      cancelReason: null,
    };
    const payment: StoredPayment = {
      paymentId: nextDemoId("member-payment", 7100),
      reservationId,
      userId: account.id,
      productId: product.id,
      orderId: `IG-ORDER-${reservationId}`,
      paymentReference: `ig_pay_${reservationId}`,
      amount: reservation.totalPrice,
      cancelAmount: 0,
      status: "PENDING",
      failureReason: null,
      approvedAt: null,
      failedAt: null,
      canceledAt: null,
    };
    writeReservations([...readReservations(), reservation]);
    writePayments([...readPayments(), payment]);
    markSlotBooked(slotId, true);
    syncAdmin(reservationId);
    return demoJson(
      createdBody(reservation, payment, held ? held.totalPrice : null, Boolean(held)),
      201,
    );
  });
}

function cancelReservation(request: DemoRequest): Response | Promise<Response> {
  return withAccount(request, (account) => {
    const reservationId = Number(request.params.reservationId);
    const reservation = readReservations().find(
      (item) =>
        item.reservationId === reservationId && item.userId === account.id,
    );
    if (!reservation) return demoNotFound();
    cancelReservationState(reservationId, "USER_REQUESTED");
    writePayments(
      readPayments().map((item) =>
        item.reservationId === reservationId && item.status === "SUCCEEDED"
          ? { ...item, status: "REFUNDED", cancelAmount: item.amount }
          : item,
      ),
    );
    syncAdmin(reservationId);
    const updated = readReservations().find(
      (item) => item.reservationId === reservationId,
    );
    return demoJson(reservationSummary(updated ?? reservation, request.lang));
  });
}

function failForClosedSale(payment: StoredPayment): void {
  writePayments(
    readPayments().map((item) =>
      item.paymentId === payment.paymentId
        ? {
            ...item,
            status: "FAILED",
            failureReason: "판매 기간이 끝나 결제를 승인하지 않았습니다.",
            failedAt: demoLocalDateTimeAfterMinutes(0),
          }
        : item,
    ),
  );
  writeReservations(
    readReservations().map((item) =>
      item.reservationId === payment.reservationId
        ? { ...item, status: "CANCELED", expiresAt: null }
        : item,
    ),
  );
  syncAdmin(payment.reservationId);
}

function confirmTossPayment(
  request: DemoRequest,
): Response | Promise<Response> {
  return withAccount(request, (account) => {
    const body = readJsonBody<{ orderId: string; paymentKey: string }>(request);
    const payment = readPayments().find(
      (item) => item.orderId === body.orderId && item.userId === account.id,
    );
    if (!payment) {
      return demoError(
        404,
        "PAYMENT_NOT_FOUND",
        "주문번호를 찾을 수 없습니다.",
      );
    }
    const saleClosed = demoSaleClosedResponse(payment.productId);
    if (saleClosed) {
      failForClosedSale(payment);
      return saleClosed;
    }
    const approved: StoredPayment = {
      ...payment,
      status: "SUCCEEDED",
      approvedAt: demoLocalDateTimeAfterMinutes(0),
    };
    writePayments(
      readPayments().map((item) =>
        item.paymentId === payment.paymentId ? approved : item,
      ),
    );
    writeReservations(
      readReservations().map((item) =>
        item.reservationId === payment.reservationId
          ? {
              ...item,
              status: "BOOKED",
              expiresAt: null,
              confirmedAt: approved.approvedAt,
            }
          : item,
      ),
    );
    syncAdmin(payment.reservationId);
    return demoJson(paymentResponse(approved));
  });
}

const readWaitlist = (): StoredWaitlist[] => readDemoState(WAITLIST, () => []);

function waitlistEntry(entry: StoredWaitlist, lang: DemoLang) {
  const product = findProduct(entry.productId) ?? DEMO_PRODUCTS[0];
  const slotTime = findSlotTime(entry.reservationSlotId, product.id);
  return {
    id: entry.id,
    productId: product.id,
    productName: productName(product, lang),
    reservationSlotId: entry.reservationSlotId,
    reservationDate: slotTime?.visitDate ?? demoDate(entry.dayOffset),
    startTime: slotTime?.visitStartTime ?? "15:00:00",
    endTime: slotTime?.visitEndTime ?? "16:00:00",
  };
}

function joinWaitlist(request: DemoRequest): Response | Promise<Response> {
  return withAccount(request, (account) => {
    const slotId = Number(request.params.reservationSlotId);
    const existing = readWaitlist().find(
      (item) => item.userId === account.id && item.reservationSlotId === slotId,
    );
    if (existing) return demoJson(waitlistEntry(existing, request.lang));
    const entry: StoredWaitlist = {
      id: nextDemoId("member-waitlist", 40),
      userId: account.id,
      productId: productIdParam(request),
      reservationSlotId: slotId,
      dayOffset: 5,
    };
    writeDemoState(WAITLIST, [...readWaitlist(), entry]);
    return demoJson(waitlistEntry(entry, request.lang));
  });
}

function leaveWaitlist(request: DemoRequest): Response | Promise<Response> {
  return withAccount(request, (account) => {
    const slotId = Number(request.params.reservationSlotId);
    writeDemoState(
      WAITLIST,
      readWaitlist().filter(
        (item) =>
          !(item.userId === account.id && item.reservationSlotId === slotId),
      ),
    );
    return new Response(null, { status: 204 });
  });
}

const promoText = {
  before: {
    ko: "오늘의 추천 콘텐츠 ",
    en: "Today's pick from ",
    ja: "今日のおすすめ ",
    zh: "今日推荐 ",
  },
  after: {
    ko: " 아티클을 만나 보세요",
    en: " articles",
    ja: " の記事をチェック",
    zh: " 文章",
  },
  cta: { ko: "보러 가기", en: "Read now", ja: "見に行く", zh: "去看看" },
  secondaryBefore: {
    ko: "다가오는 예약이 ",
    en: "You have ",
    ja: "今後の予約が ",
    zh: "即将到来的预约有 ",
  },
  strong: {
    ko: "예정된 일정",
    en: "upcoming bookings",
    ja: "予定",
    zh: "预定行程",
  },
  secondaryAfter: {
    ko: "으로 잡혀 있어요",
    en: " coming up",
    ja: " あります",
    zh: "",
  },
  unit: { ko: "건", en: "", ja: "件", zh: "项" },
} as const;

function promoStrip(request: DemoRequest): Response | Promise<Response> {
  return withAccount(request, (account) => {
    const lang = request.lang;
    return demoJson({
      primary: {
        variant: "DEFAULT",
        textBeforeHighlight: promoText.before[lang],
        highlight: "IDOL GLOW",
        textAfterHighlight: promoText.after[lang],
        href: "/articles",
        ctaLabel: promoText.cta[lang],
      },
      secondary: {
        variant: "UPCOMING",
        textBeforeStrong: promoText.secondaryBefore[lang],
        strong: promoText.strong[lang],
        textAfterStrong: promoText.secondaryAfter[lang],
        metricValue: memberReservationCount(account.id),
        metricUnit: promoText.unit[lang],
        href: "/mypage#recent-bookings",
      },
    });
  });
}

const PAYMENT_STATUS_LABEL: Readonly<Record<PaymentStatus, string>> = {
  PENDING: "결제 대기",
  SUCCEEDED: "결제 완료",
  FAILED: "결제 실패",
  CANCELED: "결제 취소",
  EXPIRED: "기한 만료",
  REFUNDED: "환불 완료",
  PARTIAL_CANCELED: "부분 취소",
};

function exportMyPayments(request: DemoRequest): Response | Promise<Response> {
  return withAccount(request, (account) =>
    demoXlsx(
      [
        [
          "결제 ID",
          "예약 ID",
          "상품명",
          "결제 금액",
          "취소 금액",
          "상태",
          "승인 일시",
          "방문일",
        ],
        ...userPayments(account.id).map((item) => {
          const summary = paymentSummary(item, "ko");
          return [
            summary.paymentId,
            summary.reservationId,
            summary.productName,
            summary.amount,
            summary.cancelAmount,
            PAYMENT_STATUS_LABEL[summary.status],
            summary.approvedAt ?? "",
            summary.visitDate,
          ];
        }),
      ],
      "my-payments.xlsx",
      "payments",
    ),
  );
}

function listMyPayments(request: DemoRequest): Response | Promise<Response> {
  return withAccount(request, (account) =>
    demoJson(
      userPayments(account.id).map((item) =>
        paymentSummary(item, request.lang),
      ),
    ),
  );
}

function myPaymentDetail(request: DemoRequest): Response | Promise<Response> {
  return withAccount(request, (account) => {
    const found = userPayments(account.id).find(
      (item) => item.paymentId === Number(request.params.paymentId),
    );
    return found
      ? demoJson(paymentSummary(found, request.lang))
      : demoNotFound();
  });
}

function myPaymentReceipt(request: DemoRequest): Response | Promise<Response> {
  return withAccount(request, (account) => {
    const found = userPayments(account.id).find(
      (item) => item.paymentId === Number(request.params.paymentId),
    );
    return found
      ? demoPdf(
          `IdolGlow receipt #${found.paymentId} KRW ${found.amount}`,
          `my-payment-${found.paymentId}-receipt.pdf`,
        )
      : demoNotFound();
  });
}

const paymentPrefixRoutes = (prefix: string): DemoRoute[] => [
  { method: "GET", path: prefix, handle: listMyPayments },
  {
    method: "GET",
    path: `${prefix}/:paymentId/receipt.pdf`,
    handle: myPaymentReceipt,
  },
  { method: "GET", path: `${prefix}/:paymentId`, handle: myPaymentDetail },
  {
    method: "POST",
    path: `${prefix}/:paymentId/cancel`,
    handle: cancelMyPayment,
  },
];

const QUICK_CANCEL_MINUTES: Readonly<Record<DemoBookingChannel, number>> = {
  NORMAL: 0,
  QUICK_BOOK: 30,
  AUTO_PICK: 120,
};

const MINUTE_MS = 60 * 1000;
const DAY_MS = 24 * 60 * MINUTE_MS;

const localNow = (): string => {
  const now = new Date();
  const pad = (value: number) => String(value).padStart(2, "0");
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}T${pad(now.getHours())}:${pad(now.getMinutes())}:${pad(now.getSeconds())}`;
};

export type DemoQuickBooked = {
  readonly reservationId: number;
  readonly payment: ReturnType<typeof paymentResponse>;
};

export function demoQuickBook(
  userId: number,
  productId: number,
  slotId: number,
  amount: number,
  discount: number,
  channel: DemoBookingChannel,
): DemoQuickBooked | null {
  const slotTime = findSlotTime(slotId, productId);
  if (!slotTime) return null;
  const reservationId = nextDemoId("member-reservation", 3100);
  const now = localNow();
  const reservation: StoredReservation = {
    reservationId,
    userId,
    productId,
    slotId,
    status: "BOOKED",
    totalPrice: amount,
    ...slotTime,
    expiresAt: null,
    confirmedAt: now,
    canceledAt: null,
    cancelReason: null,
    bookingChannel: channel,
    membershipDiscount: discount,
  };
  const payment: StoredPayment = {
    paymentId: nextDemoId("member-payment", 7100),
    reservationId,
    userId,
    productId,
    orderId: `IG-ORDER-${reservationId}`,
    paymentReference: `ig_pay_${reservationId}`,
    amount,
    cancelAmount: 0,
    status: "SUCCEEDED",
    failureReason: null,
    approvedAt: now,
    failedAt: null,
    canceledAt: null,
  };
  writeReservations([...readReservations(), reservation]);
  writePayments([...readPayments(), payment]);
  markSlotBooked(slotId, true);
  syncAdmin(reservationId);
  return { reservationId, payment: paymentResponse(payment) };
}

export function demoQuickCancel(
  userId: number,
  reservationId: number,
): "ok" | "notFound" | "expired" {
  const reservation = readReservations().find(
    (item) => item.reservationId === reservationId,
  );
  if (!reservation || reservation.userId !== userId) return "notFound";
  const payment = readPayments().find(
    (item) => item.reservationId === reservationId,
  );
  const minutes = QUICK_CANCEL_MINUTES[reservation.bookingChannel ?? "NORMAL"];
  const approvedAt = payment?.approvedAt
    ? new Date(payment.approvedAt).getTime()
    : null;
  if (
    !payment ||
    payment.status !== "SUCCEEDED" ||
    approvedAt === null ||
    minutes === 0
  )
    return "expired";
  if (Date.now() > approvedAt + minutes * MINUTE_MS) return "expired";
  writePayments(
    readPayments().map((item) =>
      item.paymentId === payment.paymentId
        ? {
            ...item,
            status: "REFUNDED",
            cancelAmount: item.amount,
            canceledAt: localNow(),
          }
        : item,
    ),
  );
  cancelReservationState(reservationId, "USER_REQUESTED");
  syncAdmin(reservationId);
  return "ok";
}

export function demoAutoPickBookedInMonth(userId: number): number {
  const month = localNow().slice(0, 7);
  return readReservations().filter(
    (item) =>
      item.userId === userId &&
      item.bookingChannel === "AUTO_PICK" &&
      (item.status === "BOOKED" || item.status === "COMPLETED") &&
      item.confirmedAt?.startsWith(month),
  ).length;
}

export type DemoBookingStats = {
  readonly savedByDiscount: number;
  readonly earlyBookings: number;
  readonly freeCancels: number;
};

const visitTime = (reservation: StoredReservation): number =>
  new Date(`${reservation.visitDate}T${reservation.visitStartTime}`).getTime();

export function demoBookingStats(userId: number): DemoBookingStats {
  const payments = readPayments().filter((item) => item.userId === userId);
  const paidOf = (status: PaymentStatus) =>
    new Set(
      payments
        .filter((item) => item.status === status)
        .map((item) => item.reservationId),
    );
  const succeeded = paidOf("SUCCEEDED");
  const refunded = paidOf("REFUNDED");
  const mine = readReservations().filter((item) => item.userId === userId);
  const booked = mine.filter(
    (item) =>
      succeeded.has(item.reservationId) &&
      (item.status === "BOOKED" || item.status === "COMPLETED"),
  );
  const freeCancels = mine.filter((item) => {
    if (
      !refunded.has(item.reservationId) ||
      item.status !== "CANCELED" ||
      !item.canceledAt
    )
      return false;
    const canceled = new Date(item.canceledAt).getTime();
    return (
      canceled > visitTime(item) - 3 * DAY_MS &&
      canceled <= visitTime(item) - DAY_MS
    );
  }).length;
  return {
    savedByDiscount: booked.reduce(
      (sum, item) => sum + (item.membershipDiscount ?? 0),
      0,
    ),
    earlyBookings: booked.filter(
      (item) =>
        item.confirmedAt &&
        new Date(item.confirmedAt).getTime() < visitTime(item) - 7 * DAY_MS,
    ).length,
    freeCancels,
  };
}

export const bookingRoutes: readonly DemoRoute[] = [
  { method: "GET", path: "/my/payments/export.xlsx", handle: exportMyPayments },
  ...paymentPrefixRoutes("/my/payments"),
  ...paymentPrefixRoutes("/mypage/payments"),
  { method: "GET", path: "/mypage/promo", handle: promoStrip },
  {
    method: "GET",
    path: "/mypage/bookings",
    handle: (request) =>
      withAccount(request, (account) =>
        demoJson(
          userReservations(account.id).map((item) =>
            reservationSummary(item, request.lang),
          ),
        ),
      ),
  },
  {
    method: "GET",
    path: "/mypage/bookings/upcoming",
    handle: (request) =>
      withAccount(request, (account) =>
        demoJson(
          userReservations(account.id)
            .filter(
              (item) => isFuture(item.visitDate) && item.status !== "CANCELED",
            )
            .map((item) => reservationSummary(item, request.lang)),
        ),
      ),
  },
  {
    method: "GET",
    path: "/mypage/bookings/:reservationId",
    handle: (request) =>
      withAccount(request, (account) => {
        const found = userReservations(account.id).find(
          (item) => item.reservationId === Number(request.params.reservationId),
        );
        return found
          ? demoJson(reservationSummary(found, request.lang))
          : demoNotFound();
      }),
  },
  {
    method: "POST",
    path: "/products/:productId/reservations",
    handle: createReservation,
  },
  {
    method: "POST",
    path: "/products/:productId/reservations/:reservationId/cancel",
    handle: cancelReservation,
  },
  {
    method: "POST",
    path: "/products/:productId/reservation-slots/:reservationSlotId/waitlist",
    handle: joinWaitlist,
  },
  {
    method: "DELETE",
    path: "/products/:productId/reservation-slots/:reservationSlotId/waitlist",
    handle: leaveWaitlist,
  },
  {
    method: "GET",
    path: "/reservation-slot-waitlist",
    handle: (request) =>
      withAccount(request, (account) =>
        demoJson(
          readWaitlist()
            .filter((item) => item.userId === account.id)
            .map((item) => waitlistEntry(item, request.lang)),
        ),
      ),
  },
  {
    method: "POST",
    path: "/payments/toss/confirm",
    handle: confirmTossPayment,
  },
  {
    method: "GET",
    path: "/products/rankings/popular",
    handle: (request) => {
      const size = queryNumber(request, "size", 10);
      return demoJson(
        [...DEMO_PRODUCTS]
          .sort((a, b) => b.wishCount - a.wishCount)
          .slice(0, size)
          .map((product) => ({
            id: product.id,
            name: productName(product, request.lang),
            description: productDescription(product, request.lang),
            basePrice: product.price,
            optionsTotalPrice: 0,
            minPrice: product.price,
            totalPrice: product.price,
            tagNames: product.tags,
            wishCount: product.wishCount,
            averageRating: Number(product.rating.toFixed(2)),
            reviewCount: product.reviewCount,
            matchedTags: [],
            thumbnailUrl: product.imageUrl,
          })),
      );
    },
  },
];
