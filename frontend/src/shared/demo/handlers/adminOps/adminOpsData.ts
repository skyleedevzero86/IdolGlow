import type { ProductEventSaleInput } from "../../../data/productEventSale";
import { DEMO_EVENT_PRODUCTS } from "../../demoEventCatalog";
import { seedDemoEvent, seedEventDayEvent } from "./productEventDemo";
import type {
  AdminOptionSummary,
  AdminPaymentLogSummary,
  AdminPaymentRefundSummary,
  AdminPaymentSummary,
  AdminReservationSummary,
  AdminSlotSummary,
  PaymentStatus,
  ProductLocationSummary,
  ProductTourAttractionItem,
  ReservationStatus,
} from "../../../data/adminBookingApi";
import type { AdminAuthVerificationLog } from "../../../data/adminAuthVerificationApi";
import type { PartnerSummary } from "../../../data/adminPartnerApi";
import type { AdminProductReviewSummary } from "../../../data/adminReviewApi";
import type {
  AdminUserAccountStatus,
  AdminUserRole,
  AdminUserSummary,
} from "../../../data/adminUserApi";
import type { OpsChangeItem } from "../../../data/opsChangeApi";
import { DEMO_ACCOUNTS } from "../../demoAccounts";
import { DEMO_PRODUCT_PRECAUTIONS, DEMO_PRODUCTS } from "../../demoCatalog";
import { demoDate, demoIso } from "../../demoClock";
import { demoAvatar, demoImage } from "../../demoImages";
import { readDemoState, writeDemoState } from "../../demoStore";

export type StoredProduct = {
  readonly id: number;
  readonly name: string;
  readonly description: string;
  readonly basePrice: number;
  readonly optionIds: readonly number[];
  readonly tagNames: readonly string[];
  readonly slotStartDate: string | null;
  readonly slotEndDate: string | null;
  readonly slotStartTime: string | null;
  readonly slotEndTime: string | null;
  readonly location: ProductLocationSummary | null;
  readonly thumbnailUrl: string | null;
  readonly imageUrls: readonly string[];
  readonly tourAttractionPicks: readonly ProductTourAttractionItem[];
  readonly event?: ProductEventSaleInput | null;
  readonly saleStartsAt?: string | null;
  readonly saleEndsAt?: string | null;
  readonly precautions?: string | null;
};

export type StoredPayment = AdminPaymentSummary & {
  readonly canceledAt: string | null;
};

const KEY = {
  products: "adminops-products",
  options: "adminops-options",
  slots: "adminops-slots",
  reservations: "adminops-reservations",
  payments: "adminops-payments",
  refunds: "adminops-refunds",
  users: "adminops-users",
  reviews: "adminops-reviews",
  partners: "adminops-partners",
  opsChanges: "adminops-ops-changes",
  authLogs: "adminops-auth-logs",
} as const;

export const DISTRICT_NAMES: readonly string[] = [
  "성동구",
  "마포구",
  "용산구",
  "종로구",
  "강남구",
  "마포구",
  "중구",
  "송파구",
];

export const NEARBY_PLACES: readonly string[] = [
  "갤러리 거리",
  "전통시장 먹자골목",
  "한강 공원 산책로",
  "카페 골목",
  "문화예술회관",
  "야경 전망대",
  "플래그십 스토어 거리",
  "한옥 골목길",
];

const DISTRICT_COORDS: readonly (readonly [number, number])[] = [
  [37.5446, 127.0557],
  [37.5563, 126.9236],
  [37.5347, 127.0006],
  [37.5826, 126.9831],
  [37.4979, 127.0276],
  [37.5559, 126.9104],
  [37.5662, 126.991],
  [37.5133, 127.1001],
];

const seedOptions = (): AdminOptionSummary[] => [
  {
    id: 1,
    name: "전문 포토그래퍼 촬영",
    description: "전문 사진가가 보정본 20컷을 촬영해 드립니다.",
    price: 30000,
    location: "현장",
  },
  {
    id: 2,
    name: "통역 가이드 동행",
    description: "영어·일본어·중국어 가이드가 함께합니다.",
    price: 25000,
    location: "현장",
  },
  {
    id: 3,
    name: "기념 굿즈 세트",
    description: "체험 기념 포토카드와 스티커 세트입니다.",
    price: 12000,
    location: "현장 수령",
  },
  {
    id: 4,
    name: "픽업 서비스",
    description: "숙소 근처 지정 장소에서 차량으로 픽업합니다.",
    price: 40000,
    location: "서울 시내",
  },
  {
    id: 5,
    name: "메이크업 업그레이드",
    description: "무대용 메이크업으로 바꿉니다.",
    price: 35000,
    location: "현장",
  },
  {
    id: 6,
    name: "음료 쿠폰",
    description: "체험 장소 근처 제휴 카페 음료 쿠폰입니다.",
    price: 5000,
    location: "제휴 카페",
  },
];

