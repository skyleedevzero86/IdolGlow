import { apiRequest } from "./apiClient";

export type GuidePlaceKind = "FOOD" | "METRO" | "AREA_REGION" | "AREA_SPOT" | "ACADEMY";

export const GUIDE_PLACE_KINDS: readonly GuidePlaceKind[] = ["FOOD", "METRO", "AREA_REGION", "AREA_SPOT", "ACADEMY"];

export interface ServerGuidePlace {
  readonly id: number;
  readonly kind: GuidePlaceKind;
  readonly code: string;
  readonly parentCode: string | null;
  readonly category: string | null;
  readonly name: string;
  readonly price: number;
  readonly rating: number;
  readonly reviewCount: number;
  readonly latitude: number | null;
  readonly longitude: number | null;
  readonly imageUrls: readonly string[];
  readonly tags: readonly string[];
  readonly displayOrder: number;
  readonly version: number;
}

const PUBLIC_PATH = "/api/idolglow/archive/guide-places";

export const fetchGuidePlaces = (kind: GuidePlaceKind): Promise<readonly ServerGuidePlace[]> =>
  apiRequest<readonly ServerGuidePlace[]>(PUBLIC_PATH, { query: { kind } });

export const serverGuidePlaceOf = (
  rows: readonly ServerGuidePlace[],
  code: string,
  parentCode: string | null = null,
): ServerGuidePlace | undefined => rows.find((row) => row.code === code && row.parentCode === parentCode);
