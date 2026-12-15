import { DEMO_PRODUCT_PRECAUTIONS, DEMO_PRODUCTS, pickLang } from "../../demoCatalog";
import { findDemoProductSeed } from "../../demoEventCatalog";
import {
  type DemoLang,
  type DemoRequest,
  type DemoRoute,
  demoError,
  demoForbidden,
  demoJson,
  demoNoContent,
  demoNotFound,
  demoUnauthorized,
  queryNumber,
  readJsonBody,
} from "../../demoHttp";
import { nextDemoId, readDemoState, writeDemoState } from "../../demoStore";
import { festivalTitle, writeFestivalTitleOverride } from "./festivalRoutes";
import { DEMO_FESTIVALS } from "./festivalSeeds";
import { readMbrdDocuments } from "./mbrdRoutes";
import { seedDocTranslation } from "./mbrdSeeds";

type ContentType =
  | "NOTICE"
  | "EVENT"
  | "PRODUCT"
  | "ARTICLE"
  | "GLOW_COMMUNITY_POST"
  | "CONTENT_COMMENT";

type Fields = Readonly<Record<string, string>>;

const LOCALES: readonly DemoLang[] = ["en", "ja", "zh"];

const toLang = (value: string | null): DemoLang => {
  const primary = (value ?? "").slice(0, 2).toLowerCase();
  return primary === "en" || primary === "ja" || primary === "zh"
    ? primary
    : "ko";
};

const hashId = (text: string): number => {
  let hash = 7;
  for (const char of text) hash = (hash * 31 + char.charCodeAt(0)) % 900_000;
  return hash + 100_000;
};

const docFields = (
  key: string,
  lang: DemoLang,
): { source: Fields; fields: Fields } | null => {
  const doc = readMbrdDocuments().find((item) => item.documentId === key);
  if (!doc) return null;
  const source: Fields = {
    title: doc.title,
    introduction: doc.introduction ?? "",
    body: doc.markdown,
  };
  const seeded = seedDocTranslation(key, lang);
  const ko = seedDocTranslation(key, "ko");
  if (seeded && ko && ko.title === doc.title) {
    return {
      source,
      fields: {
        title: seeded.title,
        introduction: seeded.introduction,
        body: seeded.body,
      },
    };
  }
  const tag = `[${lang.toUpperCase()}]`;
  return {
    source,
    fields: {
      title: `${tag} ${doc.title}`,
      introduction: `${tag} ${doc.introduction ?? ""}`,
      body: doc.markdown,
    },
  };
};

const productFields = (
  key: string,
  lang: DemoLang,
): { source: Fields; fields: Fields } | null => {
  const product = findDemoProductSeed(Number(key));
  if (!product) return null;
  const precautions = DEMO_PRODUCT_PRECAUTIONS[product.id];
  return {
    source: {
      name: product.name.ko,
      description: product.description.ko,
      ...(precautions ? { precautions: precautions.ko } : {}),
    },
    fields: {
      name: pickLang(product.name, lang),
      description: pickLang(product.description, lang),
      ...(precautions ? { precautions: pickLang(precautions, lang) } : {}),
    },
  };
};

const resolveFields = (
  type: ContentType,
  key: string,
  lang: DemoLang,
): { source: Fields; fields: Fields } | null => {
  if (type === "NOTICE" || type === "EVENT") return docFields(key, lang);
  if (type === "PRODUCT") return productFields(key, lang);
  return null;
};

type LookupItem = { readonly type: ContentType; readonly key: string };

const lookupOne = (item: LookupItem, lang: DemoLang) => {
  const resolved =
    lang === "ko" ? null : resolveFields(item.type, String(item.key), lang);
  return {
    type: item.type,
    key: String(item.key),
    status: resolved ? "TRANSLATED" : "ORIGINAL",
    requestedLocale: lang,
    resolvedLocale: resolved ? lang : "ko",
    machine: true,
    translationId: resolved ? hashId(`${item.type}|${item.key}|${lang}`) : null,
    fields: resolved?.fields ?? {},
  };
};

const lookup = (request: DemoRequest): Response => {
  const lang = toLang(request.query.get("lang"));
  const body = readJsonBody<{ items: readonly LookupItem[] }>(request);
  return demoJson((body.items ?? []).map((item) => lookupOne(item, lang)));
};

const REPORTS_KEY = "event-translation-reports";

const report = (request: DemoRequest): Response => {
  if (!request.account) return demoUnauthorized();
  const translationId = Number(request.params.translationId);
  const counts = readDemoState<Record<string, number>>(REPORTS_KEY, () => ({}));
  const reportCount = (counts[String(translationId)] ?? 0) + 1;
  writeDemoState(REPORTS_KEY, {
    ...counts,
    [String(translationId)]: reportCount,
  });
  return demoJson({ translationId, reportCount, hidden: reportCount >= 3 });
};