const seedAttraction = (
  productId: number,
  rank: number,
): ProductTourAttractionItem => {
  const [lat, lng] = DISTRICT_COORDS[(productId - 1) % DISTRICT_COORDS.length];
  return {
    attractionCode: `ATR-${productId}-${rank}`,
    name: NEARBY_PLACES[(productId + rank) % NEARBY_PLACES.length],
    areaName: "서울특별시",
    signguName: DISTRICT_NAMES[(productId - 1) % DISTRICT_NAMES.length],
    categoryLarge: "관광지",
    categoryMiddle: rank % 2 === 0 ? "문화시설" : "쇼핑",
    rank,
    mapX: lng + rank * 0.002,
    mapY: lat + rank * 0.001,
    score: Math.round((0.95 - rank * 0.07) * 100) / 100,
    reason: "상품 위치와 가깝고 방문자 수가 많은 곳입니다.",
  };
};

const seedProducts = (): StoredProduct[] =>
  DEMO_PRODUCTS.map((product, index): StoredProduct => {
    const [lat, lng] = DISTRICT_COORDS[index % DISTRICT_COORDS.length];
    return {
      id: product.id,
      name: product.name.ko,
      description: product.description.ko,
      precautions: DEMO_PRODUCT_PRECAUTIONS[product.id]?.ko ?? null,
      basePrice: product.price,
      optionIds: [1 + (index % 6), 1 + ((index + 2) % 6)],
      tagNames: [...product.tags, product.categoryLabel],
      slotStartDate: demoDate(0),
      slotEndDate: demoDate(30),
      slotStartTime: "10:00",
      slotEndTime: "18:00",
      location: {
        name: product.location,
        latitude: lat,
        longitude: lng,
        roadAddressName: product.location,
        addressName: product.location,
        displayAddress: product.location,
      },
      thumbnailUrl: product.imageUrl,
      imageUrls: [
        product.imageUrl,
        demoImage(`${product.name.en} #2`, product.id + 2),
      ],
      tourAttractionPicks: [1, 2, 3].map((rank) =>
        seedAttraction(product.id, rank),
      ),
      event: seedDemoEvent(index, product.price),
    };
  }).concat(seedEventDayProducts());

const seedEventDayProducts = (): StoredProduct[] =>
  DEMO_EVENT_PRODUCTS.map((product, index): StoredProduct => {
    const [lat, lng] = DISTRICT_COORDS[index % DISTRICT_COORDS.length];
    return {
      id: product.id,
      name: product.name.ko,
      description: product.description.ko,
      basePrice: product.price,
      optionIds: [1 + (index % 6)],
      tagNames: [...product.tags],
      slotStartDate: demoDate(0),
      slotEndDate: demoDate(30),
      slotStartTime: "10:00",
      slotEndTime: "18:00",
      location: {
        name: product.location,
        latitude: lat,
        longitude: lng,
        roadAddressName: product.location,
        addressName: product.location,
        displayAddress: product.location,
      },
      thumbnailUrl: product.imageUrl,
      imageUrls: [product.imageUrl],
      tourAttractionPicks: [],
      event: seedEventDayEvent(index, product.price),
    };
  });

const SLOT_HOURS: readonly number[] = [10, 13, 15, 17];

const hh = (hour: number): string => `${String(hour).padStart(2, "0")}:00`;

export const slotFor = (
  id: number,
  productId: number,
  date: string,
  hour: number,
  booked: boolean,
): AdminSlotSummary => ({
  id,
  productId,
  productName:
    DEMO_PRODUCTS.find((item) => item.id === productId)?.name.ko ??
    `상품 ${productId}`,
  reservationDate: date,
  startTime: hh(hour),
  endTime: hh(hour + 1),
  booked,
  holdReservationId: null,
  holdExpiresAt: null,
  adminNote: null,
});

const SLOT_DAYS = 14;

