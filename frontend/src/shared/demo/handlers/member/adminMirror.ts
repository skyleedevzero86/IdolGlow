import type {
  AdminReservationSummary,
  AdminSlotSummary,
  PaymentStatus,
  ReservationStatus,
} from "../../../data/adminBookingApi";
import type { AdminProductReviewSummary } from "../../../data/adminReviewApi";
import { DEMO_PRODUCTS } from "../../demoCatalog";
import {
  type StoredPayment as AdminStoredPayment,
  paymentStore,
  reservationStore,
  reviewStore,
  slotStore,
} from "../adminOps/adminOpsData";

export type MirrorReservation = {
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
};

export type MirrorPayment = {
  readonly paymentId: number;
  readonly reservationId: number;
  readonly userId: number;
  readonly productId: number;
  readonly paymentReference: string;
  readonly amount: number;
  readonly cancelAmount: number;
  readonly status: PaymentStatus;
  readonly failureReason: string | null;
  readonly approvedAt: string | null;
  readonly failedAt: string | null;
  readonly canceledAt: string | null;
};

export type SlotTime = {
  readonly visitDate: string;
  readonly visitStartTime: string;
  readonly visitEndTime: string;
};

const shortTime = (time: string): string => time.slice(0, 5);

const longTime = (time: string): string =>
  time.length === 5 ? `${time}:00` : time;

const productNameKo = (productId: number): string =>
  DEMO_PRODUCTS.find((item) => item.id === productId)?.name.ko ?? "";

export function findSlotTime(
  slotId: number,
  productId: number,
): SlotTime | null {
  const slot = slotStore
    .read()
    .find((item) => item.id === slotId && item.productId === productId);
  if (!slot) return null;
  return {
    visitDate: slot.reservationDate,
    visitStartTime: longTime(slot.startTime),
    visitEndTime: longTime(slot.endTime),
  };
}

export function markSlotBooked(slotId: number, booked: boolean): void {
  slotStore.write(
    slotStore
      .read()
      .map(
        (item): AdminSlotSummary =>
          item.id === slotId ? { ...item, booked } : item,
      ),
  );
}

const toAdminReservation = (
  reservation: MirrorReservation,
  payment: MirrorPayment | null,
  previous: AdminReservationSummary | undefined,
): AdminReservationSummary => ({
  reservationId: reservation.reservationId,
  userId: reservation.userId,
  productId: reservation.productId,
  productName: productNameKo(reservation.productId),
  status: reservation.status,
  totalPrice: reservation.totalPrice,
  visitDate: reservation.visitDate,
  visitStartTime: shortTime(reservation.visitStartTime),
  visitEndTime: shortTime(reservation.visitEndTime),
  expiresAt: reservation.expiresAt,
  confirmedAt: reservation.confirmedAt,
  canceledAt: reservation.canceledAt,
  cancelReason: reservation.cancelReason,
  paymentReference: payment?.paymentReference ?? null,
  paymentStatus: payment?.status ?? null,
  paymentFailureReason: payment?.failureReason ?? null,
  adminMemo: previous?.adminMemo ?? null,
});

const toAdminPayment = (
  payment: MirrorPayment,
  reservation: MirrorReservation,
): AdminStoredPayment => ({
  paymentId: payment.paymentId,
  reservationId: payment.reservationId,
  userId: payment.userId,
  productId: payment.productId,
  productName: productNameKo(payment.productId),
  provider: "TOSS",
  paymentReference: payment.paymentReference,
  amount: payment.amount,
  cancelAmount: payment.cancelAmount,
  status: payment.status,
  failureReason: payment.failureReason,
  approvedAt: payment.approvedAt,
  failedAt: payment.failedAt,
  expiredAt: null,
  visitDate: reservation.visitDate,
  visitStartTime: shortTime(reservation.visitStartTime),
  visitEndTime: shortTime(reservation.visitEndTime),
  canceledAt: payment.canceledAt,
});

function upsertReservation(
  reservation: MirrorReservation,
  payment: MirrorPayment | null,
): void {
  const current = reservationStore.read();
  const previous = current.find(
    (item) => item.reservationId === reservation.reservationId,
  );
  const next = toAdminReservation(reservation, payment, previous);
  reservationStore.write(
    previous
      ? current.map((item) =>
          item.reservationId === next.reservationId ? next : item,
        )
      : [next, ...current],
  );
}

function upsertPayment(
  payment: MirrorPayment,
  reservation: MirrorReservation,
): void {
  const current = paymentStore.read();
  const next = toAdminPayment(payment, reservation);
  const exists = current.some((item) => item.paymentId === next.paymentId);
  paymentStore.write(
    exists
      ? current.map((item) => (item.paymentId === next.paymentId ? next : item))
      : [next, ...current],
  );
}

export function mirrorToAdmin(
  reservation: MirrorReservation,
  payment: MirrorPayment | null,
): void {
  upsertReservation(reservation, payment);
  if (payment) upsertPayment(payment, reservation);
}

export type MirrorReview = Omit<
  AdminProductReviewSummary,
  "productName" | "hiddenReason"
>;

export function mirrorReview(review: MirrorReview): void {
  const current = reviewStore.read();
  const previous = current.find((item) => item.reviewId === review.reviewId);
  const next: AdminProductReviewSummary = {
    reviewId: review.reviewId,
    productId: review.productId,
    userId: review.userId,
    rating: review.rating,
    content: review.content,
    createdAt: review.createdAt,
    helpfulCount: review.helpfulCount,
    images: review.images,
    productName: productNameKo(review.productId),
    hidden: previous?.hidden ?? review.hidden,
    hiddenReason: previous?.hiddenReason ?? null,
  };
  reviewStore.write(
    previous
      ? current.map((item) => (item.reviewId === next.reviewId ? next : item))
      : [next, ...current],
  );
}

export function removeAdminReview(reviewId: number): void {
  reviewStore.write(
    reviewStore.read().filter((item) => item.reviewId !== reviewId),
  );
}

export function adminHiddenReviewIds(): ReadonlySet<number> {
  return new Set(
    reviewStore
      .read()
      .filter((item) => item.hidden)
      .map((item) => item.reviewId),
  );
}
