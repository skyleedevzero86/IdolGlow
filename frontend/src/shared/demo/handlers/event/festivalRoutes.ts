import { pickLang } from "../../demoCatalog";
import { demoCompactDate, demoDate, demoIso } from "../../demoClock";
import {
  type DemoLang,
  type DemoRequest,
  type DemoRoute,
  demoJson,
  demoNoContent,
  demoNotFound,
  demoUnauthorized,
  queryNumber,
} from "../../demoHttp";
import { demoImage } from "../../demoImages";
import { readDemoState, writeDemoState } from "../../demoStore";
import {
  DEMO_DISTRICTS,
  DEMO_FESTIVALS,
  DEMO_LCLS,
  DEMO_REGIONS,
  type DemoFestivalSeed,
} from "./festivalSeeds";

const PREFIXES: readonly string[] = ["/mypage/event-info", "/api/event-info"];

const OVERRIDES_KEY = "event-title-overrides";

type TitleOverrides = Record<string, Partial<Record<DemoLang, string>>>;

const readOverrides = (): TitleOverrides =>
  readDemoState<TitleOverrides>(OVERRIDES_KEY, () => ({}));

export function writeFestivalTitleOverride(
  globalId: string,
  lang: DemoLang,
  title: string,
): boolean {
  if (!DEMO_FESTIVALS.some((item) => item.globalId === globalId)) return false;
  const current = readOverrides();
  writeDemoState<TitleOverrides>(OVERRIDES_KEY, {
    ...current,
    [globalId]: { ...current[globalId], [lang]: title },
  });
  return true;
}

export function festivalTitle(seed: DemoFestivalSeed, lang: DemoLang): string {
  return readOverrides()[seed.globalId]?.[lang] ?? pickLang(seed.title, lang);
}

export function festivalTranslationOrigin(
  seed: DemoFestivalSeed,
  lang: DemoLang,
): string {
  if (readOverrides()[seed.globalId]?.[lang]) return "MANUAL";
  return lang === "ko" ? "ORIGINAL" : "MACHINE";
}

const imageOf = (seed: DemoFestivalSeed): string =>
  demoImage(seed.title.en, Number(seed.globalId.slice(-2)));

export function festivalItem(seed: DemoFestivalSeed, lang: DemoLang) {
  const image = imageOf(seed);
  return {
    contentId: seed.contentId,
    title: festivalTitle(seed, lang),
    address: seed.address,
    eventStartDate: demoCompactDate(seed.startOffset),
    eventEndDate: demoCompactDate(seed.endOffset),
    thumbnailImageUrl: image,
    imageUrl: image,
    mapX: seed.mapX,
    mapY: seed.mapY,
    phone: "02-0000-0000",
    detailUrl: null,
    category: seed.category,
    synopsis: pickLang(seed.synopsis, lang),
    source: seed.source,
    cast: seed.cast,
    runningTime: seed.runningTime,
    age: seed.age,
    bookingPlaces: seed.source === "KOPIS" ? "IdolGlow 티켓" : null,
    introImageUrls: [],
    resolvedLocale: lang,
    translationOrigin: festivalTranslationOrigin(seed, lang),
  };
}

const commonDetail = (seed: DemoFestivalSeed, lang: DemoLang) => {
  const image = imageOf(seed);
  return {
    contentId: seed.contentId,
    contentTypeId: "15",
    title: festivalTitle(seed, lang),
    homepage: null,
    overview: pickLang(seed.synopsis, lang),
    address: seed.address,
    addressDetail: null,
    mapX: seed.mapX,
    mapY: seed.mapY,
    tel: "02-0000-0000",
    firstImage: image,
    firstImage2: image,
    resolvedLocale: lang,
    translationOrigin: festivalTranslationOrigin(seed, lang),
  };
};

const toOffsetDay = (compact: string | null): number | null => {
  if (!compact || !/^\d{8}$/.test(compact)) return null;
  const target = new Date(
    Number(compact.slice(0, 4)),
    Number(compact.slice(4, 6)) - 1,
    Number(compact.slice(6, 8)),
  );
  const today = new Date();
  today.setHours(0, 0, 0, 0);
  return Math.round((target.getTime() - today.getTime()) / 86_400_000);
};

const bySource = (
  predicate: (seed: DemoFestivalSeed) => boolean,
): readonly DemoFestivalSeed[] => DEMO_FESTIVALS.filter(predicate);

