import { apiRequest } from "./apiClient";

export type EventInterestStatus = {
  readonly globalId: string | null;
  readonly interested: boolean;
};

export function fetchEventInterestStatus(
  accessToken: string,
  source: string,
  sourceId: string,
  signal?: AbortSignal,
): Promise<EventInterestStatus> {
  return apiRequest<EventInterestStatus>("/api/event-info/interests/status", {
    accessToken,
    query: { source, sourceId },
    signal,
  });
}

export type EventInterestItem = {
  readonly globalId: string;
  readonly title: string;
};

export function fetchMyEventInterests(
  accessToken: string,
): Promise<readonly EventInterestItem[]> {
  return apiRequest<readonly EventInterestItem[]>(
    "/api/event-info/interests",
    { accessToken },
  );
}

export function setEventInterest(
  accessToken: string,
  globalId: string,
  interested: boolean,
): Promise<unknown> {
  return apiRequest<unknown>(
    `/api/event-info/interests/${encodeURIComponent(globalId)}`,
    {
      method: interested ? "POST" : "DELETE",
      accessToken,
    },
  );
}