const SLOT_NOTES: readonly string[] = [
  "## 준비물\n- 무대용 조명 2대 점검\n- 거울 앞 바닥 테이프 다시 붙이기",
  "외국인 단체 4명 예약 예정. **영어 안내 강사** 배정 필요",
  "에어컨 필터 교체 후 오픈. 입장 10분 전 환기",
  "촬영 소품(응원봉·머리띠) 재고 확인 완료",
];

const seedSlots = (): AdminSlotSummary[] => {
  const slots: AdminSlotSummary[] = [];
  let id = 5000;
  for (const product of DEMO_PRODUCTS) {
    for (let day = 1; day <= SLOT_DAYS; day += 1) {
      for (const hour of SLOT_HOURS) {
        id += 1;
        const booked = (id + day) % 3 === 0;
        const held = !booked && (id + day) % 7 === 0;
        const base = slotFor(id, product.id, demoDate(day), hour, booked);
        slots.push({
          ...base,
          holdReservationId: held ? 9000 + id : null,
          holdExpiresAt: held ? demoIso(0, 23, 50) : null,
          adminNote: id % 5 === 0 ? SLOT_NOTES[id % SLOT_NOTES.length] : null,
        });
      }
    }
  }
  return slots;
};

const RESERVATION_STATUSES: readonly ReservationStatus[] = [
  "BOOKED",
  "BOOKED",
  "COMPLETED",
  "PENDING",
  "CANCELED",
  "BOOKED",
  "COMPLETED",
  "PREBOOK",
];

const paymentStatusFor = (
  status: ReservationStatus,
  index: number,
): PaymentStatus | null => {
  if (status === "PREBOOK") return null;
  if (status === "PENDING") return index % 2 === 0 ? "PENDING" : "FAILED";
  if (status === "CANCELED") return index % 2 === 0 ? "REFUNDED" : "CANCELED";
  return "SUCCEEDED";
};

export const DEMO_MEMBER_IDS: readonly number[] = Array.from(
  { length: 20 },
  (_, index) => 101 + index,
);

const MEMBER_PROFILES: readonly (readonly [string, string])[] = [
  ["별빛여행자", "minji.kim"],
  ["서울산책러", "seoyeon.park"],
  ["댄스초보", "jihoon.lee"],
  ["Haruka", "haruka.sato"],
  ["Emma W", "emma.wilson"],
  ["小雨", "xiaoyu.wang"],
  ["한복좋아", "yuna.choi"],
  ["Daniel", "daniel.brown"],
  ["そら", "sora.tanaka"],
  ["응원봉수집가", "hyejin.jung"],
  ["Lucas", "lucas.martin"],
  ["뷰티탐험가", "jiwoo.han"],
  ["공연덕후", "taeyang.oh"],
  ["李薇", "liwei.chen"],
  ["망원맛집러", "sumin.yoon"],
  ["Mia", "mia.garcia"],
  ["북촌걷기", "dohyun.kang"],
  ["ゆい", "yui.suzuki"],
  ["야경헌터", "hana.shin"],
  ["주말클래스", "eunji.lim"],
];

const memberProfile = (userId: number): readonly [string, string] =>
  MEMBER_PROFILES[Math.abs(userId - 101) % MEMBER_PROFILES.length];

export const memberEmail = (userId: number): string =>
  `${memberProfile(userId)[1]}@example.com`;

export const memberNickname = (userId: number): string =>
  userId === DEMO_ACCOUNTS.admin.id
    ? DEMO_ACCOUNTS.admin.nickname
    : memberProfile(userId)[0];

