import { translateNow } from "../../../ui/i18n/I18nProvider";
import { getGraphqlUrl } from "../../../auth/authConfig";
import { ApiError } from "../../data/apiClient";

export type GraphqlErrorExtensions = {
  readonly classification?: string;
  readonly errorCode?: string;
  readonly status?: number;
};

export type GraphqlError = {
  readonly message: string;
  readonly extensions?: GraphqlErrorExtensions;
};

export type GraphqlPayload<T> = {
  readonly data?: T;
  readonly errors?: ReadonlyArray<GraphqlError>;
};

const CLASSIFICATION_STATUS: Readonly<Record<string, number>> = {
  BAD_REQUEST: 400,
  ValidationError: 400,
  InvalidSyntax: 400,
  UNAUTHORIZED: 401,
  FORBIDDEN: 403,
  NOT_FOUND: 404,
};

export const apiErrorFromGraphql = (
  error: GraphqlError | undefined,
): ApiError => {
  const extensions = error?.extensions ?? {};
  const status =
    typeof extensions.status === "number"
      ? extensions.status
      : (CLASSIFICATION_STATUS[extensions.classification ?? ""] ?? 500);
  const errorCode = extensions.errorCode?.trim() || null;
  return new ApiError(status, {
    errorCode,
    serverMessage: errorCode ? error?.message?.trim() || null : null,
  });
};

export const requestGraphql = async <T>(
  query: string,
  variables?: Record<string, unknown>,
  init?: RequestInit,
): Promise<T> => {
  const res = await fetch(getGraphqlUrl(), {
    ...init,
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      Accept: "application/json",
      ...init?.headers,
    },
    credentials: init?.credentials ?? "include",
    body: JSON.stringify({ query, variables }),
  });
  const json = (await res.json()) as GraphqlPayload<T>;
  if (!res.ok) {
    throw new ApiError(res.status);
  }
  if (json.errors?.length) {
    throw apiErrorFromGraphql(json.errors[0]);
  }
  if (json.data === undefined) {
    throw new Error(translateNow("apiError.graphqlNoData"));
  }
  return json.data;
};
