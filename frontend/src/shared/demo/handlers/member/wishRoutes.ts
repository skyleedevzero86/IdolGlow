import { DEMO_PRODUCTS } from "../../demoCatalog";
import { demoIso, demoLocalDateTime } from "../../demoClock";
import {
  type DemoRequest,
  type DemoRoute,
  demoError,
  demoJson,
  demoNotFound,
  queryNumber,
} from "../../demoHttp";
import { nextDemoId, readDemoState, writeDemoState } from "../../demoStore";
import { demoProductEventEnded } from "../adminOps/adminCatalogRoutes";
import { slotStore } from "../adminOps/adminOpsData";
import { demoLuckyDrawWishView } from "../adminOps/luckyDrawRoutes";
import {
  type StoredEventWish,
  isEventEnded,
  readEventWishes,
  readLuckyWishes,
} from "./wishTargetRoutes";
import {
  findProduct,
  productIdParam,
  productName,
  withAccount,
} from "./memberSupport";

type StoredWish = {
  readonly id: number;
  readonly userId: number;
  readonly productId: number;
  readonly wishedAt?: string;
};

type StoredSlotWish = {
  readonly id: number;
  readonly userId: number;
  readonly slotId: number;
  readonly wishedAt: string;
};

type DemoSlot = ReturnType<typeof slotStore.read>[number];

type GalleryRow = {
  readonly kind: "PRODUCT" | "SLOT" | "EVENT_INFO" | "LUCKY_DRAW";
  readonly wishId: number;
  readonly wishedAt: string;
  readonly productId: number;
  readonly slot: DemoSlot | null;
  readonly event?: StoredEventWish;
  readonly luckyDrawId?: number;
};

const KIND_ORDER: Record<GalleryRow["kind"], number> = {
  SLOT: 0,
  PRODUCT: 1,
  EVENT_INFO: 2,
  LUCKY_DRAW: 3,
};

const STATUS_MAX = 50;

const WISHES = "member-wishes";
const SLOT_WISHES = "member-slot-wishes";
const GALLERY_SIZE = 12;
const MAX_SIZE = 50;
const MAX_TAGS = 3;

const seedWishes = (): StoredWish[] =>
  [101, 1].flatMap((userId) =>
    [2, 3, 7, 1, 4, 5, 6, 8].map((productId, index) => ({
      id: userId * 100 + productId,
      userId,
      productId,
      wishedAt: demoIso(-index - 1),
    })),
  );

const readWishes = (): StoredWish[] => readDemoState(WISHES, seedWishes);

export const demoWishedProductIds = (userId: number): readonly number[] =>
  readWishes()
    .filter((wish) => wish.userId === userId)
    .map((wish) => wish.productId);
const readSlotWishes = (): StoredSlotWish[] =>
  readDemoState(SLOT_WISHES, (): StoredSlotWish[] => []);

const slotStart = (slot: DemoSlot): number =>
  new Date(`${slot.reservationDate}T${slot.startTime}:00`).getTime();

const isSlotEnded = (slot: DemoSlot, now: number): boolean =>
  slot.booked || slotStart(slot) <= now;

const isProductEnded = (productId: number, now: number): boolean =>
  demoProductEventEnded(productId) ||
  !slotStore
    .read()
    .some((slot) => slot.productId === productId && !isSlotEnded(slot, now));

const nowLocal = (): string =>
  demoLocalDateTime(0, new Date().getHours(), new Date().getMinutes());

const wishEnded = (code: string, message: string): Response =>
  demoError(409, code, message);

function toggleProductWish(request: DemoRequest): Response | Promise<Response> {
  return withAccount(request, (account) => {
    const productId = productIdParam(request);
    if (!findProduct(productId)) return demoNotFound();
    const current = readWishes();
    const existing = current.find(
      (item) => item.userId === account.id && item.productId === productId,
    );
    if (existing) {
      writeDemoState(
        WISHES,
        current.filter((item) => item.id !== existing.id),
      );
      return demoJson({ id: existing.id, wished: false });
    }
    if (isProductEnded(productId, Date.now())) {
      return wishEnded(
        "WISH_PRODUCT_ENDED",
        "판매가 끝난 상품은 찜할 수 없습니다.",
      );
    }
    const id = nextDemoId("member-wish", 5000);
    writeDemoState(WISHES, [
      ...current,
      { id, userId: account.id, productId, wishedAt: nowLocal() },
    ]);
    return demoJson({ id, wished: true });
  });
}

