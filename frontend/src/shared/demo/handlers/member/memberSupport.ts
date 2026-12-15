import type { DemoAccount } from "../../demoAccounts";
import {
  type DemoLocalizedText,
  type DemoProductSeed,
  DEMO_PRODUCTS,
  pickLang,
} from "../../demoCatalog";
import type { DemoLang, DemoRequest } from "../../demoHttp";
import { demoUnauthorized } from "../../demoHttp";

export const MEMBER_DEMO_USER_IDS: readonly number[] = [101, 1];

export function withAccount(
  request: DemoRequest,
  handle: (account: DemoAccount) => Response | Promise<Response>,
): Response | Promise<Response> {
  return request.account ? handle(request.account) : demoUnauthorized();
}

export function localized(text: DemoLocalizedText, lang: DemoLang): string {
  return pickLang(text, lang);
}

export function productName(product: DemoProductSeed, lang: DemoLang): string {
  return pickLang(product.name, lang);
}

export function productDescription(
  product: DemoProductSeed,
  lang: DemoLang,
): string {
  return pickLang(product.description, lang);
}

export function findProduct(id: number): DemoProductSeed | null {
  return DEMO_PRODUCTS.find((item) => item.id === id) ?? null;
}

export function productIdParam(request: DemoRequest): number {
  return Number(request.params.productId ?? 0);
}

export function formText(request: DemoRequest, name: string): string | null {
  const fromForm = request.formData?.get(name);
  if (typeof fromForm === "string") return fromForm;
  const body = request.body;
  if (body && typeof body === "object" && name in body) {
    const value = (body as Record<string, unknown>)[name];
    return value === null || value === undefined ? null : String(value);
  }
  return null;
}

export function optionsTotal(product: DemoProductSeed): number {
  return Math.round(product.price * 0.2);
}

export function productPriceFields(product: DemoProductSeed) {
  const extras = optionsTotal(product);
  return {
    basePrice: product.price,
    optionsTotalPrice: extras,
    minPrice: product.price,
    totalPrice: product.price + extras,
  };
}

export function recommendationItem(product: DemoProductSeed, lang: DemoLang) {
  return {
    id: product.id,
    name: productName(product, lang),
    description: productDescription(product, lang),
    ...productPriceFields(product),
    tagNames: product.tags,
    thumbnailUrl: product.imageUrl,
    wishCount: product.wishCount,
    averageRating: Number(product.rating.toFixed(2)),
    reviewCount: product.reviewCount,
    tourAttractionPickCount: (product.id % 4) + 1,
  };
}