const seedReservations = (): AdminReservationSummary[] =>
  Array.from({ length: 22 }, (_, index) => {
    const product = DEMO_PRODUCTS[index % DEMO_PRODUCTS.length];
    const status = RESERVATION_STATUSES[index % RESERVATION_STATUSES.length];
    const dayOffset =
      status === "COMPLETED" ? -(index % 9) - 1 : (index % 10) - 2;
    const hour = SLOT_HOURS[index % SLOT_HOURS.length];
    const paymentStatus = paymentStatusFor(status, index);
    return {
      reservationId: 3001 + index,
      userId: DEMO_MEMBER_IDS[index % DEMO_MEMBER_IDS.length],
      productId: product.id,
      productName: product.name.ko,
      status,
      totalPrice: product.price + (index % 3) * 12000,
      visitDate: demoDate(dayOffset),
      visitStartTime: hh(hour),
      visitEndTime: hh(hour + 1),
      expiresAt:
        status === "PREBOOK" || status === "PENDING"
          ? demoIso(0, 23, 50)
          : null,
      confirmedAt:
        status === "BOOKED" || status === "COMPLETED"
          ? demoIso(dayOffset - 3, 14)
          : null,
      canceledAt: status === "CANCELED" ? demoIso(-1, 16) : null,
      cancelReason: status === "CANCELED" ? "고객 일정 변경" : null,
      paymentReference: paymentStatus
        ? `PAYREF-${String(index + 1).padStart(6, "0")}`
        : null,
      paymentStatus,
      paymentFailureReason:
        paymentStatus === "FAILED" ? "카드 한도 초과" : null,
      adminMemo: index % 5 === 0 ? "**고객 요청**: 창가 자리 요청" : null,
    };
  });

const seedPayments = (): StoredPayment[] =>
  readReservations()
    .filter((item) => item.paymentStatus && item.paymentReference)
    .map((item, index) => {
      const status = item.paymentStatus ?? "PENDING";
      const approved =
        status === "SUCCEEDED" ||
        status === "REFUNDED" ||
        status === "CANCELED";
      return {
        paymentId: 7001 + index,
        reservationId: item.reservationId,
        userId: item.userId,
        productId: item.productId,
        productName: item.productName,
        provider: "TOSS",
        paymentReference: item.paymentReference ?? "",
        amount: item.totalPrice,
        cancelAmount:
          status === "REFUNDED" || status === "CANCELED" ? item.totalPrice : 0,
        status,
        failureReason: item.paymentFailureReason,
        approvedAt: approved ? demoIso(-(index % 150), 12) : null,
        failedAt: status === "FAILED" ? demoIso(-1, 11) : null,
        expiredAt: null,
        visitDate: item.visitDate,
        visitStartTime: item.visitStartTime,
        visitEndTime: item.visitEndTime,
        canceledAt:
          status === "REFUNDED" || status === "CANCELED"
            ? item.canceledAt
            : null,
      };
    });

const seedRefunds = (): AdminPaymentRefundSummary[] =>
  readPayments()
    .filter((item) => item.status === "REFUNDED" || item.status === "CANCELED")
    .map((item, index) => ({
      refundId: 8001 + index,
      paymentId: item.paymentId,
      reservationId: item.reservationId,
      cancelAmount: item.amount,
      cancelReason: "고객 일정 변경",
      status: "SUCCEEDED",
      requestedBy: DEMO_ACCOUNTS.admin.email,
      externalTransactionKey: `tx-${item.paymentId}`,
      failCode: null,
      failMessage: null,
    }));

export const ROLE_LABEL: Readonly<Record<AdminUserRole, string>> = {
  USER: "일반 회원",
  ADMIN: "관리자",
  OPERATOR: "운영자",
  APPROVER: "승인자",
};

export const STATUS_LABEL: Readonly<Record<AdminUserAccountStatus, string>> = {
  PENDING: "승인 대기",
  APPROVED: "승인",
  REJECTED: "거절",
  SUSPENDED: "정지",
  WITHDRAWN: "탈퇴",
};

const userSummary = (
  id: number,
  email: string,
  nickname: string,
  role: AdminUserRole,
  accountStatus: AdminUserAccountStatus,
  loginFailCount: number,
): AdminUserSummary => ({
  id,
  email,
  nickname,
  role,
  roleLabel: ROLE_LABEL[role],
  accountStatus,
  accountStatusLabel: STATUS_LABEL[accountStatus],
  loginFailCount,
  locked: loginFailCount >= 5,
  platformUsername: null,
  profileImageUrl: demoAvatar(nickname.slice(-2), id),
  lastLoginAt: demoIso(-(id % 12), 9 + (id % 8)),
  oauthLinked: id % 4 === 0,
  oauthProviders: id % 4 === 0 ? ["GOOGLE"] : [],
});

const USER_STATUSES: readonly AdminUserAccountStatus[] = [
  "APPROVED",
  "APPROVED",
  "APPROVED",
  "PENDING",
  "APPROVED",
  "SUSPENDED",
  "APPROVED",
  "WITHDRAWN",
];

