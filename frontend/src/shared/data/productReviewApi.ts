import { apiRequest } from "./apiClient";
import type { ProductReview } from "./productBrowseApi";

export const PRODUCT_REVIEW_CONTENT_MAX = 2000;
export const PRODUCT_REVIEW_RATING_MAX = 5;

export type ProductReviewInput = {
  readonly rating: number;
  readonly content: string;
};

const requestPart = (body: Record<string, number | string>): FormData => {
  const formData = new FormData();
  formData.append(
    "request",
    new Blob([JSON.stringify(body)], { type: "application/json" }),
  );
  return formData;
};

export function createProductReview(
  productId: number,
  reservationId: number,
  input: ProductReviewInput,
  accessToken: string | null,
): Promise<ProductReview> {
  return apiRequest<ProductReview>(`/products/${productId}/reviews`, {
    method: "POST",
    accessToken,
    formData: requestPart({ reservationId, ...input }),
  });
}

export function updateProductReview(
  productId: number,
  reviewId: number,
  input: ProductReviewInput,
  accessToken: string | null,
): Promise<ProductReview> {
  return apiRequest<ProductReview>(
    `/products/${productId}/reviews/${reviewId}`,
    { method: "PUT", accessToken, formData: requestPart({ ...input }) },
  );
}

export function deleteProductReview(
  productId: number,
  reviewId: number,
  accessToken: string | null,
): Promise<void> {
  return apiRequest<void>(`/products/${productId}/reviews/${reviewId}`, {
    method: "DELETE",
    accessToken,
  });
}
