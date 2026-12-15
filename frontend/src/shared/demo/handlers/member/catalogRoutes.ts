import { demoIso, demoLocalDateTime } from "../../demoClock";
import { DEMO_PRODUCTS } from "../../demoCatalog";
import {
  type DemoRequest,
  type DemoRoute,
  demoError,
  demoIcs,
  demoJson,
  demoNoContent,
  demoNotFound,
  queryNumber,
  readJsonBody,
} from "../../demoHttp";
import { demoImage } from "../../demoImages";
import { nextDemoId, readDemoState, writeDemoState } from "../../demoStore";
import {
  findProduct,
  formText,
  productIdParam,
  productName,
  withAccount,
} from "./memberSupport";
import { isWithdrawnAuthor } from "../adminOps/withdrawnAuthors";
import { demoReviewReservationProblem } from "./bookingRoutes";
import {
  adminHiddenReviewIds,
  mirrorReview,
  removeAdminReview,
} from "./adminMirror";

type ReviewImage = {
  readonly id: number;
  readonly originalFilename: string;
  readonly url: string;
  readonly sortOrder: number;
};

type StoredReview = {
  readonly reviewId: number;
  readonly productId: number;
  readonly userId: number;
  readonly rating: number;
  readonly content: string;
  readonly createdAt: string;
  readonly images: readonly ReviewImage[];
  readonly verifiedPurchase: boolean;
  readonly helpfulCount: number;
  readonly hidden: boolean;
};

type StoredSchedule = {
  readonly scheduleId: number;
  readonly userId: number;
  readonly productId: number;
  readonly title: string;
  readonly startAt: string;
  readonly endAt: string;
};

const REVIEWS = "member-reviews";
const SCHEDULES = "member-schedules";

const REVIEW_LINES: readonly string[] = [
  "강사님이 정말 친절하셨고 두 시간이 금방 지나갔어요.",
  "예약부터 체험까지 안내가 꼼꼼해서 처음인데도 편했어요.",
  "사진이 너무 예쁘게 나와서 바로 프로필로 바꿨어요.",
  "다음에는 친구들이랑 같이 또 오고 싶어요!",
];

const REVIEW_OWNER_BY_OFFSET: readonly (number | undefined)[] = [
  101,
  undefined,
  1,
];

function seedReviews(): StoredReview[] {
  return DEMO_PRODUCTS.flatMap((product, index) =>
    [0, 1, 2].map((offset) => {
      const reviewId = 300 + index * 3 + offset;
      return {
        reviewId,
        productId: product.id,
        userId: REVIEW_OWNER_BY_OFFSET[offset] ?? 900 + index,
        rating: 5 - ((index + offset) % 2),
        content: REVIEW_LINES[(index + offset) % REVIEW_LINES.length],
        createdAt: demoIso(-(index * 3 + offset + 2), 18),
        images:
          offset === 0
            ? [
                {
                  id: reviewId * 10,
                  originalFilename: "review-photo.png",
                  url: demoImage("REVIEW", reviewId, 600, 400),
                  sortOrder: 0,
                },
              ]
            : [],
        verifiedPurchase: true,
        helpfulCount: (reviewId % 7) + 1,
        hidden: false,
      };
    }),
  );
}

function seedSchedules(): StoredSchedule[] {
  return [101, 1].flatMap((userId) =>
    [1, 4, 8].map((productId, index) => {
      const product = findProduct(productId) ?? DEMO_PRODUCTS[0];
      return {
        scheduleId: 200 + userId * 10 + index,
        userId,
        productId,
        title: `${product.name.ko}`,
        startAt: demoLocalDateTime(index * 4 + 2, 14),
        endAt: demoLocalDateTime(index * 4 + 2, 16),
      };
    }),
  );
}

const readReviews = (): StoredReview[] => readDemoState(REVIEWS, seedReviews);
const writeReviews = (items: StoredReview[]): void =>
  writeDemoState(REVIEWS, items);
const readSchedules = (): StoredSchedule[] =>
  readDemoState(SCHEDULES, seedSchedules);
