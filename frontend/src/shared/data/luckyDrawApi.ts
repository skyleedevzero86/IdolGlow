import { apiRequest } from "./apiClient";

export type LuckyDrawStatus = "SCHEDULED" | "OPEN" | "CLOSED" | "DRAWN";

export interface LuckyDrawSummary {
  readonly id: number;
  readonly title: string;
  readonly prizeName: string;
  readonly prizeDescription: string;
  readonly winnerCount: number;
  readonly entryStartsAt: string;
  readonly entryEndsAt: string;
  readonly drawAt: string;
  readonly status: LuckyDrawStatus;
  readonly drawnAt: string | null;
  readonly winners: readonly string[];
}

export interface LuckyDrawMyStatus {
  readonly drawId: number;
  readonly enteredToday: boolean;
  readonly entryCount: number;
  readonly purchaseCount: number;
  readonly tickets: number;
}

export interface LuckyDrawAdminWinner {
  readonly userId: number;
  readonly nickname: string;
  readonly winnerOrder: number;
}

export interface LuckyDrawAdmin extends Omit<LuckyDrawSummary, "winners"> {
  readonly drawSeed: number | null;
  readonly entrantCount: number;
  readonly entryCount: number;
  readonly purchaseCount: number;
  readonly winners: readonly LuckyDrawAdminWinner[];
}

export interface LuckyDrawInput {
  readonly title: string;
  readonly prizeName: string;
  readonly prizeDescription: string;
  readonly winnerCount: number;
  readonly entryStartsAt: string;
  readonly entryEndsAt: string;
  readonly drawAt: string;
}

export const LUCKY_DRAW_PURCHASE_BONUS = 10;

export async function fetchCurrentLuckyDraw(): Promise<LuckyDrawSummary | null> {
  const draw = await apiRequest<LuckyDrawSummary | undefined>(
    "/lucky-draws/current",
  );
  return draw ?? null;
}

export function fetchMyLuckyDrawStatus(
  accessToken: string,
  drawId: number,
): Promise<LuckyDrawMyStatus> {
  return apiRequest<LuckyDrawMyStatus>(`/lucky-draws/${drawId}/me`, {
    accessToken,
  });
}

export function enterLuckyDraw(
  accessToken: string,
  drawId: number,
): Promise<LuckyDrawMyStatus> {
  return apiRequest<LuckyDrawMyStatus>(`/lucky-draws/${drawId}/entries`, {
    accessToken,
    method: "POST",
  });
}

export function fetchAdminLuckyDraws(
  accessToken: string,
): Promise<readonly LuckyDrawAdmin[]> {
  return apiRequest<readonly LuckyDrawAdmin[]>("/admin/lucky-draws", {
    accessToken,
    query: { page: 0, size: 50 },
  });
}

export function createAdminLuckyDraw(
  accessToken: string,
  input: LuckyDrawInput,
): Promise<LuckyDrawAdmin> {
  return apiRequest<LuckyDrawAdmin>("/admin/lucky-draws", {
    accessToken,
    method: "POST",
    json: input,
  });
}

export function updateAdminLuckyDraw(
  accessToken: string,
  drawId: number,
  input: LuckyDrawInput,
): Promise<LuckyDrawAdmin> {
  return apiRequest<LuckyDrawAdmin>(`/admin/lucky-draws/${drawId}`, {
    accessToken,
    method: "PUT",
    json: input,
  });
}

export function deleteAdminLuckyDraw(
  accessToken: string,
  drawId: number,
): Promise<void> {
  return apiRequest<void>(`/admin/lucky-draws/${drawId}`, {
    accessToken,
    method: "DELETE",
  });
}
