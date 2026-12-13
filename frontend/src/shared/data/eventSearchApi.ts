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

export function searchEvents(
  query: string,
  signal?: AbortSignal,
): Promise<EventSearchItem[]> {
  return apiRequest<EventSearchItem[]>("/api/event-info/search", {
    query: { q: query },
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
