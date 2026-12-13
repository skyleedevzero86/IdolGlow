import { getApiBaseUrl } from "../../auth/authConfig";
import { refreshExpiredSession } from "../../auth/sessionRefresh";
import { translateNow } from "../../ui/i18n/I18nProvider";
import { MESSAGES, type MessageKey } from "../../ui/i18n/messages";
import { acceptLanguageHeader, readUiLang } from "../../ui/i18n/uiLangStorage";

export type ApiErrorDetail = {
  readonly serverMessage?: string | null;
  readonly errorCode?: string | null;
  readonly fallbackKey?: MessageKey | null;
};

const isMessageKey = (value: string): value is MessageKey =>
  value in MESSAGES.ko;

const statusFallbackKey = (status: number): MessageKey => {
  if (status === 401) return "apiError.status401";
  if (status === 403) return "apiError.status403";
  if (status === 404) return "apiError.status404";
  if (status >= 500) return "apiError.status5xx";
  return "apiError.statusOther";
};

export class ApiError extends Error {
  readonly status: number;
  readonly errorCode: string | null;
  readonly serverMessage: string | null;
  readonly fallbackKey: MessageKey | null;

  constructor(status: number, detail: ApiErrorDetail = {}) {
    super(detail.serverMessage ?? "");
    this.name = "ApiError";
    this.status = status;
    this.errorCode = detail.errorCode ?? null;
    this.serverMessage = detail.serverMessage ?? null;
    this.fallbackKey = detail.fallbackKey ?? null;
    Object.defineProperty(this, "message", {
      get: () => this.displayMessage(),
      configurable: true,
    });
  }

  displayMessage(): string {
    if (this.serverMessage && readUiLang() === "ko") return this.serverMessage;
    const codeKey = this.errorCode ? `apiError.${this.errorCode}` : "";
    if (isMessageKey(codeKey)) return translateNow(codeKey);
    return translateNow(this.fallbackKey ?? statusFallbackKey(this.status));
  }
}

export type OffsetPage<T> = {
  readonly items: readonly T[];
  readonly page: number;
  readonly size: number;
  readonly totalElements: number;
  readonly totalPages: number;
  readonly hasNext: boolean;
};

type ApiRequestOptions = {
  readonly method?: "GET" | "POST" | "PUT" | "PATCH" | "DELETE";
  readonly accessToken?: string | null;
  readonly json?: unknown;
  readonly formData?: FormData;
  readonly query?: Record<string, string | number | null | undefined>;
  readonly signal?: AbortSignal;
  readonly headers?: Readonly<Record<string, string>>;
};

const trimmedText = (value: unknown): string | null =>
  typeof value === "string" && value.trim() ? value.trim() : null;

export function apiErrorFromBody(
  status: number,
  body: unknown,
  fallbackKey?: MessageKey,
): ApiError {
  const fields: { readonly message?: unknown; readonly errorCode?: unknown } =
    body && typeof body === "object" ? body : {};
  return new ApiError(status, {
    serverMessage: trimmedText(fields.message),
    errorCode: trimmedText(fields.errorCode),
    fallbackKey,
  });
}

export async function readApiError(
  response: Response,
  fallbackKey?: MessageKey,
): Promise<ApiError> {
  try {
    return apiErrorFromBody(
      response.status,
      await response.json(),
      fallbackKey,
    );
  } catch {
    return new ApiError(response.status, { fallbackKey });
  }
}

export function serverTextOr(value: unknown, key: MessageKey): string {
  const text = trimmedText(value);
  return text && readUiLang() === "ko" ? text : translateNow(key);
}

export function buildApiUrl(
  path: string,
  query?: ApiRequestOptions["query"],
): string {
  const params = new URLSearchParams();
  if (query) {
    for (const [key, value] of Object.entries(query)) {
      if (value === null || value === undefined || value === "") continue;
      params.set(key, String(value));
    }
  }
  const search = params.toString();
  return `${getApiBaseUrl()}${path}${search ? `?${search}` : ""}`;
}

export async function apiRequest<T>(
  path: string,
  options: ApiRequestOptions = {},
): Promise<T> {
  try {
    return await sendApiRequest<T>(path, options);
  } catch (error) {
    if (
      !(error instanceof ApiError) ||
      error.status !== 401 ||
      !options.accessToken
    ) {
      throw error;
    }
    const refreshed = await refreshExpiredSession(options.accessToken);
    if (!refreshed || refreshed === options.accessToken) {
      throw new ApiError(401, { fallbackKey: "apiError.sessionExpired" });
    }
    return sendApiRequest<T>(path, { ...options, accessToken: refreshed });
  }
}

async function sendApiRequest<T>(
  path: string,
  options: ApiRequestOptions,
): Promise<T> {
  const headers: Record<string, string> = {
    ...options.headers,
    "Accept-Language": acceptLanguageHeader(),
  };
  if (options.accessToken) {
    headers.Authorization = `Bearer ${options.accessToken}`;
  }
  let body: BodyInit | undefined;
  if (options.formData) {
    body = options.formData;
  } else if (options.json !== undefined) {
    headers["Content-Type"] = "application/json";
    body = JSON.stringify(options.json);
  }

  let response: Response;
  try {
    response = await fetch(buildApiUrl(path, options.query), {
      method: options.method ?? "GET",
      cache: "no-store",
      credentials: "include",
      headers,
      body,
      signal: options.signal,
    });
  } catch (error) {
    if (error instanceof DOMException && error.name === "AbortError") {
      throw error;
    }
    throw new ApiError(0, { fallbackKey: "apiError.network" });
  }

  if (!response.ok) {
    throw await readApiError(response);
  }
  if (response.status === 204) {
    return undefined as T;
  }
  const text = await response.text();
  return (text ? JSON.parse(text) : undefined) as T;
}

export function apiErrorMessage(error: unknown, fallback: string): string {
  if (error instanceof Error && error.message.trim()) {
    return error.message;
  }
  return fallback;
}

export function isAbortError(error: unknown): boolean {
  return error instanceof DOMException && error.name === "AbortError";
}
