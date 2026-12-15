import type { DemoAccount } from "../../demoAccounts";
import { DEMO_ACCOUNTS } from "../../demoAccounts";
import {
  type DemoLang,
  type DemoRequest,
  type DemoRoute,
  demoError,
  demoJson,
  demoNoContent,
  readJsonBody,
} from "../../demoHttp";
import { memberSucceededPayments } from "../member/bookingRoutes";
import { pushNotification } from "../member/notificationRoutes";
import { productStore } from "./adminOpsData";
import { adminOnly, idParam } from "./adminOpsGuard";
import {
  DEMO_ENTRANTS,
  type StoredDraw,
  type StoredEntry,
  plainText,
  readDraws,
  readEntries,
  seoulNow,
  writeDraws,
  writeEntries,
} from "./luckyDrawDemoData";
import { demoEventStatus } from "./productEventDemo";

type DrawStatus = "SCHEDULED" | "OPEN" | "CLOSED" | "DRAWN";

type TicketRow = {
  readonly userId: number;
  readonly entryCount: number;
  readonly purchaseCount: number;
  readonly tickets: number;
};

type DrawInput = {
  readonly title: string;
  readonly prizeName: string;
  readonly prizeDescription: string;
  readonly winnerCount: number;
  readonly entryStartsAt: string;
  readonly entryEndsAt: string;
  readonly drawAt: string;
};

const PURCHASE_BONUS = 10;

const statusOf = (draw: StoredDraw, now: string): DrawStatus => {
  if (draw.drawnAt) return "DRAWN";
  if (now < draw.entryStartsAt) return "SCHEDULED";
  return now < draw.entryEndsAt ? "OPEN" : "CLOSED";
};

const nicknameOf = (userId: number): string => {
  const account = Object.values(DEMO_ACCOUNTS).find(
    (item) => item.id === userId,
  );
  return account?.nickname ?? DEMO_ENTRANTS[userId] ?? `user${userId}`;
};

const mask = (nickname: string): string => {
  const points = Array.from(nickname);
  return points.length > 4
    ? `${points.slice(0, 4).join("")}***`
    : `${points[0] ?? ""}***`;
};

const purchaseCount = (draw: StoredDraw, userId: number): number =>
  memberSucceededPayments().filter((payment) => {
    if (payment.userId !== userId) return false;
    if (
      payment.approvedAt < draw.entryStartsAt ||
      payment.approvedAt >= draw.entryEndsAt
    )
      return false;
    const product = productStore
      .read()
      .find((item) => item.id === payment.productId);
    return (
      demoEventStatus(product?.event, payment.approvedAt.slice(0, 10)) ===
      "ACTIVE"
    );
  }).length;

const ticketRow = (
  draw: StoredDraw,
  userId: number,
  entries: readonly StoredEntry[],
): TicketRow => {
  const entryCount = entries.filter(
    (item) => item.drawId === draw.id && item.userId === userId,
  ).length;
  const purchases = purchaseCount(draw, userId);
  const tickets =
    entryCount === 0 ? 0 : entryCount + purchases * PURCHASE_BONUS;
  return { userId, entryCount, purchaseCount: purchases, tickets };
};

const ticketRows = (draw: StoredDraw): TicketRow[] => {
  const entries = readEntries();
  const userIds = [
    ...new Set(
      entries
        .filter((item) => item.drawId === draw.id)
        .map((item) => item.userId),
    ),
  ];
  return userIds.map((userId) => ticketRow(draw, userId, entries));
};

const seededRandom = (seed: number): (() => number) => {
  let state = seed >>> 0;
  return () => {
    state = (state + 0x6d2b79f5) >>> 0;
    let mixed = Math.imul(state ^ (state >>> 15), 1 | state);
    mixed ^= mixed + Math.imul(mixed ^ (mixed >>> 7), 61 | mixed);
    return ((mixed ^ (mixed >>> 14)) >>> 0) / 4294967296;
  };
};

