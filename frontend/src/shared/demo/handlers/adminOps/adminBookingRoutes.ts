import type {
  AdminMenuStats,
  AdminPaymentCharts,
  AdminPaymentDetail,
  AdminPaymentOverview,
  AdminPaymentRefundSummary,
  AdminReservationSummary,
  PaymentStatus,
  ReservationDashboardResponse,
} from "../../../data/adminBookingApi";
import {
  type DemoRequest,
  type DemoRoute,
  demoCsv,
  demoJson,
  demoNotFound,
  demoPdf,
  demoXlsx,
  queryNumber,
  readJsonBody,
} from "../../demoHttp";
import { nextDemoId } from "../../demoStore";
import { adminOnly, idParam } from "./adminOpsGuard";
import {
  type StoredPayment,
  memberNickname,
  optionStore,
  paymentLogs,
  paymentStore,
  productStore,
  refundStore,
  reservationStore,
  slotStore,
} from "./adminOpsData";
import {
  mirrorAdminPaymentRefund,
  mirrorAdminReservationCancel,
} from "./memberMirror";

const matchesFilters = (
  request: DemoRequest,
  item: { readonly visitDate: string; readonly productId: number },
): boolean => {
  const visitDate = request.query.get("visitDate");
  const productId = queryNumber(request, "productId", 0);
  if (visitDate && item.visitDate !== visitDate) return false;
  return !productId || item.productId === productId;
};

const filteredReservations = (
  request: DemoRequest,
): AdminReservationSummary[] => {
  const status = request.query.get("status");
  return reservationStore
    .read()
    .filter(
      (item) =>
        (!status || item.status === status) && matchesFilters(request, item),
    )
    .sort((left, right) => right.reservationId - left.reservationId);
};

const filteredPayments = (request: DemoRequest): StoredPayment[] => {
  const status = request.query.get("status");
  return paymentStore
    .read()
    .filter(
      (item) =>
        (!status || item.status === status) && matchesFilters(request, item),
    )
    .sort((left, right) => right.paymentId - left.paymentId);
};

const countBy = <T>(
  items: readonly T[],
  predicate: (item: T) => boolean,
): number => items.filter(predicate).length;

const paymentCount = (
  payments: readonly StoredPayment[],
  status: PaymentStatus,
): number => countBy(payments, (item) => item.status === status);

const dashboard = (request: DemoRequest): Response => {
  const reservations = reservationStore.read();
  const payments = paymentStore.read();
  const body: ReservationDashboardResponse = {
    pendingCount: countBy(
      reservations,
      (item) => item.status === "PENDING" || item.status === "PREBOOK",
    ),
    bookedCount: countBy(reservations, (item) => item.status === "BOOKED"),
    completedCount: countBy(
      reservations,
      (item) => item.status === "COMPLETED",
    ),
    canceledCount: countBy(reservations, (item) => item.status === "CANCELED"),
    paymentPendingCount: paymentCount(payments, "PENDING"),
    paymentSucceededCount: paymentCount(payments, "SUCCEEDED"),
    paymentFailedCount: paymentCount(payments, "FAILED"),
    paymentCanceledCount:
      paymentCount(payments, "CANCELED") + paymentCount(payments, "REFUNDED"),
    paymentExpiredCount: paymentCount(payments, "EXPIRED"),
    recentReservations: [...reservations]
      .sort((left, right) => right.reservationId - left.reservationId)
      .slice(0, queryNumber(request, "recentSize", 5)),
  };
  return demoJson(body);
};

const menuStats = (): Response => {
  const reservations = reservationStore.read();
  const payments = paymentStore.read();
  const body: AdminMenuStats = {
    productsCount: productStore.read().length,
    optionsCount: optionStore.read().length,
    slotsCount: slotStore.read().length,
    reservationsPendingCount: countBy(
      reservations,
      (item) => item.status === "PENDING" || item.status === "PREBOOK",
    ),
    reservationsBookedCount: countBy(
      reservations,
      (item) => item.status === "BOOKED",
    ),
    reservationsCompletedCount: countBy(
      reservations,
      (item) => item.status === "COMPLETED",
    ),
    reservationsCanceledCount: countBy(
      reservations,
      (item) => item.status === "CANCELED",
    ),
    paymentsPendingCount: paymentCount(payments, "PENDING"),
    paymentsSucceededCount: paymentCount(payments, "SUCCEEDED"),
    paymentsFailedCount: paymentCount(payments, "FAILED"),
    paymentsCanceledCount: paymentCount(payments, "CANCELED"),
    paymentsExpiredCount: paymentCount(payments, "EXPIRED"),
    paymentsRefundedCount: paymentCount(payments, "REFUNDED"),
    paymentsPartialCanceledCount: paymentCount(payments, "PARTIAL_CANCELED"),
  };
  return demoJson(body);
};

