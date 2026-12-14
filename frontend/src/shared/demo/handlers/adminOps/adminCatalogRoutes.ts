import type {
  AdminOptionSummary,
  AdminProductDetail,
  AdminProductOption,
  AdminProductSummary,
  AdminSlotSummary,
  CreateSlotsInput,
  ProductCommandInput,
  ProductSaleStatus,
  ProductTourAttractionItem,
  ProductTourAttractionResult,
} from "../../../data/adminBookingApi";
import { pickLang } from "../../demoCatalog";
import { findDemoProductSeed } from "../../demoEventCatalog";
import {
  type DemoRequest,
  type DemoRoute,
  demoError,
  demoJson,
  demoNoContent,
  demoNotFound,
  queryNumber,
  readJsonBody,
  springPage,
} from "../../demoHttp";
import { demoImage } from "../../demoImages";
import { nextDemoId } from "../../demoStore";
import { adminOnly, idParam, numberOr, textOr } from "./adminOpsGuard";
import { demoSlotRangeError, realignDemoSlots } from "./productSlotRangeDemo";
import { demoWishFilter } from "./wishCategoryDemo";
import {
  demoLocalizedPrecautions,
  demoPrecautionsError,
  demoPrecautionsInput,
} from "./productPrecautionsDemo";
import {
  DEMO_BROWSE_SORT_ERROR,
  browseDemoProducts,
  demoAggregate,
  parseDemoBrowseSort,
  readDemoBrowseCriteria,
} from "./productBrowseDemo";
import {
  demoEventError,
  demoEventResponse,
  demoEventStartPrice,
  demoEventStatus,
  demoSeoulToday,
} from "./productEventDemo";
import {
  DISTRICT_NAMES,
  NEARBY_PLACES,
  type StoredProduct,
  optionStore,
  productStore,
  slotFor,
  slotStore,
} from "./adminOpsData";

const localizedName = (
  product: StoredProduct,
  request: DemoRequest,
): string => {
  const seed = findDemoProductSeed(product.id);
  if (
    !seed ||
    request.account?.role === "ADMIN" ||
    seed.name.ko !== product.name
  ) {
    return product.name;
  }
  return pickLang(seed.name, request.lang);
};

const localizedDescription = (
  product: StoredProduct,
  request: DemoRequest,
): string => {
  const seed = findDemoProductSeed(product.id);
  if (
    !seed ||
    request.account?.role === "ADMIN" ||
    seed.description.ko !== product.description
  ) {
    return product.description;
  }
  return pickLang(seed.description, request.lang);
};

const productOptions = (product: StoredProduct): AdminProductOption[] => {
  const options = optionStore.read();
  return product.optionIds
    .map((id) => options.find((option) => option.id === id))
    .filter((option): option is AdminOptionSummary => Boolean(option))
    .map((option) => ({
      ...option,
      imageUrls: [demoImage(option.name, option.id, 400, 260)],
    }));
};

const prices = (product: StoredProduct) => {
  const optionsTotalPrice = productOptions(product).reduce(
    (sum, option) => sum + option.price,
    0,
  );
  return {
    basePrice: product.basePrice,
    optionsTotalPrice,
    minPrice: product.basePrice,
    totalPrice: product.basePrice + optionsTotalPrice,
  };
};

const SALE_ACCEPT_AFTER_END_MS = 2 * 60_000;

const seoulMillis = (local: string): number => new Date(`${local.slice(0, 16)}:00+09:00`).getTime();

const demoSaleStatus = (product: StoredProduct | undefined, now: number = Date.now()): ProductSaleStatus => {
  if (!product?.saleStartsAt || !product.saleEndsAt) return "ON_SALE";
  if (now < seoulMillis(product.saleStartsAt)) return "BEFORE_SALE";
  if (now < seoulMillis(product.saleEndsAt) + SALE_ACCEPT_AFTER_END_MS) return "ON_SALE";
  return "SALE_ENDED";
};

export const demoSaleClosedResponse = (productId: number): Response | null => {
  const product = productStore.read().find((item) => item.id === productId);
  if (demoSaleStatus(product) === "ON_SALE") return null;
  return demoError(409, "PRODUCT_NOT_ON_SALE", "지금은 이 상품의 판매 기간이 아닙니다.");
};

