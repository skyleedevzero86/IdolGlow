import { translateNow } from "../../ui/i18n/I18nProvider";
import { getApiBaseUrl } from "../../auth/authConfig";
import { acceptLanguageHeader } from "../../ui/i18n/uiLangStorage";

export type FestivalEventItem = {
  readonly contentId: string;
  readonly title: string;
  readonly address: string | null;
  readonly eventStartDate: string | null;
  readonly eventEndDate: string | null;
  readonly thumbnailImageUrl: string | null;
  readonly imageUrl: string | null;
  readonly mapX: number | null;
  readonly mapY: number | null;
  readonly phone: string | null;
  readonly detailUrl: string | null;
  readonly category: string | null;
  readonly synopsis: string | null;
  readonly source: string;
  readonly cast: string | null;
  readonly runningTime: string | null;
  readonly age: string | null;
  readonly bookingPlaces: string | null;
  readonly introImageUrls: readonly string[];
  readonly translationOrigin?: string | null;
};

export type FestivalCommonDetail = {
  readonly contentId: string;
  readonly contentTypeId: string | null;
  readonly title: string | null;
  readonly homepage: string | null;
  readonly overview: string | null;
  readonly address: string | null;
  readonly addressDetail: string | null;
  readonly mapX: number | null;
  readonly mapY: number | null;
  readonly tel: string | null;
  readonly firstImage: string | null;
  readonly firstImage2: string | null;
};

export type FestivalImageItem = {
  readonly contentId: string;
  readonly imageName: string | null;
  readonly originImageUrl: string | null;
  readonly smallImageUrl: string | null;
  readonly copyrightType: string | null;
  readonly serialNum: string | null;
};

export type TourCodeItem = {
  readonly code: string | null;
  readonly name: string | null;
  readonly rnum: number | null;
  readonly lDongRegnCd: string | null;
  readonly lDongRegnNm: string | null;
  readonly lDongSignguCd: string | null;
  readonly lDongSignguNm: string | null;
  readonly lclsSystm1Cd: string | null;
  readonly lclsSystm1Nm: string | null;
  readonly lclsSystm2Cd: string | null;
  readonly lclsSystm2Nm: string | null;
  readonly lclsSystm3Cd: string | null;
  readonly lclsSystm3Nm: string | null;
};

export type KopisAreaStatItem = {
  readonly area: string;
  readonly fcltycnt: number | null;
  readonly prfplccnt: number | null;
  readonly seatcnt: number | null;
  readonly prfcnt: number | null;
  readonly prfprocnt: number | null;
  readonly prfdtcnt: number | null;
  readonly nmrs: number | null;
  readonly nmrcancl: number | null;
  readonly totnmrs: number | null;
  readonly amount: number | null;
};

export type SpecialDayItem = {
  readonly dateName: string;
  readonly locDate: string;
  readonly dateKind: string | null;
  readonly isHoliday: string | null;
  readonly seq: number | null;
  readonly source: string;
};

export type OptionalAccessToken = string | null | undefined;

function authHeaders(accessToken: OptionalAccessToken): Record<string, string> {
  const headers: Record<string, string> = {
    "Accept-Language": acceptLanguageHeader(),
  };
  if (accessToken) headers.Authorization = `Bearer ${accessToken}`;
  return headers;
}

const EVENT_INFO_API_PREFIX = "/mypage/event-info";

function eventInfoUrl(path: string): string {
  return `${getApiBaseUrl()}${EVENT_INFO_API_PREFIX}${path}`;
}

function proxiedEventInfoUrl(path: string): string {
  return `${EVENT_INFO_API_PREFIX}${path}`;
}

function isNetworkFetchError(cause: unknown): boolean {
  if (!(cause instanceof Error)) return false;
  return cause instanceof TypeError || /failed to fetch|network/i.test(cause.message);
}

async function fetchEventInfo(path: string, init: RequestInit): Promise<Response> {
  try {
    return await fetch(eventInfoUrl(path), init);
  } catch (cause) {
    if (!isNetworkFetchError(cause)) throw cause;
    return fetch(proxiedEventInfoUrl(path), init);
  }
}

