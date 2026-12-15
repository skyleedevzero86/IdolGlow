import { demoIso } from "../../demoClock";
import {
  type DemoRequest,
  type DemoRoute,
  demoError,
  demoForbidden,
  demoJson,
  demoNoContent,
  demoNotFound,
  readJsonBody,
} from "../../demoHttp";
import { readDemoState, writeDemoState } from "../../demoStore";
import { DEMO_FESTIVALS } from "./festivalSeeds";

type DeadLetter = {
  readonly id: number;
  readonly consumerName: string;
  readonly eventId: string;
  readonly errorType: string | null;
  readonly failedAt: string;
  readonly reprocessedAt: string | null;
};

type ExternalId = { readonly scheme: string; readonly id: string };

const DEAD_LETTERS_KEY = "event-dead-letters";
const EXTERNAL_IDS_KEY = "event-external-ids";

const seedDeadLetters = (): DeadLetter[] => [
  {
    id: 31,
    consumerName: "event-meta-projection",
    eventId: "EVT-2026-005",
    errorType: "TimeoutException",
    failedAt: demoIso(-1, 3, 12),
    reprocessedAt: null,
  },
  {
    id: 32,
    consumerName: "event-meta-interest-alert",
    eventId: "EVT-2026-006",
    errorType: "IllegalStateException",
    failedAt: demoIso(-1, 4, 40),
    reprocessedAt: null,
  },
  {
    id: 33,
    consumerName: "event-meta-projection",
    eventId: "EVT-2026-008",
    errorType: "DataIntegrityViolationException",
    failedAt: demoIso(-2, 22, 5),
    reprocessedAt: null,
  },
  {
    id: 34,
    consumerName: "event-meta-interest-alert",
    eventId: "EVT-2026-001",
    errorType: "TimeoutException",
    failedAt: demoIso(-4, 11, 30),
    reprocessedAt: demoIso(-3, 9, 0),
  },
];

const seedExternalIds = (): Record<string, ExternalId[]> =>
  Object.fromEntries(
    DEMO_FESTIVALS.map((seed) => [
      seed.globalId,
      [{ scheme: seed.source, id: seed.contentId }],
    ]),
  );

const isAdmin = (request: DemoRequest): boolean =>
  request.account?.role === "ADMIN";

const readDeadLetters = (): DeadLetter[] =>
  readDemoState<DeadLetter[]>(DEAD_LETTERS_KEY, seedDeadLetters);

const listDeadLetters = (request: DemoRequest): Response => {
  if (!isAdmin(request)) return demoForbidden();
  const pendingOnly = request.query.get("pendingOnly") === "true";
  return demoJson(
    readDeadLetters().filter(
      (item) => !pendingOnly || item.reprocessedAt === null,
    ),
  );
};

const reprocess = (request: DemoRequest): Response => {
  if (!isAdmin(request)) return demoForbidden();
  const id = Number(request.params.id);
  const letters = readDeadLetters();
  const target = letters.find((item) => item.id === id);
  if (!target) return demoNotFound();
  const updated: DeadLetter = {
    ...target,
    reprocessedAt: new Date().toISOString(),
  };
  writeDemoState(
    DEAD_LETTERS_KEY,
    letters.map((item) => (item.id === id ? updated : item)),
  );
  return demoJson({
    deadLetter: updated,
    result: id % 2 === 0 ? "APPLIED" : "DUPLICATE",
  });
};

const readExternalIds = (): Record<string, ExternalId[]> =>
  readDemoState<Record<string, ExternalId[]>>(
    EXTERNAL_IDS_KEY,
    seedExternalIds,
  );

const knownGlobalId = (globalId: string): boolean =>
  DEMO_FESTIVALS.some((seed) => seed.globalId === globalId);

const listExternalIds = (request: DemoRequest): Response => {
  if (!isAdmin(request)) return demoForbidden();
  if (!knownGlobalId(request.params.globalId)) return demoNotFound();
  return demoJson(readExternalIds()[request.params.globalId] ?? []);
};

const attachExternalId = (request: DemoRequest): Response => {
  if (!isAdmin(request)) return demoForbidden();
  const globalId = request.params.globalId;
  if (!knownGlobalId(globalId)) return demoNotFound();
  const body = readJsonBody<{ scheme: string; externalId: string }>(request);
  const scheme = body.scheme?.trim() ?? "";
  const id = body.externalId?.trim() ?? "";
  if (!scheme || !id)
    return demoError(400, "INVALID_INPUT", "공급처와 외부 ID를 입력해 주세요.");
  const all = readExternalIds();
  const current = all[globalId] ?? [];
  if (current.some((item) => item.scheme === scheme && item.id === id)) {
    return demoError(
      409,
      "EVENT_EXTERNAL_ID_DUPLICATED",
      "이미 연결된 외부 ID입니다.",
    );
  }
  writeDemoState(EXTERNAL_IDS_KEY, {
    ...all,
    [globalId]: [...current, { scheme, id }],
  });
  return demoJson({ scheme, id });
};

const detachExternalId = (request: DemoRequest): Response => {
  if (!isAdmin(request)) return demoForbidden();
  const { globalId, scheme, externalId } = request.params;
  const all = readExternalIds();
  const current = all[globalId] ?? [];
  writeDemoState(EXTERNAL_IDS_KEY, {
    ...all,
    [globalId]: current.filter(
      (item) => !(item.scheme === scheme && item.id === externalId),
    ),
  });
  return demoNoContent();
};

const adminOnly =
  (payload: () => unknown) =>
  (request: DemoRequest): Response =>
    isAdmin(request) ? demoJson(payload()) : demoForbidden();

export const eventAdminRoutes: readonly DemoRoute[] = [
  {
    method: "GET",
    path: "/api/admin/event-meta/dead-letters",
    handle: listDeadLetters,
  },
  {
    method: "POST",
    path: "/api/admin/event-meta/dead-letters/:id/reprocess",
    handle: reprocess,
  },
  {
    method: "GET",
    path: "/api/admin/events/:globalId/external-ids",
    handle: listExternalIds,
  },
  {
    method: "POST",
    path: "/api/admin/events/:globalId/external-ids",
    handle: attachExternalId,
  },
  {
    method: "DELETE",
    path: "/api/admin/events/:globalId/external-ids/:scheme/:externalId",
    handle: detachExternalId,
  },
  {
    method: "POST",
    path: "/api/admin/event-search/reindex",
    handle: adminOnly(() => ({ indexed: DEMO_FESTIVALS.length, stale: 0 })),
  },
];
