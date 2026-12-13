import { ApiError } from './apiClient';
import type { MessageKey } from '../../ui/i18n/messages';
import { translateNow } from '../../ui/i18n/I18nProvider';
import { getApiBaseUrl } from '../../auth/authConfig';
import { acceptLanguageHeader } from '../../ui/i18n/uiLangStorage';

export type UserSurveyConceptType =
  | 'GIRL_CRUSH'
  | 'LOVELY_FRESH'
  | 'ELEGANT_GLAM'
  | 'DREAMY'
  | 'HIGHTEEN'
  | 'ETC';

function conceptOption(
  value: UserSurveyConceptType,
  labelKey: MessageKey,
): { readonly value: UserSurveyConceptType; readonly label: string } {
  return {
    value,
    get label() {
      return translateNow(labelKey);
    },
  };
}

export const USER_SURVEY_CONCEPT_OPTIONS: ReadonlyArray<{
  readonly value: UserSurveyConceptType;
  readonly label: string;
}> = [
  conceptOption('GIRL_CRUSH', 'survey.conceptOption.girlCrush'),
  conceptOption('LOVELY_FRESH', 'survey.conceptOption.lovelyFresh'),
  conceptOption('ELEGANT_GLAM', 'survey.conceptOption.elegantGlam'),
  conceptOption('DREAMY', 'survey.conceptOption.dreamy'),
  conceptOption('HIGHTEEN', 'survey.conceptOption.highteen'),
  conceptOption('ETC', 'survey.conceptOption.etc'),
];

export interface UserSurveyResponse {
  readonly id: number;
  readonly concept: UserSurveyConceptType;
  readonly idolName: string;
  readonly visitStartDate: string;
  readonly visitEndDate: string;
  readonly visitStartTime?: string | null;
  readonly visitEndTime?: string | null;
  readonly places: readonly string[];
}

export interface CreateUserSurveyBody {
  readonly concept: UserSurveyConceptType;
  readonly idolName: string;
  readonly visitStartDate: string;
  readonly visitEndDate: string;
  readonly visitStartTime?: string | null;
  readonly visitEndTime?: string | null;
  readonly places: readonly string[];
}

interface ErrorBody {
  readonly message?: string;
  readonly errorCode?: string;
  readonly error?: string;
  readonly errors?: unknown;
  readonly fieldErrors?: unknown;
}

function extractValidationMessage(input: unknown): string | null {
  if (!input) return null;
  if (Array.isArray(input)) {
    for (const item of input) {
      const found = extractValidationMessage(item);
      if (found) return found;
    }
    return null;
  }
  if (typeof input === 'object') {
    const record = input as Record<string, unknown>;
    const direct = record.defaultMessage ?? record.message ?? record.reason;
    if (typeof direct === 'string' && direct.trim()) {
      return direct.trim();
    }
    for (const value of Object.values(record)) {
      const found = extractValidationMessage(value);
      if (found) return found;
    }
  }
  return null;
}

const withAuth = (accessToken: string, headers?: HeadersInit): HeadersInit => ({
  Authorization: `Bearer ${accessToken}`,
  'Accept-Language': acceptLanguageHeader(),
  ...headers,
});

async function readSurveyError(response: Response): Promise<ApiError> {
  const fallbackKey = response.status === 400 ? 'survey.err.validation' : null;
  try {
    const body = (await response.json()) as ErrorBody;
    const serverMessage =
      body.message?.trim() ||
      body.error?.trim() ||
      (extractValidationMessage(body.errors) ?? extractValidationMessage(body.fieldErrors));
    return new ApiError(response.status, {
      serverMessage: serverMessage || null,
      errorCode: body.errorCode?.trim() || null,
      fallbackKey,
    });
  } catch {
    return new ApiError(response.status, { fallbackKey });
  }
}

export async function fetchUserSurvey(accessToken: string): Promise<UserSurveyResponse | null> {
  const response = await fetch(`${getApiBaseUrl()}/surveys`, {
    method: 'GET',
    credentials: 'include',
    cache: 'no-store',
    headers: withAuth(accessToken),
  });
  if (response.status === 204 || response.status === 404) {
    return null;
  }
  if (!response.ok) {
    throw await readSurveyError(response);
  }
  return (await response.json()) as UserSurveyResponse;
}

export async function saveUserSurvey(accessToken: string, body: CreateUserSurveyBody): Promise<{ readonly id: number }> {
  const response = await fetch(`${getApiBaseUrl()}/surveys`, {
    method: 'POST',
    credentials: 'include',
    headers: withAuth(accessToken, { 'Content-Type': 'application/json' }),
    body: JSON.stringify(body),
  });
  if (!response.ok) {
    throw await readSurveyError(response);
  }
  return (await response.json()) as { readonly id: number };
}

export async function clearUserSurveyPlaces(accessToken: string): Promise<void> {
  const response = await fetch(`${getApiBaseUrl()}/surveys/places`, {
    method: 'DELETE',
    credentials: 'include',
    headers: withAuth(accessToken),
  });
  if (!response.ok) {
    throw await readSurveyError(response);
  }
}