export async function fetchFestivalEventsByDate(
  accessToken: OptionalAccessToken,
  date: string,
  options?: {
    pageNo?: number;
    numOfRows?: number;
  },
): Promise<readonly FestivalEventItem[]> {
  const params = new URLSearchParams({
    date,
    pageNo: String(options?.pageNo ?? 1),
    numOfRows: String(options?.numOfRows ?? 30),
  });
  const response = await fetchEventInfo(
    `/festivals?${params.toString()}`,
    {
      method: "GET",
      credentials: "include",
      cache: "no-store",
      headers: authHeaders(accessToken),
    },
  );
  if (!response.ok) {
    if (response.status === 401 || response.status === 403) {
      throw new Error(translateNow("apiError.status401"));
    }
    const text = response.statusText || translateNow("apiError.requestFailed");
    throw new Error(translateNow("eventInfo.err.list", { status: response.status, text }));
  }
  return (await response.json()) as FestivalEventItem[];
}

export async function fetchFestivalCommonDetail(
  accessToken: string,
  contentId: string,
): Promise<FestivalCommonDetail | null> {
  const response = await fetch(
    `${getApiBaseUrl()}/mypage/event-info/festivals/${encodeURIComponent(contentId)}/common`,
    {
      method: "GET",
      credentials: "include",
      cache: "no-store",
      headers: authHeaders(accessToken),
    },
  );
  if (!response.ok) {
    if (response.status === 404) return null;
    throw new Error(translateNow("eventInfo.err.detail", { status: response.status }));
  }
  return (await response.json()) as FestivalCommonDetail | null;
}

export async function fetchCultureCalendarDetail(
  accessToken: string,
  contentId: string,
): Promise<FestivalCommonDetail | null> {
  const seq = /^culture-(\d+)$/.exec(contentId.trim())?.[1];
  if (!seq) return null;
  const params = new URLSearchParams({ seq });
  const response = await fetch(`${getApiBaseUrl()}/mypage/event-info/culture-calendar/detail?${params.toString()}`, {
    method: "GET",
    credentials: "include",
    cache: "no-store",
    headers: authHeaders(accessToken),
  });
  if (!response.ok) {
    if (response.status === 404) return null;
    throw new Error(translateNow("eventInfo.err.cultureDetail", { status: response.status }));
  }
  return (await response.json()) as FestivalCommonDetail | null;
}

export async function fetchCultureRealm2Events(
  accessToken: OptionalAccessToken,
  options: {
    readonly from: string;
    readonly to: string;
    readonly serviceTp: "A" | "B" | "C";
    readonly realmCode?: string;
    readonly sortStdr?: 1 | 2 | 3;
    readonly pageNo?: number;
    readonly numOfrows?: number;
  },
): Promise<readonly FestivalEventItem[]> {
  const params = new URLSearchParams({
    from: options.from,
    to: options.to,
    serviceTp: options.serviceTp,
    sortStdr: String(options.sortStdr ?? 1),
    pageNo: String(options.pageNo ?? 1),
    numOfrows: String(Math.min(1000, Math.max(1, options.numOfrows ?? 1000))),
  });
  if (options.realmCode?.trim()) params.set("realmCode", options.realmCode.trim());
  const response = await fetch(
    `${getApiBaseUrl()}/mypage/event-info/culture-calendar/realm2?${params.toString()}`,
    {
      method: "GET",
      credentials: "include",
      cache: "no-store",
      headers: authHeaders(accessToken),
    },
  );
  if (!response.ok) {
    if (response.status === 401 || response.status === 403) {
      throw new Error(translateNow("apiError.status401"));
    }
    throw new Error(translateNow("eventInfo.err.realm", { status: response.status }));
  }
  return (await response.json()) as FestivalEventItem[];
}

export async function fetchCultureArea2Events(
  accessToken: OptionalAccessToken,
  options: {
    readonly from: string;
    readonly to: string;
    readonly serviceTp: "A" | "B" | "C";
    readonly sortStdr?: 1 | 2 | 3;
    readonly pageNo?: number;
    readonly numOfrows?: number;
  },
): Promise<readonly FestivalEventItem[]> {
  const params = new URLSearchParams({
    from: options.from,
    to: options.to,
    serviceTp: options.serviceTp,
    sortStdr: String(options.sortStdr ?? 1),
    pageNo: String(options.pageNo ?? 1),
    numOfrows: String(Math.min(1000, Math.max(1, options.numOfrows ?? 1000))),
  });
  const response = await fetch(
    `${getApiBaseUrl()}/mypage/event-info/culture-calendar/area2?${params.toString()}`,
    {
      method: "GET",
      credentials: "include",
      cache: "no-store",
      headers: authHeaders(accessToken),
    },
  );
  if (!response.ok) {
    if (response.status === 401 || response.status === 403) {
      throw new Error(translateNow("apiError.status401"));
    }
    throw new Error(translateNow("eventInfo.err.area", { status: response.status }));
  }
  return (await response.json()) as FestivalEventItem[];
}