function toggleSlotWish(request: DemoRequest): Response | Promise<Response> {
  return withAccount(request, (account) => {
    const slotId = Number(request.params.slotId ?? 0);
    const slot = slotStore.read().find((item) => item.id === slotId);
    if (!slot) return demoNotFound();
    const current = readSlotWishes();
    const existing = current.find(
      (item) => item.userId === account.id && item.slotId === slotId,
    );
    if (existing) {
      writeDemoState(
        SLOT_WISHES,
        current.filter((item) => item.id !== existing.id),
      );
      return demoJson({ id: existing.id, wished: false });
    }
    const now = Date.now();
    if (isSlotEnded(slot, now) || isProductEnded(slot.productId, now)) {
      return wishEnded(
        "WISH_SLOT_ENDED",
        "예약이 끝난 시간은 찜할 수 없습니다.",
      );
    }
    const id = nextDemoId("member-slot-wish", 7000);
    writeDemoState(SLOT_WISHES, [
      ...current,
      { id, userId: account.id, slotId, wishedAt: nowLocal() },
    ]);
    return demoJson({ id, wished: true });
  });
}

function listWishes(request: DemoRequest): Response | Promise<Response> {
  return withAccount(request, (account) => {
    const size = queryNumber(request, "size", 20);
    return demoJson(
      readWishes()
        .filter((item) => item.userId === account.id)
        .slice(0, size)
        .map((item) => {
          const product = findProduct(item.productId) ?? DEMO_PRODUCTS[0];
          return {
            id: product.id,
            name: productName(product, request.lang),
            minPrice: product.price,
            tagNames: product.tags,
            thumbnailUrl: product.imageUrl,
          };
        }),
    );
  });
}

function galleryRows(userId: number): GalleryRow[] {
  const slots = slotStore.read();
  const products: GalleryRow[] = readWishes()
    .filter((item) => item.userId === userId)
    .map((item) => ({
      kind: "PRODUCT",
      wishId: item.id,
      wishedAt: item.wishedAt ?? demoIso(-30),
      productId: item.productId,
      slot: null,
    }));
  const slotRows: GalleryRow[] = readSlotWishes()
    .filter((item) => item.userId === userId)
    .flatMap((item) => {
      const slot = slots.find((candidate) => candidate.id === item.slotId);
      return slot
        ? [
            {
              kind: "SLOT" as const,
              wishId: item.id,
              wishedAt: item.wishedAt,
              productId: slot.productId,
              slot,
            },
          ]
        : [];
    });
  const eventRows: GalleryRow[] = readEventWishes()
    .filter((item) => item.userId === userId)
    .map((item) => ({
      kind: "EVENT_INFO",
      wishId: item.id,
      wishedAt: item.wishedAt,
      productId: 0,
      slot: null,
      event: item,
    }));
  const luckyRows: GalleryRow[] = readLuckyWishes()
    .filter((item) => item.userId === userId)
    .map((item) => ({
      kind: "LUCKY_DRAW",
      wishId: item.id,
      wishedAt: item.wishedAt,
      productId: 0,
      slot: null,
      luckyDrawId: item.luckyDrawId,
    }));
  return [...products, ...slotRows, ...eventRows, ...luckyRows].sort(
    (left, right) =>
      new Date(right.wishedAt).getTime() - new Date(left.wishedAt).getTime() ||
      KIND_ORDER[left.kind] - KIND_ORDER[right.kind] ||
      right.wishId - left.wishId,
  );
}

const TARGET_ITEM_BASE = {
  productId: null,
  productName: null,
  thumbnailUrl: null,
  minPrice: null,
  tagNames: [] as string[],
  slotId: null,
  reservationDate: null,
  startTime: null,
  endTime: null,
  eventKey: null,
  title: null,
  startDate: null,
  endDate: null,
  luckyDrawId: null,
  prizeName: null,
  entryEndsAt: null,
};

function targetItem(row: GalleryRow, lang: DemoRequest["lang"]) {
  const head = { kind: row.kind, wishId: row.wishId, wishedAt: row.wishedAt };
  if (row.event) {
    return {
      ...TARGET_ITEM_BASE,
      ...head,
      thumbnailUrl: row.event.imageUrl,
      ended: isEventEnded(row.event.endDate),
      eventKey: row.event.eventKey,
      title: row.event.title,
      startDate: row.event.startDate,
      endDate: row.event.endDate,
    };
  }
  const draw = demoLuckyDrawWishView(row.luckyDrawId ?? 0, lang);
  if (!draw) return null;
  return {
    ...TARGET_ITEM_BASE,
    ...head,
    ended: draw.ended,
    title: draw.title,
    luckyDrawId: draw.id,
    prizeName: draw.prizeName,
    entryEndsAt: draw.entryEndsAt,
  };
}