const pickWinners = (
  seed: number,
  rows: readonly TicketRow[],
  count: number,
): number[] => {
  const random = seededRandom(seed);
  const pool = [...rows]
    .filter((row) => row.tickets > 0)
    .sort((left, right) => left.userId - right.userId);
  const winners: number[] = [];
  while (winners.length < count && pool.length > 0) {
    const total = pool.reduce((sum, row) => sum + row.tickets, 0);
    let target = Math.floor(random() * total);
    const index = pool.findIndex((row) => {
      target -= row.tickets;
      return target < 0;
    });
    winners.push(pool[index].userId);
    pool.splice(index, 1);
  }
  return winners;
};

const notifyWinner = (draw: StoredDraw, userId: number): void => {
  const account = Object.values(DEMO_ACCOUNTS).find(
    (item) => item.id === userId,
  );
  if (!account) return;
  pushNotification(account, {
    id: 900_000 + draw.id,
    type: "LUCKY_DRAW_WON",
    title: {
      ko: "응모 이벤트에 당첨되었어요",
      en: "You won the lucky draw",
      ja: "抽選イベントに当選しました",
      zh: "您在抽奖活动中中奖了",
    },
    message: {
      ko: `${draw.title.ko} 경품 ${draw.prizeName.ko}에 당첨되었습니다.`,
      en: `You won ${draw.prizeName.en} in ${draw.title.en}.`,
      ja: `${draw.title.ja}の景品「${draw.prizeName.ja}」に当選しました。`,
      zh: `您在${draw.title.zh}中赢得了${draw.prizeName.zh}。`,
    },
    link: "/event-day",
    readAt: null,
    createdAt: new Date().toISOString(),
  });
};

const runDraw = (draw: StoredDraw, now: string): StoredDraw => {
  const seed = Math.floor(Math.random() * 2_147_483_647);
  const winners = pickWinners(seed, ticketRows(draw), draw.winnerCount);
  for (const userId of winners) notifyWinner(draw, userId);
  return {
    ...draw,
    drawnAt: now,
    drawSeed: seed,
    winners: winners.map((userId, index) => ({
      userId,
      nickname: nicknameOf(userId),
      winnerOrder: index + 1,
    })),
  };
};

const settledDraws = (): StoredDraw[] => {
  const now = seoulNow();
  const draws = readDraws();
  if (!draws.some((draw) => !draw.drawnAt && draw.drawAt <= now)) return draws;
  const next = draws.map((draw) =>
    !draw.drawnAt && draw.drawAt <= now ? runDraw(draw, now) : draw,
  );
  writeDraws(next);
  return next;
};

const summary = (draw: StoredDraw, lang: DemoLang, now: string) => ({
  id: draw.id,
  title: draw.title[lang],
  prizeName: draw.prizeName[lang],
  prizeDescription: draw.prizeDescription[lang],
  winnerCount: draw.winnerCount,
  entryStartsAt: draw.entryStartsAt,
  entryEndsAt: draw.entryEndsAt,
  drawAt: draw.drawAt,
  status: statusOf(draw, now),
  drawnAt: draw.drawnAt,
  winners: draw.drawnAt
    ? draw.winners.map((winner) => mask(winner.nickname))
    : [],
});

export type DemoLuckyDrawWishView = {
  readonly id: number;
  readonly title: string;
  readonly prizeName: string;
  readonly entryEndsAt: string;
  readonly ended: boolean;
};

export function demoLuckyDrawWishView(
  drawId: number,
  lang: DemoLang,
): DemoLuckyDrawWishView | null {
  const draw = settledDraws().find((item) => item.id === drawId);
  if (!draw) return null;
  return {
    id: draw.id,
    title: draw.title[lang],
    prizeName: draw.prizeName[lang],
    entryEndsAt: draw.entryEndsAt,
    ended: seoulNow() >= draw.entryEndsAt,
  };
}

const adminView = (draw: StoredDraw, now: string) => {
  const rows = ticketRows(draw);
  return {
    ...summary(draw, "ko", now),
    drawSeed: draw.drawSeed,
    entrantCount: rows.length,
    entryCount: rows.reduce((sum, row) => sum + row.entryCount, 0),
    purchaseCount: rows.reduce(
      (sum, row) => sum + (row.entryCount > 0 ? row.purchaseCount : 0),
      0,
    ),
    winners: draw.winners,
  };
};