const salePeriodError = (product: StoredProduct): string | null => {
  const start = product.saleStartsAt ?? null;
  const end = product.saleEndsAt ?? null;
  if (!start && !end) return null;
  if (!start || !end) return "판매 기간은 시작 일시와 종료 일시를 함께 입력해야 합니다.";
  if (start.length > 16 && start.slice(16) !== ":00") return "판매 기간은 분 단위까지만 입력할 수 있습니다.";
  if (end.length > 16 && end.slice(16) !== ":00") return "판매 기간은 분 단위까지만 입력할 수 있습니다.";
  if (seoulMillis(end) <= seoulMillis(start)) return "판매 종료 일시는 판매 시작 일시보다 늦어야 합니다.";
  return null;
};

export const demoProductEventEnded = (productId: number): boolean => {
  const product = productStore.read().find((item) => item.id === productId);
  return demoEventStatus(product?.event, demoSeoulToday()) === "ENDED";
};

export const demoReservationStartPrice = (productId: number): number | null => {
  const product = productStore.read().find((item) => item.id === productId);
  return product ? demoEventStartPrice(product.event, prices(product)) : null;
};

const toSummary = (
  product: StoredProduct,
  request: DemoRequest,
): AdminProductSummary => ({
  id: product.id,
  name: localizedName(product, request),
  description: localizedDescription(product, request),
  ...prices(product),
  tagNames: product.tagNames,
  location: product.location,
  thumbnailUrl: product.thumbnailUrl,
  tourAttractionPickCount: product.tourAttractionPicks.length,
  event: demoEventResponse(product.event, prices(product)),
  saleStartsAt: product.saleStartsAt ?? null,
  saleEndsAt: product.saleEndsAt ?? null,
  saleStatus: demoSaleStatus(product),
});

const toDetail = (
  product: StoredProduct,
  request: DemoRequest,
): AdminProductDetail => ({
  id: product.id,
  name: localizedName(product, request),
  description: localizedDescription(product, request),
  options: productOptions(product),
  tagNames: product.tagNames,
  slotStartDate: product.slotStartDate,
  slotEndDate: product.slotEndDate,
  slotStartTime: product.slotStartTime,
  slotEndTime: product.slotEndTime,
  reservationSlotCount: slotStore
    .read()
    .filter((slot) => slot.productId === product.id).length,
  ...prices(product),
  location: product.location,
  thumbnailUrl: product.thumbnailUrl,
  imageUrls: product.imageUrls,
  tourAttractionPicks: product.tourAttractionPicks,
  event: demoEventResponse(product.event, prices(product)),
  saleStartsAt: product.saleStartsAt ?? null,
  saleEndsAt: product.saleEndsAt ?? null,
  saleStatus: demoSaleStatus(product),
  precautions: demoLocalizedPrecautions(product, request),
});

const findProduct = (request: DemoRequest): StoredProduct | null => {
  const id = idParam(request, "productId");
  return Number.isFinite(id)
    ? (productStore.read().find((item) => item.id === id) ?? null)
    : null;
};

const listProducts = (request: DemoRequest): Response => {
  const sort = parseDemoBrowseSort(request.query.get("sort"));
  if (sort === null) {
    return demoError(400, "BAD_REQUEST", DEMO_BROWSE_SORT_ERROR);
  }
  const wishFilter = demoWishFilter(request);
  if (wishFilter instanceof Response) return wishFilter;
  const result = browseDemoProducts(
    productStore.read(),
    readDemoBrowseCriteria(request, sort, wishFilter),
  );
  return demoJson({
    items: result.items.map((item) => ({ ...toSummary(item, request), ...demoAggregate(item.id) })),
    nextCursor: result.nextCursor,
    nextOffset: result.nextOffset,
    totalCount: result.totalCount,
  });
};