function galleryItem(row: GalleryRow, lang: DemoRequest["lang"], now: number) {
  if (row.kind === "EVENT_INFO" || row.kind === "LUCKY_DRAW")
    return targetItem(row, lang);
  const product = findProduct(row.productId) ?? DEMO_PRODUCTS[0];
  const productEnded = isProductEnded(row.productId, now);
  return {
    kind: row.kind,
    wishId: row.wishId,
    wishedAt: row.wishedAt,
    productId: product.id,
    productName: productName(product, lang),
    thumbnailUrl: product.imageUrl,
    minPrice: product.price,
    tagNames: product.tags.slice(0, MAX_TAGS),
    ended: productEnded || (row.slot !== null && isSlotEnded(row.slot, now)),
    slotId: row.slot?.id ?? null,
    reservationDate: row.slot?.reservationDate ?? null,
    startTime: row.slot ? `${row.slot.startTime}:00` : null,
    endTime: row.slot ? `${row.slot.endTime}:00` : null,
    eventKey: null,
    title: null,
    startDate: null,
    endDate: null,
    luckyDrawId: null,
    prizeName: null,
    entryEndsAt: null,
  };
}

function wishGallery(request: DemoRequest): Response | Promise<Response> {
  return withAccount(request, (account) => {
    const size = Math.min(
      MAX_SIZE,
      Math.max(1, queryNumber(request, "size", GALLERY_SIZE)),
    );
    const page = Math.max(0, queryNumber(request, "page", 0));
    const rows = galleryRows(account.id);
    const now = Date.now();
    return demoJson({
      items: rows
        .slice(page * size, page * size + size)
        .map((row) => galleryItem(row, request.lang, now))
        .filter((item) => item !== null),
      page,
      size,
      totalElements: rows.length,
      totalPages: Math.max(1, Math.ceil(rows.length / size)),
      hasNext: (page + 1) * size < rows.length,
    });
  });
}

function wishStatus(request: DemoRequest): Response | Promise<Response> {
  return withAccount(request, (account) => {
    const productId = productIdParam(request);
    if (!findProduct(productId)) return demoNotFound();
    const slotIds = new Set(
      slotStore
        .read()
        .filter((slot) => slot.productId === productId)
        .map((slot) => slot.id),
    );
    return demoJson({
      productWished: readWishes().some(
        (item) => item.userId === account.id && item.productId === productId,
      ),
      wishedSlotIds: readSlotWishes()
        .filter(
          (item) => item.userId === account.id && slotIds.has(item.slotId),
        )
        .map((item) => item.slotId)
        .sort((left, right) => left - right),
      productEnded: isProductEnded(productId, Date.now()),
    });
  });
}

const listParam = (request: DemoRequest, name: string): string[] =>
  (request.query.get(name) ?? "")
    .split(",")
    .map((value) => value.trim())
    .filter((value) => value.length > 0);

function wishStatuses(request: DemoRequest): Response | Promise<Response> {
  return withAccount(request, (account) => {
    const productIds = [...new Set(listParam(request, "productIds").map(Number))];
    const eventKeys = [...new Set(listParam(request, "eventKeys"))];
    const drawIds = [...new Set(listParam(request, "luckyDrawIds").map(Number))];
    if ([productIds, eventKeys, drawIds].some((list) => list.length > STATUS_MAX)) {
      return demoError(
        400,
        "WISH_STATUS_TOO_MANY",
        "찜 상태는 종류마다 50개까지 한 번에 확인할 수 있습니다.",
      );
    }
    const now = Date.now();
    const mineProducts = readWishes().filter((item) => item.userId === account.id);
    const mineEvents = readEventWishes().filter((item) => item.userId === account.id);
    const mineDraws = readLuckyWishes().filter((item) => item.userId === account.id);
    return demoJson({
      wishedProductIds: productIds.filter((id) =>
        mineProducts.some((item) => item.productId === id),
      ),
      endedProductIds: productIds.filter((id) => isProductEnded(id, now)),
      wishedEventKeys: eventKeys.filter((key) =>
        mineEvents.some((item) => item.eventKey === key),
      ),
      wishedLuckyDrawIds: drawIds.filter((id) =>
        mineDraws.some((item) => item.luckyDrawId === id),
      ),
      endedLuckyDrawIds: drawIds.filter(
        (id) => demoLuckyDrawWishView(id, request.lang)?.ended === true,
      ),
    });
  });
}

export const wishRoutes: readonly DemoRoute[] = [
  { method: "GET", path: "/wishes/status", handle: wishStatuses },
  { method: "POST", path: "/wishes/slots/:slotId", handle: toggleSlotWish },
  { method: "GET", path: "/wishes/page", handle: wishGallery },
  { method: "GET", path: "/wishes/:productId/status", handle: wishStatus },
  { method: "POST", path: "/wishes/:productId", handle: toggleProductWish },
  { method: "GET", path: "/wishes", handle: listWishes },
];
