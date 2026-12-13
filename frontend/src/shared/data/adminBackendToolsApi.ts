import { getApiBaseUrl } from "../../auth/authConfig";
import { acceptLanguageHeader } from "../../ui/i18n/uiLangStorage";
import { ApiError, apiRequest, buildApiUrl, readApiError } from "./apiClient";

export type BackendToolMethod = "GET" | "POST" | "PUT" | "DELETE";

export type BackendToolRequest = {
  readonly method: BackendToolMethod;
  readonly path: string;
  readonly query: Record<string, string>;
  readonly json?: unknown;
  readonly formData?: FormData;
  readonly accessToken: string | null;
};

export type BackendToolDownload = {
  readonly filename: string;
  readonly size: number;
};

export function callBackendTool(request: BackendToolRequest): Promise<unknown> {
  return apiRequest<unknown>(request.path, {
    method: request.method,
    accessToken: request.accessToken,
    query: request.query,
    json: request.json,
    formData: request.formData,
  });
}

const filenameFromDisposition = (
  disposition: string | null,
  fallback: string,
): string => {
  if (!disposition) return fallback;
  const encoded = /filename\*=UTF-8''([^;]+)/i.exec(disposition);
  if (encoded?.[1]) return decodeURIComponent(encoded[1]);
  const plain = /filename="?([^";]+)"?/i.exec(disposition);
  return plain?.[1]?.trim() || fallback;
};

const saveBlob = (blob: Blob, filename: string): void => {
  const url = window.URL.createObjectURL(blob);
  const anchor = document.createElement("a");
  anchor.href = url;
  anchor.download = filename;
  document.body.append(anchor);
  anchor.click();
  anchor.remove();
  window.URL.revokeObjectURL(url);
};

export async function downloadBackendTool(
  request: BackendToolRequest,
): Promise<BackendToolDownload> {
  const headers: Record<string, string> = {
    "Accept-Language": acceptLanguageHeader(),
  };
  if (request.accessToken) {
    headers.Authorization = `Bearer ${request.accessToken}`;
  }
  let response: Response;
  try {
    response = await fetch(buildApiUrl(request.path, request.query), {
      method: request.method,
      cache: "no-store",
      credentials: "include",
      headers,
    });
  } catch (error) {
    console.error(
      "백엔드 기능 파일 내려받기 연결 실패",
      getApiBaseUrl(),
      error,
    );
    throw new ApiError(0, { fallbackKey: "apiError.network" });
  }
  if (!response.ok) {
    throw await readApiError(response);
  }
  const fallbackName = request.path.split("/").pop() || "download";
  const filename = filenameFromDisposition(
    response.headers.get("Content-Disposition"),
    fallbackName,
  );
  const blob = await response.blob();
  saveBlob(blob, filename);
  return { filename, size: blob.size };
}