const productFromInput = (
  id: number,
  input: Partial<ProductCommandInput>,
  previous: StoredProduct | null,
): StoredProduct => {
  const name = textOr(input.name, previous?.name ?? "새 상품");
  const thumbnail = previous?.thumbnailUrl ?? demoImage(name, id);
  const location = input.location
    ? {
        name: input.location.name,
        latitude: input.location.latitude,
        longitude: input.location.longitude,
        roadAddressName: input.location.roadAddressName ?? null,
        addressName: input.location.addressName ?? null,
        displayAddress:
          input.location.roadAddressName ||
          input.location.addressName ||
          input.location.name,
      }
    : (previous?.location ?? null);
  return {
    id,
    name,
    description: textOr(input.description, previous?.description ?? ""),
    basePrice: numberOr(input.basePrice, previous?.basePrice ?? 0),
    optionIds: input.optionIds
      ? [...input.optionIds]
      : (previous?.optionIds ?? []),
    tagNames: input.tagNames ? [...input.tagNames] : (previous?.tagNames ?? []),
    slotStartDate: input.slotStartDate ?? previous?.slotStartDate ?? null,
    slotEndDate: input.slotEndDate ?? previous?.slotEndDate ?? null,
    slotStartTime: input.slotStartTime ?? previous?.slotStartTime ?? null,
    slotEndTime: input.slotEndTime ?? previous?.slotEndTime ?? null,
    location,
    thumbnailUrl: thumbnail,
    imageUrls: previous?.imageUrls ?? [thumbnail],
    tourAttractionPicks: input.tourAttractionPicks
      ? [...input.tourAttractionPicks]
      : (previous?.tourAttractionPicks ?? []),
    event: input.event ?? null,
    saleStartsAt: input.saleStartsAt?.trim() ? input.saleStartsAt : null,
    saleEndsAt: input.saleEndsAt?.trim() ? input.saleEndsAt : null,
    precautions: demoPrecautionsInput(input.precautions),
  };
};

const EVENT_SIZE_MIN = 1;
const EVENT_SIZE_MAX = 100;

const listEventProducts = (request: DemoRequest): Response => {
  const size = queryNumber(request, "size", 20);
  if (size < EVENT_SIZE_MIN || size > EVENT_SIZE_MAX) {
    return demoError(400, "BAD_REQUEST", "조회 개수는 1 이상 100 이하여야 합니다.");
  }
  const tag = (request.query.get("tag") ?? "").trim().toLowerCase();
  const today = demoSeoulToday();
  const active = productStore
    .read()
    .filter((item) => demoEventStatus(item.event, today) === "ACTIVE")
    .filter((item) => !tag || item.tagNames.some((name) => name.toLowerCase() === tag))
    .sort((left, right) =>
      (left.event?.endsOn ?? "").localeCompare(right.event?.endsOn ?? "") || right.id - left.id,
    );
  return demoJson(active.slice(0, size).map((item) => toSummary(item, request)));
};

const UPCOMING_SIZE_MAX = 30;

const addDays = (date: string, days: number): string =>
  new Date(new Date(`${date}T00:00:00Z`).getTime() + days * 86_400_000).toISOString().slice(0, 10);

const listUpcomingEventProducts = (request: DemoRequest): Response => {
  const size = queryNumber(request, "size", 12);
  if (size < EVENT_SIZE_MIN || size > UPCOMING_SIZE_MAX) {
    return demoError(400, "BAD_REQUEST", "조회 개수는 1 이상 30 이하여야 합니다.");
  }
  const today = demoSeoulToday();
  const from = addDays(today, 1);
  const to = addDays(today, 7);
  const upcoming = productStore
    .read()
    .filter((item) => item.event && item.event.startsOn >= from && item.event.startsOn <= to)
    .sort(
      (left, right) =>
        (left.event?.startsOn ?? "").localeCompare(right.event?.startsOn ?? "") || right.id - left.id,
    );
  return demoJson(upcoming.slice(0, size).map((item) => toSummary(item, request)));
};

const createProduct = (request: DemoRequest): Response => {
  const input = readJsonBody<ProductCommandInput>(request);
  const rangeError = demoSlotRangeError(input);
  if (rangeError) return demoError(400, "BAD_REQUEST", rangeError);
  const id = Math.max(
    nextDemoId("adminops-product", 100),
    productStore.read().reduce((max, item) => Math.max(max, item.id), 0) + 1,
  );
  const product = productFromInput(id, input, null);
  const eventError =
    demoEventError(product.event, product.basePrice) ??
    salePeriodError(product) ??
    demoPrecautionsError(product.precautions ?? null);
  if (eventError) return demoError(400, "BAD_REQUEST", eventError);
  productStore.write([...productStore.read(), product]);
  realignDemoSlots(id, input);
  return demoJson({ id }, 201);
};

const updateProduct = (request: DemoRequest): Response => {
  const previous = findProduct(request);
  if (!previous) return demoNotFound();
  const input = readJsonBody<ProductCommandInput>(request);
  const next = productFromInput(previous.id, input, previous);
  const eventError =
    demoEventError(next.event, next.basePrice) ??
    salePeriodError(next) ??
    demoSlotRangeError(input) ??
    demoPrecautionsError(next.precautions ?? null);
  if (eventError) return demoError(400, "BAD_REQUEST", eventError);
  productStore.write(
    productStore.read().map((item) => (item.id === previous.id ? next : item)),
  );
  realignDemoSlots(previous.id, input);
  return demoNoContent();
};

