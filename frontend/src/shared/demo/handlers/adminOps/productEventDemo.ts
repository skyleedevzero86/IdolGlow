import {
  MAX_EVENT_DISCOUNT_RATE,
  MIN_EVENT_DISCOUNT_RATE,
  type ProductEventSale,
  type ProductEventSaleInput,
  type ProductEventStatus,
} from "../../../data/productEventSale";
import { demoDate } from "../../demoClock";

export type DemoEventPrices = {
  readonly basePrice: number;
  readonly minPrice: number;
  readonly totalPrice: number;
};

const SEOUL_DATE = new Intl.DateTimeFormat("en-CA", {
  timeZone: "Asia/Seoul",
  year: "numeric",
  month: "2-digit",
  day: "2-digit",
});

export function demoSeoulToday(): string {
  return SEOUL_DATE.format(new Date());
}

export function seedDemoEvent(index: number, basePrice: number): ProductEventSaleInput | null {
  const fixedPrice = Math.max(0, Math.floor((basePrice * 0.6) / 1000) * 1000);
  const seeds: readonly (ProductEventSaleInput | null)[] = [
    { startsOn: demoDate(-1), endsOn: demoDate(6), priceType: "DISCOUNT_RATE", discountRate: 30, eventBasePrice: null },
    basePrice > 0
      ? { startsOn: demoDate(0), endsOn: demoDate(2), priceType: "FIXED_BASE_PRICE", discountRate: null, eventBasePrice: fixedPrice }
      : null,
    { startsOn: demoDate(3), endsOn: demoDate(10), priceType: "DISCOUNT_RATE", discountRate: 20, eventBasePrice: null },
    { startsOn: demoDate(-10), endsOn: demoDate(-1), priceType: "DISCOUNT_RATE", discountRate: 50, eventBasePrice: null },
    { startsOn: demoDate(-2), endsOn: demoDate(13), priceType: "DISCOUNT_RATE", discountRate: 15, eventBasePrice: null },
    { startsOn: demoDate(1), endsOn: demoDate(8), priceType: "DISCOUNT_RATE", discountRate: 25, eventBasePrice: null },
    { startsOn: demoDate(4), endsOn: demoDate(11), priceType: "DISCOUNT_RATE", discountRate: 20, eventBasePrice: null },
    { startsOn: demoDate(6), endsOn: demoDate(14), priceType: "DISCOUNT_RATE", discountRate: 30, eventBasePrice: null },
  ];
  return seeds[index] ?? null;
}

const EVENT_DAY_RATES: readonly number[] = [10, 15, 20, 25, 30, 35, 40];

export function seedEventDayEvent(index: number, basePrice: number): ProductEventSaleInput {
  const startsOn = demoDate(-1 - (index % 3));
  const endsOn = demoDate(1 + ((index * 2) % 13));
  if (index % 5 === 4) {
    const fixed = Math.floor((basePrice * 0.65) / 1000) * 1000;
    return { startsOn, endsOn, priceType: "FIXED_BASE_PRICE", discountRate: null, eventBasePrice: fixed };
  }
  return {
    startsOn,
    endsOn,
    priceType: "DISCOUNT_RATE",
    discountRate: EVENT_DAY_RATES[index % EVENT_DAY_RATES.length],
    eventBasePrice: null,
  };
}

export function demoEventStatus(event: ProductEventSaleInput | null | undefined, today: string): ProductEventStatus {
  if (!event) return "NONE";
  if (today < event.startsOn) return "SCHEDULED";
  if (today > event.endsOn) return "ENDED";
  return "ACTIVE";
}

function applyEvent(event: ProductEventSaleInput, price: number, basePrice: number): number {
  if (event.priceType === "DISCOUNT_RATE") {
    return Math.floor((price * (100 - (event.discountRate ?? 0))) / 100);
  }
  return (event.eventBasePrice ?? 0) + (price - basePrice);
}

export function demoEventResponse(
  event: ProductEventSaleInput | null | undefined,
  prices: DemoEventPrices,
): ProductEventSale | null {
  if (!event) return null;
  const status = demoEventStatus(event, demoSeoulToday());
  const active = status === "ACTIVE";
  return {
    ...event,
    status,
    eventMinPrice: active ? applyEvent(event, prices.minPrice, prices.basePrice) : null,
    eventTotalPrice: active ? applyEvent(event, prices.totalPrice, prices.basePrice) : null,
  };
}

export function demoEventStartPrice(
  event: ProductEventSaleInput | null | undefined,
  prices: DemoEventPrices,
): number {
  return demoEventResponse(event, prices)?.eventTotalPrice ?? prices.totalPrice;
}

function rateMessage(event: ProductEventSaleInput): string | null {
  if (event.eventBasePrice !== null && event.eventBasePrice !== undefined) {
    return "이벤트 가격 방식에 맞는 값 하나만 입력해야 합니다.";
  }
  const rate = event.discountRate;
  const valid =
    rate !== null && Number.isInteger(rate) && rate >= MIN_EVENT_DISCOUNT_RATE && rate <= MAX_EVENT_DISCOUNT_RATE;
  return valid ? null : "할인율은 1 이상 99 이하의 정수여야 합니다.";
}

function fixedMessage(event: ProductEventSaleInput, basePrice: number): string | null {
  if (event.discountRate !== null && event.discountRate !== undefined) {
    return "이벤트 가격 방식에 맞는 값 하나만 입력해야 합니다.";
  }
  if (basePrice <= 0) return "상품 기본가가 0원이면 이벤트 기본가 방식을 쓸 수 없습니다.";
  const value = event.eventBasePrice;
  if (value === null || value < 0 || value >= basePrice) {
    return "이벤트 기본가는 0원 이상이고 상품 기본가보다 작아야 합니다.";
  }
  return Number.isInteger(value) ? null : "이벤트 기본가는 원 단위 정수여야 합니다.";
}

export function demoEventError(event: ProductEventSaleInput | null | undefined, basePrice: number): string | null {
  if (!event) return null;
  if (!event.startsOn || !event.endsOn || !event.priceType) {
    return "이벤트를 켜면 시작일, 종료일, 가격 방식을 모두 입력해야 합니다.";
  }
  if (event.endsOn < event.startsOn) return "이벤트 종료일은 시작일과 같거나 뒤여야 합니다.";
  return event.priceType === "DISCOUNT_RATE" ? rateMessage(event) : fixedMessage(event, basePrice);
}
