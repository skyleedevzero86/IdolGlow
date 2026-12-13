import { apiRequest } from "./apiClient";

export const PARTNER_LOCALES = ["en", "ja", "zh"] as const;

export type PartnerSummary = {
  readonly id: number;
  readonly name: string;
  readonly locales: readonly string[];
  readonly rateLimitPerMinute: number;
  readonly enabled: boolean;
};

export type PartnerIssued = {
  readonly id: number;
  readonly name: string;
  readonly apiKey: string;
  readonly locales: readonly string[];
  readonly rateLimitPerMinute: number;
};

const BASE = "/api/admin/partners";

export function fetchPartners(
  accessToken: string | null,
): Promise<PartnerSummary[]> {
  return apiRequest<PartnerSummary[]>(BASE, { accessToken });
}

export function issuePartner(
  accessToken: string | null,
  name: string,
  locales: readonly string[],
  rateLimitPerMinute: number,
): Promise<PartnerIssued> {
  return apiRequest<PartnerIssued>(BASE, {
    method: "POST",
    accessToken,
    json: { name, locales, rateLimitPerMinute },
  });
}

export function changePartnerEnabled(
  accessToken: string | null,
  id: number,
  enabled: boolean,
): Promise<PartnerSummary> {
  return apiRequest<PartnerSummary>(`${BASE}/${id}/enabled`, {
    method: "PATCH",
    accessToken,
    json: { enabled },
  });
}
