import {
  type DemoRequest,
  type DemoRoute,
  demoError,
  demoJson,
} from "../../demoHttp";
import { adminOnly } from "./adminOpsGuard";

type DemoEventSource = {
  readonly source: string;
  readonly contentId: string;
  readonly title: string;
  readonly startDate: string | null;
  readonly endDate: string | null;
  readonly venue: string | null;
  readonly matchStatus: "CANDIDATE" | "CONFLICT";
  readonly globalId: string | null;
};

const PAGE_SIZE = 20;

const SHOWS: readonly (readonly [string, string])[] = [
  ["별빛 콘서트", "예술의전당"],
  ["Seoul Dance Night", "세종문화회관"],
  ["星の光コンサート", "国立劇場"],
  ["星光演唱会", "首尔艺术殿堂"],
  ["한강 재즈 페스티벌", "난지한강공원"],
  ["K-POP 커버댄스 쇼케이스", "홍대 라이브홀"],
  ["국악 한마당", "국립국악원"],
  ["겨울 발레 갈라", "LG아트센터"],
  ["인디 밴드 위크", "롤링홀"],
  ["전통 탈춤 공연", "남산골한옥마을"],
  ["뮤지컬 달빛", "블루스퀘어"],
];

const day = (index: number, offset: number): string =>
  `2026-12-${String(((index + offset) % 27) + 1).padStart(2, "0")}`;

const DEMO_EVENT_SOURCES: readonly DemoEventSource[] = SHOWS.flatMap(
  ([title, venue], index): DemoEventSource[] => [
    {
      source: "KOPIS_PBLPRFR",
      contentId: `PF${String(260100 + index)}`,
      title,
      startDate: day(index, 0),
      endDate: day(index, 2),
      venue,
      matchStatus: "CONFLICT",
      globalId: null,
    },
    {
      source: "TOUR_API",
      contentId: String(3100200 + index),
      title: index % 3 === 0 ? `${title} [서울]` : title,
      startDate: day(index, index % 4 === 0 ? 9 : 1),
      endDate: day(index, index % 4 === 0 ? 11 : 3),
      venue: index % 2 === 0 ? venue : `${venue} 소극장`,
      matchStatus: "CANDIDATE",
      globalId: null,
    },
  ],
).sort(
  (a, b) =>
    a.source.localeCompare(b.source) || a.contentId.localeCompare(b.contentId),
);

const badRequest = (message: string): Response =>
  demoError(400, "BAD_REQUEST", message);

const normalize = (text: string | null): string =>
  (text ?? "")
    .replace(/\[[^\]]*\]/g, "")
    .replace(/\s+/g, "")
    .toLowerCase();

function findSource(target: string): DemoEventSource | Response {
  const separator = target.indexOf("|");
  const source = separator < 0 ? "" : target.slice(0, separator).trim();
  const contentId = separator < 0 ? "" : target.slice(separator + 1).trim();
  if (!source || !contentId) {
    return badRequest(
      `공연 대상 형식은 공급처|공급처ID 입니다. target=${target}`,
    );
  }
  return (
    DEMO_EVENT_SOURCES.find(
      (item) => item.source === source && item.contentId === contentId,
    ) ??
    badRequest(`공연 공급처 원본을 찾을 수 없습니다. target=${target}`)
  );
}

function overlaps(left: DemoEventSource, right: DemoEventSource): boolean {
  if (!left.startDate || !left.endDate || !right.startDate || !right.endDate)
    return false;
  return left.startDate <= right.endDate && right.startDate <= left.endDate;
}

function reasonOf(title: boolean, period: boolean, venue: boolean): string {
  if (title && period && venue)
    return "같은 공연으로 보임. 근거: 기간·장소가 같고 제목은 부제만 다릅니다.";
  if (title && period)
    return "같은 공연으로 보임. 근거: 기간이 겹치고 제목이 같습니다. 장소는 다릅니다.";
  return "다른 공연으로 보임. 근거: 제목, 기간, 장소가 모두 같지는 않습니다.";
}

function listConflicts(request: DemoRequest): Response {
  const raw = request.query.get("page") ?? "1";
  const page = Number(raw);
  if (!Number.isInteger(page))
    return badRequest("요청 값의 형식이 올바르지 않습니다.");
  if (page < 1)
    return badRequest(`쪽 번호는 1 이상이어야 합니다. page=${page}`);
  const start = (page - 1) * PAGE_SIZE;
  return demoJson({
    items: DEMO_EVENT_SOURCES.slice(start, start + PAGE_SIZE),
    totalCount: DEMO_EVENT_SOURCES.length,
    page,
    size: PAGE_SIZE,
  });
}

function compareSources(request: DemoRequest): Response {
  const left = findSource(request.query.get("left") ?? "");
  if (left instanceof Response) return left;
  const right = findSource(request.query.get("right") ?? "");
  if (right instanceof Response) return right;
  const sameNormalizedTitle = normalize(left.title) === normalize(right.title);
  const periodsOverlap = overlaps(left, right);
  const sameVenue = normalize(left.venue) === normalize(right.venue);
  return demoJson({
    left,
    right,
    sameNormalizedTitle,
    periodsOverlap,
    sameVenue,
    reason: reasonOf(sameNormalizedTitle, periodsOverlap, sameVenue),
  });
}

export const eventMatchRoutes: readonly DemoRoute[] = [
  {
    method: "GET",
    path: "/api/admin/event-matches",
    handle: adminOnly(listConflicts),
  },
  {
    method: "GET",
    path: "/api/admin/event-matches/compare",
    handle: adminOnly(compareSources),
  },
];
