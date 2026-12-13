import { apiRequest } from "./apiClient";

export type EventMetaApplyResult =
  | "APPLIED"
  | "DUPLICATE"
  | "STALE"
  | "IGNORED";

export type EventMetaDeadLetter = {
  readonly id: number;
  readonly consumerName: string;
  readonly eventId: string;
  readonly errorType: string | null;
  readonly failedAt: string;
  readonly reprocessedAt: string | null;
};

export type EventMetaDeadLetterReprocessed = {
  readonly deadLetter: EventMetaDeadLetter;
  readonly result: EventMetaApplyResult;
};

export type EventExternalId = {
  readonly scheme: string;
  readonly id: string;
};

const DEAD_LETTER_BASE = "/api/admin/event-meta/dead-letters";

const externalIdBase = (globalId: string): string =>
  `/api/admin/events/${encodeURIComponent(globalId)}/external-ids`;

export function fetchEventMetaDeadLetters(
  accessToken: string | null,
  pendingOnly: boolean,
): Promise<EventMetaDeadLetter[]> {
  return apiRequest<EventMetaDeadLetter[]>(DEAD_LETTER_BASE, {
    accessToken,
    query: { pendingOnly: String(pendingOnly) },
  });
}

export function reprocessEventMetaDeadLetter(
  accessToken: string | null,
  id: number,
): Promise<EventMetaDeadLetterReprocessed> {
  return apiRequest<EventMetaDeadLetterReprocessed>(
    `${DEAD_LETTER_BASE}/${id}/reprocess`,
    {
      method: "POST",
      accessToken,
    },
  );
}

export function fetchEventExternalIds(
  accessToken: string | null,
  globalId: string,
): Promise<EventExternalId[]> {
  return apiRequest<EventExternalId[]>(externalIdBase(globalId), {
    accessToken,
  });
}

export function attachEventExternalId(
  accessToken: string | null,
  globalId: string,
  scheme: string,
  externalId: string,
): Promise<EventExternalId> {
  return apiRequest<EventExternalId>(externalIdBase(globalId), {
    method: "POST",
    accessToken,
    json: { scheme, externalId },
  });
}

export function detachEventExternalId(
  accessToken: string | null,
  globalId: string,
  scheme: string,
  externalId: string,
): Promise<void> {
  return apiRequest<void>(
    `${externalIdBase(globalId)}/${encodeURIComponent(scheme)}/${encodeURIComponent(externalId)}`,
    { method: "DELETE", accessToken },
  );
}
