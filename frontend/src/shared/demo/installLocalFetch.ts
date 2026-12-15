import {
  consumeDemoLoginHash,
  demoAccountFromToken,
  endDemoSession,
  readDemoSession,
  syncDemoSessionCookie,
} from "./demoAccounts";
import {
  type DemoLang,
  type DemoMethod,
  type DemoRequest,
  demoError,
  demoJson,
  matchDemoPath,
} from "./demoHttp";
import { DEMO_API_ORIGIN } from "./demoMode";
import { DEMO_ROUTES } from "./demoRoutes";
import { clearDemoStorage, ensureDemoDataVersion } from "./demoStore";

const BACKEND_PREFIXES: readonly string[] = [
  "/auth/",
  "/oauth2",
  "/login/oauth2",
  "/site-content",
  "/search-keywords",
  "/api/",
  "/graphql",
  "/mypage/",
  "/admin/",
  "/products",
  "/options",
  "/surveys",
  "/survey-forms",
  "/survey-auto-pick",
  "/reservations/",
  "/my/",
  "/me/",
  "/recommendation-mail",
  "/users",
  "/schedules",
  "/notifications",
  "/payments",
  "/health",
  "/platform",
  "/glow-alerts",
  "/ws-mbrd",
];

const METHODS: readonly DemoMethod[] = [
  "GET",
  "POST",
  "PUT",
  "PATCH",
  "DELETE",
];

const LATENCY_MS = 90;

const toMethod = (raw: string | undefined): DemoMethod => {
  const upper = (raw ?? "GET").toUpperCase();
  return METHODS.find((method) => method === upper) ?? "GET";
};

const toLang = (header: string | null): DemoLang => {
  const primary = (header ?? "ko").slice(0, 2).toLowerCase();
  if (primary === "en" || primary === "ja" || primary === "zh") return primary;
  return "ko";
};

const rawUrl = (input: RequestInfo | URL): string => {
  if (typeof input === "string") return input;
  if (input instanceof URL) return input.toString();
  return input.url;
};

const demoTarget = (input: RequestInfo | URL): URL | null => {
  const url = new URL(rawUrl(input), window.location.href);
  if (url.origin === DEMO_API_ORIGIN) return url;
  if (url.origin !== window.location.origin) return null;
  return BACKEND_PREFIXES.some((prefix) => url.pathname.startsWith(prefix))
    ? url
    : null;
};

const jsonPartOf = async (formData: FormData): Promise<unknown> => {
  const part = formData.get("request");
  if (!(part instanceof Blob)) return null;
  try {
    return JSON.parse(await part.text());
  } catch (error) {
    console.warn("multipart request 조각을 JSON 으로 읽지 못했습니다", error);
    return null;
  }
};

const readBody = async (
  input: RequestInfo | URL,
  init: RequestInit | undefined,
): Promise<{ readonly body: unknown; readonly formData: FormData | null }> => {
  const source =
    init?.body ??
    (input instanceof Request ? await input.clone().text() : null);
  if (source instanceof FormData)
    return { body: await jsonPartOf(source), formData: source };
  if (source instanceof URLSearchParams) {
    return { body: Object.fromEntries(source.entries()), formData: null };
  }
  if (typeof source !== "string" || !source)
    return { body: null, formData: null };
  try {
    return { body: JSON.parse(source), formData: null };
  } catch {
    return { body: source, formData: null };
  }
};

const resolveAccount = (headers: Headers) => {
  const authorization = headers.get("Authorization") ?? "";
  const token = authorization.startsWith("Bearer ")
    ? authorization.slice("Bearer ".length).trim()
    : null;
  return token ? demoAccountFromToken(token) : readDemoSession();
};

const unmatched = (request: DemoRequest): Response => {
  console.warn(
    "응답이 준비되지 않은 요청입니다",
    request.method,
    request.path,
  );
  if (request.method === "GET") {
    return demoError(404, "NOT_FOUND", "요청한 데이터를 찾을 수 없습니다.");
  }
  return demoJson({ ok: true });
};

const pathWithoutApiPrefix = (path: string): string | null =>
  path.startsWith("/api/admin/") ? path.slice("/api".length) : null;

async function dispatch(
  request: Omit<DemoRequest, "params">,
): Promise<Response> {
  const candidates = [request.path, pathWithoutApiPrefix(request.path)];
  for (const path of candidates) {
    if (!path) continue;
    for (const route of DEMO_ROUTES) {
      if (route.method !== request.method) continue;
      const params = matchDemoPath(route.path, path);
      if (params) return route.handle({ ...request, path, params });
    }
  }
  return unmatched({ ...request, params: {} });
}

const wait = (
  ms: number,
  signal: AbortSignal | null | undefined,
): Promise<void> =>
  new Promise((resolve, reject) => {
    if (signal?.aborted) {
      reject(new DOMException("요청이 취소되었습니다", "AbortError"));
      return;
    }
    const timer = window.setTimeout(resolve, ms);
    signal?.addEventListener("abort", () => {
      window.clearTimeout(timer);
      reject(new DOMException("요청이 취소되었습니다", "AbortError"));
    });
  });

async function handleDemoFetch(
  url: URL,
  input: RequestInfo | URL,
  init: RequestInit | undefined,
): Promise<Response> {
  const headers = new Headers(
    init?.headers ?? (input instanceof Request ? input.headers : undefined),
  );
  const { body, formData } = await readBody(input, init);
  await wait(LATENCY_MS, init?.signal);
  try {
    return await dispatch({
      method: toMethod(
        init?.method ?? (input instanceof Request ? input.method : "GET"),
      ),
      path: url.pathname,
      query: url.searchParams,
      body,
      formData,
      headers,
      lang: toLang(headers.get("Accept-Language")),
      account: resolveAccount(headers),
    });
  } catch (error) {
    console.error("응답을 만들다 실패했습니다", url.pathname, error);
    return demoError(
      500,
      "INTERNAL_SERVER_ERROR",
      "요청을 처리하지 못했습니다. 잠시 후 다시 시도해 주세요.",
    );
  }
}

const RESET_PATTERN = /([?&])reset=1(&|$)/;

const consumeResetFlag = (): boolean => {
  const inSearch = RESET_PATTERN.test(window.location.search);
  const inHash = RESET_PATTERN.test(window.location.hash);
  if (!inSearch && !inHash) return false;
  clearDemoStorage();
  endDemoSession();
  const search = window.location.search
    .replace(RESET_PATTERN, "$1")
    .replace(/[?&]$/, "");
  const hash = window.location.hash
    .replace(RESET_PATTERN, "$1")
    .replace(/[?&]$/, "");
  window.history.replaceState(
    null,
    "",
    `${window.location.pathname}${search}${hash || "#/"}`,
  );
  return true;
};

export function installLocalFetch(): void {
  ensureDemoDataVersion();
  consumeResetFlag();
  syncDemoSessionCookie();
  consumeDemoLoginHash();
  window.addEventListener("popstate", consumeDemoLoginHash);
  window.addEventListener("hashchange", consumeDemoLoginHash);
  window.addEventListener("hashchange", () => {
    if (consumeResetFlag()) window.location.reload();
  });
  const originalFetch = window.fetch.bind(window);
  window.fetch = (input: RequestInfo | URL, init?: RequestInit) => {
    const target = demoTarget(input);
    return target
      ? handleDemoFetch(target, input, init)
      : originalFetch(input, init);
  };
}