const pickCurrent = (
  draws: readonly StoredDraw[],
  now: string,
): StoredDraw | undefined => {
  const byStartDesc = [...draws].sort((left, right) =>
    right.entryStartsAt.localeCompare(left.entryStartsAt),
  );
  return (
    byStartDesc.find((draw) => statusOf(draw, now) === "OPEN") ??
    byStartDesc.find((draw) => statusOf(draw, now) === "CLOSED") ??
    [...byStartDesc]
      .reverse()
      .find((draw) => statusOf(draw, now) === "SCHEDULED") ??
    [...draws]
      .filter((draw) => draw.drawnAt)
      .sort((left, right) =>
        (right.drawnAt ?? "").localeCompare(left.drawnAt ?? ""),
      )[0]
  );
};

const current = (request: DemoRequest): Response => {
  const now = seoulNow();
  const draw = pickCurrent(settledDraws(), now);
  return draw ? demoJson(summary(draw, request.lang, now)) : demoNoContent();
};

const notFound = (): Response =>
  demoError(404, "LUCKY_DRAW_NOT_FOUND", "추첨을 찾을 수 없습니다.");

const findDraw = (request: DemoRequest): StoredDraw | undefined =>
  settledDraws().find((draw) => draw.id === idParam(request, "drawId"));

const myStatus = (draw: StoredDraw, account: DemoAccount) => {
  const today = seoulNow().slice(0, 10);
  const entries = readEntries();
  const row = ticketRow(draw, account.id, entries);
  return {
    drawId: draw.id,
    enteredToday: entries.some(
      (item) =>
        item.drawId === draw.id &&
        item.userId === account.id &&
        item.entryDate === today,
    ),
    entryCount: row.entryCount,
    purchaseCount: row.purchaseCount,
    tickets: row.tickets,
  };
};

const withMember = (
  request: DemoRequest,
  handle: (draw: StoredDraw, account: DemoAccount) => Response,
): Response => {
  if (!request.account)
    return demoError(401, "UNAUTHENTICATED", "로그인이 필요합니다.");
  const draw = findDraw(request);
  return draw ? handle(draw, request.account) : notFound();
};

const enter = (request: DemoRequest): Response =>
  withMember(request, (draw, account) => {
    if (statusOf(draw, seoulNow()) !== "OPEN") {
      return demoError(
        409,
        "LUCKY_DRAW_NOT_OPEN",
        "지금은 응모 기간이 아닙니다.",
      );
    }
    if (myStatus(draw, account).enteredToday) {
      return demoError(
        409,
        "LUCKY_DRAW_ALREADY_ENTERED",
        "오늘은 이미 응모했습니다. 내일 다시 응모해 주세요.",
      );
    }
    writeEntries([
      ...readEntries(),
      {
        drawId: draw.id,
        userId: account.id,
        entryDate: seoulNow().slice(0, 10),
      },
    ]);
    return demoJson(myStatus(draw, account), 201);
  });

const codePoints = (value: string): number => Array.from(value.trim()).length;

const inputError = (input: Partial<DrawInput>): string | null => {
  const winnerCount = Number(input.winnerCount);
  if (!Number.isInteger(winnerCount) || winnerCount < 1 || winnerCount > 10) {
    return "당첨 인원은 1명 이상 10명 이하여야 합니다.";
  }
  const title = codePoints(input.title ?? "");
  const prize = codePoints(input.prizeName ?? "");
  const description = codePoints(input.prizeDescription ?? "");
  if (title < 1 || title > 100 || prize < 1 || prize > 100)
    return "제목과 경품 이름은 1자 이상 100자 이하여야 합니다.";
  if (description < 1 || description > 1000)
    return "경품 설명은 1자 이상 1000자 이하여야 합니다.";
  const starts = input.entryStartsAt ?? "";
  const ends = input.entryEndsAt ?? "";
  if (!starts || !ends || ends <= starts)
    return "응모 종료 시각은 시작 시각보다 늦어야 합니다.";
  if (!input.drawAt || input.drawAt < ends)
    return "추첨 시각은 응모 종료 시각과 같거나 늦어야 합니다.";
  return null;
};