const seedUsers = (): AdminUserSummary[] => [
  userSummary(
    1,
    DEMO_ACCOUNTS.admin.email,
    DEMO_ACCOUNTS.admin.nickname,
    "ADMIN",
    "APPROVED",
    0,
  ),
  userSummary(
    2,
    "operator@example.com",
    "운영매니저",
    "OPERATOR",
    "APPROVED",
    0,
  ),
  userSummary(3, "approver@example.com", "승인담당", "APPROVER", "APPROVED", 0),
  userSummary(
    101,
    DEMO_ACCOUNTS.member.email,
    DEMO_ACCOUNTS.member.nickname,
    "USER",
    "APPROVED",
    0,
  ),
  ...DEMO_MEMBER_IDS.slice(1).map((id, index) =>
    userSummary(
      id,
      memberEmail(id),
      memberNickname(id),
      "USER",
      USER_STATUSES[index % USER_STATUSES.length],
      index === 4 ? 5 : index % 3,
    ),
  ),
];

const REVIEW_TEXTS: readonly string[] = [
  "강사님이 친절하고 동작을 천천히 알려 주셨어요.",
  "사진이 정말 잘 나왔어요. 다시 오고 싶어요.",
  "위치 찾기가 조금 어려웠지만 체험은 만족스러웠어요.",
  "외국인 친구와 함께 즐겁게 참여했습니다.",
  "가격 대비 구성이 알찼어요.",
];

const seedReviews = (): AdminProductReviewSummary[] =>
  Array.from({ length: 14 }, (_, index) => {
    const product = DEMO_PRODUCTS[index % DEMO_PRODUCTS.length];
    const hidden = index % 6 === 5;
    return {
      reviewId: 9001 + index,
      productId: product.id,
      productName: product.name.ko,
      userId: DEMO_MEMBER_IDS[(index * 3) % DEMO_MEMBER_IDS.length],
      rating: 5 - (index % 3),
      content: REVIEW_TEXTS[index % REVIEW_TEXTS.length],
      createdAt: demoIso(-index - 1, 15),
      hidden,
      hiddenReason: hidden ? "광고성 문구" : null,
      helpfulCount: (index * 7) % 23,
      images:
        index % 3 === 0
          ? [
              {
                id: 9500 + index,
                originalFilename: `review-${index}.png`,
                url: demoImage("Photo", index),
                sortOrder: 0,
              },
            ]
          : [],
    };
  });

const seedPartners = (): PartnerSummary[] => [
  {
    id: 1,
    name: "글로벌 여행 파트너",
    locales: ["en", "ja"],
    rateLimitPerMinute: 120,
    enabled: true,
  },
  {
    id: 2,
    name: "중화권 관광 앱",
    locales: ["zh"],
    rateLimitPerMinute: 60,
    enabled: true,
  },
  {
    id: 3,
    name: "종료된 시범 연동",
    locales: ["en"],
    rateLimitPerMinute: 30,
    enabled: false,
  },
];

export type DemoOpsChange = OpsChangeItem & {
  readonly requestedVia?: string;
};

const seedOpsChanges = (): DemoOpsChange[] => [
  {
    id: 1,
    type: "EVENT_MATCH_MERGE",
    target: "KOPIS|PF240001",
    payload: JSON.stringify({ globalId: "evt-0001" }),
    requestedBy: "operator@example.com",
    requestedByKind: "USER",
    status: "REQUESTED",
    beforeSnapshot: null,
    approvedBy: null,
    appliedAt: null,
  },
  {
    id: 2,
    type: "EVENT_MASTER_MERGE",
    target: "evt-0007",
    payload: JSON.stringify({ intoGlobalId: "evt-0003" }),
    requestedBy: "matcher-bot",
    requestedByKind: "AGENT",
    status: "APPROVED",
    beforeSnapshot: JSON.stringify({ title: "중복 등록된 공연" }),
    approvedBy: "approver@example.com",
    appliedAt: null,
  },
  {
    id: 3,
    type: "EVENT_MATCH_MERGE",
    target: "TOUR|2780001",
    payload: JSON.stringify({ globalId: "evt-0012" }),
    requestedBy: "operator@example.com",
    requestedByKind: "USER",
    status: "APPLIED",
    beforeSnapshot: JSON.stringify({ globalId: null }),
    approvedBy: DEMO_ACCOUNTS.admin.email,
    appliedAt: demoIso(-2, 11),
  },
  {
    id: 4,
    type: "EVENT_MATCH_MERGE",
    target: "CULTURE|55001",
    payload: JSON.stringify({ globalId: "evt-0020" }),
    requestedBy: "matcher-bot",
    requestedByKind: "AGENT",
    status: "REJECTED",
    beforeSnapshot: null,
    approvedBy: DEMO_ACCOUNTS.admin.email,
    appliedAt: null,
  },
  {
    id: 5,
    type: "CONTENT_COMMENT_MODERATION",
    target: "1",
    payload: JSON.stringify({
      action: "BLIND",
      reason: "욕설이 담긴 댓글이라는 신고가 3건 들어왔습니다.",
    }),
    requestedBy: "content-moderation-agent",
    requestedByKind: "AGENT",
    status: "REQUESTED",
    beforeSnapshot: null,
    approvedBy: null,
    appliedAt: null,
  },
  {
    id: 6,
    type: "GLOW_POST_MODERATION",
    target: "1",
    payload: JSON.stringify({
      action: "BLIND",
      reason: "광고 글이라는 신고가 4건 들어왔습니다.",
    }),
    requestedBy: "content-moderation-agent",
    requestedByKind: "AGENT",
    status: "REQUESTED",
    beforeSnapshot: null,
    approvedBy: null,
    appliedAt: null,
  },
];

