import { demoLocalDateTime } from "../../demoClock";
import {
  type DemoRequest,
  type DemoRoute,
  demoError,
  demoJson,
  demoNotFound,
} from "../../demoHttp";
import { nextDemoId, readDemoState, writeDemoState } from "../../demoStore";
import { demoLuckyDrawWishView } from "../adminOps/luckyDrawRoutes";
import { withAccount } from "./memberSupport";

export type StoredEventWish = {
  readonly id: number;
  readonly userId: number;
  readonly eventKey: string;
  readonly title: string;
  readonly imageUrl: string | null;
  readonly startDate: string | null;
  readonly endDate: string | null;
  readonly wishedAt: string;
};

export type StoredLuckyWish = {
  readonly id: number;
  readonly userId: number;
  readonly luckyDrawId: number;
  readonly wishedAt: string;
};

type EventWishBody = {
  readonly title?: unknown;
  readonly imageUrl?: unknown;
  readonly startDate?: unknown;
  readonly endDate?: unknown;
};

const EVENT_WISHES = "member-event-wishes";
const LUCKY_WISHES = "member-lucky-draw-wishes";
const TITLE_MAX = 200;
const IMAGE_MAX = 500;

export const readEventWishes = (): StoredEventWish[] =>
  readDemoState(EVENT_WISHES, (): StoredEventWish[] => []);

export const readLuckyWishes = (): StoredLuckyWish[] =>
  readDemoState(LUCKY_WISHES, (): StoredLuckyWish[] => []);

const nowLocal = (): string =>
  demoLocalDateTime(0, new Date().getHours(), new Date().getMinutes());

const seoulToday = (): string =>
  new Intl.DateTimeFormat("en-CA", { timeZone: "Asia/Seoul" }).format(
    new Date(),
  );

export const isoDate = (raw: unknown): string | null => {
  const text = typeof raw === "string" ? raw.trim() : "";
  const iso = /^\d{8}$/.test(text)
    ? `${text.slice(0, 4)}-${text.slice(4, 6)}-${text.slice(6, 8)}`
    : text;
  if (!/^\d{4}-\d{2}-\d{2}$/.test(iso)) return null;
  return Number.isNaN(new Date(`${iso}T00:00:00Z`).getTime()) ? null : iso;
};

export const isEventEnded = (endDate: string | null): boolean =>
  endDate !== null && endDate < seoulToday();

const cleanImage = (raw: unknown): string | null => {
  const url = typeof raw === "string" ? raw.trim() : "";
  const web = url.startsWith("http://") || url.startsWith("https://");
  return web && url.length <= IMAGE_MAX ? url : null;
};

const cleanTitle = (raw: unknown): string | null => {
  const title = typeof raw === "string" ? raw.trim() : "";
  const length = Array.from(title).length;
  return length === 0 || length > TITLE_MAX ? null : title;
};

const ended = (): Response =>
  demoError(409, "WISH_TARGET_ENDED", "종료가 된 상품입니다.");

function toggleEventWish(request: DemoRequest): Response | Promise<Response> {
  return withAccount(request, (account) => {
    const eventKey = `${request.params.source ?? ""}:${request.params.contentId ?? ""}`;
    const current = readEventWishes();
    const existing = current.find(
      (item) => item.userId === account.id && item.eventKey === eventKey,
    );
    if (existing) {
      writeDemoState(
        EVENT_WISHES,
        current.filter((item) => item.id !== existing.id),
      );
      return demoJson({ id: existing.id, wished: false });
    }
    const body = (request.body ?? {}) as EventWishBody;
    const title = cleanTitle(body.title);
    if (!title) {
      return demoError(
        400,
        "WISH_TITLE_INVALID",
        "공연 제목이 비어 있거나 너무 깁니다.",
      );
    }
    const endDate = isoDate(body.endDate);
    if (isEventEnded(endDate)) return ended();
    const id = nextDemoId("member-event-wish", 8000);
    writeDemoState(EVENT_WISHES, [
      ...current,
      {
        id,
        userId: account.id,
        eventKey,
        title,
        imageUrl: cleanImage(body.imageUrl),
        startDate: isoDate(body.startDate),
        endDate,
        wishedAt: nowLocal(),
      },
    ]);
    return demoJson({ id, wished: true });
  });
}

function toggleLuckyWish(request: DemoRequest): Response | Promise<Response> {
  return withAccount(request, (account) => {
    const luckyDrawId = Number(request.params.luckyDrawId ?? 0);
    const draw = demoLuckyDrawWishView(luckyDrawId, request.lang);
    if (!draw) return demoNotFound();
    const current = readLuckyWishes();
    const existing = current.find(
      (item) => item.userId === account.id && item.luckyDrawId === luckyDrawId,
    );
    if (existing) {
      writeDemoState(
        LUCKY_WISHES,
        current.filter((item) => item.id !== existing.id),
      );
      return demoJson({ id: existing.id, wished: false });
    }
    if (draw.ended) return ended();
    const id = nextDemoId("member-lucky-wish", 9000);
    writeDemoState(LUCKY_WISHES, [
      ...current,
      { id, userId: account.id, luckyDrawId, wishedAt: nowLocal() },
    ]);
    return demoJson({ id, wished: true });
  });
}

export const wishTargetRoutes: readonly DemoRoute[] = [
  {
    method: "POST",
    path: "/wishes/event-info/:source/:contentId",
    handle: toggleEventWish,
  },
  {
    method: "POST",
    path: "/wishes/lucky-draws/:luckyDrawId",
    handle: toggleLuckyWish,
  },
];
