import {
  type DemoRequest,
  type DemoRoute,
  demoForbidden,
  demoUnauthorized,
} from "../../demoHttp";
import { demoImage } from "../../demoImages";

export const STATE_PREFIX = "admincontent-";

export type DemoHandler = DemoRoute["handle"];

export function adminOnly(handle: DemoHandler): DemoHandler {
  return (request: DemoRequest) => {
    if (!request.account) return demoUnauthorized();
    if (request.account.role !== "ADMIN") return demoForbidden();
    return handle(request);
  };
}

export type OneBasedPage<T> = {
  readonly items: readonly T[];
  readonly page: number;
  readonly size: number;
  readonly totalElements: number;
  readonly totalPages: number;
  readonly hasNext: boolean;
};

export function oneBasedPage<T>(
  items: readonly T[],
  page: number,
  size: number,
): OneBasedPage<T> {
  const safePage = Math.max(1, page);
  const safeSize = Math.max(1, size);
  const start = (safePage - 1) * safeSize;
  return {
    items: items.slice(start, start + safeSize),
    page: safePage,
    size: safeSize,
    totalElements: items.length,
    totalPages: Math.max(1, Math.ceil(items.length / safeSize)),
    hasNext: start + safeSize < items.length,
  };
}

export function containsKeyword(
  keyword: string | null,
  values: readonly (string | null | undefined)[],
): boolean {
  const needle = keyword?.trim().toLowerCase();
  if (!needle) return true;
  return values.some((value) => value?.toLowerCase().includes(needle));
}

const readFileAsDataUrl = (file: File): Promise<string> =>
  new Promise((resolve) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result));
    reader.onerror = () => resolve(demoImage("IdolGlow", 3));
    reader.readAsDataURL(file);
  });

export type DemoUploadResult = {
  readonly url: string;
  readonly objectKey: string;
  readonly contentType: string;
  readonly size: number;
};

const MAX_INLINE_IMAGE_BYTES = 350_000;

export async function demoUpload(
  request: DemoRequest,
  folder: string,
): Promise<DemoUploadResult> {
  const file = request.formData?.get("file");
  const name = file instanceof File ? file.name : "image.svg";
  const inline =
    file instanceof File &&
    file.type.startsWith("image/") &&
    file.size <= MAX_INLINE_IMAGE_BYTES;
  const url = inline
    ? await readFileAsDataUrl(file)
    : demoImage(name, name.length);
  return {
    url,
    objectKey: `idolglow/${folder}/${Date.now()}-${name}`,
    contentType:
      file instanceof File && file.type ? file.type : "image/svg+xml",
    size: file instanceof File ? file.size : url.length,
  };
}

export function stringField(value: unknown, fallback: string): string {
  return typeof value === "string" ? value : fallback;
}

export function numberField(value: unknown, fallback: number): number {
  return typeof value === "number" && Number.isFinite(value) ? value : fallback;
}

export function stringList(value: unknown): readonly string[] {
  return Array.isArray(value)
    ? value.filter((item): item is string => typeof item === "string")
    : [];
}