const list = (
  request: DemoRequest,
  seeds: readonly DemoFestivalSeed[],
): Response => demoJson(seeds.map((seed) => festivalItem(seed, request.lang)));

const festivalsByDate = (request: DemoRequest): Response => {
  const offset = toOffsetDay(request.query.get("date"));
  const tour = bySource(
    (seed) => seed.source === "TOUR_API" || seed.source === "CULTURE",
  );
  const active =
    offset === null
      ? tour
      : tour.filter(
          (seed) => seed.startOffset <= offset && offset <= seed.endOffset,
        );
  return list(request, active.length > 0 ? active : tour);
};

const matchesKeyword = (seed: DemoFestivalSeed, keyword: string): boolean => {
  const needle = keyword.trim().toLowerCase();
  if (!needle) return true;
  return Object.values(seed.title).some((title) =>
    title.toLowerCase().includes(needle),
  );
};

const searchKeyword = (request: DemoRequest): Response => {
  const keyword = request.query.get("keyword") ?? "";
  const region = request.query.get("lDongRegnCd") ?? "";
  const matched = DEMO_FESTIVALS.filter(
    (seed) =>
      matchesKeyword(seed, keyword) && (!region || seed.lDongRegnCd === region),
  );
  return list(request, matched);
};

const findByContentId = (contentId: string): DemoFestivalSeed | undefined =>
  DEMO_FESTIVALS.find((seed) => seed.contentId === contentId);

const detailOf = (request: DemoRequest, contentId: string): Response => {
  const seed = findByContentId(contentId);
  return seed ? demoJson(commonDetail(seed, request.lang)) : demoNotFound();
};

const itemOf = (request: DemoRequest, contentId: string): Response => {
  const seed = findByContentId(contentId);
  return seed ? demoJson(festivalItem(seed, request.lang)) : demoNotFound();
};

const images = (request: DemoRequest): Response => {
  const seed = findByContentId(request.params.contentId);
  if (!seed) return demoJson([]);
  return demoJson(
    [1, 2, 3].map((index) => {
      const url = demoImage(`${seed.title.en} #${index}`, index + 1);
      return {
        contentId: seed.contentId,
        imageName: `${seed.contentId}-${index}.svg`,
        originImageUrl: url,
        smallImageUrl: url,
        copyrightType: "Type1",
        serialNum: `${seed.contentId}_${index}`,
      };
    }),
  );
};

const codeRow = (
  overrides: Partial<Record<string, string | number | null>>,
) => ({
  code: null,
  name: null,
  rnum: null,
  lDongRegnCd: null,
  lDongRegnNm: null,
  lDongSignguCd: null,
  lDongSignguNm: null,
  lclsSystm1Cd: null,
  lclsSystm1Nm: null,
  lclsSystm2Cd: null,
  lclsSystm2Nm: null,
  lclsSystm3Cd: null,
  lclsSystm3Nm: null,
  ...overrides,
});

const ldongCodes = (request: DemoRequest): Response => {
  const region = request.query.get("lDongRegnCd");
  if (!region) {
    return demoJson(
      DEMO_REGIONS.map(([code, name], index) =>
        codeRow({
          code,
          name,
          rnum: index + 1,
          lDongRegnCd: code,
          lDongRegnNm: name,
        }),
      ),
    );
  }
  return demoJson(
    DEMO_DISTRICTS.filter(([parent]) => parent === region).map(
      ([parent, code, name], index) =>
        codeRow({
          code,
          name,
          rnum: index + 1,
          lDongRegnCd: parent,
          lDongSignguCd: code,
          lDongSignguNm: name,
        }),
    ),
  );
};

const lclsCodes = (): Response =>
  demoJson(
    DEMO_LCLS.map(([c1, n1, c2, n2, c3, n3], index) =>
      codeRow({
        code: c3,
        name: n3,
        rnum: index + 1,
        lclsSystm1Cd: c1,
        lclsSystm1Nm: n1,
        lclsSystm2Cd: c2,
        lclsSystm2Nm: n2,
        lclsSystm3Cd: c3,
        lclsSystm3Nm: n3,
      }),
    ),
  );

const sidoReference = (): Response =>
  demoJson(
    DEMO_REGIONS.map(([code, name], index) =>
      codeRow({ code, name, rnum: index + 1 }),
    ),
  );

