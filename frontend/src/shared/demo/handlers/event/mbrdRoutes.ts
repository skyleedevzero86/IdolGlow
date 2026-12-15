import { demoIso } from "../../demoClock";
import {
  type DemoRequest,
  type DemoRoute,
  demoError,
  demoForbidden,
  demoJson,
  demoNoContent,
  demoNotFound,
  queryNumber,
  readJsonBody,
} from "../../demoHttp";
import { demoImage } from "../../demoImages";
import { nextDemoId, readDemoState, writeDemoState } from "../../demoStore";
import {
  type DemoMbrdDocument,
  type DemoMbrdStatus,
  seedMbrdDocuments,
} from "./mbrdSeeds";

const DOCS_KEY = "event-mbrd-documents";

export const readMbrdDocuments = (): DemoMbrdDocument[] =>
  readDemoState<DemoMbrdDocument[]>(DOCS_KEY, seedMbrdDocuments);

const writeDocs = (docs: readonly DemoMbrdDocument[]): void =>
  writeDemoState<readonly DemoMbrdDocument[]>(DOCS_KEY, docs);

const summaryOf = (doc: DemoMbrdDocument) => ({
  documentId: doc.documentId,
  title: doc.title,
  author: doc.author,
  introduction: doc.introduction,
  thumbnailImageUrl: doc.thumbnailImageUrl,
  tags: doc.tags,
  status: doc.status,
  updatedAt: doc.updatedAt,
  viewCount: doc.viewCount,
});

const isAdmin = (request: DemoRequest): boolean =>
  request.account?.role === "ADMIN";

const byNewest = (left: DemoMbrdDocument, right: DemoMbrdDocument): number =>
  right.updatedAt.localeCompare(left.updatedAt);

const listDocuments = (request: DemoRequest): Response => {
  const page = Math.max(0, queryNumber(request, "page", 0));
  const size = Math.max(1, queryNumber(request, "size", 20));
  const status = request.query.get("status") ?? "published";
  const keyword = (request.query.get("query") ?? "").trim().toLowerCase();
  const filtered = readMbrdDocuments()
    .filter((doc) => (status === "all" ? true : doc.status === status))
    .filter((doc) => (status === "draft" ? isAdmin(request) : true))
    .filter(
      (doc) =>
        !keyword ||
        `${doc.title} ${doc.introduction ?? ""} ${doc.tags.join(" ")}`
          .toLowerCase()
          .includes(keyword),
    )
    .sort(byNewest);
  return demoJson({
    content: filtered.slice(page * size, page * size + size).map(summaryOf),
    page,
    size,
    totalElements: filtered.length,
    totalPages: Math.max(1, Math.ceil(filtered.length / size)),
  });
};

const findDoc = (
  predicate: (doc: DemoMbrdDocument) => boolean,
): DemoMbrdDocument | undefined => readMbrdDocuments().find(predicate);

const getDocument = (request: DemoRequest): Response => {
  const doc = findDoc((item) => item.documentId === request.params.documentId);
  return doc ? demoJson(doc) : demoNotFound();
};

const getBySlug = (request: DemoRequest): Response => {
  const doc = findDoc((item) => item.urlSlug === request.params.urlSlug);
  return doc ? demoJson(doc) : demoNotFound();
};

const recordView = (request: DemoRequest): Response => {
  writeDocs(
    readMbrdDocuments().map((doc) =>
      doc.documentId === request.params.documentId
        ? { ...doc, viewCount: doc.viewCount + 1 }
        : doc,
    ),
  );
  return demoNoContent();
};

type DraftInput = {
  readonly documentId: string | null;
  readonly title: string;
  readonly author: string;
  readonly markdown: string;
  readonly tags: readonly string[];
  readonly urlSlug: string | null;
  readonly introduction: string | null;
  readonly thumbnailImageUrl: string | null;
  readonly status: string;
};

const toStatus = (value: string | undefined): DemoMbrdStatus =>
  value === "draft" ? "draft" : "published";

const upsertDocument = (input: Partial<DraftInput>): DemoMbrdDocument => {
  const docs = readMbrdDocuments();
  const existing = docs.find((doc) => doc.documentId === input.documentId);
  const documentId = existing?.documentId ?? `doc-${nextDemoId("event-mbrd")}`;
  const saved: DemoMbrdDocument = {
    documentId,
    title: input.title?.trim() || existing?.title || "제목 없음",
    author: input.author?.trim() || existing?.author || "IdolGlow 운영팀",
    markdown: input.markdown ?? existing?.markdown ?? "",
    tags: input.tags ?? existing?.tags ?? [],
    urlSlug: input.urlSlug ?? existing?.urlSlug ?? documentId,
    introduction: input.introduction ?? existing?.introduction ?? null,
    thumbnailImageUrl:
      input.thumbnailImageUrl ?? existing?.thumbnailImageUrl ?? null,
    status: toStatus(input.status),
    updatedAt: demoIso(0, new Date().getHours(), new Date().getMinutes()),
    viewCount: existing?.viewCount ?? 0,
  };
  writeDocs(
    existing
      ? docs.map((doc) => (doc.documentId === documentId ? saved : doc))
      : [saved, ...docs],
  );
  return saved;
};

const saveDraft = (request: DemoRequest): Response => {
  if (!isAdmin(request)) return demoForbidden();
  return demoJson(upsertDocument(readJsonBody<DraftInput>(request)));
};

const deleteDocument = (request: DemoRequest): Response => {
  if (!isAdmin(request)) return demoForbidden();
  const docs = readMbrdDocuments();
  if (!docs.some((doc) => doc.documentId === request.params.documentId))
    return demoNotFound();
  writeDocs(docs.filter((doc) => doc.documentId !== request.params.documentId));
  return demoNoContent();
};