const writeSchedules = (items: StoredSchedule[]): void =>
  writeDemoState(SCHEDULES, items);

const uploadedImages = (
  request: DemoRequest,
  reviewId: number,
): ReviewImage[] => {
  const files = request.formData?.getAll("images") ?? [];
  return files
    .filter((file): file is File => file instanceof File)
    .map((file, index) => ({
      id: reviewId * 10 + index,
      originalFilename: file.name,
      url: demoImage("PHOTO", reviewId + index, 600, 400),
      sortOrder: index,
    }));
};

const REVIEW_CONTENT_MAX = 2000;

const badReview = (message: string): Response =>
  demoError(400, "BAD_REQUEST", message);

function reviewInputProblem(request: DemoRequest): Response | null {
  const rating = Number(formText(request, "rating"));
  const content = formText(request, "content") ?? "";
  const valid =
    Number.isInteger(rating) &&
    rating >= 1 &&
    rating <= 5 &&
    content.trim().length > 0 &&
    content.length <= REVIEW_CONTENT_MAX;
  return valid ? null : badReview("입력값을 확인해 주세요.");
}

function reviewCreateProblem(
  request: DemoRequest,
  userId: number,
): Response | null {
  const productId = productIdParam(request);
  const reservationId = Number(formText(request, "reservationId"));
  const reviews = readReviews();
  if (reviews.some((item) => item.productId === productId && item.userId === userId))
    return demoError(
      400,
      "PRODUCT_REVIEW_ALREADY_WRITTEN",
      "이 상품에는 이미 리뷰를 작성했습니다.",
    );
  const problem = demoReviewReservationProblem(userId, productId, reservationId);
  if (problem)
    return demoError(problem.status, problem.errorCode, problem.message);
  return null;
}

function createReview(request: DemoRequest): Response | Promise<Response> {
  return withAccount(request, (account) => {
    const problem =
      reviewInputProblem(request) ?? reviewCreateProblem(request, account.id);
    if (problem) return problem;
    const reviewId = nextDemoId("member-review", 400);
    const review: StoredReview = {
      reviewId,
      productId: productIdParam(request),
      userId: account.id,
      rating: Number(formText(request, "rating") ?? 5),
      content: formText(request, "content") ?? "좋은 체험이었어요.",
      createdAt: new Date().toISOString(),
      images: uploadedImages(request, reviewId),
      verifiedPurchase: true,
      helpfulCount: 0,
      hidden: false,
    };
    writeReviews([...readReviews(), review]);
    mirrorReview(review);
    return demoJson(review, 201);
  });
}

function updateReview(request: DemoRequest): Response | Promise<Response> {
  return withAccount(request, (account) => {
    const reviewId = Number(request.params.reviewId);
    const found = readReviews().find((item) => item.reviewId === reviewId);
    if (!found) return demoNotFound();
    if (found.userId !== account.id) {
      return demoError(
        403,
        "REVIEW_FORBIDDEN",
        "본인 리뷰만 수정할 수 있습니다.",
      );
    }
    const problem = reviewInputProblem(request);
    if (problem) return problem;
    const updated: StoredReview = {
      ...found,
      rating: Number(formText(request, "rating") ?? found.rating),
      content: formText(request, "content") ?? found.content,
    };
    writeReviews(
      readReviews().map((item) =>
        item.reviewId === reviewId ? updated : item,
      ),
    );
    mirrorReview(updated);
    return demoJson(updated);
  });
}

function deleteReview(request: DemoRequest): Response | Promise<Response> {
  return withAccount(request, (account) => {
    const reviewId = Number(request.params.reviewId);
    const owned = readReviews().some(
      (item) => item.reviewId === reviewId && item.userId === account.id,
    );
    if (!owned) return demoNotFound();
    writeReviews(readReviews().filter((item) => item.reviewId !== reviewId));
    removeAdminReview(reviewId);
    return demoNoContent();
  });
}

const reviewNotFound = (): Response =>
  demoError(400, "INVALID_INPUT", "리뷰를 찾을 수 없습니다.");