const VERIFICATION_TYPES: readonly string[] = [
  "SIGNUP_EMAIL_CHECK",
  "SIGNUP_EMAIL_VERIFICATION_REQUEST",
  "SIGNUP_EMAIL_VERIFICATION_CONFIRM",
  "ACCOUNT_ID_FIND",
  "PASSWORD_TEMP_ISSUED",
  "PASSWORD_CHANGED",
  "ACCOUNT_RECOVERY_INITIATE",
];

const seedAuthLogs = (): AdminAuthVerificationLog[] =>
  Array.from({ length: 36 }, (_, index) => {
    const userId = 101 + (index % 20);
    return {
      id: 600 + index,
      verificationType: VERIFICATION_TYPES[index % VERIFICATION_TYPES.length],
      email: memberEmail(userId),
      username: memberNickname(userId),
      ipAddress: `198.51.100.${(index * 7) % 250}`,
      success: index % 5 !== 3,
      detail: index % 5 === 3 ? "인증 코드 불일치" : "정상 처리",
      createdAt: demoIso(
        -Math.floor(index / 4),
        8 + (index % 12),
        (index * 13) % 60,
      ),
    };
  });

const store = <T>(key: string, seed: () => T) => ({
  read: (): T => readDemoState<T>(key, seed),
  write: (value: T): void => writeDemoState<T>(key, value),
});

export const productStore = store(KEY.products, seedProducts);
export const optionStore = store(KEY.options, seedOptions);
export const slotStore = store(KEY.slots, seedSlots);
export const reservationStore = store(KEY.reservations, seedReservations);
export const paymentStore = store(KEY.payments, seedPayments);
export const refundStore = store(KEY.refunds, seedRefunds);
export const userStore = store(KEY.users, seedUsers);
export const reviewStore = store(KEY.reviews, seedReviews);
export const partnerStore = store(KEY.partners, seedPartners);
export const opsChangeStore = store(KEY.opsChanges, seedOpsChanges);
export const authLogStore = store(KEY.authLogs, seedAuthLogs);

function readReservations(): AdminReservationSummary[] {
  return reservationStore.read();
}

function readPayments(): StoredPayment[] {
  return paymentStore.read();
}

export function paymentLogs(payment: StoredPayment): AdminPaymentLogSummary[] {
  const logs: AdminPaymentLogSummary[] = [
    {
      logId: payment.paymentId * 10 + 1,
      logType: "REQUEST",
      step: "READY",
      requestUrl: "https://api.tosspayments.com/v1/payments",
      httpMethod: "POST",
      httpStatus: 200,
      errorCode: null,
      errorMessage: null,
      createdAt: payment.approvedAt ?? demoIso(-1, 10),
    },
  ];
  if (payment.status === "FAILED") {
    logs.push({
      logId: payment.paymentId * 10 + 2,
      logType: "RESPONSE",
      step: "CONFIRM",
      requestUrl: "https://api.tosspayments.com/v1/payments/confirm",
      httpMethod: "POST",
      httpStatus: 400,
      errorCode: "EXCEED_MAX_CARD_LIMIT",
      errorMessage: payment.failureReason,
      createdAt: payment.failedAt,
    });
  }
  return logs;
}