const normalize = (value: string): string =>
  value.length === 16 ? `${value}:00` : value;

const overlaps = (
  draws: readonly StoredDraw[],
  input: DrawInput,
  excludeId: number,
): boolean =>
  draws.some(
    (draw) =>
      draw.id !== excludeId &&
      draw.entryStartsAt < normalize(input.entryEndsAt) &&
      normalize(input.entryStartsAt) < draw.entryEndsAt,
  );

const toStored = (id: number, input: DrawInput): StoredDraw => ({
  id,
  title: plainText(input.title.trim()),
  prizeName: plainText(input.prizeName.trim()),
  prizeDescription: plainText(input.prizeDescription.trim()),
  winnerCount: Number(input.winnerCount),
  entryStartsAt: normalize(input.entryStartsAt),
  entryEndsAt: normalize(input.entryEndsAt),
  drawAt: normalize(input.drawAt),
  drawnAt: null,
  drawSeed: null,
  winners: [],
});

const saveDraw = (request: DemoRequest, editingId: number | null): Response => {
  const input = readJsonBody<DrawInput>(request);
  const error = inputError(input);
  if (error) return demoError(400, "BAD_REQUEST", error);
  const draws = settledDraws();
  const now = seoulNow();
  const previous =
    editingId === null
      ? undefined
      : draws.find((draw) => draw.id === editingId);
  if (editingId !== null && !previous) return notFound();
  if (previous && statusOf(previous, now) !== "SCHEDULED")
    return startedError();
  if (overlaps(draws, input as DrawInput, editingId ?? -1)) {
    return demoError(
      409,
      "LUCKY_DRAW_PERIOD_OVERLAP",
      "응모 기간이 겹치는 추첨이 이미 있습니다.",
    );
  }
  const id = editingId ?? Math.max(0, ...draws.map((draw) => draw.id)) + 1;
  const saved = toStored(id, input as DrawInput);
  writeDraws(
    previous
      ? draws.map((draw) => (draw.id === id ? saved : draw))
      : [...draws, saved],
  );
  return demoJson(adminView(saved, now), previous ? 200 : 201);
};

const startedError = (): Response =>
  demoError(
    409,
    "LUCKY_DRAW_ALREADY_STARTED",
    "응모가 시작된 추첨은 수정하거나 삭제할 수 없습니다.",
  );

const removeDraw = (request: DemoRequest): Response => {
  const draw = findDraw(request);
  if (!draw) return notFound();
  if (statusOf(draw, seoulNow()) !== "SCHEDULED") return startedError();
  writeDraws(readDraws().filter((item) => item.id !== draw.id));
  return demoNoContent();
};

const adminList = (): Response => {
  const now = seoulNow();
  const draws = [...settledDraws()].sort((left, right) =>
    right.entryStartsAt.localeCompare(left.entryStartsAt),
  );
  return demoJson(draws.map((draw) => adminView(draw, now)));
};

export const luckyDrawRoutes: readonly DemoRoute[] = [
  { method: "GET", path: "/lucky-draws/current", handle: current },
  {
    method: "GET",
    path: "/lucky-draws/:drawId/me",
    handle: (request) =>
      withMember(request, (draw, account) => demoJson(myStatus(draw, account))),
  },
  { method: "POST", path: "/lucky-draws/:drawId/entries", handle: enter },
  { method: "GET", path: "/admin/lucky-draws", handle: adminOnly(adminList) },
  {
    method: "GET",
    path: "/admin/lucky-draws/:drawId",
    handle: adminOnly((request) => {
      const draw = findDraw(request);
      return draw ? demoJson(adminView(draw, seoulNow())) : notFound();
    }),
  },
  {
    method: "POST",
    path: "/admin/lucky-draws",
    handle: adminOnly((request) => saveDraw(request, null)),
  },
  {
    method: "PUT",
    path: "/admin/lucky-draws/:drawId",
    handle: adminOnly((request) =>
      saveDraw(request, idParam(request, "drawId")),
    ),
  },
  {
    method: "DELETE",
    path: "/admin/lucky-draws/:drawId",
    handle: adminOnly(removeDraw),
  },
];
