import { apiRequest } from "./apiClient";

export const PRODUCT_QNA_QUESTION_MAX = 500;
export const PRODUCT_QNA_ANSWER_MAX = 1000;

export type ProductQna = {
  readonly id: number;
  readonly productId: number;
  readonly question: string | null;
  readonly secret: boolean;
  readonly answered: boolean;
  readonly answer: string | null;
  readonly authorName: string | null;
  readonly authorWithdrawn: boolean;
  readonly mine: boolean;
  readonly canEdit: boolean;
  readonly canDelete: boolean;
  readonly createdAt: string;
  readonly answeredAt: string | null;
};

export type ProductQnaPage = {
  readonly items: readonly ProductQna[];
  readonly totalCount: number;
  readonly page: number;
  readonly size: number;
  readonly hasNext: boolean;
};

export type AdminProductQna = {
  readonly id: number;
  readonly productId: number;
  readonly productName: string;
  readonly question: string;
  readonly secret: boolean;
  readonly authorName: string | null;
  readonly authorWithdrawn: boolean;
  readonly createdAt: string;
};

export type AdminProductQnaPage = {
  readonly items: readonly AdminProductQna[];
  readonly totalCount: number;
  readonly page: number;
  readonly size: number;
  readonly hasNext: boolean;
};

export type ProductQnaInput = {
  readonly question: string;
  readonly secret: boolean;
};

const ADMIN_PATH = "/admin/product-qnas";

const qnaPath = (productId: number): string => `/products/${productId}/qnas`;

export function codePointLength(text: string): number {
  return Array.from(text).length;
}

export function fetchProductQnas(
  productId: number,
  page: number,
  accessToken: string | null,
): Promise<ProductQnaPage> {
  return apiRequest<ProductQnaPage>(`${qnaPath(productId)}?page=${page}`, {
    accessToken,
  });
}

export function createProductQna(
  productId: number,
  input: ProductQnaInput,
  accessToken: string | null,
): Promise<ProductQna> {
  return apiRequest<ProductQna>(qnaPath(productId), {
    method: "POST",
    accessToken,
    json: input,
  });
}

export function updateProductQna(
  productId: number,
  qnaId: number,
  input: ProductQnaInput,
  accessToken: string | null,
): Promise<ProductQna> {
  return apiRequest<ProductQna>(`${qnaPath(productId)}/${qnaId}`, {
    method: "PUT",
    accessToken,
    json: input,
  });
}

export function deleteProductQna(
  productId: number,
  qnaId: number,
  accessToken: string | null,
): Promise<void> {
  return apiRequest<void>(`${qnaPath(productId)}/${qnaId}`, {
    method: "DELETE",
    accessToken,
  });
}

export function fetchPendingProductQnas(
  page: number,
  keyword: string,
  accessToken: string | null,
): Promise<AdminProductQnaPage> {
  const params = new URLSearchParams({ page: String(page) });
  const trimmed = keyword.trim();
  if (trimmed) params.set("keyword", trimmed);
  return apiRequest<AdminProductQnaPage>(`${ADMIN_PATH}/pending?${params}`, {
    accessToken,
  });
}

export function answerProductQna(
  qnaId: number,
  answer: string,
  accessToken: string | null,
): Promise<ProductQna> {
  return apiRequest<ProductQna>(`${ADMIN_PATH}/${qnaId}/answer`, {
    method: "POST",
    accessToken,
    json: { answer },
  });
}

export function updateProductQnaAnswer(
  qnaId: number,
  answer: string,
  accessToken: string | null,
): Promise<ProductQna> {
  return apiRequest<ProductQna>(`${ADMIN_PATH}/${qnaId}/answer`, {
    method: "PUT",
    accessToken,
    json: { answer },
  });
}
