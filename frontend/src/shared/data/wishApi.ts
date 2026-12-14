import { apiRequest } from "./apiClient";

export type WishedProduct = {
  readonly id: number;
  readonly name: string;
  readonly minPrice: number;
  readonly tagNames: readonly string[];
  readonly thumbnailUrl: string | null;
};

export type WishToggleResult = {
  readonly id: number;
  readonly wished: boolean;
};

const WISH_PAGE_SIZE = 50;

export function fetchMyWishes(
  accessToken: string | null,
): Promise<readonly WishedProduct[]> {
  return apiRequest<readonly WishedProduct[]>("/wishes", {
    accessToken,
    query: { size: WISH_PAGE_SIZE },
  });
}

export function toggleWish(
  accessToken: string | null,
  productId: number,
): Promise<WishToggleResult> {
  return apiRequest<WishToggleResult>(`/wishes/${productId}`, {
    method: "POST",
    accessToken,
  });
}

export type WishKind = "PRODUCT" | "SLOT" | "EVENT_INFO" | "LUCKY_DRAW";

export type WishGalleryItem = {
  readonly kind: WishKind;
  readonly wishId: number;
  readonly wishedAt: string;
  readonly productId: number | null;
  readonly productName: string | null;
  readonly thumbnailUrl: string | null;
  readonly minPrice: number | null;
  readonly tagNames: readonly string[];
  readonly ended: boolean;
  readonly slotId: number | null;
  readonly reservationDate: string | null;
  readonly startTime: string | null;
  readonly endTime: string | null;
  readonly eventKey: string | null;
  readonly title: string | null;
  readonly startDate: string | null;
  readonly endDate: string | null;
  readonly luckyDrawId: number | null;
  readonly prizeName: string | null;
  readonly entryEndsAt: string | null;
};

export type WishGalleryPage = {
  readonly items: readonly WishGalleryItem[];
  readonly page: number;
  readonly size: number;
  readonly totalElements: number;
  readonly totalPages: number;
  readonly hasNext: boolean;
};

export type WishStatus = {
  readonly productWished: boolean;
  readonly wishedSlotIds: readonly number[];
  readonly productEnded: boolean;
};

export const WISH_GALLERY_SIZE = 12;

export function fetchWishGallery(
  accessToken: string | null,
  page: number,
): Promise<WishGalleryPage> {
  return apiRequest<WishGalleryPage>("/wishes/page", {
    accessToken,
    query: { page, size: WISH_GALLERY_SIZE },
  });
}

export function fetchWishStatus(
  accessToken: string | null,
  productId: number,
): Promise<WishStatus> {
  return apiRequest<WishStatus>(`/wishes/${productId}/status`, {
    accessToken,
  });
}

export function toggleSlotWish(
  accessToken: string | null,
  slotId: number,
): Promise<WishToggleResult> {
  return apiRequest<WishToggleResult>(`/wishes/slots/${slotId}`, {
    method: "POST",
    accessToken,
  });
}

export type EventInfoWishTarget = {
  readonly kind: "EVENT_INFO";
  readonly source: string;
  readonly contentId: string;
  readonly title: string;
  readonly imageUrl?: string | null;
  readonly startDate?: string | null;
  readonly endDate?: string | null;
};

export type WishTarget =
  | { readonly kind: "PRODUCT"; readonly productId: number }
  | EventInfoWishTarget
  | { readonly kind: "LUCKY_DRAW"; readonly luckyDrawId: number };

export type WishStatuses = {
  readonly wishedProductIds: readonly number[];
  readonly endedProductIds: readonly number[];
  readonly wishedEventKeys: readonly string[];
  readonly wishedLuckyDrawIds: readonly number[];
  readonly endedLuckyDrawIds: readonly number[];
};

export type WishStatusQuery = {
  readonly productIds?: readonly number[];
  readonly eventKeys?: readonly string[];
  readonly luckyDrawIds?: readonly number[];
};

export const WISH_STATUS_MAX_PER_KIND = 50;

export const EMPTY_WISH_STATUSES: WishStatuses = {
  wishedProductIds: [],
  endedProductIds: [],
  wishedEventKeys: [],
  wishedLuckyDrawIds: [],
  endedLuckyDrawIds: [],
};

export const WISH_ENDED_ERROR_CODES: readonly string[] = [
  "WISH_TARGET_ENDED",
  "WISH_PRODUCT_ENDED",
  "WISH_SLOT_ENDED",
];

export const eventWishKey = (source: string, contentId: string): string =>
  `${source}:${contentId}`;

const joinIds = (
  values: readonly (string | number)[] | undefined,
): string | undefined =>
  values && values.length > 0
    ? values.slice(0, WISH_STATUS_MAX_PER_KIND).join(",")
    : undefined;

export function fetchWishStatuses(
  accessToken: string | null,
  query: WishStatusQuery,
): Promise<WishStatuses> {
  return apiRequest<WishStatuses>("/wishes/status", {
    accessToken,
    query: {
      productIds: joinIds(query.productIds),
      eventKeys: joinIds(query.eventKeys),
      luckyDrawIds: joinIds(query.luckyDrawIds),
    },
  });
}

export function toggleEventInfoWish(
  accessToken: string | null,
  target: EventInfoWishTarget,
): Promise<WishToggleResult> {
  return apiRequest<WishToggleResult>(
    `/wishes/event-info/${encodeURIComponent(target.source)}/${encodeURIComponent(target.contentId)}`,
    {
      method: "POST",
      accessToken,
      json: {
        title: target.title,
        imageUrl: target.imageUrl ?? null,
        startDate: target.startDate ?? null,
        endDate: target.endDate ?? null,
      },
    },
  );
}

export function toggleLuckyDrawWish(
  accessToken: string | null,
  luckyDrawId: number,
): Promise<WishToggleResult> {
  return apiRequest<WishToggleResult>(`/wishes/lucky-draws/${luckyDrawId}`, {
    method: "POST",
    accessToken,
  });
}

export function toggleWishTarget(
  accessToken: string | null,
  target: WishTarget,
): Promise<WishToggleResult> {
  if (target.kind === "PRODUCT") return toggleWish(accessToken, target.productId);
  if (target.kind === "LUCKY_DRAW")
    return toggleLuckyDrawWish(accessToken, target.luckyDrawId);
  return toggleEventInfoWish(accessToken, target);
}