function reportReview(request: DemoRequest): Response | Promise<Response> {
  return withAccount(request, () => {
    const reviewId = Number(request.params.reviewId);
    const found = readReviews().find((item) => item.reviewId === reviewId);
    if (found && isWithdrawnAuthor(found.userId)) return reviewNotFound();
    return demoNoContent();
  });
}

function helpfulReview(request: DemoRequest): Response | Promise<Response> {
  return withAccount(request, () => {
    const reviewId = Number(request.params.reviewId);
    const found = readReviews().find((item) => item.reviewId === reviewId);
    if (!found) return demoNotFound();
    if (isWithdrawnAuthor(found.userId)) return reviewNotFound();
    const helpfulCount = found.helpfulCount + 1;
    writeReviews(
      readReviews().map((item) =>
        item.reviewId === reviewId ? { ...item, helpfulCount } : item,
      ),
    );
    return demoJson({ helpfulCount });
  });
}

const scheduleResponse = (item: StoredSchedule) => ({
  scheduleId: item.scheduleId,
  productId: item.productId,
  title: item.title,
  startAt: item.startAt,
  endAt: item.endAt,
});

function listSchedules(request: DemoRequest): Response | Promise<Response> {
  return withAccount(request, (account) => {
    const size = queryNumber(request, "size", 10);
    const cursorId = queryNumber(request, "cursorId", Number.MAX_SAFE_INTEGER);
    const mine = readSchedules()
      .filter(
        (item) => item.userId === account.id && item.scheduleId < cursorId,
      )
      .sort((a, b) => b.scheduleId - a.scheduleId);
    const page = mine.slice(0, size);
    const hasNext = mine.length > size;
    return demoJson({
      schedules: page.map(scheduleResponse),
      hasNext,
      nextCursorId: hasNext
        ? (page[page.length - 1]?.scheduleId ?? null)
        : null,
    });
  });
}

type ScheduleBody = {
  productId: number;
  title: string;
  startAt: string;
  endAt: string;
};

function createSchedule(request: DemoRequest): Response | Promise<Response> {
  return withAccount(request, (account) => {
    const body = readJsonBody<ScheduleBody>(request);
    const item: StoredSchedule = {
      scheduleId: nextDemoId("member-schedule", 3000),
      userId: account.id,
      productId: Number(body.productId ?? 1),
      title: body.title ?? "새 일정",
      startAt: body.startAt ?? demoLocalDateTime(1, 10),
      endAt: body.endAt ?? demoLocalDateTime(1, 11),
    };
    writeSchedules([...readSchedules(), item]);
    return demoJson(scheduleResponse(item), 201);
  });
}

function findSchedule(request: DemoRequest): StoredSchedule | null {
  const scheduleId = Number(request.params.scheduleId);
  return (
    readSchedules().find(
      (item) =>
        item.scheduleId === scheduleId && item.userId === request.account?.id,
    ) ?? null
  );
}

function updateSchedule(request: DemoRequest): Response | Promise<Response> {
  return withAccount(request, () => {
    const found = findSchedule(request);
    if (!found) return demoNotFound();
    const body = readJsonBody<ScheduleBody>(request);
    const updated: StoredSchedule = {
      ...found,
      title: body.title ?? found.title,
      startAt: body.startAt ?? found.startAt,
      endAt: body.endAt ?? found.endAt,
    };
    writeSchedules(
      readSchedules().map((item) =>
        item.scheduleId === found.scheduleId ? updated : item,
      ),
    );
    return demoJson(scheduleResponse(updated));
  });
}

function scheduleRoute(
  handle: (found: StoredSchedule, request: DemoRequest) => Response,
): (request: DemoRequest) => Response | Promise<Response> {
  return (request) =>
    withAccount(request, () => {
      const found = findSchedule(request);
      return found ? handle(found, request) : demoNotFound();
    });
}

