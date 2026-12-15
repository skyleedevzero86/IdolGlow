import type { AdminProductQna, ProductQna } from "../../../data/productQnaApi";
import type { DemoAccount } from "../../demoAccounts";
import { demoLocalDateTime } from "../../demoClock";
import {
  type DemoRequest,
  type DemoRoute,
  demoError,
  demoJson,
  demoNoContent,
  demoUnauthorized,
  readJsonBody,
} from "../../demoHttp";
import { nextDemoId, readDemoState, writeDemoState } from "../../demoStore";
import { productStore } from "./adminOpsData";
import { adminOnly, idParam } from "./adminOpsGuard";
import { isWithdrawnAuthor } from "./withdrawnAuthors";

type StoredQna = {
  readonly id: number;
  readonly productId: number;
  readonly authorId: number;
  readonly authorName: string;
  readonly question: string;
  readonly secret: boolean;
  readonly answer: string | null;
  readonly answeredAt: string | null;
  readonly deleted: boolean;
  readonly createdAt: string;
};

type Viewer = { readonly userId: number | null; readonly staff: boolean };

const STORE_KEY = "product-qnas";
const QUESTION_MAX = 500;
const ANSWER_MAX = 1000;
const PRODUCT_PAGE = 10;
const PENDING_PAGE = 20;

const SEED: readonly StoredQna[] = [
  {
    id: 1,
    productId: 1,
    authorId: 202,
    authorName: "서울여행자",
    question: "초보자도 따라갈 수 있는 난이도인가요?",
    secret: false,
    answer:
      "네, 처음 오시는 분 기준으로 진행합니다. 편한 운동화를 신고 오세요.",
    answeredAt: demoLocalDateTime(-2, 15),
    deleted: false,
    createdAt: demoLocalDateTime(-3, 11),
  },
  {
    id: 2,
    productId: 1,
    authorId: 203,
    authorName: "케이팝러버",
    question: "단체 예약 할인이 있는지 알고 싶습니다. 인원은 8명입니다.",
    secret: true,
    answer: null,
    answeredAt: null,
    deleted: false,
    createdAt: demoLocalDateTime(-1, 9),
  },
  {
    id: 3,
    productId: 1,
    authorId: 101,
    authorName: "guest",
    question: "수업 끝나고 영상 촬영도 해 주시나요?",
    secret: false,
    answer: null,
    answeredAt: null,
    deleted: false,
    createdAt: demoLocalDateTime(0, 10),
  },
];

class DemoQnaError extends Error {
  constructor(
    readonly status: number,
    readonly code: string,
    message: string,
  ) {
    super(message);
  }
}

const readQnas = (): readonly StoredQna[] =>
  readDemoState(STORE_KEY, () => SEED);

const writeQna = (next: StoredQna): void =>
  writeDemoState(STORE_KEY, [
    ...readQnas().filter((item) => item.id !== next.id),
    next,
  ]);

const viewerOf = (account: DemoAccount | null): Viewer => ({
  userId: account?.id ?? null,
  staff: account?.role === "ADMIN",
});

const maskName = (name: string): string => `${Array.from(name)[0] ?? ""}**`;

const newestFirst = (a: StoredQna, b: StoredQna): number =>
  b.createdAt.localeCompare(a.createdAt) || b.id - a.id;

function normalize(raw: unknown, max: number, label: string): string {
  const text = typeof raw === "string" ? raw.trim() : "";
  const length = Array.from(text).length;
  if (length < 1)
    throw new DemoQnaError(400, "BAD_REQUEST", `${label}을 적어 주세요.`);
  if (length > max)
    throw new DemoQnaError(
      400,
      "BAD_REQUEST",
      `${label}은 ${max}자 이하여야 합니다. length=${length}`,
    );
  return text;
}

function toResponse(qna: StoredQna, viewer: Viewer): ProductQna {
  const mine = viewer.userId !== null && viewer.userId === qna.authorId;
  const readable = !qna.secret || viewer.staff || mine;
  const answered = qna.answer !== null;
  return {
    id: qna.id,
    productId: qna.productId,
    question: readable ? qna.question : null,
    answer: readable ? qna.answer : null,
    secret: qna.secret,
    answered,
    authorName: readable ? qna.authorName : maskName(qna.authorName),
    authorWithdrawn: false,
    mine,
    canEdit: mine && !answered,
    canDelete: viewer.staff || (mine && !answered),
    createdAt: qna.createdAt,
    answeredAt: readable ? qna.answeredAt : null,
  };
}

