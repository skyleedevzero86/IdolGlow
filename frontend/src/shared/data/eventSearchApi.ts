import { apiRequest } from "./apiClient";

export type EventSearchItem = {
  readonly globalId: string;
  readonly title: string;
  readonly originalTitle: string;
  readonly venue: string | null;
  readonly startDate: string | null;
  readonly endDate: string | null;
  readonly source: string | null;
  readonly sourceId: string | null;
};

export type EventSearchReindexResult = {
  readonly indexed: number;
  readonly stale: number;
};

const SEARCH_RESULT_LIMIT = 50;

export function searchEvents(
  query: string,
  signal?: AbortSignal,
): Promise<EventSearchItem[]> {
  return apiRequest<EventSearchItem[]>("/api/event-info/search", {
    query: { q: query, size: SEARCH_RESULT_LIMIT },
    signal,
  });
}

export function reindexEventSearch(
  accessToken: string | null,
): Promise<EventSearchReindexResult> {
  return apiRequest<EventSearchReindexResult>(
    "/api/admin/event-search/reindex",
    {
      method: "POST",
      accessToken,
    },
  );
}