export async function fetchCultureSidoReference(accessToken: OptionalAccessToken): Promise<readonly TourCodeItem[]> {
  const response = await fetch(`${getApiBaseUrl()}/mypage/event-info/culture-calendar/areas`, {
    method: "GET",
    credentials: "include",
    cache: "no-store",
    headers: authHeaders(accessToken),
  });
  if (!response.ok) {
    throw new Error(translateNow("eventInfo.err.sido", { status: response.status }));
  }
  return (await response.json()) as TourCodeItem[];
}

export async function fetchCultureRealmCodeReference(accessToken: OptionalAccessToken): Promise<readonly TourCodeItem[]> {
  const response = await fetch(`${getApiBaseUrl()}/mypage/event-info/culture-calendar/realm-code-reference`, {
    method: "GET",
    credentials: "include",
    cache: "no-store",
    headers: authHeaders(accessToken),
  });
  if (!response.ok) {
    throw new Error(translateNow("eventInfo.err.categoryCodes", { status: response.status }));
  }
  return (await response.json()) as TourCodeItem[];
}

export async function fetchFestivalImages(
  accessToken: string,
  contentId: string,
  imageYn: "Y" | "N" = "Y",
): Promise<readonly FestivalImageItem[]> {
  const params = new URLSearchParams({ imageYn });
  const response = await fetch(
    `${getApiBaseUrl()}/mypage/event-info/festivals/${encodeURIComponent(contentId)}/images?${params.toString()}`,
    {
      method: "GET",
      credentials: "include",
      cache: "no-store",
      headers: authHeaders(accessToken),
    },
  );
  if (!response.ok) {
    throw new Error(translateNow("eventInfo.err.images", { status: response.status }));
  }
  return (await response.json()) as FestivalImageItem[];
}

export async function searchFestivalByKeyword(
  accessToken: OptionalAccessToken,
  keyword: string,
  options?: {
    lDongRegnCd?: string;
    lDongSignguCd?: string;
    lclsSystm1?: string;
    lclsSystm2?: string;
    lclsSystm3?: string;
    pageNo?: number;
    numOfRows?: number;
  },
): Promise<readonly FestivalEventItem[]> {
  const params = new URLSearchParams({
    keyword,
    pageNo: String(options?.pageNo ?? 1),
    numOfRows: String(options?.numOfRows ?? 30),
  });
  if (options?.lDongRegnCd) params.set("lDongRegnCd", options.lDongRegnCd);
  if (options?.lDongSignguCd) params.set("lDongSignguCd", options.lDongSignguCd);
  if (options?.lclsSystm1) params.set("lclsSystm1", options.lclsSystm1);
  if (options?.lclsSystm2) params.set("lclsSystm2", options.lclsSystm2);
  if (options?.lclsSystm3) params.set("lclsSystm3", options.lclsSystm3);
  const response = await fetch(`${getApiBaseUrl()}/mypage/event-info/search-keyword?${params.toString()}`, {
    method: "GET",
    credentials: "include",
    cache: "no-store",
    headers: authHeaders(accessToken),
  });
  if (!response.ok) {
    throw new Error(translateNow("eventInfo.err.keyword", { status: response.status }));
  }
  return (await response.json()) as FestivalEventItem[];
}

export async function fetchLDongCodes(
  accessToken: OptionalAccessToken,
  lDongRegnCd?: string,
  lDongListYn: "Y" | "N" = "N",
): Promise<readonly TourCodeItem[]> {
  const params = new URLSearchParams({ lDongListYn });
  if (lDongRegnCd) params.set("lDongRegnCd", lDongRegnCd);
  const response = await fetch(`${getApiBaseUrl()}/mypage/event-info/ldong-codes?${params.toString()}`, {
    method: "GET",
    credentials: "include",
    cache: "no-store",
    headers: authHeaders(accessToken),
  });
  if (!response.ok) {
    throw new Error(translateNow("eventInfo.err.ldong", { status: response.status }));
  }
  return (await response.json()) as TourCodeItem[];
}

