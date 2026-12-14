import type { MessageKey } from "../../ui/i18n/messages";
import type { WishCategory, WishCategoryGroupCode } from "./wishCategoryApi";

export type WishGroup = "travel" | "beauty";

export type WishMenuItem = {
  readonly label: string;
  readonly src: string;
};

export const WISH_ALL_LABEL = "모두";
export const WISH_EVENT_LABEL = "예약 판매";
export const EVENT_DAY_PATH = "/event-day";

export const WISH_CATEGORY_LABEL_KEYS: Readonly<Record<string, MessageKey>> = {
  모두: "home.menu.all",
  "예약 판매": "home.menu.reserve",
  경험: "home.menu.experience",
  "음식 및 음료": "home.menu.food",
  케이팝: "home.menu.kpop",
  미용실: "home.menu.salon",
  "K-뷰티": "home.menu.kbeauty",
  피부과: "home.menu.derma",
  뜨거워: "home.menu.hot",
  "색상 분석": "home.menu.colorAnalysis",
  "스파 및 미학": "home.menu.spa",
  "뷰티 메이크업": "home.menu.makeup",
  "미적 요소": "home.menu.aesthetic",
  "헤드 스파 및 치료": "home.menu.headSpa",
  "컬러 및 펌": "home.menu.colorPerm",
  "아웃핏 렌탈": "home.menu.outfit",
  "신분증 및 초상화": "home.menu.portrait",
  "프라이빗 스크럽": "home.menu.scrub",
  스킨케어: "home.menu.skincare",
  의학: "home.menu.medical",
  "네일 및 메이크업": "home.menu.nail",
  "배우고 빛나기": "home.menu.learn",
  반영구적: "home.menu.semi",
};

export const TRAVEL_MENU_ITEMS: readonly WishMenuItem[] = [
  { label: WISH_EVENT_LABEL, src: "/home-menu/travel-reserve.png" },
  { label: "경험", src: "/home-menu/travel-experience.png" },
  { label: "음식 및 음료", src: "/home-menu/travel-food.png" },
  { label: "케이팝", src: "/home-menu/travel-kpop.png" },
  { label: "미용실", src: "/home-menu/travel-salon.png" },
  { label: "K-뷰티", src: "/home-menu/travel-kbeauty.png" },
  { label: "피부과", src: "/home-menu/travel-derma.png" },
  { label: WISH_ALL_LABEL, src: "/home-menu/travel-all.png" },
];

export const TRAVEL_TREND_CHIPS: readonly string[] = [
  "뜨거워",
  "색상 분석",
  "스파 및 미학",
  "뷰티 메이크업",
  "미적 요소",
  "헤드 스파 및 치료",
  "컬러 및 펌",
  "아웃핏 렌탈",
  "신분증 및 초상화",
  "프라이빗 스크럽",
];

export const BEAUTY_MENU_ITEMS: readonly WishMenuItem[] = [
  { label: "스킨케어", src: "/home-menu/beauty-skincare.png" },
  { label: "의학", src: "/home-menu/beauty-medical.png" },
  { label: "네일 및 메이크업", src: "/home-menu/beauty-nail.png" },
  { label: "미용실", src: "/home-menu/beauty-salon.png" },
  { label: "색상 분석", src: "/home-menu/beauty-color.png" },
  { label: "배우고 빛나기", src: "/home-menu/beauty-learn.png" },
  { label: "반영구적", src: "/home-menu/beauty-semi.png" },
];

export const WISH_GROUPS: readonly WishGroup[] = ["travel", "beauty"];

export function wishCategoryLabels(group: WishGroup): readonly string[] {
  const labels =
    group === "travel"
      ? [...TRAVEL_MENU_ITEMS.map((item) => item.label), ...TRAVEL_TREND_CHIPS]
      : BEAUTY_MENU_ITEMS.map((item) => item.label);
  return Array.from(
    new Set(labels.filter((label) => label !== WISH_ALL_LABEL)),
  );
}

export type WishGroupSelection = "all" | WishGroup;

export const WISH_GROUP_SELECTIONS: readonly WishGroupSelection[] = [
  "all",
  "travel",
  "beauty",
];

const GROUP_CODES: Readonly<Record<WishGroup, WishCategoryGroupCode>> = {
  travel: "TRAVEL",
  beauty: "BEAUTY",
};

export function wishGroupCode(group: WishGroup): WishCategoryGroupCode {
  return GROUP_CODES[group];
}

export function wishGroupOf(code: WishCategoryGroupCode): WishGroup {
  return code === "BEAUTY" ? "beauty" : "travel";
}

export function parseWishGroupSelection(
  raw: string | null,
): WishGroupSelection {
  return raw === "travel" || raw === "beauty" ? raw : "all";
}

export function resolveWishCategory(
  categories: readonly WishCategory[],
  group: WishGroupSelection,
  raw: string | null,
): WishCategory | null {
  if (!raw) return null;
  if (/^\d+$/.test(raw)) {
    return categories.find((category) => category.id === Number(raw)) ?? null;
  }
  return (
    categories.find(
      (category) =>
        category.nameKo === raw &&
        (group === "all" || wishGroupOf(category.group) === group),
    ) ?? null
  );
}

export function wishListPath(
  group: WishGroupSelection,
  categoryId: number | null,
  extra?: URLSearchParams,
): string {
  const params = new URLSearchParams();
  if (group !== "all") params.set("group", group);
  if (categoryId !== null) params.set("category", String(categoryId));
  extra?.forEach((value, key) => params.set(key, value));
  const search = params.toString();
  return search ? `/wish?${search}` : "/wish";
}

export function wishCategoryPath(
  group: WishGroup,
  category: string | null,
): string {
  const params = new URLSearchParams({ group });
  if (category && category !== WISH_ALL_LABEL) params.set("category", category);
  return `/wish?${params.toString()}`;
}