type Status = "PENDING" | "VISIBLE" | "REVIEW" | "FAILED" | "SKIPPED";

type AdminRow = {
  readonly id: number;
  readonly type: ContentType;
  readonly key: string;
  readonly locale: string;
  readonly status: Status;
  readonly origin: string | null;
  readonly model: string | null;
  readonly promptVersion: string | null;
  readonly checkNotes: string | null;
  readonly attempts: number;
  readonly reportCount: number;
  readonly fields: Fields;
  readonly source: Fields;
};

const STATUS_CYCLE: readonly Status[] = [
  "VISIBLE",
  "REVIEW",
  "VISIBLE",
  "FAILED",
  "PENDING",
  "VISIBLE",
  "SKIPPED",
];

const seedRows = (): AdminRow[] => {
  const keys: LookupItem[] = [
    ...readMbrdDocuments().map((doc) => ({
      type: (doc.tags.includes("notice-board")
        ? "NOTICE"
        : "EVENT") as ContentType,
      key: doc.documentId,
    })),
    ...DEMO_PRODUCTS.slice(0, 4).map((product) => ({
      type: "PRODUCT" as ContentType,
      key: String(product.id),
    })),
  ];
  return keys.flatMap((item, itemIndex) =>
    LOCALES.map((locale, localeIndex) => {
      const status =
        STATUS_CYCLE[(itemIndex + localeIndex) % STATUS_CYCLE.length];
      const resolved = resolveFields(item.type, item.key, locale);
      return {
        id: 5000 + itemIndex * 3 + localeIndex,
        type: item.type,
        key: item.key,
        locale,
        status,
        origin:
          status === "VISIBLE" && localeIndex === 0 ? "MANUAL" : "MACHINE",
        model: "gemma-3-12b",
        promptVersion: "v3",
        checkNotes:
          status === "REVIEW"
            ? "용어집 확인 필요"
            : status === "FAILED"
              ? "응답 시간 초과"
              : null,
        attempts: status === "FAILED" ? 3 : 1,
        reportCount: status === "REVIEW" ? 1 : 0,
        fields:
          status === "PENDING" || status === "FAILED"
            ? {}
            : (resolved?.fields ?? {}),
        source: resolved?.source ?? {},
      };
    }),
  );
};

const ROWS_KEY = "event-admin-translations";

const readRows = (): AdminRow[] =>
  readDemoState<AdminRow[]>(ROWS_KEY, seedRows);

const isAdmin = (request: DemoRequest): boolean =>
  request.account?.role === "ADMIN";

const adminList = (request: DemoRequest): Response => {
  if (!isAdmin(request)) return demoForbidden();
  const status = request.query.get("status");
  const type = request.query.get("type");
  const page = Math.max(0, queryNumber(request, "page", 0));
  const size = Math.max(1, queryNumber(request, "size", 20));
  const rows = readRows().filter(
    (row) => (!status || row.status === status) && (!type || row.type === type),
  );
  return demoJson(rows.slice(page * size, page * size + size));
};

const summary = (request: DemoRequest): Response => {
  if (!isAdmin(request)) return demoForbidden();
  const counts = new Map<
    string,
    { type: ContentType; locale: string; status: Status; count: number }
  >();
  for (const row of readRows()) {
    const id = `${row.type}|${row.locale}|${row.status}`;
    const current = counts.get(id);
    counts.set(id, {
      type: row.type,
      locale: row.locale,
      status: row.status,
      count: (current?.count ?? 0) + 1,
    });
  }
  return demoJson(Array.from(counts.values()));
};

const updateRow = (
  request: DemoRequest,
  change: (row: AdminRow) => AdminRow,
): Response => {
  if (!isAdmin(request)) return demoForbidden();
  const id = Number(request.params.id);
  const rows = readRows();
  const target = rows.find((row) => row.id === id);
  if (!target) return demoNotFound();
  const updated = change(target);
  writeDemoState(
    ROWS_KEY,
    rows.map((row) => (row.id === id ? updated : row)),
  );
  return demoJson(updated);
};

const getRow = (request: DemoRequest): Response => {
  if (!isAdmin(request)) return demoForbidden();
  const row = readRows().find((item) => item.id === Number(request.params.id));
  return row ? demoJson(row) : demoNotFound();
};