const ATTRACTIONS: readonly {
  readonly name: string;
  readonly category: string;
}[] = [
  { name: "뚝섬 한강공원 산책로", category: "자연관광지" },
  { name: "광장시장", category: "쇼핑" },
  { name: "K-팝 스타 거리", category: "문화시설" },
  { name: "해방촌 루프톱 카페 거리", category: "음식" },
  { name: "창덕궁 후원", category: "역사관광지" },
  { name: "명동 굿즈 골목", category: "쇼핑" },
  { name: "남산 서울타워 전망대", category: "자연관광지" },
  { name: "올림픽공원 평화의 광장", category: "문화시설" },
];

export function demoTourAttractions(seed: number, size: number) {
  return ATTRACTIONS.slice(
    0,
    Math.max(1, Math.min(size, ATTRACTIONS.length)),
  ).map((item, index) => ({
    attractionCode: `ATTR-${seed}-${index + 1}`,
    name: item.name,
    areaName: "서울",
    signguName: "중구",
    categoryLarge: item.category,
    categoryMiddle: item.category,
    rank: index + 1,
    mapX: 126.98 + index * 0.01,
    mapY: 37.56 - index * 0.006,
    score: Number((0.95 - index * 0.07).toFixed(2)),
    reason: "상품 위치에서 가깝고 방문객 평가가 높은 관광지입니다.",
  }));
}

export const catalogRoutes: readonly DemoRoute[] = [
  {
    method: "GET",
    path: "/mypage/reviews",
    handle: (request) =>
      withAccount(request, (account) =>
        demoJson(readReviews().filter((item) => item.userId === account.id)),
      ),
  },
  {
    method: "GET",
    path: "/products/:productId/reviews",
    handle: (request) => {
      const hiddenIds = adminHiddenReviewIds();
      return demoJson(
        readReviews()
          .filter(
            (item) =>
              item.productId === productIdParam(request) &&
              !item.hidden &&
              !hiddenIds.has(item.reviewId) &&
              !isWithdrawnAuthor(item.userId),
          )
          .map((item) => ({ ...item, hidden: false })),
      );
    },
  },
  {
    method: "POST",
    path: "/products/:productId/reviews",
    handle: createReview,
  },
  {
    method: "PUT",
    path: "/products/:productId/reviews/:reviewId",
    handle: updateReview,
  },
  {
    method: "DELETE",
    path: "/products/:productId/reviews/:reviewId",
    handle: deleteReview,
  },
  {
    method: "POST",
    path: "/products/:productId/reviews/:reviewId/helpful",
    handle: helpfulReview,
  },
  {
    method: "POST",
    path: "/products/:productId/reviews/:reviewId/reports",
    handle: reportReview,
  },
  { method: "GET", path: "/schedules", handle: listSchedules },
  { method: "POST", path: "/schedules", handle: createSchedule },
  { method: "PUT", path: "/schedules/:scheduleId", handle: updateSchedule },
  {
    method: "DELETE",
    path: "/schedules/:scheduleId",
    handle: (request) =>
      withAccount(request, (account) => {
        const scheduleId = Number(request.params.scheduleId);
        writeSchedules(
          readSchedules().filter(
            (item) =>
              !(item.scheduleId === scheduleId && item.userId === account.id),
          ),
        );
        return demoNoContent();
      }),
  },
  {
    method: "GET",
    path: "/schedules/:scheduleId",
    handle: scheduleRoute((found) => demoJson(scheduleResponse(found))),
  },
  {
    method: "GET",
    path: "/schedules/:scheduleId/calendar-export",
    handle: scheduleRoute((found) =>
      demoJson({
        googleCalendarUrl: `https://calendar.google.com/calendar/render?action=TEMPLATE&text=${encodeURIComponent(found.title)}`,
        icsRelativePath: `/schedules/${found.scheduleId}/calendar.ics`,
      }),
    ),
  },
  {
    method: "GET",
    path: "/schedules/:scheduleId/calendar.ics",
    handle: scheduleRoute((found) =>
      demoIcs(
        found.title,
        new Date(found.startAt).toISOString(),
        `schedule-${found.scheduleId}.ics`,
      ),
    ),
  },
];
