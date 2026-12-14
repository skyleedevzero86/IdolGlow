import { apiRequest } from "./apiClient";

export type CheckoutPayment = {
  readonly paymentId: number;
  readonly reservationId: number;
  readonly provider: "MOCK" | "TOSS";
  readonly orderId: string;
  readonly amount: number;
  readonly status: string;
};

export type CreatedReservation = {
  readonly id: number;
  readonly status: string;
  readonly expiresAt: string | null;
  readonly payment: CheckoutPayment;
  readonly resumed?: boolean;
  readonly previousTotalPrice?: number | null;
};

export type ReservationRequest = {
  readonly reservationSlotId: number;
  readonly totalPrice: number;
};

export type TossConfirmRequest = {
  readonly paymentKey: string;
  readonly orderId: string;
  readonly amount: number;
};

export function createReservation(
  accessToken: string,
  productId: number,
  request: ReservationRequest,
): Promise<CreatedReservation> {
  return apiRequest<CreatedReservation>(`/products/${productId}/reservations`, {
    method: "POST",
    accessToken,
    json: request,
  });
}

export function confirmTossPayment(
  accessToken: string,
  request: TossConfirmRequest,
): Promise<CheckoutPayment> {
  return apiRequest<CheckoutPayment>("/payments/toss/confirm", {
    method: "POST",
    accessToken,
    json: request,
    headers: { "Idempotency-Key": `confirm-${request.orderId}` },
  });
}
