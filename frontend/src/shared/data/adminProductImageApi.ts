import { apiRequest } from "./apiClient";

export type ProductImage = {
  readonly id: number;
  readonly url: string;
  readonly sortOrder: number;
  readonly originalFilename: string;
  readonly fileSize: number;
};

export const PRODUCT_IMAGE_MAX_COUNT = 10;
export const PRODUCT_IMAGE_MAX_BYTES = 10 * 1024 * 1024;
export const PRODUCT_IMAGE_ACCEPT = "image/png,image/jpeg,image/gif,image/webp";

const imagesPath = (productId: number): string =>
  `/admin/products/${productId}/images`;

export function fetchProductImages(
  accessToken: string | null,
  productId: number,
): Promise<readonly ProductImage[]> {
  return apiRequest<readonly ProductImage[]>(imagesPath(productId), {
    accessToken,
  });
}

export function uploadProductImages(
  accessToken: string | null,
  productId: number,
  files: readonly File[],
): Promise<readonly ProductImage[]> {
  const formData = new FormData();
  for (const file of files) formData.append("files", file, file.name);
  return apiRequest<readonly ProductImage[]>(imagesPath(productId), {
    method: "POST",
    accessToken,
    formData,
  });
}

export function deleteProductImage(
  accessToken: string | null,
  productId: number,
  imageId: number,
): Promise<readonly ProductImage[]> {
  return apiRequest<readonly ProductImage[]>(
    `${imagesPath(productId)}/${imageId}`,
    { method: "DELETE", accessToken },
  );
}
