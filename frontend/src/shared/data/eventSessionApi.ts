import { apiRequest } from "./apiClient";

export type EventSessionStatus = "SCHEDULED" | "CANCELLED";

export type EventSessionItem = {
  readonly startsAt: string;
  readonly status: EventSessionStatus;
};

export type EventSessionsOfSource = {
  readonly globalId: string | null;
  readonly sessions: readonly EventSessionItem[];
};

export function fetchEventSessions(
  source: string,
  sourceId: string,
  signal?: AbortSignal,
): Promise<EventSessionsOfSource> {
  return apiRequest<EventSessionsOfSource>("/api/event-info/sessions", {
    query: { source, sourceId },
    signal,
  });
}
