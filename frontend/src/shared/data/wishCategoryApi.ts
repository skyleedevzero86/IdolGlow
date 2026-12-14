import type { UiLang } from "../../ui/i18n/uiLangStorage";
import { apiRequest } from "./apiClient";

export type WishCategoryGroupCode = "TRAVEL" | "BEAUTY";

export type WishCategoryFilterType = "TAG" | "EVENT_SALE" | "HOT";

export const WISH_CATEGORY_GROUP_CODES: readonly WishCategoryGroupCode[] = [
  "TRAVEL",
  "BEAUTY",
];

export const WISH_CATEGORY_FILTER_TYPES: readonly WishCategoryFilterType[] = [
  "TAG",
  "EVENT_SALE",
  "HOT",
];

export type WishCategory = {
  readonly id: number;
  readonly group: WishCategoryGroupCode;
  readonly filterType: WishCategoryFilterType;
  readonly nameKo: string;
  readonly nameEn: string | null;
  readonly nameJa: string | null;
  readonly nameZh: string | null;
  readonly tags: readonly string[];
  readonly sortOrder: number;
  readonly visible: boolean;
  readonly iconUrl: string | null;
};

export type WishCategoryInput = {
  readonly group: WishCategoryGroupCode;
  readonly filterType: WishCategoryFilterType;
  readonly nameKo: string;
  readonly nameEn: string | null;
  readonly nameJa: string | null;
  readonly nameZh: string | null;
  readonly tags: readonly string[];
  readonly sortOrder: number;
  readonly iconUrl: string | null;
};

const ADMIN_PATH = "/admin/wish-categories";

export function wishCategoryName(category: WishCategory, lang: UiLang): string {
  const localized: Readonly<Record<UiLang, string | null>> = {
    ko: category.nameKo,
    en: category.nameEn,
    ja: category.nameJa,
    zh: category.nameZh,
  };
  return localized[lang] ?? category.nameKo;
}

export function fetchPublicWishCategories(
  signal?: AbortSignal,
): Promise<readonly WishCategory[]> {
  return apiRequest<readonly WishCategory[]>("/wish-categories", { signal });
}

export function fetchAdminWishCategories(
  accessToken: string | null,
): Promise<readonly WishCategory[]> {
  return apiRequest<readonly WishCategory[]>(ADMIN_PATH, { accessToken });
}

export function createWishCategory(
  accessToken: string | null,
  input: WishCategoryInput,
): Promise<WishCategory> {
  return apiRequest<WishCategory>(ADMIN_PATH, {
    method: "POST",
    accessToken,
    json: input,
  });
}

export function updateWishCategory(
  accessToken: string | null,
  id: number,
  input: WishCategoryInput,
): Promise<WishCategory> {
  return apiRequest<WishCategory>(`${ADMIN_PATH}/${id}`, {
    method: "PUT",
    accessToken,
    json: input,
  });
}

export function setWishCategoryVisible(
  accessToken: string | null,
  id: number,
  visible: boolean,
): Promise<WishCategory> {
  return apiRequest<WishCategory>(`${ADMIN_PATH}/${id}/visibility`, {
    method: "PATCH",
    accessToken,
    json: { visible },
  });
}
