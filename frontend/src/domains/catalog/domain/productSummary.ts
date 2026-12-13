export type ProductRankingSummary = {
  readonly id: string;
  readonly name: string;
  readonly minPrice: string;
  readonly wishCount: number;
  readonly tagNames: ReadonlyArray<string>;
  readonly averageRating: string;
  readonly reviewCount: number;
  readonly thumbnailUrl: string | null;
};

export type PopularPayload = {
  readonly popularProducts: ReadonlyArray<ProductRankingSummary>;
};

export const takePopularFromPayload = (
  p: PopularPayload,
): ReadonlyArray<ProductRankingSummary> =>
  p.popularProducts.map((x) => ({
    id: x.id,
    name: x.name,
    minPrice: x.minPrice,
    wishCount: x.wishCount,
    tagNames: x.tagNames ?? [],
    averageRating: x.averageRating ?? "0",
    reviewCount: x.reviewCount ?? 0,
    thumbnailUrl: x.thumbnailUrl ?? null,
  }));
