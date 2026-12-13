import { apiRequest } from "./apiClient";

export type TranslationContentType =
  | "NOTICE"
  | "EVENT"
  | "PRODUCT"
  | "ARTICLE"
  | "GLOW_COMMUNITY_POST"
  | "CONTENT_COMMENT";

export type TranslationLookupStatus = "TRANSLATED" | "PENDING" | "ORIGINAL";

export type TranslationLookup = {
  readonly type: TranslationContentType;
  readonly key: string;
  readonly status: TranslationLookupStatus;
  readonly requestedLocale: string;
  readonly resolvedLocale: string;
  readonly machine: boolean;
  readonly translationId: number | null;
  readonly fields: Readonly<Record<string, string>>;
};

export type TranslationReportResult = {
  readonly translationId: number;
  readonly reportCount: number;
  readonly hidden: boolean;
};

const LOOKUP_LIMIT = 100;

export async function lookupTranslations(
  lang: string,
  items: ReadonlyArray<{
    readonly type: TranslationContentType;
    readonly key: string;
  }>,
): Promise<readonly TranslationLookup[]> {
  if (items.length === 0) return [];
  const chunks: Array<typeof items> = [];
  for (let start = 0; start < items.length; start += LOOKUP_LIMIT) {
    chunks.push(items.slice(start, start + LOOKUP_LIMIT));
  }
  const results = await Promise.all(
    chunks.map((chunk) =>
      apiRequest<TranslationLookup[]>("/api/translations/lookup", {
        method: "POST",
        query: { lang },
        json: { items: chunk },
      }),
    ),
  );
  return results.flat();
}

export async function reportTranslation(
  translationId: number,
  accessToken: string,
): Promise<TranslationReportResult> {
  return apiRequest<TranslationReportResult>(
    `/api/translations/${translationId}/reports`,
    { method: "POST", accessToken },
  );
}