const findReservation = (
  request: DemoRequest,
): AdminReservationSummary | null => {
  const id = idParam(request, "reservationId");
  return (
    reservationStore.read().find((item) => item.reservationId === id) ?? null
  );
};

const saveReservation = (next: AdminReservationSummary): void => {
  reservationStore.write(
    reservationStore
      .read()
      .map((item) => (item.reservationId === next.reservationId ? next : item)),
  );
};

const cancelReservation = (request: DemoRequest): Response => {
  const reservation = findReservation(request);
  if (!reservation) return demoNotFound();
  const next: AdminReservationSummary = {
    ...reservation,
    status: "CANCELED",
    canceledAt: new Date().toISOString(),
    cancelReason: "관리자 취소",
  };
  saveReservation(next);
  mirrorAdminReservationCancel(
    next.reservationId,
    next.canceledAt ?? new Date().toISOString(),
    "관리자 취소",
  );
  return demoJson(next);
};

const updateMemo = (request: DemoRequest): Response => {
  const reservation = findReservation(request);
  if (!reservation) return demoNotFound();
  const markdown = readJsonBody<{ markdown: string }>(request).markdown ?? "";
  const next: AdminReservationSummary = {
    ...reservation,
    adminMemo: markdown.trim() ? markdown : null,
  };
  saveReservation(next);
  return demoJson(next);
};

const overview = (request: DemoRequest): Response => {
  const payments = filteredPayments(request);
  const gross = payments
    .filter((item) => item.approvedAt)
    .reduce((sum, item) => sum + item.amount, 0);
  const refunded = payments.reduce((sum, item) => sum + item.cancelAmount, 0);
  const body: AdminPaymentOverview = {
    totalCount: payments.length,
    pendingCount: paymentCount(payments, "PENDING"),
    succeededCount: paymentCount(payments, "SUCCEEDED"),
    failedCount: paymentCount(payments, "FAILED"),
    canceledCount: paymentCount(payments, "CANCELED"),
    expiredCount: paymentCount(payments, "EXPIRED"),
    refundedCount: paymentCount(payments, "REFUNDED"),
    partialCanceledCount: paymentCount(payments, "PARTIAL_CANCELED"),
    cancelableCount: paymentCount(payments, "SUCCEEDED"),
    processingCount:
      paymentCount(payments, "CONFIRMING") +
      paymentCount(payments, "REFUNDING"),
    processingStaleCount: 0,
    grossAmount: gross,
    refundedAmount: refunded,
    netAmount: gross - refunded,
  };
  return demoJson(body);
};

