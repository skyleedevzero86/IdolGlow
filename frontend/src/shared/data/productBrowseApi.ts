import type {
  ProductLocationSummary,
  ProductSaleStatus,
} from "./adminBookingApi";
import { apiRequest } from "./apiClient";
import type { ProductEventSale } from "./productEventSale";
import {
  type PersonalizedRecommendationItem,
  sanitizePersonalizedRecommendationList,
} from "./productRecommendationApi";
import type { WishCategoryGroupCode } from "./wishCategoryApi";

export type ProductBrowseSort =
  | "POPULARITY"
  | "RATING"
  | "REVIEW_COUNT"
  | "NEWEST";

export const PRODUCT_BROWSE_SORTS: readonly ProductBrowseSort[] = [
  "POPULARITY",
  "RATING",
  "REVIEW_COUNT",
  "NEWEST",
];

export const PRODUCT_BROWSE_PAGE_SIZE = 15;

export function parseBrowseSort(raw: string | null): ProductBrowseSort {
  return PRODUCT_BROWSE_SORTS.find((sort) => sort === raw) ?? "POPULARITY";
}

export type ProductBrowseItem = {
  readonly id: number;
  readonly name: string;
  readonly description: string;
  readonly minPrice: number;
  readonly totalPrice: number;
  readonly tagNames: readonly string[];
  readonly location: ProductLocationSummary | null;
  readonly wishCount: number;
  readonly averageRating: number;
  readonly reviewCount: number;
  readonly thumbnailUrl: string | null;
  readonly event: ProductEventSale | null;
  readonly saleStatus: ProductSaleStatus;
};

export type ProductBrowsePage = {
  readonly items: readonly ProductBrowseItem[];
  readonly nextCursor: number | null;
  readonly nextOffset: number | null;
  readonly totalCount: number;
};

export type ProductBrowseQuery = {
  readonly wishCategoryId: number | null;
  readonly wishGroup: WishCategoryGroupCode | null;
  readonly sort: ProductBrowseSort;
  readonly visitDate: string | null;
  readonly reservableOnly: boolean;
  readonly lastId: number | null;
  readonly offset: number;
};

export type ProductReview = {
  readonly reviewId: number;
  readonly productId: number;
  readonly userId: number;
  readonly rating: number;
  readonly content: string;
  readonly createdAt: string;
  readonly verifiedPurchase: boolean;
  readonly helpfulCount: number;
};

export function fetchProductBrowsePage(
  query: ProductBrowseQuery,
  signal?: AbortSignal,
): Promise<ProductBrowsePage> {
  return apiRequest<ProductBrowsePage>("/products", {
    signal,
    query: {
      size: PRODUCT_BROWSE_PAGE_SIZE,
      sort: query.sort,
      wishCategoryId: query.wishCategoryId,
      wishGroup: query.wishGroup,
      visitDate: query.visitDate,
      reservableOnly: query.reservableOnly ? "true" : null,
      lastId: query.sort === "NEWEST" ? query.lastId : null,
      offset: query.sort === "NEWEST" ? null : query.offset,
    },
  });
}

export function nextBrowseQuery(
  query: ProductBrowseQuery,
  page: ProductBrowsePage,
): ProductBrowseQuery | null {
  if (query.sort === "NEWEST") {
    return page.nextCursor === null
      ? null
      : { ...query, lastId: page.nextCursor };
  }
  return page.nextOffset === null
    ? null
    : { ...query, offset: page.nextOffset };
}

export async function fetchPopularProducts(
  size: number,
): Promise<readonly PersonalizedRecommendationItem[]> {
  const raw = await apiRequest<unknown>("/products/rankings/popular", {
    query: { size },
  });
  return sanitizePersonalizedRecommendationList(raw);
}

export async function fetchProductReviews(
  productId: number,
): Promise<readonly ProductReview[]> {
  const reviews = await apiRequest<readonly ProductReview[]>(
    `/products/${productId}/reviews`,
  );
  return [...reviews].sort((left, right) =>
    right.createdAt.localeCompare(left.createdAt),
  );
}
