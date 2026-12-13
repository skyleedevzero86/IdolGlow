import { fetchAdminProducts } from "./adminBookingApi";
import { fetchFestivalEventsByDate } from "./festivalInfoApi";

export type MetroNearbyKind = "product" | "event";

export type MetroNearbyItem = {
  readonly id: string;
  readonly kind: MetroNearbyKind;
  readonly title: string;
  readonly imageUrl: string | null;
  readonly price: number | null;
  readonly startDate: string | null;
  readonly endDate: string | null;
  readonly latitude: number;
  readonly longitude: number;
  readonly path: string;
};

export type MetroNearbyHit = MetroNearbyItem & {
  readonly meters: number;
};

export type MetroPoint = {
  readonly latitude: number;
  readonly longitude: number;
};

export const METRO_NEARBY_RADIUS_METERS = 3000;
export const METRO_NEARBY_LIMIT = 6;

const EARTH_RADIUS_METERS = 6371000;
const EVENT_PAGE_SIZE = 30;
const EVENT_MAX_PAGES = 7;
const PRODUCT_LIMIT = 200;

const radians = (degrees: number): number => (degrees * Math.PI) / 180;

export function metersBetween(from: MetroPoint, to: MetroPoint): number {
  const latitudeGap = radians(to.latitude - from.latitude);
  const longitudeGap = radians(to.longitude - from.longitude);
  const half =
    Math.sin(latitudeGap / 2) ** 2 +
    Math.cos(radians(from.latitude)) * Math.cos(radians(to.latitude)) * Math.sin(longitudeGap / 2) ** 2;
  return Math.round(2 * EARTH_RADIUS_METERS * Math.asin(Math.sqrt(half)));
}

export function nearestTo(
  items: readonly MetroNearbyItem[],
  origin: MetroPoint,
): readonly MetroNearbyHit[] {
  return items
    .map((item) => ({ ...item, meters: metersBetween(origin, item) }))
    .filter((hit) => hit.meters <= METRO_NEARBY_RADIUS_METERS)
    .sort((left, right) => left.meters - right.meters)
    .slice(0, METRO_NEARBY_LIMIT);
}

const finiteOrNull = (value: unknown): number | null => {
  const parsed = typeof value === "number" ? value : Number(value);
  return value != null && value !== "" && Number.isFinite(parsed) ? parsed : null;
};

const todayKey = (): string => {
  const now = new Date();
  const pad = (value: number) => String(value).padStart(2, "0");
  return `${now.getFullYear()}${pad(now.getMonth() + 1)}${pad(now.getDate())}`;
};

export async function fetchMetroNearbyProducts(
  accessToken: string | null,
): Promise<readonly MetroNearbyItem[]> {
  const products = await fetchAdminProducts(accessToken, undefined, { limit: PRODUCT_LIMIT });
  return products.flatMap((product) => {
    const latitude = finiteOrNull(product.location?.latitude);
    const longitude = finiteOrNull(product.location?.longitude);
    if (latitude == null || longitude == null) return [];
    return [
      {
        id: `product-${product.id}`,
        kind: "product" as const,
        title: product.name,
        imageUrl: product.thumbnailUrl,
        price: product.totalPrice,
        startDate: null,
        endDate: null,
        latitude,
        longitude,
        path: `/products/${product.id}`,
      },
    ];
  });
}

export async function fetchMetroNearbyEvents(accessToken: string): Promise<readonly MetroNearbyItem[]> {
  const date = todayKey();
  const collected = new Map<string, MetroNearbyItem>();
  for (let pageNo = 1; pageNo <= EVENT_MAX_PAGES; pageNo += 1) {
    const rows = await fetchFestivalEventsByDate(accessToken, date, { pageNo, numOfRows: EVENT_PAGE_SIZE });
    for (const row of rows) {
      const latitude = finiteOrNull(row.mapY);
      const longitude = finiteOrNull(row.mapX);
      if (latitude == null || longitude == null) continue;
      const id = `event-${row.source}-${row.contentId}`;
      collected.set(id, {
        id,
        kind: "event",
        title: row.title,
        imageUrl: row.thumbnailImageUrl ?? row.imageUrl,
        price: null,
        startDate: row.eventStartDate,
        endDate: row.eventEndDate,
        latitude,
        longitude,
        path: `/event-info/${encodeURIComponent(row.source)}/${encodeURIComponent(row.contentId)}`,
      });
    }
    if (rows.length < EVENT_PAGE_SIZE) break;
  }
  return [...collected.values()];
}