const monthKey = (offset: number): string => {
  const date = new Date();
  date.setDate(1);
  date.setMonth(date.getMonth() - offset);
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, "0")}`;
};

const charts = (request: DemoRequest): Response => {
  const payments = filteredPayments(request);
  const statuses = [...new Set(payments.map((item) => item.status))];
  const body: AdminPaymentCharts = {
    byStatus: statuses.map((status) => ({
      status,
      count: paymentCount(payments, status),
    })),
    byMonth: [5, 4, 3, 2, 1, 0].map((offset) => {
      const month = monthKey(offset);
      const inMonth = payments.filter((item) =>
        (item.approvedAt ?? item.failedAt ?? "").startsWith(month),
      );
      const base = 6 - offset;
      return {
        month,
        totalCount: inMonth.length + base * 3,
        succeededCount: paymentCount(inMonth, "SUCCEEDED") + base * 2,
        failedCount: paymentCount(inMonth, "FAILED") + (offset % 2),
        canceledCount:
          paymentCount(inMonth, "CANCELED") +
          paymentCount(inMonth, "REFUNDED") +
          (offset % 3 === 0 ? 1 : 0),
      };
    }),
  };
  return demoJson(body);
};

const refundsOf = (paymentId: number): AdminPaymentRefundSummary[] =>
  refundStore.read().filter((item) => item.paymentId === paymentId);

const toDetail = (payment: StoredPayment): AdminPaymentDetail => ({
  ...payment,
  paymentNo: `PAY-${String(payment.paymentId).padStart(8, "0")}`,
  orderId: `order-${String(payment.reservationId).padStart(8, "0")}`,
  paymentKey: payment.approvedAt
    ? `tgen_${String(payment.paymentId).padStart(10, "0")}`
    : null,
  orderName: payment.productName,
  currency: "KRW",
  gatewayMethod: "CARD",
  gatewayType: "NORMAL",
  externalStatus: payment.status === "SUCCEEDED" ? "DONE" : payment.status,
  failCode: payment.status === "FAILED" ? "EXCEED_MAX_CARD_LIMIT" : null,
  cardCompany: "궁금카드",
  cardNumber: "5365-****-****-1234",
  easyPayProvider: null,
  virtualAccountBank: null,
  virtualAccountNumber: null,
  virtualAccountDueDate: null,
  canCancel: payment.status === "SUCCEEDED",
  receiptAvailable: Boolean(payment.approvedAt),
  refunds: refundsOf(payment.paymentId),
  logs: paymentLogs(payment),
});

const findPayment = (request: DemoRequest): StoredPayment | null => {
  const id = idParam(request, "paymentId");
  return paymentStore.read().find((item) => item.paymentId === id) ?? null;
};

const cancelPayment = (request: DemoRequest): Response => {
  const payment = findPayment(request);
  if (!payment) return demoNotFound();
  const reason =
    readJsonBody<{ reason: string }>(request).reason ?? "관리자 환불";
  const canceledAt = new Date().toISOString();
  const next: StoredPayment = {
    ...payment,
    status: "REFUNDED",
    cancelAmount: payment.amount,
    canceledAt,
  };
  paymentStore.write(
    paymentStore
      .read()
      .map((item) => (item.paymentId === payment.paymentId ? next : item)),
  );
  mirrorAdminPaymentRefund(payment.paymentId, payment.amount, canceledAt);
  refundStore.write([
    ...refundStore.read(),
    {
      refundId: nextDemoId("adminops-refund", 8500),
      paymentId: payment.paymentId,
      reservationId: payment.reservationId,
      cancelAmount: payment.amount,
      cancelReason: reason,
      status: "SUCCEEDED",
      requestedBy: request.account?.email ?? "admin",
      externalTransactionKey: `tx-${payment.paymentId}-${Date.now()}`,
      failCode: null,
      failMessage: null,
    },
  ]);
  const reservation = reservationStore
    .read()
    .find((item) => item.reservationId === payment.reservationId);
  if (reservation) {
    saveReservation({
      ...reservation,
      status: "CANCELED",
      canceledAt,
      cancelReason: reason,
      paymentStatus: "REFUNDED",
    });
  }
  return demoJson(toDetail(next));
};

const retryRefund = (request: DemoRequest): Response => {
  const payment = findPayment(request);
  if (!payment) return demoNotFound();
  const latest = refundsOf(payment.paymentId).pop();
  if (!latest) return demoNotFound();
  const next: AdminPaymentRefundSummary = {
    ...latest,
    status: "SUCCEEDED",
    failCode: null,
    failMessage: null,
  };
  refundStore.write(
    refundStore
      .read()
      .map((item) => (item.refundId === latest.refundId ? next : item)),
  );
  return demoJson(next);
};

const exportStamp = (): string => {
  const now = new Date();
  return `${now.getFullYear()}${String(now.getMonth() + 1).padStart(2, "0")}${String(now.getDate()).padStart(2, "0")}`;
};

const exportFilename = (request: DemoRequest): string => {
  const last = request.path.split("/").pop() ?? "export.csv";
  const extension = last.endsWith(".xlsx") ? "xlsx" : "csv";
  const base = last.replace(/\.(xlsx|csv)$/, "");
  const scope = request.path.includes("/admin/payments/") ? "payments" : base;
  return `${scope}-${exportStamp()}.${extension}`;
};

const reservationRows = (): (readonly unknown[])[] => [
  ["예약번호", "회원", "상품", "상태", "방문일", "시간", "금액"],
  ...reservationStore
    .read()
    .map((item) => [
      item.reservationId,
      memberNickname(item.userId),
      item.productName,
      item.status,
      item.visitDate,
      `${item.visitStartTime}-${item.visitEndTime}`,
      item.totalPrice,
    ]),
];

const paymentRows = (): (readonly unknown[])[] => [
  ["결제번호", "예약번호", "상품", "상태", "결제금액", "취소금액", "승인일시"],
  ...paymentStore
    .read()
    .map((item) => [
      item.paymentId,
      item.reservationId,
      item.productName,
      item.status,
      item.amount,
      item.cancelAmount,
      item.approvedAt ?? "",
    ]),
];

const productRows = (): (readonly unknown[])[] => [
  ["상품번호", "상품명", "기본가", "태그"],
  ...productStore
    .read()
    .map((item) => [
      item.id,
      item.name,
      item.basePrice,
      item.tagNames.join("|"),
    ]),
];

const optionRows = (): (readonly unknown[])[] => [
  ["옵션번호", "옵션명", "가격", "장소"],
  ...optionStore
    .read()
    .map((item) => [item.id, item.name, item.price, item.location]),
];

const slotRows = (request: DemoRequest): (readonly unknown[])[] => {
  const productId = queryNumber(request, "productId", 0);
  return [
    ["슬롯번호", "상품번호", "날짜", "시작", "종료", "예약됨"],
    ...slotStore
      .read()
      .filter((item) => !productId || item.productId === productId)
      .map((item) => [
        item.id,
        item.productId,
        item.reservationDate,
        item.startTime,
        item.endTime,
        item.booked ? "Y" : "N",
      ]),
  ];
};

const exportRoute = (
  path: string,
  rows: (request: DemoRequest) => (readonly unknown[])[],
): DemoRoute => ({
  method: "GET",
  path,
  handle: adminOnly((request) =>
    path.endsWith(".xlsx")
      ? demoXlsx(rows(request), exportFilename(request))
      : demoCsv(rows(request), exportFilename(request)),
  ),
});

export const adminBookingRoutes: readonly DemoRoute[] = [
  {
    method: "GET",
    path: "/admin/reservations/dashboard",
    handle: adminOnly(dashboard),
  },
  {
    method: "GET",
    path: "/admin/reservations",
    handle: adminOnly((request) =>
      demoJson(
        filteredReservations(request).slice(
          0,
          queryNumber(request, "size", 100),
        ),
      ),
    ),
  },
  {
    method: "POST",
    path: "/admin/reservations/:reservationId/cancel",
    handle: adminOnly(cancelReservation),
  },
  {
    method: "PATCH",
    path: "/admin/reservations/:reservationId/memo",
    handle: adminOnly(updateMemo),
  },
  {
    method: "GET",
    path: "/admin/operations/analytics/menu-stats",
    handle: adminOnly(menuStats),
  },
  {
    method: "GET",
    path: "/admin/payments/overview",
    handle: adminOnly(overview),
  },
  { method: "GET", path: "/admin/payments/charts", handle: adminOnly(charts) },
  exportRoute("/admin/payments/export.xlsx", paymentRows),
  {
    method: "GET",
    path: "/admin/payments",
    handle: adminOnly((request) =>
      demoJson(
        filteredPayments(request)
          .slice(0, queryNumber(request, "size", 100))
          .map(({ canceledAt: _canceledAt, ...summary }) => summary),
      ),
    ),
  },
  {
    method: "GET",
    path: "/admin/payments/:paymentId",
    handle: adminOnly((request) => {
      const payment = findPayment(request);
      return payment ? demoJson(toDetail(payment)) : demoNotFound();
    }),
  },
  {
    method: "POST",
    path: "/admin/payments/:paymentId/cancel",
    handle: adminOnly(cancelPayment),
  },
  {
    method: "GET",
    path: "/admin/payments/:paymentId/refunds",
    handle: adminOnly((request) =>
      demoJson(refundsOf(idParam(request, "paymentId"))),
    ),
  },
  {
    method: "POST",
    path: "/admin/payments/:paymentId/refunds/retry",
    handle: adminOnly(retryRefund),
  },
  {
    method: "GET",
    path: "/admin/payments/:paymentId/receipt.pdf",
    handle: adminOnly((request) =>
      demoPdf(
        `IdolGlow receipt #${request.params.paymentId}`,
        `receipt-${request.params.paymentId}.pdf`,
      ),
    ),
  },
  exportRoute("/admin/operations/export/reservations.xlsx", reservationRows),
  exportRoute("/admin/operations/export/products.xlsx", productRows),
  exportRoute("/admin/operations/export/options.xlsx", optionRows),
  exportRoute("/admin/operations/export/slots.xlsx", slotRows),
  exportRoute("/admin/operations/export/reservations.csv", reservationRows),
  exportRoute("/admin/operations/export/payments.csv", paymentRows),
  exportRoute("/admin/operations/export/payments.xlsx", paymentRows),
];
