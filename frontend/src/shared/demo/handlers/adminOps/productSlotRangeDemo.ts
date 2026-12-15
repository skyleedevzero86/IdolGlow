import type { AdminSlotSummary } from "../../../data/adminBookingApi";
import { nextDemoId } from "../../demoStore";
import { slotFor, slotStore } from "./adminOpsData";

type SlotRangeInput = {
  readonly slotStartDate?: string | null;
  readonly slotEndDate?: string | null;
  readonly slotStartTime?: string | null;
  readonly slotEndTime?: string | null;
};

type SlotRange = {
  readonly startDate: string;
  readonly endDate: string;
  readonly startTime: string;
  readonly endTime: string;
};

const hhmm = (value: string): string => value.slice(0, 5);

const pad2 = (value: number): string => String(value).padStart(2, "0");

const localDate = (date: Date): string =>
  `${date.getFullYear()}-${pad2(date.getMonth() + 1)}-${pad2(date.getDate())}`;

function requestedRange(input: SlotRangeInput): SlotRange | null {
  if (!input.slotStartDate || !input.slotEndDate) return null;
  return {
    startDate: input.slotStartDate,
    endDate: input.slotEndDate,
    startTime: hhmm(input.slotStartTime ?? "09:00"),
    endTime: hhmm(input.slotEndTime ?? "16:00"),
  };
}

export function demoSlotRangeError(input: SlotRangeInput): string | null {
  const range = requestedRange(input);
  if (!range) return null;
  if (range.endDate < range.startDate) return "종료일은 시작일보다 빠를 수 없습니다.";
  if (range.startTime >= range.endTime) return "예약 시작 시간은 종료 시간보다 빨라야 합니다.";
  return null;
}

function covering(slots: readonly AdminSlotSummary[]): SlotRange | null {
  if (slots.length === 0) return null;
  const dates = slots.map((slot) => slot.reservationDate).sort();
  const starts = slots.map((slot) => hhmm(slot.startTime)).sort();
  const ends = slots.map((slot) => hhmm(slot.endTime)).sort();
  return {
    startDate: dates[0],
    endDate: dates[dates.length - 1],
    startTime: starts[0],
    endTime: ends[ends.length - 1],
  };
}

const sameRange = (left: SlotRange | null, right: SlotRange): boolean =>
  left !== null &&
  left.startDate === right.startDate &&
  left.endDate === right.endDate &&
  left.startTime === right.startTime &&
  left.endTime === right.endTime;

const inside = (slot: AdminSlotSummary, range: SlotRange): boolean =>
  slot.reservationDate >= range.startDate &&
  slot.reservationDate <= range.endDate &&
  hhmm(slot.startTime) >= range.startTime &&
  hhmm(slot.endTime) <= range.endTime;

const occupied = (slot: AdminSlotSummary, now: number): boolean =>
  slot.booked ||
  (slot.holdReservationId !== null &&
    slot.holdExpiresAt !== null &&
    new Date(slot.holdExpiresAt).getTime() > now);

function missingSlots(
  productId: number,
  range: SlotRange,
  existing: readonly AdminSlotSummary[],
  now: number,
): AdminSlotSummary[] {
  const keys = new Set(existing.map((slot) => `${slot.reservationDate} ${hhmm(slot.startTime)}`));
  const startHour = Number(range.startTime.slice(0, 2));
  const endHour = Number(range.endTime.slice(0, 2));
  const created: AdminSlotSummary[] = [];
  const cursor = new Date(`${range.startDate}T00:00:00`);
  const last = new Date(`${range.endDate}T00:00:00`);
  while (cursor <= last) {
    const date = localDate(cursor);
    for (let hour = startHour; hour < endHour; hour += 1) {
      const startsAt = new Date(`${date}T${pad2(hour)}:00:00`).getTime();
      if (!keys.has(`${date} ${pad2(hour)}:00`) && startsAt > now) {
        created.push(slotFor(nextDemoId("adminops-slot", 9000), productId, date, hour, false));
      }
    }
    cursor.setDate(cursor.getDate() + 1);
  }
  return created;
}

export function realignDemoSlots(productId: number, input: SlotRangeInput): void {
  const range = requestedRange(input);
  if (!range) return;
  const all = slotStore.read();
  const mine = all.filter((slot) => slot.productId === productId);
  if (sameRange(covering(mine), range)) return;
  const now = Date.now();
  const removed = new Set(
    mine.filter((slot) => !inside(slot, range) && !occupied(slot, now)).map((slot) => slot.id),
  );
  const kept = all.filter((slot) => !removed.has(slot.id));
  const created = missingSlots(
    productId,
    range,
    kept.filter((slot) => slot.productId === productId),
    now,
  );
  slotStore.write([...kept, ...created]);
}