const realmReference = (): Response =>
  demoJson(
    [
      ["A000", "연극"],
      ["B000", "음악/콘서트"],
      ["C000", "국악"],
      ["D000", "전시"],
      ["E000", "축제"],
    ].map(([code, name], index) => codeRow({ code, name, rnum: index + 1 })),
  );

const cultureDetail = (request: DemoRequest): Response =>
  detailOf(request, `culture-${request.query.get("seq") ?? ""}`);

const kopisAreaStats = (): Response =>
  demoJson(
    DEMO_REGIONS.map(([, area], index) => ({
      area,
      fcltycnt: 12 + index * 3,
      prfplccnt: 20 + index * 4,
      seatcnt: 5000 + index * 800,
      prfcnt: 40 + index * 6,
      prfprocnt: 35 + index * 5,
      prfdtcnt: 300 + index * 20,
      nmrs: 12000 + index * 1500,
      nmrcancl: 300 + index * 20,
      totnmrs: 12300 + index * 1520,
      amount: 450000000 + index * 30000000,
    })),
  );

const specialDays =
  (kind: string, names: readonly string[]) =>
  (request: DemoRequest): Response => {
    const year = request.query.get("solYear") ?? demoDate(0).slice(0, 4);
    const month = (
      request.query.get("solMonth") ?? demoDate(0).slice(5, 7)
    ).padStart(2, "0");
    return demoJson(
      names.map((dateName, index) => ({
        dateName,
        locDate: `${year}${month}${String(5 + index * 9).padStart(2, "0")}`,
        dateKind: kind,
        isHoliday: kind === "01" ? "Y" : "N",
        seq: index + 1,
        source: "KASI",
      })),
    );
  };

const searchEvents = (request: DemoRequest): Response => {
  const query = request.query.get("q") ?? "";
  const size = Math.min(Math.max(queryNumber(request, "size", 20), 1), 50);
  return demoJson(
    DEMO_FESTIVALS.filter((seed) => matchesKeyword(seed, query))
      .slice(0, size)
      .map((seed) => ({
        globalId: seed.globalId,
        title: festivalTitle(seed, request.lang),
        originalTitle: seed.title.ko,
        venue: seed.address,
        startDate: demoDate(seed.startOffset),
        endDate: demoDate(seed.endOffset),
        source: seed.source,
        sourceId: seed.contentId,
      })),
  );
};

const findBySource = (request: DemoRequest): DemoFestivalSeed | undefined => {
  const source = request.query.get("source") ?? "";
  const sourceId = request.query.get("sourceId") ?? "";
  return DEMO_FESTIVALS.find(
    (seed) =>
      seed.contentId === sourceId &&
      (source.startsWith(seed.source) || seed.source.startsWith(source)),
  );
};

const sessions = (request: DemoRequest): Response => {
  const seed = findBySource(request);
  if (!seed) return demoJson({ globalId: null, sessions: [] });
  const start = Math.max(seed.startOffset, 0);
  return demoJson({
    globalId: seed.globalId,
    sessions: [0, 1, 2, 3].map((index) => ({
      startsAt: demoIso(start + index, index % 2 === 0 ? 14 : 19, 30),
      status: index === 2 ? "CANCELLED" : "SCHEDULED",
    })),
  });
};

const interestKey = (request: DemoRequest): string | null =>
  request.account ? `event-interests-${request.account.key}` : null;

const readInterests = (key: string): string[] =>
  readDemoState<string[]>(key, () => ["EVT-2026-005"]);

const interestStatus = (request: DemoRequest): Response => {
  const key = interestKey(request);
  if (!key) return demoUnauthorized();
  const seed = findBySource(request);
  if (!seed) return demoJson({ globalId: null, interested: false });
  return demoJson({
    globalId: seed.globalId,
    interested: readInterests(key).includes(seed.globalId),
  });
};

const interestList = (request: DemoRequest): Response => {
  const key = interestKey(request);
  if (!key) return demoUnauthorized();
  const ids = readInterests(key);
  return demoJson(
    DEMO_FESTIVALS.filter((seed) => ids.includes(seed.globalId)).map(
      (seed) => ({
        globalId: seed.globalId,
        title: festivalTitle(seed, request.lang),
      }),
    ),
  );
};

