import { getApiBaseUrl } from '../../auth/authConfig';
import { acceptLanguageHeader } from '../../ui/i18n/uiLangStorage';
import { readApiError } from './apiClient';

export type OpsChangeStatus = 'REQUESTED' | 'APPROVED' | 'REJECTED' | 'APPLIED' | 'REVERTED';

export interface OpsChangeItem {
  readonly id: number;
  readonly type: string;
  readonly target: string;
  readonly payload: string;
  readonly requestedBy: string;
  readonly requestedByKind: string;
  readonly status: OpsChangeStatus;
  readonly beforeSnapshot: string | null;
  readonly approvedBy: string | null;
  readonly appliedAt: string | null;
}

const withHeaders = (accessToken: string | null, json = false): HeadersInit => ({
  ...(accessToken ? { Authorization: `Bearer ${accessToken}` } : {}),
  'Accept-Language': acceptLanguageHeader(),
  ...(json ? { 'Content-Type': 'application/json' } : {}),
});

async function requestJson<T>(path: string, init: RequestInit): Promise<T> {
  const response = await fetch(`${getApiBaseUrl()}${path}`, { ...init, credentials: 'include' });
  if (!response.ok) {
    throw await readApiError(response);
  }
  return (await response.json()) as T;
}

export function fetchOpsChanges(accessToken: string | null): Promise<OpsChangeItem[]> {
  return requestJson<OpsChangeItem[]>('/admin/ops-changes', {
    method: 'GET',
    headers: withHeaders(accessToken),
    cache: 'no-store',
  });
}

export interface AdminAuditTopAction {
  readonly rank: number;
  readonly actionCode: string;
  readonly count: number;
}

export interface AdminAuditTop {
  readonly basis: string;
  readonly actions: readonly AdminAuditTopAction[];
  readonly automationActionCode: string | null;
  readonly automationReason: string;
}

export function fetchAdminAuditTop(accessToken: string | null): Promise<AdminAuditTop> {
  return requestJson<AdminAuditTop>('/admin/operations/audit-logs/top', {
    method: 'GET',
    headers: withHeaders(accessToken),
    cache: 'no-store',
  });
}

export function createEventMatchMerge(
  accessToken: string | null,
  source: string,
  sourceId: string,
  globalId: string,
): Promise<OpsChangeItem> {
  return requestJson<OpsChangeItem>('/admin/ops-changes', {
    method: 'POST',
    headers: withHeaders(accessToken, true),
    body: JSON.stringify({
      type: 'EVENT_MATCH_MERGE',
      target: `${source}|${sourceId}`,
      payload: JSON.stringify({ globalId }),
      requestedByKind: 'USER',
    }),
  });
}

export function createEventMasterMerge(
  accessToken: string | null,
  fromGlobalId: string,
  intoGlobalId: string,
): Promise<OpsChangeItem> {
  return requestJson<OpsChangeItem>('/admin/ops-changes', {
    method: 'POST',
    headers: withHeaders(accessToken, true),
    body: JSON.stringify({
      type: 'EVENT_MASTER_MERGE',
      target: fromGlobalId,
      payload: JSON.stringify({ intoGlobalId }),
      requestedByKind: 'USER',
    }),
  });
}

export function postOpsAction(
  accessToken: string | null,
  requestId: number,
  action: 'approve' | 'reject' | 'apply' | 'revert',
): Promise<OpsChangeItem> {
  return requestJson<OpsChangeItem>(`/admin/ops-changes/${requestId}/${action}`, {
    method: 'POST',
    headers: withHeaders(accessToken),
  });
}

export interface EventMatchConflict {
  readonly source: string;
  readonly contentId: string;
  readonly title: string;
  readonly startDate: string | null;
  readonly endDate: string | null;
  readonly venue: string | null;
  readonly matchStatus: string;
  readonly globalId: string | null;
}

export interface EventMatchConflictPage {
  readonly items: readonly EventMatchConflict[];
  readonly totalCount: number;
  readonly page: number;
  readonly size: number;
}

export interface EventMatchComparison {
  readonly left: EventMatchConflict;
  readonly right: EventMatchConflict;
  readonly sameNormalizedTitle: boolean;
  readonly periodsOverlap: boolean;
  readonly sameVenue: boolean;
  readonly reason: string;
}

export const eventMatchTarget = (item: EventMatchConflict): string => `${item.source}|${item.contentId}`;

export function fetchEventMatchConflicts(accessToken: string | null, page: number): Promise<EventMatchConflictPage> {
  return requestJson<EventMatchConflictPage>(`/api/admin/event-matches?page=${page}`, {
    method: 'GET',
    headers: withHeaders(accessToken),
    cache: 'no-store',
  });
}

export function fetchEventMatchComparison(
  accessToken: string | null,
  left: string,
  right: string,
): Promise<EventMatchComparison> {
  const query = new URLSearchParams({ left, right });
  return requestJson<EventMatchComparison>(`/api/admin/event-matches/compare?${query.toString()}`, {
    method: 'GET',
    headers: withHeaders(accessToken),
    cache: 'no-store',
  });
}
