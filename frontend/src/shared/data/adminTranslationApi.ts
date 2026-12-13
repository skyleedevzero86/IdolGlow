import { apiRequest } from "./apiClient";
import type { TranslationContentType } from "./contentTranslationApi";

export type TranslationStatus = "PENDING" | "VISIBLE" | "REVIEW" | "FAILED" | "SKIPPED";

export type GlossaryMode = "FIXED" | "KEEP";

export type AdminTranslationRow = {
  readonly id: number;
  readonly type: TranslationContentType;
  readonly key: string;
  readonly locale: string;
  readonly status: TranslationStatus;
  readonly origin: string | null;
  readonly model: string | null;
  readonly promptVersion: string | null;
  readonly checkNotes: string | null;
  readonly attempts: number;
  readonly reportCount: number;
  readonly fields: Readonly<Record<string, string>>;
  readonly source: Readonly<Record<string, string>>;
};

export type TranslationSummaryRow = {
  readonly type: TranslationContentType;
  readonly locale: string;
  readonly status: TranslationStatus;
  readonly count: number;
};

export type GlossaryTerm = {
  readonly id: number;
  readonly sourceTerm: string;
  readonly locale: string;
  readonly targetTerm: string | null;
  readonly mode: GlossaryMode;
};

export const TRANSLATION_STATUSES: readonly TranslationStatus[] = ["REVIEW", "FAILED", "PENDING", "VISIBLE", "SKIPPED"];

export const TRANSLATION_TYPES: readonly TranslationContentType[] = [
  "NOTICE",
  "EVENT",
  "PRODUCT",
  "ARTICLE",
  "GLOW_COMMUNITY_POST",
  "CONTENT_COMMENT",
];

const BASE = "/api/admin/translations";

export function fetchAdminTranslations(
  accessToken: string,
  status: TranslationStatus,
  type: TranslationContentType | null,
  page: number,
  size: number,
): Promise<AdminTranslationRow[]> {
  return apiRequest<AdminTranslationRow[]>(BASE, {
    accessToken,
    query: { status, type: type ?? undefined, page, size },
  });
}

export function fetchTranslationSummary(accessToken: string): Promise<TranslationSummaryRow[]> {
  return apiRequest<TranslationSummaryRow[]>(`${BASE}/summary`, { accessToken });
}

export function fetchAdminTranslation(accessToken: string, id: number): Promise<AdminTranslationRow> {
  return apiRequest<AdminTranslationRow>(`${BASE}/${id}`, { accessToken });
}

export function approveTranslation(accessToken: string, id: number): Promise<AdminTranslationRow> {
  return apiRequest<AdminTranslationRow>(`${BASE}/${id}/approve`, { method: "POST", accessToken });
}

export function editTranslation(
  accessToken: string,
  id: number,
  fields: Readonly<Record<string, string>>,
): Promise<AdminTranslationRow> {
  return apiRequest<AdminTranslationRow>(`${BASE}/${id}`, { method: "PUT", accessToken, json: { fields } });
}

export function requeueTranslation(accessToken: string, id: number): Promise<AdminTranslationRow> {
  return apiRequest<AdminTranslationRow>(`${BASE}/${id}/requeue`, { method: "POST", accessToken });
}

export function fetchGlossary(accessToken: string): Promise<GlossaryTerm[]> {
  return apiRequest<GlossaryTerm[]>(`${BASE}/glossary`, { accessToken });
}

export function addGlossaryTerm(
  accessToken: string,
  term: {
    readonly sourceTerm: string;
    readonly mode: GlossaryMode;
    readonly locale: string | null;
    readonly targetTerm: string | null;
  },
): Promise<GlossaryTerm> {
  return apiRequest<GlossaryTerm>(`${BASE}/glossary`, { method: "POST", accessToken, json: term });
}

export function deleteGlossaryTerm(accessToken: string, id: number): Promise<void> {
  return apiRequest<void>(`${BASE}/glossary/${id}`, { method: "DELETE", accessToken });
}
