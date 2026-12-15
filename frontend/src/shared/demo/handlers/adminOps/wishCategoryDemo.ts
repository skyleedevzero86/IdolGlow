import {
  WISH_CATEGORY_FILTER_TYPES,
  WISH_CATEGORY_GROUP_CODES,
  type WishCategory,
  type WishCategoryFilterType,
  type WishCategoryGroupCode,
} from "../../../data/wishCategoryApi";
import {
  type DemoRequest,
  type DemoRoute,
  demoError,
  demoJson,
  readJsonBody,
} from "../../demoHttp";
import { nextDemoId, readDemoState, writeDemoState } from "../../demoStore";
import { adminOnly, idParam } from "./adminOpsGuard";
import { DEMO_WISH_CATEGORY_SEED } from "./wishCategoryDemoSeed";

const STORE_KEY = "wish-categories";
const MAX_NAME = 30;
const MAX_TAG = 50;
const MAX_TAGS = 20;
const MAX_ICON = 500;

export type DemoWishFilter = {
  readonly anyTags: readonly string[] | null;
  readonly eventOnly: boolean;
  readonly hot: boolean;
};

const NO_FILTER: DemoWishFilter = {
  anyTags: null,
  eventOnly: false,
  hot: false,
};

class DemoRuleError extends Error {}

const readCategories = (): readonly WishCategory[] =>
  readDemoState(STORE_KEY, () => DEMO_WISH_CATEGORY_SEED);

const writeCategories = (next: readonly WishCategory[]): void =>
  writeDemoState(STORE_KEY, next);

const ordered = (items: readonly WishCategory[]): readonly WishCategory[] =>
  [...items].sort(
    (a, b) =>
      a.group.localeCompare(b.group) ||
      a.sortOrder - b.sortOrder ||
      a.id - b.id,
  );

const spaces = (raw: unknown): string =>
  typeof raw === "string" ? raw.replace(/[\s ]+/g, " ").trim() : "";

const length = (text: string): number => Array.from(text).length;

const nameKey = (name: string): string => spaces(name).toLowerCase();

function rule(ok: boolean, message: string): void {
  if (!ok) throw new DemoRuleError(message);
}

function optionalName(label: string, raw: unknown): string | null {
  const name = spaces(raw);
  if (!name) return null;
  rule(
    length(name) <= MAX_NAME,
    `${label} 이름은 ${MAX_NAME}자 이하여야 합니다. length=${length(name)}`,
  );
  return name;
}

function tagsFor(filterType: WishCategoryFilterType, raw: unknown): string[] {
  if (filterType !== "TAG") return [];
  const list = Array.isArray(raw) ? raw : [];
  const tags = Array.from(new Set(list.map(spaces).filter((tag) => tag)));
  rule(
    tags.length >= 1 && tags.length <= MAX_TAGS,
    `태그로 고르는 분류는 태그가 1개 이상 ${MAX_TAGS}개 이하여야 합니다. count=${tags.length}`,
  );
  for (const tag of tags) {
    rule(
      length(tag) <= MAX_TAG,
      `태그는 ${MAX_TAG}자 이하여야 합니다. tag=${tag}`,
    );
  }
  return tags;
}

function iconOf(raw: unknown): string | null {
  const url = typeof raw === "string" ? raw.trim() : "";
  if (!url) return null;
  rule(url.length <= MAX_ICON, `아이콘 주소는 ${MAX_ICON}자 이하여야 합니다.`);
  rule(
    (url.startsWith("/") && !url.startsWith("//")) ||
      url.startsWith("https://"),
    "아이콘 주소는 / 로 시작하는 사이트 경로 또는 https 주소여야 합니다.",
  );
  return url;
}

function codeOf<T extends string>(
  allowed: readonly T[],
  raw: unknown,
  message: string,
): T {
  const value = typeof raw === "string" ? raw.trim().toUpperCase() : "";
  const found = allowed.find((item) => item === value);
  rule(found !== undefined, `${message}=${typeof raw === "string" ? raw : ""}`);
  return found as T;
}

function draftOf(
  body: Record<string, unknown>,
  id: number,
  visible: boolean,
): WishCategory {
  const group = codeOf<WishCategoryGroupCode>(
    WISH_CATEGORY_GROUP_CODES,
    body.group,
    "묶음은 TRAVEL, BEAUTY 중 하나여야 합니다. group",
  );
  const filterType = codeOf<WishCategoryFilterType>(
    WISH_CATEGORY_FILTER_TYPES,
    body.filterType,
    "거르는 방식은 TAG, EVENT_SALE, HOT 중 하나여야 합니다. filterType",
  );
  const nameKo = spaces(body.nameKo);
  rule(nameKo.length > 0, "한국어 이름은 비울 수 없습니다.");
  rule(
    length(nameKo) <= MAX_NAME,
    `한국어 이름은 ${MAX_NAME}자 이하여야 합니다. length=${length(nameKo)}`,
  );
  const sortOrder = typeof body.sortOrder === "number" ? body.sortOrder : 0;
  rule(sortOrder >= 0, `순서는 0 이상이어야 합니다. sortOrder=${sortOrder}`);
  return {
    id,
    group,
    filterType,
    nameKo,
    nameEn: optionalName("영어", body.nameEn),
    nameJa: optionalName("일본어", body.nameJa),
    nameZh: optionalName("중국어", body.nameZh),
    tags: tagsFor(filterType, body.tags),
    sortOrder,
    visible,
    iconUrl: iconOf(body.iconUrl),
  };
}

