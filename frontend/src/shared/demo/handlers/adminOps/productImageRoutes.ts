import {
  type DemoRequest,
  type DemoRoute,
  demoError,
  demoJson,
  demoNotFound,
} from "../../demoHttp";
import { productStore } from "./adminOpsData";
import { adminOnly, idParam } from "./adminOpsGuard";

type DemoProductImage = {
  readonly id: number;
  readonly url: string;
  readonly sortOrder: number;
  readonly originalFilename: string;
  readonly fileSize: number;
};

const MAX_COUNT = 10;
const MAX_BYTES = 10 * 1024 * 1024;
const NAME_MAX = 255;
const SIGNATURES: readonly (readonly (readonly [
  number,
  readonly number[],
])[])[] = [
  [[0, [0x89, 0x50, 0x4e, 0x47]]],
  [[0, [0xff, 0xd8, 0xff]]],
  [[0, [0x47, 0x49, 0x46, 0x38]]],
  [
    [0, [0x52, 0x49, 0x46, 0x46]],
    [8, [0x57, 0x45, 0x42, 0x50]],
  ],
];

const imagesByProduct = new Map<number, DemoProductImage[]>();
let nextImageId = 90000;

const isImage = (bytes: Uint8Array): boolean =>
  SIGNATURES.some((signature) =>
    signature.every(([offset, expected]) =>
      expected.every((value, index) => bytes[offset + index] === value),
    ),
  );

const cleanName = (raw: string): string => {
  const trimmed = raw.trim();
  if (!trimmed) return "image";
  return Array.from(trimmed).slice(0, NAME_MAX).join("");
};

const productExists = (productId: number): boolean =>
  productStore.read().some((item) => item.id === productId);

const listOf = (productId: number): DemoProductImage[] =>
  imagesByProduct.get(productId) ?? [];

const renumber = (images: readonly DemoProductImage[]): DemoProductImage[] =>
  images.map((image, index) => ({ ...image, sortOrder: index }));

const rejected = (code: string, message: string): Response =>
  demoError(400, code, message);

async function checkFiles(files: readonly File[]): Promise<Response | null> {
  if (files.length === 0)
    return rejected("PRODUCT_IMAGE_EMPTY", "빈 파일은 올릴 수 없습니다.");
  for (const file of files) {
    if (file.size === 0)
      return rejected("PRODUCT_IMAGE_EMPTY", "빈 파일은 올릴 수 없습니다.");
    if (file.size > MAX_BYTES)
      return rejected(
        "PRODUCT_IMAGE_TOO_LARGE",
        "이미지는 한 장에 10MB까지 올릴 수 있습니다.",
      );
    const head = new Uint8Array(await file.slice(0, 12).arrayBuffer());
    if (!isImage(head))
      return rejected(
        "PRODUCT_IMAGE_INVALID_FORMAT",
        "PNG, JPG, GIF, WEBP 이미지만 올릴 수 있습니다.",
      );
  }
  return null;
}

function listImages(request: DemoRequest): Response {
  const productId = idParam(request, "productId");
  if (!productExists(productId)) return demoNotFound();
  return demoJson(listOf(productId));
}

async function uploadImages(request: DemoRequest): Promise<Response> {
  const productId = idParam(request, "productId");
  if (!productExists(productId)) return demoNotFound();
  const files = (request.formData?.getAll("files") ?? []).filter(
    (entry): entry is File => entry instanceof File,
  );
  const problem = await checkFiles(files);
  if (problem) return problem;
  const current = listOf(productId);
  if (current.length + files.length > MAX_COUNT)
    return rejected(
      "PRODUCT_IMAGE_LIMIT_EXCEEDED",
      "상품 이미지는 10장까지 둘 수 있습니다.",
    );
  const added = files.map((file, index) => ({
    id: nextImageId++,
    url: URL.createObjectURL(file),
    sortOrder: current.length + index,
    originalFilename: cleanName(file.name),
    fileSize: file.size,
  }));
  const next = [...current, ...added];
  imagesByProduct.set(productId, next);
  return demoJson(next);
}

function deleteImage(request: DemoRequest): Response {
  const productId = idParam(request, "productId");
  if (!productExists(productId)) return demoNotFound();
  const imageId = idParam(request, "imageId");
  const current = listOf(productId);
  const target = current.find((image) => image.id === imageId);
  if (!target)
    return demoError(
      404,
      "PRODUCT_IMAGE_NOT_FOUND",
      "상품 이미지를 찾을 수 없습니다.",
    );
  URL.revokeObjectURL(target.url);
  const next = renumber(current.filter((image) => image.id !== imageId));
  imagesByProduct.set(productId, next);
  return demoJson(next);
}

export const productImageRoutes: readonly DemoRoute[] = [
  {
    method: "GET",
    path: "/admin/products/:productId/images",
    handle: adminOnly(listImages),
  },
  {
    method: "POST",
    path: "/admin/products/:productId/images",
    handle: adminOnly(uploadImages),
  },
  {
    method: "DELETE",
    path: "/admin/products/:productId/images/:imageId",
    handle: adminOnly(deleteImage),
  },
];