function productExists(productId: number): boolean {
  return productStore.read().some((item) => item.id === productId);
}

function findLive(request: DemoRequest): StoredQna {
  const found = readQnas().find(
    (item) => item.id === idParam(request, "qnaId") && !item.deleted,
  );
  if (!found)
    throw new DemoQnaError(
      404,
      "PRODUCT_QNA_NOT_FOUND",
      "질문을 찾을 수 없습니다.",
    );
  return found;
}

function findInProduct(request: DemoRequest): StoredQna {
  const found = findLive(request);
  if (found.productId !== idParam(request, "productId"))
    throw new DemoQnaError(
      404,
      "PRODUCT_QNA_NOT_FOUND",
      "질문을 찾을 수 없습니다.",
    );
  return found;
}

function ensureAuthorBeforeAnswer(qna: StoredQna, viewer: Viewer): void {
  if (viewer.userId !== qna.authorId)
    throw new DemoQnaError(
      403,
      "PRODUCT_QNA_FORBIDDEN",
      "이 질문을 고치거나 지울 수 없습니다.",
    );
  if (qna.answer !== null)
    throw new DemoQnaError(
      409,
      "PRODUCT_QNA_ALREADY_ANSWERED",
      "이미 답변한 질문입니다.",
    );
}

function guarded(handle: (request: DemoRequest) => Response) {
  return (request: DemoRequest): Response => {
    try {
      return handle(request);
    } catch (error) {
      if (error instanceof DemoQnaError)
        return demoError(error.status, error.code, error.message);
      throw error;
    }
  };
}

function memberOnly(handle: (request: DemoRequest) => Response) {
  return (request: DemoRequest): Response =>
    request.account ? handle(request) : demoUnauthorized();
}

const pageOf = (request: DemoRequest): number =>
  Math.max(0, Number(request.query.get("page") ?? 0) || 0);

function list(request: DemoRequest): Response {
  const productId = idParam(request, "productId");
  if (!productExists(productId))
    throw new DemoQnaError(
      404,
      "PRODUCT_QNA_PRODUCT_NOT_FOUND",
      "상품을 찾을 수 없습니다.",
    );
  const viewer = viewerOf(request.account);
  const live = readQnas()
    .filter((item) => item.productId === productId && !item.deleted)
    .filter((item) => !isWithdrawnAuthor(item.authorId))
    .sort(newestFirst);
  const page = pageOf(request);
  const items = live.slice(page * PRODUCT_PAGE, (page + 1) * PRODUCT_PAGE);
  return demoJson({
    items: items.map((item) => toResponse(item, viewer)),
    totalCount: live.length,
    page,
    size: PRODUCT_PAGE,
    hasNext: (page + 1) * PRODUCT_PAGE < live.length,
  });
}

function ask(request: DemoRequest): Response {
  const account = request.account as DemoAccount;
  const productId = idParam(request, "productId");
  if (!productExists(productId))
    throw new DemoQnaError(
      404,
      "PRODUCT_QNA_PRODUCT_NOT_FOUND",
      "상품을 찾을 수 없습니다.",
    );
  const body = readJsonBody<Record<string, unknown>>(request);
  const qna: StoredQna = {
    id: nextDemoId("product-qna", SEED.length + 1),
    productId,
    authorId: account.id,
    authorName: account.nickname,
    question: normalize(body.question, QUESTION_MAX, "질문"),
    secret: body.secret === true,
    answer: null,
    answeredAt: null,
    deleted: false,
    createdAt: demoLocalDateTime(
      0,
      new Date().getHours(),
      new Date().getMinutes(),
    ),
  };
  writeQna(qna);
  return demoJson(toResponse(qna, viewerOf(account)), 201);
}

function edit(request: DemoRequest): Response {
  const viewer = viewerOf(request.account);
  const qna = findInProduct(request);
  ensureAuthorBeforeAnswer(qna, viewer);
  const body = readJsonBody<Record<string, unknown>>(request);
  const next = {
    ...qna,
    question: normalize(body.question, QUESTION_MAX, "질문"),
    secret: body.secret === true,
  };
  writeQna(next);
  return demoJson(toResponse(next, viewer));
}