const notFound = (): Response =>
  demoError(404, "WISH_CATEGORY_NOT_FOUND", "WISH 분류를 찾을 수 없습니다.");

const duplicated = (): Response =>
  demoError(
    409,
    "WISH_CATEGORY_NAME_DUPLICATED",
    "같은 묶음에 같은 이름의 분류가 이미 있습니다.",
  );

const nameTaken = (draft: WishCategory): boolean =>
  readCategories().some(
    (item) =>
      item.id !== draft.id &&
      item.group === draft.group &&
      nameKey(item.nameKo) === nameKey(draft.nameKo),
  );

function save(request: DemoRequest, existing: WishCategory | null): Response {
  const body: Record<string, unknown> =
    readJsonBody<Record<string, unknown>>(request);
  try {
    const id =
      existing?.id ??
      nextDemoId("wish-category", DEMO_WISH_CATEGORY_SEED.length);
    const draft = draftOf(body, id, existing?.visible ?? true);
    if (nameTaken(draft)) return duplicated();
    const others = readCategories().filter((item) => item.id !== id);
    writeCategories([...others, draft]);
    return demoJson(draft);
  } catch (error) {
    if (error instanceof DemoRuleError)
      return demoError(400, "BAD_REQUEST", error.message);
    throw error;
  }
}

const findCategory = (request: DemoRequest): WishCategory | null =>
  readCategories().find((item) => item.id === idParam(request, "categoryId")) ??
  null;

function changeVisibility(request: DemoRequest): Response {
  const body = readJsonBody<{ readonly visible: unknown }>(request);
  if (typeof body.visible !== "boolean") {
    return demoError(400, "BAD_REQUEST", "공개 여부를 보내야 합니다.");
  }
  const found = findCategory(request);
  if (!found) return notFound();
  const next = { ...found, visible: body.visible };
  writeCategories([
    ...readCategories().filter((item) => item.id !== found.id),
    next,
  ]);
  return demoJson(next);
}

function filterOf(category: WishCategory): DemoWishFilter {
  if (category.filterType === "EVENT_SALE")
    return { ...NO_FILTER, eventOnly: true };
  if (category.filterType === "HOT") return { ...NO_FILTER, hot: true };
  return { ...NO_FILTER, anyTags: category.tags };
}

export function demoWishFilter(
  request: DemoRequest,
): DemoWishFilter | Response {
  const visible = readCategories().filter((item) => item.visible);
  const rawId = request.query.get("wishCategoryId")?.trim();
  if (rawId) {
    const found = visible.find((item) => item.id === Number(rawId));
    return found ? filterOf(found) : notFound();
  }
  const rawGroup = request.query.get("wishGroup")?.trim();
  if (!rawGroup) return NO_FILTER;
  const group = WISH_CATEGORY_GROUP_CODES.find(
    (code) => code === rawGroup.toUpperCase(),
  );
  if (!group) {
    return demoError(
      400,
      "BAD_REQUEST",
      `묶음은 TRAVEL, BEAUTY 중 하나여야 합니다. group=${rawGroup}`,
    );
  }
  const tags = visible
    .filter((item) => item.group === group && item.filterType === "TAG")
    .flatMap((item) => item.tags);
  return { ...NO_FILTER, anyTags: Array.from(new Set(tags)) };
}

export const wishCategoryRoutes: readonly DemoRoute[] = [
  {
    method: "GET",
    path: "/wish-categories",
    handle: () =>
      demoJson(ordered(readCategories().filter((item) => item.visible))),
  },
  {
    method: "GET",
    path: "/admin/wish-categories",
    handle: adminOnly(() => demoJson(ordered(readCategories()))),
  },
  {
    method: "POST",
    path: "/admin/wish-categories",
    handle: adminOnly((request) => save(request, null)),
  },
  {
    method: "PUT",
    path: "/admin/wish-categories/:categoryId",
    handle: adminOnly((request) => {
      const found = findCategory(request);
      return found ? save(request, found) : notFound();
    }),
  },
  {
    method: "PATCH",
    path: "/admin/wish-categories/:categoryId/visibility",
    handle: adminOnly(changeVisibility),
  },
];