const deleteProduct = (request: DemoRequest): Response => {
  const id = idParam(request, "productId");
  productStore.write(productStore.read().filter((item) => item.id !== id));
  return demoNoContent();
};

const tourAttractions = (request: DemoRequest): Response => {
  const product = findProduct(request);
  if (!product) return demoNotFound();
  const size = queryNumber(request, "size", 8);
  const latitude = Number(product.location?.latitude ?? 37.5665);
  const longitude = Number(product.location?.longitude ?? 126.978);
  const extra: ProductTourAttractionItem[] = Array.from(
    { length: Math.max(0, size - product.tourAttractionPicks.length) },
    (_, index) => ({
      attractionCode: `ATR-${product.id}-X${index}`,
      name: NEARBY_PLACES[(product.id + index + 4) % NEARBY_PLACES.length],
      areaName: "서울특별시",
      signguName: DISTRICT_NAMES[(product.id - 1) % DISTRICT_NAMES.length],
      categoryLarge: "관광지",
      categoryMiddle: index % 2 === 0 ? "공원" : "카페거리",
      rank: product.tourAttractionPicks.length + index + 1,
      mapX: longitude - (index + 1) * 0.0015,
      mapY: latitude + (index + 1) * 0.001,
      score: Math.max(0.3, 0.7 - index * 0.05),
      reason: "함께 둘러보기 좋은 장소입니다.",
    }),
  );
  const result: ProductTourAttractionResult = {
    productId: product.id,
    productName: localizedName(product, request),
    district: DISTRICT_NAMES[(product.id - 1) % DISTRICT_NAMES.length],
    areaCode: queryNumber(request, "areaCode", 11),
    signguCode: queryNumber(request, "signguCode", 11530),
    baseYm:
      request.query.get("base_ym") ??
      new Date().toISOString().slice(0, 7).replace("-", ""),
    attractions: [...product.tourAttractionPicks, ...extra].slice(0, size),
  };
  return demoJson(result);
};

const optionFromInput = (
  id: number,
  request: DemoRequest,
  previous: AdminOptionSummary | null,
): AdminOptionSummary => {
  const form = request.formData;
  const body = readJsonBody<AdminOptionSummary>(request);
  const pick = (name: keyof AdminOptionSummary): unknown =>
    form ? form.get(name) : body[name];
  return {
    id,
    name: textOr(pick("name"), previous?.name ?? "새 옵션"),
    description: textOr(pick("description"), previous?.description ?? ""),
    price: numberOr(pick("price"), previous?.price ?? 0),
    location: textOr(pick("location"), previous?.location ?? "현장"),
  };
};

const findOption = (request: DemoRequest): AdminOptionSummary | null => {
  const id = idParam(request, "optionId");
  return optionStore.read().find((item) => item.id === id) ?? null;
};

const listOptionsPage = (request: DemoRequest): Response => {
  const keyword = (request.query.get("q") ?? "").trim().toLowerCase();
  const matched = optionStore
    .read()
    .filter((item) => !keyword || item.name.toLowerCase().includes(keyword));
  const page = springPage(
    matched,
    queryNumber(request, "page", 0),
    queryNumber(request, "size", 20),
  );
  return demoJson(page);
};

const createOption = (request: DemoRequest): Response => {
  const option = optionFromInput(
    nextDemoId("adminops-option", 100),
    request,
    null,
  );
  optionStore.write([...optionStore.read(), option]);
  return demoJson(option, 201);
};

const updateOption = (request: DemoRequest): Response => {
  const previous = findOption(request);
  if (!previous) return demoNotFound();
  const next = optionFromInput(previous.id, request, previous);
  optionStore.write(
    optionStore.read().map((item) => (item.id === previous.id ? next : item)),
  );
  return demoJson(next);
};

const deleteOption = (request: DemoRequest): Response => {
  const id = idParam(request, "optionId");
  optionStore.write(optionStore.read().filter((item) => item.id !== id));
  return demoNoContent();
};

const productSlots = (request: DemoRequest): Response => {
  const productId = idParam(request, "productId");
  return demoJson(
    slotStore
      .read()
      .filter((slot) => slot.productId === productId)
      .sort((left, right) =>
        `${left.reservationDate}${left.startTime}`.localeCompare(
          `${right.reservationDate}${right.startTime}`,
        ),
      ),
  );
};