export async function fetchLclsCodes(
  accessToken: OptionalAccessToken,
  options?: {
    lclsSystm1?: string;
    lclsSystm2?: string;
    lclsSystm3?: string;
    lclsSystmListYn?: "Y" | "N";
  },
): Promise<readonly TourCodeItem[]> {
  const params = new URLSearchParams({
    lclsSystmListYn: options?.lclsSystmListYn ?? "N",
  });
  if (options?.lclsSystm1) params.set("lclsSystm1", options.lclsSystm1);
  if (options?.lclsSystm2) params.set("lclsSystm2", options.lclsSystm2);
  if (options?.lclsSystm3) params.set("lclsSystm3", options.lclsSystm3);
  const response = await fetch(`${getApiBaseUrl()}/mypage/event-info/lcls-codes?${params.toString()}`, {
    method: "GET",
    credentials: "include",
    cache: "no-store",
    headers: authHeaders(accessToken),
  });
  if (!response.ok) {
    throw new Error(translateNow("eventInfo.err.lcls", { status: response.status }));
  }
  return (await response.json()) as TourCodeItem[];
}

export async function fetchKopisAreaStats(
  accessToken: OptionalAccessToken,
  stDate: string,
  edDate: string,
): Promise<readonly KopisAreaStatItem[]> {
  const params = new URLSearchParams({ stDate, edDate });
  const response = await fetch(`${getApiBaseUrl()}/mypage/event-info/kopis/area-stats?${params.toString()}`, {
    method: "GET",
    credentials: "include",
    cache: "no-store",
    headers: authHeaders(accessToken),
  });
  if (!response.ok) {
    throw new Error(translateNow("eventInfo.err.kopisStats", { status: response.status }));
  }
  return (await response.json()) as KopisAreaStatItem[];
}

export async function fetchKopisPerformanceDetail(
  accessToken: string,
  contentId: string,
): Promise<FestivalEventItem | null> {
  const response = await fetch(
    `${getApiBaseUrl()}/mypage/event-info/kopis/performances/${encodeURIComponent(contentId)}`,
    {
      method: "GET",
      credentials: "include",
      cache: "no-store",
      headers: authHeaders(accessToken),
    },
  );
  if (!response.ok) {
    if (response.status === 404) return null;
    throw new Error(translateNow("eventInfo.err.kopisDetail", { status: response.status }));
  }
  return (await response.json()) as FestivalEventItem | null;
}

export async function fetchSjwPerformanceDetail(
  accessToken: string,
  performIdx: string,
): Promise<FestivalEventItem | null> {
  const response = await fetch(
    `${getApiBaseUrl()}/mypage/event-info/sjw-perform/${encodeURIComponent(performIdx)}`,
    {
      method: "GET",
      credentials: "include",
      cache: "no-store",
      headers: authHeaders(accessToken),
    },
  );
  if (!response.ok) {
    if (response.status === 404) return null;
    throw new Error(translateNow("eventInfo.err.sejongDetail", { status: response.status }));
  }
  return (await response.json()) as FestivalEventItem | null;
}

async function fetchSpecialDaysByType(
  accessToken: OptionalAccessToken,
  endpoint: "holidays" | "rest-days" | "anniversaries",
  solYear: string,
  solMonth: string,
): Promise<readonly SpecialDayItem[]> {
  const params = new URLSearchParams({ solYear, solMonth });
  const response = await fetch(
    `${getApiBaseUrl()}/mypage/event-info/special-days/${endpoint}?${params.toString()}`,
    {
      method: "GET",
      credentials: "include",
      cache: "no-store",
      headers: authHeaders(accessToken),
    },
  );
  if (!response.ok) {
    throw new Error(translateNow("eventInfo.err.holidays", { status: response.status }));
  }
  return (await response.json()) as SpecialDayItem[];
}

export async function fetchSpecialHolidayInfo(
  accessToken: OptionalAccessToken,
  solYear: string,
  solMonth: string,
): Promise<readonly SpecialDayItem[]> {
  return fetchSpecialDaysByType(accessToken, "holidays", solYear, solMonth);
}

export async function fetchSpecialRestDayInfo(
  accessToken: OptionalAccessToken,
  solYear: string,
  solMonth: string,
): Promise<readonly SpecialDayItem[]> {
  return fetchSpecialDaysByType(accessToken, "rest-days", solYear, solMonth);
}

export async function fetchSpecialAnniversaryInfo(
  accessToken: OptionalAccessToken,
  solYear: string,
  solMonth: string,
): Promise<readonly SpecialDayItem[]> {
  return fetchSpecialDaysByType(accessToken, "anniversaries", solYear, solMonth);
}