const editRow = (request: DemoRequest): Response => {
  const body = readJsonBody<{ fields: Fields }>(request);
  return updateRow(request, (row) => ({
    ...row,
    fields: body.fields ?? row.fields,
    status: "VISIBLE",
    origin: "MANUAL",
  }));
};

type GlossaryTerm = {
  readonly id: number;
  readonly sourceTerm: string;
  readonly locale: string;
  readonly targetTerm: string | null;
  readonly mode: "FIXED" | "KEEP";
};

const GLOSSARY_KEY = "event-glossary";

const seedGlossary = (): GlossaryTerm[] => [
  {
    id: 1,
    sourceTerm: "IdolGlow",
    locale: "*",
    targetTerm: null,
    mode: "KEEP",
  },
  {
    id: 2,
    sourceTerm: "응원봉",
    locale: "en",
    targetTerm: "lightstick",
    mode: "FIXED",
  },
  {
    id: 3,
    sourceTerm: "응원봉",
    locale: "ja",
    targetTerm: "ペンライト",
    mode: "FIXED",
  },
  {
    id: 4,
    sourceTerm: "한복",
    locale: "zh",
    targetTerm: "韩服",
    mode: "FIXED",
  },
];

const readGlossary = (): GlossaryTerm[] =>
  readDemoState<GlossaryTerm[]>(GLOSSARY_KEY, seedGlossary);

const addGlossary = (request: DemoRequest): Response => {
  if (!isAdmin(request)) return demoForbidden();
  const body = readJsonBody<{
    sourceTerm: string;
    mode: string;
    locale: string | null;
    targetTerm: string | null;
  }>(request);
  if (!body.sourceTerm?.trim())
    return demoError(400, "INVALID_INPUT", "원문 용어를 입력해 주세요.");
  const term: GlossaryTerm = {
    id: nextDemoId("event-glossary", 100),
    sourceTerm: body.sourceTerm.trim(),
    locale: body.locale ?? "*",
    targetTerm: body.targetTerm ?? null,
    mode: body.mode === "KEEP" ? "KEEP" : "FIXED",
  };
  writeDemoState(GLOSSARY_KEY, [...readGlossary(), term]);
  return demoJson(term);
};

const deleteGlossary = (request: DemoRequest): Response => {
  if (!isAdmin(request)) return demoForbidden();
  writeDemoState(
    GLOSSARY_KEY,
    readGlossary().filter((term) => term.id !== Number(request.params.id)),
  );
  return demoNoContent();
};

const putEventTranslation = (request: DemoRequest): Response => {
  if (!isAdmin(request)) return demoForbidden();
  const locale = toLang(request.params.locale);
  const title = readJsonBody<{ title: string }>(request).title?.trim() ?? "";
  if (locale === "ko" || !title)
    return demoError(400, "INVALID_INPUT", "언어와 제목을 확인해 주세요.");
  if (!writeFestivalTitleOverride(request.params.globalId, locale, title))
    return demoNotFound();
  const seed = DEMO_FESTIVALS.find(
    (item) => item.globalId === request.params.globalId,
  );
  return demoJson({
    globalId: request.params.globalId,
    locale,
    title: seed ? festivalTitle(seed, locale) : title,
    origin: "MANUAL",
  });
};

export const translationRoutes: readonly DemoRoute[] = [
  { method: "POST", path: "/api/translations/lookup", handle: lookup },
  {
    method: "POST",
    path: "/api/translations/:translationId/reports",
    handle: report,
  },
  { method: "GET", path: "/api/admin/translations", handle: adminList },
  { method: "GET", path: "/api/admin/translations/summary", handle: summary },
  {
    method: "GET",
    path: "/api/admin/translations/glossary",
    handle: (r) => (isAdmin(r) ? demoJson(readGlossary()) : demoForbidden()),
  },
  {
    method: "POST",
    path: "/api/admin/translations/glossary",
    handle: addGlossary,
  },
  {
    method: "DELETE",
    path: "/api/admin/translations/glossary/:id",
    handle: deleteGlossary,
  },
  { method: "GET", path: "/api/admin/translations/:id", handle: getRow },
  { method: "PUT", path: "/api/admin/translations/:id", handle: editRow },
  {
    method: "POST",
    path: "/api/admin/translations/:id/approve",
    handle: (r) => updateRow(r, (row) => ({ ...row, status: "VISIBLE" })),
  },
  {
    method: "POST",
    path: "/api/admin/translations/:id/requeue",
    handle: (r) =>
      updateRow(r, (row) => ({
        ...row,
        status: "PENDING",
        attempts: row.attempts + 1,
        fields: {},
      })),
  },
  {
    method: "PUT",
    path: "/api/admin/events/:globalId/translations/:locale",
    handle: putEventTranslation,
  },
];
