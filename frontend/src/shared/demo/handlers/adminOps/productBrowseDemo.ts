import { DEMO_PRODUCTS } from "../../demoCatalog";
import type { DemoRequest } from "../../demoHttp";
import { type StoredProduct, slotStore } from "./adminOpsData";
import { demoSeoulToday } from "./productEventDemo";
import type { DemoWishFilter } from "./wishCategoryDemo";

export type DemoBrowseSort =
  | "NEWEST"
  | "POPULARITY"
  | "RATING"
  | "REVIEW_COUNT";

const SORTS: readonly DemoBrowseSort[] = [
  "NEWEST",
  "POPULARITY",
  "RATING",
  "REVIEW_COUNT",
];

export const DEMO_BROWSE_SORT_ERROR =
  "sort는 NEWEST, POPULARITY, RATING, REVIEW_COUNT, DISTANCE 중 하나여야 합니다.";

export type DemoAggregate = {
  readonly wishCount: number;
  readonly averageRating: number;
  readonly reviewCount: number;
};

export type DemoBrowseCriteria = {
  readonly tags: readonly string[];
  readonly keyword: string;
  readonly visitDate: string | null;
  readonly reservableOnly: boolean;
  readonly eventOnly: boolean;
  readonly anyTags: readonly string[] | null;
  readonly hot: boolean;
  readonly sort: DemoBrowseSort;
  readonly size: number;
  readonly offset: number;
  readonly lastId: number | null;
};

export type DemoBrowseResult = {
  readonly items: readonly StoredProduct[];
  readonly nextCursor: number | null;
  readonly nextOffset: number | null;
  readonly totalCount: number;
};

export function demoAggregate(productId: number): DemoAggregate {
  const seed = DEMO_PRODUCTS.find((item) => item.id === productId);
  return seed
    ? {
        wishCount: seed.wishCount,
        averageRating: seed.rating,
        reviewCount: seed.reviewCount,
      }
    : { wishCount: 0, averageRating: 0, reviewCount: 0 };
}

export function parseDemoBrowseSort(raw: string | null): DemoBrowseSort | null {
  if (!raw || !raw.trim()) return "NEWEST";
  const upper = raw.trim().toUpperCase();
  if (upper === "DISTANCE") return "NEWEST";
  return SORTS.find((sort) => sort === upper) ?? null;
}

export function readDemoBrowseCriteria(
  request: DemoRequest,
  requestedSort: DemoBrowseSort,
  wishFilter: DemoWishFilter,
): DemoBrowseCriteria {
  const sort = wishFilter.hot ? "POPULARITY" : requestedSort;
  const query = request.query;
  const tags = [query.get("tag"), ...query.getAll("tags")]
    .map((value) => value?.trim() ?? "")
    .filter((value) => value.length > 0);
  const size = Math.min(50, Math.max(1, Number(query.get("size") ?? 20) || 20));
  const lastIdRaw = Number(query.get("lastId"));
  return {
    tags: Array.from(new Set(tags)),
    keyword: (query.get("keyword") ?? "").trim().toLowerCase(),
    visitDate: query.get("visitDate")?.trim() || null,
    reservableOnly: query.get("reservableOnly") === "true",
    eventOnly: query.get("eventOnly") === "true" || wishFilter.eventOnly,
    anyTags: wishFilter.anyTags,
    hot: wishFilter.hot,
    sort,
    size,
    offset:
      sort === "NEWEST"
        ? 0
        : Math.min(500, Math.max(0, Number(query.get("offset") ?? 0) || 0)),
    lastId:
      sort === "NEWEST" && Number.isFinite(lastIdRaw) && lastIdRaw > 0
        ? lastIdRaw
        : null,
  };
}

const openSlotOn = (
  productId: number,
  matches: (date: string) => boolean,
): boolean => {
  const now = Date.now();
  return slotStore
    .read()
    .some(
      (slot) =>
        slot.productId === productId &&
        !slot.booked &&
        matches(slot.reservationDate) &&
        (!slot.holdExpiresAt || new Date(slot.holdExpiresAt).getTime() < now),
    );
};

export function demoEventActive(
  product: StoredProduct,
  today: string,
): boolean {
  const event = product.event;
  return !!event && event.startsOn <= today && event.endsOn >= today;
}

function matchesCriteria(
  product: StoredProduct,
  criteria: DemoBrowseCriteria,
  today: string,
): boolean {
  if (!criteria.tags.every((tag) => product.tagNames.includes(tag)))
    return false;
  if (criteria.keyword) {
    const text =
      `${product.name} ${product.description} ${product.tagNames.join(" ")}`.toLowerCase();
    if (!text.includes(criteria.keyword)) return false;
  }
  if (
    criteria.visitDate &&
    !openSlotOn(product.id, (date) => date === criteria.visitDate)
  )
    return false;
  if (
    criteria.reservableOnly &&
    !criteria.visitDate &&
    !openSlotOn(product.id, (date) => date >= today)
  )
    return false;
  if (criteria.eventOnly && !demoEventActive(product, today)) return false;
  const anyTags = criteria.anyTags;
  if (anyTags && !anyTags.some((tag) => product.tagNames.includes(tag)))
    return false;
  if (criteria.hot && demoAggregate(product.id).wishCount === 0) return false;
  return true;
}

function compareBy(sort: DemoBrowseSort) {
  const keys: Record<
    Exclude<DemoBrowseSort, "NEWEST">,
    readonly (keyof DemoAggregate)[]
  > = {
    POPULARITY: ["wishCount", "averageRating", "reviewCount"],
    RATING: ["averageRating", "reviewCount", "wishCount"],
    REVIEW_COUNT: ["reviewCount", "averageRating", "wishCount"],
  };
  return (left: StoredProduct, right: StoredProduct): number => {
    if (sort !== "NEWEST") {
      const a = demoAggregate(left.id);
      const b = demoAggregate(right.id);
      for (const key of keys[sort]) {
        if (a[key] !== b[key]) return b[key] - a[key];
      }
    }
    return right.id - left.id;
  };
}

export function browseDemoProducts(
  products: readonly StoredProduct[],
  criteria: DemoBrowseCriteria,
): DemoBrowseResult {
  const today = demoSeoulToday();
  const matched = products
    .filter((product) => matchesCriteria(product, criteria, today))
    .sort(compareBy(criteria.sort));
  const lastId = criteria.lastId;
  const afterCursor =
    lastId === null
      ? matched
      : matched.filter((product) => product.id < lastId);
  const page = afterCursor.slice(
    criteria.offset,
    criteria.offset + criteria.size,
  );
  const full = page.length === criteria.size;
  return {
    items: page,
    nextCursor:
      full && criteria.sort === "NEWEST"
        ? (page[page.length - 1]?.id ?? null)
        : null,
    nextOffset:
      full && criteria.sort !== "NEWEST"
        ? criteria.offset + criteria.size
        : null,
    totalCount: matched.length,
  };
}