const setInterest =
  (interested: boolean) =>
  (request: DemoRequest): Response => {
    const key = interestKey(request);
    if (!key) return demoUnauthorized();
    const globalId = request.params.globalId;
    const seed = DEMO_FESTIVALS.find((item) => item.globalId === globalId);
    if (!seed) return demoNotFound();
    const rest = readInterests(key).filter((id) => id !== globalId);
    writeDemoState<string[]>(key, interested ? [...rest, globalId] : rest);
    return interested
      ? demoJson({ globalId, title: festivalTitle(seed, request.lang) })
      : demoNoContent();
  };

const pagedList =
  (seeds: readonly DemoFestivalSeed[]) =>
  (request: DemoRequest): Response => {
    const size = queryNumber(request, "numOfRows", 20);
    const page = Math.max(1, queryNumber(request, "pageNo", 1));
    return list(request, seeds.slice((page - 1) * size, page * size));
  };

const eventInfoRoutes = (prefix: string): DemoRoute[] => [
  { method: "GET", path: `${prefix}/festivals`, handle: festivalsByDate },
  {
    method: "GET",
    path: `${prefix}/festivals/:contentId/common`,
    handle: (r) => detailOf(r, r.params.contentId),
  },
  {
    method: "GET",
    path: `${prefix}/festivals/:contentId/images`,
    handle: images,
  },
  { method: "GET", path: `${prefix}/search-keyword`, handle: searchKeyword },
  { method: "GET", path: `${prefix}/ldong-codes`, handle: ldongCodes },
  { method: "GET", path: `${prefix}/lcls-codes`, handle: lclsCodes },
  {
    method: "GET",
    path: `${prefix}/kopis/performances`,
    handle: pagedList(bySource((s) => s.source === "KOPIS")),
  },
  {
    method: "GET",
    path: `${prefix}/kopis/performances/:contentId`,
    handle: (r) => itemOf(r, r.params.contentId),
  },
  {
    method: "GET",
    path: `${prefix}/kopis/festivals`,
    handle: pagedList(bySource((s) => s.source === "TOUR_API")),
  },
  { method: "GET", path: `${prefix}/kopis/area-stats`, handle: kopisAreaStats },
  {
    method: "GET",
    path: `${prefix}/sjw-perform`,
    handle: pagedList(bySource((s) => s.source === "SEOUL_SJW_PERFORM")),
  },
  {
    method: "GET",
    path: `${prefix}/sjw-perform/:contentId`,
    handle: (r) => itemOf(r, r.params.contentId),
  },
  {
    method: "GET",
    path: `${prefix}/special-days/holidays`,
    handle: specialDays("01", ["개천절"]),
  },
  {
    method: "GET",
    path: `${prefix}/special-days/rest-days`,
    handle: specialDays("01", ["대체공휴일"]),
  },
  {
    method: "GET",
    path: `${prefix}/special-days/anniversaries`,
    handle: specialDays("02", ["한글날 기념 주간", "문화가 있는 날"]),
  },
  {
    method: "GET",
    path: `${prefix}/culture-calendar/detail`,
    handle: cultureDetail,
  },
  {
    method: "GET",
    path: `${prefix}/culture-calendar/areas`,
    handle: sidoReference,
  },
  {
    method: "GET",
    path: `${prefix}/culture-calendar/realm-code-reference`,
    handle: realmReference,
  },
  {
    method: "GET",
    path: `${prefix}/culture-calendar/realm2`,
    handle: (r) =>
      list(
        r,
        bySource((s) => s.source === "CULTURE"),
      ),
  },
  {
    method: "GET",
    path: `${prefix}/culture-calendar/area2`,
    handle: (r) =>
      list(
        r,
        bySource((s) => s.source === "CULTURE"),
      ),
  },
];

export const festivalRoutes: readonly DemoRoute[] = [
  { method: "GET", path: "/api/event-info/search", handle: searchEvents },
  { method: "GET", path: "/api/event-info/sessions", handle: sessions },
  {
    method: "GET",
    path: "/api/event-info/interests/status",
    handle: interestStatus,
  },
  { method: "GET", path: "/api/event-info/interests", handle: interestList },
  {
    method: "POST",
    path: "/api/event-info/interests/:globalId",
    handle: setInterest(true),
  },
  {
    method: "DELETE",
    path: "/api/event-info/interests/:globalId",
    handle: setInterest(false),
  },
  ...PREFIXES.flatMap(eventInfoRoutes),
];
