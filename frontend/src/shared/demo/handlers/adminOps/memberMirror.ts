import { readDemoState, writeDemoState } from "../../demoStore";

type MemberRecord = {
  readonly reservationId: number;
  readonly paymentId?: number;
  readonly status: string;
};

const MEMBER_RESERVATIONS = "member-reservations";
const MEMBER_PAYMENTS = "member-payments";

const patchMemberRecords = (
  key: string,
  matches: (item: MemberRecord) => boolean,
  patch: Readonly<Record<string, string | number | null>>,
): void => {
  const items = readDemoState<MemberRecord[] | null>(key, () => null);
  if (!items) return;
  writeDemoState<MemberRecord[]>(
    key,
    items.map((item) => (matches(item) ? { ...item, ...patch } : item)),
  );
};

export function mirrorAdminReservationCancel(
  reservationId: number,
  canceledAt: string,
  cancelReason: string,
): void {
  patchMemberRecords(
    MEMBER_RESERVATIONS,
    (item) => item.reservationId === reservationId,
    { status: "CANCELED", canceledAt, cancelReason },
  );
}

export function mirrorAdminPaymentRefund(
  paymentId: number,
  amount: number,
  canceledAt: string,
): void {
  patchMemberRecords(MEMBER_PAYMENTS, (item) => item.paymentId === paymentId, {
    status: "REFUNDED",
    cancelAmount: amount,
    canceledAt,
  });
}