const readAsDataUrl = (file: File): Promise<string> =>
  new Promise((resolve) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result));
    reader.onerror = () => resolve(demoImage("IMAGE", 3));
    reader.readAsDataURL(file);
  });

type StoredUpload = {
  readonly url: string;
  readonly objectKey: string;
  readonly contentType: string;
  readonly size: number;
};

const storeUpload = async (
  request: DemoRequest,
  folder: string,
): Promise<StoredUpload> => {
  const file = request.formData?.get("file");
  const isSmallFile = file instanceof File && file.size < 300_000;
  const url = isSmallFile ? await readAsDataUrl(file) : demoImage("IMAGE", 4);
  const name = file instanceof File ? file.name : "upload.svg";
  return {
    url,
    objectKey: `${folder}/${Date.now()}-${name}`,
    contentType:
      file instanceof File && file.type ? file.type : "image/svg+xml",
    size: file instanceof File ? file.size : 0,
  };
};

const uploadImage = async (request: DemoRequest): Promise<Response> => {
  if (!request.account) return demoForbidden();
  const stored = await storeUpload(request, "mbrd/editor");
  return demoJson({
    imageUrl: stored.url,
    storedFileName: stored.objectKey.split("/").pop() ?? "upload.svg",
    size: stored.size,
  });
};

const editorImage = (request: DemoRequest): Response => {
  const svg = demoImage(`IMAGE ${request.params.assetId}`.slice(0, 24), 5);
  const markup = decodeURIComponent(svg.slice(svg.indexOf(",") + 1));
  return new Response(markup, {
    status: 200,
    headers: { "Content-Type": "image/svg+xml" },
  });
};

const adminEventList = (request: DemoRequest): Response => {
  if (!isAdmin(request)) return demoForbidden();
  const page = Math.max(1, queryNumber(request, "page", 1));
  const size = Math.min(50, Math.max(1, queryNumber(request, "size", 10)));
  const status = (request.query.get("status") ?? "published")
    .trim()
    .toLowerCase();
  const keyword = (request.query.get("query") ?? "").trim().toLowerCase();
  const filtered = readMbrdDocuments()
    .filter((doc) => status === "all" || doc.status === status)
    .filter(
      (doc) =>
        !keyword ||
        `${doc.title} ${doc.introduction ?? ""} ${doc.tags.join(" ")}`
          .toLowerCase()
          .includes(keyword),
    )
    .sort(byNewest);
  return demoJson({
    items: filtered.slice((page - 1) * size, page * size).map(summaryOf),
    page,
    size,
    totalElements: filtered.length,
    totalPages: Math.max(1, Math.ceil(filtered.length / size)),
  });
};

const adminEventDetail = (request: DemoRequest): Response => {
  if (!isAdmin(request)) return demoForbidden();
  return getDocument(request);
};

const adminEventUpsert = (request: DemoRequest): Response => {
  if (!isAdmin(request)) return demoForbidden();
  const input = readJsonBody<DraftInput>(request);
  const missing =
    !input.title?.trim() || !input.author?.trim() || !input.markdown?.trim();
  if (missing)
    return demoError(
      400,
      "INVALID_INPUT",
      "제목, 작성자, 본문을 입력해 주세요.",
    );
  if ((input.title ?? "").length > 120)
    return demoError(
      400,
      "INVALID_INPUT",
      "제목은 120자 이하로 입력해 주세요.",
    );
  if (
    input.documentId &&
    !readMbrdDocuments().some((doc) => doc.documentId === input.documentId)
  )
    return demoNotFound();
  return demoJson(upsertDocument(input), 201);
};

const adminEventUpload = async (request: DemoRequest): Promise<Response> => {
  if (!isAdmin(request)) return demoForbidden();
  return demoJson(await storeUpload(request, "site-content/events"));
};

const bootstrap = (request: DemoRequest): Response =>
  demoJson({
    author: request.account?.nickname ?? "IdolGlow 운영팀",
    documents: readMbrdDocuments().slice(0, 5).map(summaryOf),
  });

export const mbrdRoutes: readonly DemoRoute[] = [
  { method: "GET", path: "/api/mbrd/editor/documents", handle: listDocuments },
  { method: "GET", path: "/api/mbrd/editor/bootstrap", handle: bootstrap },
  {
    method: "GET",
    path: "/api/mbrd/editor/documents/slug/:urlSlug",
    handle: getBySlug,
  },
  {
    method: "GET",
    path: "/api/mbrd/editor/documents/:documentId",
    handle: getDocument,
  },
  {
    method: "POST",
    path: "/api/mbrd/editor/documents/:documentId/view",
    handle: recordView,
  },
  {
    method: "DELETE",
    path: "/api/mbrd/editor/documents/:documentId",
    handle: deleteDocument,
  },
  { method: "POST", path: "/api/mbrd/editor/draft", handle: saveDraft },
  { method: "POST", path: "/api/mbrd/editor/images", handle: uploadImage },
  {
    method: "GET",
    path: "/api/mbrd/editor/images/:assetId",
    handle: editorImage,
  },
  { method: "GET", path: "/api/admin/events", handle: adminEventList },
  {
    method: "POST",
    path: "/api/admin/events/uploads/images",
    handle: adminEventUpload,
  },
  { method: "POST", path: "/api/admin/events", handle: adminEventUpsert },
  {
    method: "GET",
    path: "/api/admin/events/:documentId",
    handle: adminEventDetail,
  },
  {
    method: "DELETE",
    path: "/api/admin/events/:documentId",
    handle: deleteDocument,
  },
];
