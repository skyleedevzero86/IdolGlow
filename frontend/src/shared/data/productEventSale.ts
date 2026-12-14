export type ProductEventPriceType = 'DISCOUNT_RATE' | 'FIXED_BASE_PRICE';

export type ProductEventStatus = 'NONE' | 'SCHEDULED' | 'ACTIVE' | 'ENDED';

export interface ProductEventSale {
  readonly startsOn: string;
  readonly endsOn: string;
  readonly priceType: ProductEventPriceType;
  readonly discountRate: number | null;
  readonly eventBasePrice: number | null;
  readonly status: ProductEventStatus;
  readonly eventMinPrice: number | null;
  readonly eventTotalPrice: number | null;
}

export interface ProductEventSaleInput {
  readonly startsOn: string;
  readonly endsOn: string;
  readonly priceType: ProductEventPriceType;
  readonly discountRate: number | null;
  readonly eventBasePrice: number | null;
}

export const MIN_EVENT_DISCOUNT_RATE = 1;
export const MAX_EVENT_DISCOUNT_RATE = 99;

const toNumberOrNull = (value: unknown): number | null => {
  if (value === null || value === undefined || value === '') return null;
  const parsed = typeof value === 'number' ? value : Number(value);
  return Number.isFinite(parsed) ? parsed : null;
};

export function normalizeProductEventSale(raw: ProductEventSale | null | undefined): ProductEventSale | null {
  if (!raw) return null;
  return {
    ...raw,
    discountRate: toNumberOrNull(raw.discountRate),
    eventBasePrice: toNumberOrNull(raw.eventBasePrice),
    eventMinPrice: toNumberOrNull(raw.eventMinPrice),
    eventTotalPrice: toNumberOrNull(raw.eventTotalPrice),
  };
}

export function isActiveEvent(event: ProductEventSale | null | undefined): event is ProductEventSale {
  return event?.status === 'ACTIVE';
}

export function toProductEventSalePayload(input: ProductEventSaleInput | null | undefined) {
  if (!input) return null;
  return {
    startsOn: input.startsOn,
    endsOn: input.endsOn,
    priceType: input.priceType,
    discountRate: input.priceType === 'DISCOUNT_RATE' ? input.discountRate : null,
    eventBasePrice: input.priceType === 'FIXED_BASE_PRICE' ? input.eventBasePrice : null,
  };
}