const datesBetween = (
  start: string,
  end: string,
  excludeWeekends: boolean,
): string[] => {
  const dates: string[] = [];
  const cursor = new Date(`${start}T00:00:00`);
  const last = new Date(`${end}T00:00:00`);
  while (cursor <= last && dates.length < 62) {
    const day = cursor.getDay();
    if (!excludeWeekends || (day !== 0 && day !== 6)) {
      dates.push(
        `${cursor.getFullYear()}-${String(cursor.getMonth() + 1).padStart(2, "0")}-${String(cursor.getDate()).padStart(2, "0")}`,
      );
    }
    cursor.setDate(cursor.getDate() + 1);
  }
  return dates;
};

const createSlots = (request: DemoRequest): Response => {
  const productId = idParam(request, "productId");
  const input = readJsonBody<CreateSlotsInput>(request);
  const startHour = numberOr(input.startHour, 10);
  const endHour = numberOr(input.endHour, 18);
  const created: AdminSlotSummary[] = [];
  for (const date of datesBetween(
    input.startDate ?? "",
    input.endDate ?? input.startDate ?? "",
    Boolean(input.excludeWeekends),
  )) {
    for (let hour = startHour; hour < endHour; hour += 1) {
      created.push({
        ...slotFor(
          nextDemoId("adminops-slot", 9000),
          productId,
          date,
          hour,
          false,
        ),
        adminNote: input.adminNote ?? null,
      });
    }
  }
  slotStore.write([...slotStore.read(), ...created]);
  return demoJson(created, 201);
};

const updateSlotNote = (request: DemoRequest): Response => {
  const id = idParam(request, "slotId");
  const markdown = readJsonBody<{ markdown: string }>(request).markdown ?? null;
  const slot = slotStore.read().find((item) => item.id === id);
  if (!slot) return demoNotFound();
  const next = { ...slot, adminNote: markdown };
  slotStore.write(
    slotStore.read().map((item) => (item.id === id ? next : item)),
  );
  return demoJson(next);
};

const deleteSlot = (request: DemoRequest): Response => {
  const id = idParam(request, "slotId");
  slotStore.write(slotStore.read().filter((item) => item.id !== id));
  return demoNoContent();
};

export const adminCatalogRoutes: readonly DemoRoute[] = [
  { method: "GET", path: "/products", handle: listProducts },
  { method: "GET", path: "/products/events", handle: listEventProducts },
  { method: "GET", path: "/products/events/upcoming", handle: listUpcomingEventProducts },
  {
    method: "GET",
    path: "/products/:productId",
    handle: (request) => {
      const product = findProduct(request);
      return product ? demoJson(toDetail(product, request)) : demoNotFound();
    },
  },
  {
    method: "GET",
    path: "/products/:productId/tour-attractions",
    handle: tourAttractions,
  },
  { method: "POST", path: "/products", handle: adminOnly(createProduct) },
  {
    method: "PUT",
    path: "/admin/products/:productId",
    handle: adminOnly(updateProduct),
  },
  {
    method: "DELETE",
    path: "/admin/products/:productId",
    handle: adminOnly(deleteProduct),
  },
  {
    method: "GET",
    path: "/options",
    handle: () => demoJson(optionStore.read()),
  },
  {
    method: "GET",
    path: "/options/:optionId",
    handle: (request) => {
      const option = findOption(request);
      return option ? demoJson(option) : demoNotFound();
    },
  },
  { method: "POST", path: "/options", handle: adminOnly(createOption) },
  {
    method: "PUT",
    path: "/options/:optionId",
    handle: adminOnly(updateOption),
  },
  { method: "GET", path: "/admin/options", handle: adminOnly(listOptionsPage) },
  {
    method: "PUT",
    path: "/admin/options/:optionId",
    handle: adminOnly(updateOption),
  },
  {
    method: "DELETE",
    path: "/admin/options/:optionId",
    handle: adminOnly(deleteOption),
  },
  {
    method: "GET",
    path: "/admin/products/:productId/slots",
    handle: adminOnly(productSlots),
  },
  {
    method: "POST",
    path: "/admin/products/:productId/slots",
    handle: adminOnly(createSlots),
  },
  {
    method: "PATCH",
    path: "/admin/slots/:slotId/note",
    handle: adminOnly(updateSlotNote),
  },
  {
    method: "DELETE",
    path: "/admin/slots/:slotId",
    handle: adminOnly(deleteSlot),
  },
];