function remove(request: DemoRequest): Response {
  const viewer = viewerOf(request.account);
  const qna = findInProduct(request);
  if (!viewer.staff) ensureAuthorBeforeAnswer(qna, viewer);
  writeQna({ ...qna, deleted: true });
  return demoNoContent();
}

const KEYWORD_MAX = 50;

function keywordOf(request: DemoRequest): string | null {
  const trimmed = (request.query.get("keyword") ?? "").trim();
  if (!trimmed) return null;
  const length = [...trimmed].length;
  if (length > KEYWORD_MAX)
    throw new DemoQnaError(
      400,
      "BAD_REQUEST",
      `검색어는 ${KEYWORD_MAX}자 이하여야 합니다. length=${length}`,
    );
  return trimmed.toLowerCase();
}

function pending(request: DemoRequest): Response {
  const keyword = keywordOf(request);
  const names = new Map(
    productStore.read().map((item) => [item.id, item.name]),
  );
  const matches = (item: StoredQna): boolean =>
    keyword === null ||
    [item.question, names.get(item.productId) ?? "", item.authorName].some(
      (field) => field.toLowerCase().includes(keyword),
    );
  const waiting = readQnas()
    .filter((item) => item.answer === null && !item.deleted)
    .filter(matches)
    .sort((a, b) => -newestFirst(a, b));
  const page = pageOf(request);
  const items: AdminProductQna[] = waiting
    .slice(page * PENDING_PAGE, (page + 1) * PENDING_PAGE)
    .map((item) => ({
      id: item.id,
      productId: item.productId,
      productName: names.get(item.productId) ?? "",
      question: item.question,
      secret: item.secret,
      authorName: item.authorName,
      authorWithdrawn: isWithdrawnAuthor(item.authorId),
      createdAt: item.createdAt,
    }));
  return demoJson({
    items,
    totalCount: waiting.length,
    page,
    size: PENDING_PAGE,
    hasNext: (page + 1) * PENDING_PAGE < waiting.length,
  });
}

function saveAnswer(request: DemoRequest, editing: boolean): Response {
  const qna = findLive(request);
  if (!editing && qna.answer !== null)
    throw new DemoQnaError(
      409,
      "PRODUCT_QNA_ALREADY_ANSWERED",
      "이미 답변한 질문입니다.",
    );
  if (editing && qna.answer === null)
    throw new DemoQnaError(
      404,
      "PRODUCT_QNA_ANSWER_NOT_FOUND",
      "고칠 답변이 없습니다.",
    );
  const body = readJsonBody<Record<string, unknown>>(request);
  const next = {
    ...qna,
    answer: normalize(body.answer, ANSWER_MAX, "답변"),
    answeredAt: qna.answeredAt ?? demoLocalDateTime(0, new Date().getHours()),
  };
  writeQna(next);
  return demoJson(toResponse(next, viewerOf(request.account)));
}

const QNA_PATH = "/products/:productId/qnas";
const ADMIN_PATH = "/admin/product-qnas";

export const productQnaRoutes: readonly DemoRoute[] = [
  { method: "GET", path: QNA_PATH, handle: guarded(list) },
  { method: "POST", path: QNA_PATH, handle: memberOnly(guarded(ask)) },
  {
    method: "PUT",
    path: `${QNA_PATH}/:qnaId`,
    handle: memberOnly(guarded(edit)),
  },
  {
    method: "DELETE",
    path: `${QNA_PATH}/:qnaId`,
    handle: memberOnly(guarded(remove)),
  },
  {
    method: "GET",
    path: `${ADMIN_PATH}/pending`,
    handle: adminOnly(guarded(pending)),
  },
  {
    method: "POST",
    path: `${ADMIN_PATH}/:qnaId/answer`,
    handle: adminOnly(guarded((request) => saveAnswer(request, false))),
  },
  {
    method: "PUT",
    path: `${ADMIN_PATH}/:qnaId/answer`,
    handle: adminOnly(guarded((request) => saveAnswer(request, true))),
  },
];
