import { DEMO_PRODUCT_PRECAUTIONS, pickLang } from "../../demoCatalog";
import type { DemoRequest } from "../../demoHttp";
import type { StoredProduct } from "./adminOpsData";

const PRECAUTIONS_MAX = 2000;

export const demoPrecautionsInput = (raw: string | null | undefined): string | null => {
  const trimmed = raw?.trim() ?? "";
  return trimmed === "" ? null : trimmed;
};

export const demoPrecautionsError = (precautions: string | null): string | null => {
  if (precautions === null) return null;
  const length = Array.from(precautions).length;
  return length > PRECAUTIONS_MAX ? `주의사항은 ${PRECAUTIONS_MAX}자 이하여야 합니다. length=${length}` : null;
};

const storedPrecautions = (product: StoredProduct): string | null =>
  product.precautions === undefined
    ? (DEMO_PRODUCT_PRECAUTIONS[product.id]?.ko ?? null)
    : product.precautions;

export const demoLocalizedPrecautions = (
  product: StoredProduct,
  request: DemoRequest,
): string | null => {
  const stored = storedPrecautions(product);
  const seed = DEMO_PRODUCT_PRECAUTIONS[product.id];
  if (stored === null || !seed || request.account?.role === "ADMIN" || seed.ko !== stored) {
    return stored;
  }
  return pickLang(seed, request.lang);
};
