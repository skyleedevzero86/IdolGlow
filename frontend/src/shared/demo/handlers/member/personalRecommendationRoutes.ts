import { DEMO_PRODUCTS, type DemoProductSeed } from "../../demoCatalog";
import {
  type DemoRequest,
  type DemoRoute,
  demoJson,
  queryNumber,
} from "../../demoHttp";
import { recommendationItem, withAccount } from "./memberSupport";
import { demoWishedProductIds } from "./wishRoutes";

const MAX_SIZE = 50;

type Scored = {
  readonly product: DemoProductSeed;
  readonly matchedTags: readonly string[];
};

const byPopularity = (left: DemoProductSeed, right: DemoProductSeed): number =>
  right.wishCount - left.wishCount ||
  right.rating - left.rating ||
  right.reviewCount - left.reviewCount ||
  right.id - left.id;

export function demoBehaviorTags(
  wishedIds: readonly number[],
): ReadonlySet<string> {
  return new Set(
    DEMO_PRODUCTS.filter((product) => wishedIds.includes(product.id)).flatMap(
      (product) => product.tags,
    ),
  );
}

export function scoreDemoRecommendations(
  tags: ReadonlySet<string>,
): readonly Scored[] {
  return DEMO_PRODUCTS.map((product) => ({
    product,
    matchedTags: product.tags.filter((tag) => tags.has(tag)),
  }))
    .filter((entry) => entry.matchedTags.length > 0)
    .sort(
      (left, right) =>
        right.matchedTags.length - left.matchedTags.length ||
        byPopularity(left.product, right.product),
    );
}

const personalRecommendations = (
  request: DemoRequest,
): Response | Promise<Response> =>
  withAccount(request, (account) => {
    const size = Math.min(
      MAX_SIZE,
      Math.max(1, queryNumber(request, "size", 10)),
    );
    const scored = scoreDemoRecommendations(
      demoBehaviorTags(demoWishedProductIds(account.id)),
    );
    if (scored.length === 0) {
      return demoJson(
        [...DEMO_PRODUCTS]
          .sort(byPopularity)
          .slice(0, size)
          .map((product) => ({
            ...recommendationItem(product, request.lang),
            matchedTags: [],
            reasons: [],
            fallback: "POPULAR",
          })),
      );
    }
    return demoJson(
      scored.slice(0, size).map(({ product, matchedTags }) => ({
        ...recommendationItem(product, request.lang),
        matchedTags,
        reasons: [{ code: "BEHAVIOR_TAG", label: matchedTags.join(", ") }],
        fallback: null,
      })),
    );
  });

export const personalRecommendationRoutes: readonly DemoRoute[] = [
  {
    method: "GET",
    path: "/products/recommendations",
    handle: personalRecommendations,
  },
];
