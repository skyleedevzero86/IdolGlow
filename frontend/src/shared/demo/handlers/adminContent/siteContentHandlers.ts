import { demoDate, demoIso } from "../../demoClock";
import {
  type DemoLang,
  type DemoRequest,
  type DemoRoute,
  demoError,
  demoJson,
  demoNoContent,
  demoNotFound,
  queryNumber,
  readJsonBody,
} from "../../demoHttp";
import { type DemoLocalizedText, pickLang } from "../../demoCatalog";
import { demoImage } from "../../demoImages";
import { nextDemoId, readDemoState, writeDemoState } from "../../demoStore";
import {
  STATE_PREFIX,
  adminOnly,
  containsKeyword,
  demoUpload,
  numberField,
  oneBasedPage,
  stringField,
} from "./adminContentCommon";

type BannerRow = {
  readonly bannerId: string;
  readonly domainId: string | null;
  readonly bannerName: string | null;
  readonly linkUrl: string | null;
  readonly imagePath: string | null;
  readonly imageFileName: string | null;
  readonly description: string | null;
  readonly sortOrder: number;
  readonly activeYn: string | null;
  readonly createdBy: string | null;
  readonly createdAt: string | null;
  readonly domainName: string | null;
};

type PopupRow = {
  readonly popupId: string;
  readonly domainId: string | null;
  readonly title: string | null;
  readonly fileUrl: string | null;
  readonly linkTarget: string | null;
  readonly imagePath: string | null;
  readonly imageFileName: string | null;
  readonly noticeStartDate: string | null;
  readonly noticeEndDate: string | null;
  readonly stopViewYn: string | null;
  readonly noticeYn: string | null;
  readonly createdBy: string | null;
  readonly createdAt: string | null;
  readonly updatedBy: string | null;
  readonly updatedAt: string | null;
  readonly domainName: string | null;
};

type MainImageRow = {
  readonly imageId: string;
  readonly domainId: string | null;
  readonly imageName: string | null;
  readonly imagePath: string | null;
  readonly imageFileName: string | null;
  readonly linkUrl: string | null;
  readonly categoryLabel: string | null;
  readonly description: string | null;
  readonly activeYn: string | null;
  readonly createdBy: string | null;
  readonly createdAt: string | null;
  readonly domainName: string | null;
};

const BANNERS = `${STATE_PREFIX}banners`;
const POPUPS = `${STATE_PREFIX}popups-v2`;
const MAIN_IMAGES = `${STATE_PREFIX}main-images`;
const DOMAIN_ID = "DOM_IDOLGLOW";
const DOMAIN_NAME = "IdolGlow";
const DEMO_AUTHOR = "ops-admin";

const seedBanners = (): BannerRow[] =>
  [
    [
      "가을 K-팝 클래스 기획전",
      "/products/1",
      "댄스·보컬 원데이 클래스를 모았어요.",
    ],
    ["처음 서울 여행이라면", "/glow", "환율·지하철·공항 혼잡도를 한 번에."],
    [
      "뷰티 체험 10% 할인",
      "/products/2",
      "이번 달 뷰티 체험을 10% 할인된 가격으로 만나 보세요.",
    ],
    [
      "이번 주 공연·축제",
      "/events",
      "공공데이터로 모은 공연 일정을 확인하세요.",
    ],
  ].map(([name, link, description], index) => ({
    bannerId: `BNR_${String(index + 1).padStart(4, "0")}`,
    domainId: DOMAIN_ID,
    bannerName: name,
    linkUrl: link,
    imagePath: demoImage("", index + 1, 1200, 400),
    imageFileName: `banner-${index + 1}.svg`,
    description,
    sortOrder: index + 1,
    activeYn: "Y",
    createdBy: DEMO_AUTHOR,
    createdAt: demoIso(-20 + index),
    domainName: DOMAIN_NAME,
  }));

const SEED_POPUPS: readonly (readonly [DemoLocalizedText, string])[] = [
  [
    {
      ko: "연말 공연 예매 안내",
      en: "Year-end Show Booking Guide",
      ja: "年末公演の予約案内",
      zh: "年末演出预订指南",
    },
    "/events",
  ],
  [
    {
      ko: "4개 언어로 이용하세요",
      en: "Available in 4 Languages",
      ja: "4言語でご利用いただけます",
      zh: "支持4种语言",
    },
    "/",
  ],
  [
    {
      ko: "첫 예약 회원 혜택",
      en: "First Booking Member Benefit",
      ja: "初回予約の会員特典",
      zh: "首次预订会员福利",
    },
    "/products",
  ],
];

const POPUP_TITLE_SCALE = 1 / 3;

const popupImage = (title: string, index: number): string =>
  demoImage(title, index + 4, 600, 800, POPUP_TITLE_SCALE);

const seedPopups = (): PopupRow[] =>
  SEED_POPUPS.map(([title, link], index) => ({
    popupId: `PUP_${String(index + 1).padStart(4, "0")}`,
    domainId: DOMAIN_ID,
    title: title.ko,
    fileUrl: link,
    linkTarget: "_self",
    imagePath: popupImage(title.ko, index),
    imageFileName: `popup-${index + 1}.svg`,
    noticeStartDate: demoDate(-7),
    noticeEndDate: demoDate(30),
    stopViewYn: "Y",
    noticeYn: "Y",
    createdBy: DEMO_AUTHOR,
    createdAt: demoIso(-10 + index),
    updatedBy: DEMO_AUTHOR,
    updatedAt: demoIso(-3 + index),
    domainName: DOMAIN_NAME,
  }));

const seedMainImages = (): MainImageRow[] =>
  [
    [
      "서울에서 만나는 K-POP",
      "K-POP",
      "/products/1",
      "전문 강사와 인기 안무를 배우는 원데이 클래스",
    ],
    ["아이돌처럼 메이크업", "K-BEAUTY", "/products/2", "무대 메이크업 체험"],
    ["한복 입고 북촌 산책", "TRAVEL", "/products/4", "골목 산책과 사진"],
    ["축제와 공연 한눈에", "EVENT", "/events", "공공데이터 공연 정보"],
  ].map(([name, category, link, description], index) => ({
    imageId: `MIM_${String(index + 1).padStart(4, "0")}`,
    domainId: DOMAIN_ID,
    imageName: name,
    imagePath: demoImage(name, index, 1600, 700),
    imageFileName: `hero-${index + 1}.svg`,
    linkUrl: link,
    categoryLabel: category,
    description,
    activeYn: "Y",
    createdBy: DEMO_AUTHOR,
    createdAt: demoIso(-30 + index),
    domainName: DOMAIN_NAME,
  }));

const readBanners = (): BannerRow[] => readDemoState(BANNERS, seedBanners);
const readPopups = (): PopupRow[] => readDemoState(POPUPS, seedPopups);
const readMainImages = (): MainImageRow[] =>
  readDemoState(MAIN_IMAGES, seedMainImages);

const isActive = (value: string | null): boolean => value !== "N";

const isPopupVisibleToday = (popup: PopupRow): boolean => {
  const today = demoDate(0);
  if (popup.noticeYn !== "Y") return false;
  if (popup.noticeStartDate && popup.noticeStartDate > today) return false;
  return !(popup.noticeEndDate && popup.noticeEndDate < today);
};

const localizedPopup = (popup: PopupRow, lang: DemoLang): PopupRow => {
  const index = SEED_POPUPS.findIndex(([title]) => title.ko === popup.title);
  if (index < 0) return popup;
  const title = pickLang(SEED_POPUPS[index][0], lang);
  return { ...popup, title, imagePath: popupImage(title, index) };
};

const homeContent = (request: DemoRequest): Response =>
  demoJson({
    heroSlides: readMainImages()
      .filter((item) => isActive(item.activeYn))
      .map((item) => ({
        imageId: item.imageId,
        title: item.imageName ?? "",
        subtitle: item.description,
        imageUrl: item.imagePath ?? demoImage("IdolGlow", 0),
        linkUrl: item.linkUrl ?? "/",
        categoryLabel: item.categoryLabel ?? "",
      })),
    banners: readBanners()
      .filter((item) => isActive(item.activeYn))
      .sort((left, right) => left.sortOrder - right.sortOrder)
      .map((item) => ({
        bannerId: item.bannerId,
        title: item.bannerName ?? "",
        description: item.description,
        imageUrl: item.imagePath,
        linkUrl: item.linkUrl ?? "/",
      })),
    popups: readPopups()
      .filter(isPopupVisibleToday)
      .map((item) => localizedPopup(item, request.lang))
      .map((item) => ({
        popupId: item.popupId,
        title: item.title ?? "",
        imageUrl: item.imagePath,
        linkUrl: item.fileUrl,
        linkTarget: item.linkTarget ?? "_self",
        noticeStartDate: item.noticeStartDate,
        noticeEndDate: item.noticeEndDate,
        stopViewYn: item.stopViewYn,
      })),
  });

const listResponse = <T>(
  request: DemoRequest,
  rows: readonly T[],
  texts: (row: T) => readonly (string | null)[],
): Response => {
  const keyword = request.query.get("keyword");
  const filtered = rows.filter((row) => containsKeyword(keyword, texts(row)));
  const { hasNext: _hasNext, ...page } = oneBasedPage(
    filtered,
    queryNumber(request, "page", 1),
    queryNumber(request, "size", 6),
  );
  return demoJson(page);
};

type Identified = { readonly [key: string]: unknown };

type Collection<T extends Identified> = {
  readonly state: string;
  readonly seed: () => T[];
  readonly idKey: keyof T & string;
  readonly idPrefix: string;
  readonly build: (
    input: Record<string, unknown>,
    previous: T | null,
    id: string,
  ) => T;
  readonly texts: (row: T) => readonly (string | null)[];
};

const collectionRoutes = <T extends Identified>(
  basePath: string,
  folder: string,
  collection: Collection<T>,
): DemoRoute[] => {
  const read = (): T[] => readDemoState(collection.state, collection.seed);
  const find = (id: string): T | null =>
    read().find((row) => row[collection.idKey] === id) ?? null;
  const save = (rows: T[]): void => writeDemoState(collection.state, rows);
  return [
    {
      method: "GET",
      path: basePath,
      handle: adminOnly((request) =>
        listResponse(request, read(), collection.texts),
      ),
    },
    {
      method: "POST",
      path: `${basePath}/uploads/images`,
      handle: adminOnly(async (request) =>
        demoJson(await demoUpload(request, folder)),
      ),
    },
    {
      method: "GET",
      path: `${basePath}/:id`,
      handle: adminOnly((request) => {
        const row = find(request.params.id);
        return row ? demoJson(row) : demoNotFound();
      }),
    },
    {
      method: "POST",
      path: basePath,
      handle: adminOnly((request) => {
        const id = `${collection.idPrefix}${nextDemoId(collection.state, 100)}`;
        const row = collection.build(
          readJsonBody<Record<string, unknown>>(request),
          null,
          id,
        );
        save([row, ...read()]);
        return demoJson(row, 201);
      }),
    },
    {
      method: "PUT",
      path: `${basePath}/:id`,
      handle: adminOnly((request) => {
        const previous = find(request.params.id);
        if (!previous) return demoNotFound();
        const row = collection.build(
          readJsonBody<Record<string, unknown>>(request),
          previous,
          request.params.id,
        );
        save(
          read().map((item) =>
            item[collection.idKey] === request.params.id ? row : item,
          ),
        );
        return demoJson(row);
      }),
    },
    {
      method: "DELETE",
      path: `${basePath}/:id`,
      handle: adminOnly((request) => {
        save(
          read().filter((item) => item[collection.idKey] !== request.params.id),
        );
        return demoNoContent();
      }),
    },
  ];
};

const nullableText = (
  value: unknown,
  fallback: string | null,
): string | null => (typeof value === "string" ? value : fallback);

const bannerCollection: Collection<BannerRow> = {
  state: BANNERS,
  seed: seedBanners,
  idKey: "bannerId",
  idPrefix: "BNR_",
  texts: (row) => [row.bannerName, row.description, row.linkUrl],
  build: (input, previous, id) => ({
    bannerId: id,
    domainId: DOMAIN_ID,
    bannerName: nullableText(input.bannerName, previous?.bannerName ?? null),
    linkUrl: nullableText(input.linkUrl, previous?.linkUrl ?? null),
    imagePath: nullableText(input.imagePath, previous?.imagePath ?? null),
    imageFileName: nullableText(
      input.imageFileName,
      previous?.imageFileName ?? null,
    ),
    description: nullableText(input.description, previous?.description ?? null),
    sortOrder: numberField(input.sortOrder, previous?.sortOrder ?? 1),
    activeYn: stringField(input.activeYn, previous?.activeYn ?? "Y"),
    createdBy: previous?.createdBy ?? DEMO_AUTHOR,
    createdAt: previous?.createdAt ?? new Date().toISOString(),
    domainName: DOMAIN_NAME,
  }),
};

const popupCollection: Collection<PopupRow> = {
  state: POPUPS,
  seed: seedPopups,
  idKey: "popupId",
  idPrefix: "PUP_",
  texts: (row) => [row.title, row.fileUrl],
  build: (input, previous, id) => ({
    popupId: id,
    domainId: DOMAIN_ID,
    title: nullableText(input.title, previous?.title ?? null),
    fileUrl: nullableText(input.fileUrl, previous?.fileUrl ?? null),
    linkTarget: nullableText(input.linkTarget, previous?.linkTarget ?? "_self"),
    imagePath: nullableText(input.imagePath, previous?.imagePath ?? null),
    imageFileName: nullableText(
      input.imageFileName,
      previous?.imageFileName ?? null,
    ),
    noticeStartDate: nullableText(
      input.noticeStartDate,
      previous?.noticeStartDate ?? null,
    ),
    noticeEndDate: nullableText(
      input.noticeEndDate,
      previous?.noticeEndDate ?? null,
    ),
    stopViewYn: nullableText(input.stopViewYn, previous?.stopViewYn ?? "Y"),
    noticeYn: nullableText(input.noticeYn, previous?.noticeYn ?? "N"),
    createdBy: previous?.createdBy ?? DEMO_AUTHOR,
    createdAt: previous?.createdAt ?? new Date().toISOString(),
    updatedBy: DEMO_AUTHOR,
    updatedAt: new Date().toISOString(),
    domainName: DOMAIN_NAME,
  }),
};

const mainImageCollection: Collection<MainImageRow> = {
  state: MAIN_IMAGES,
  seed: seedMainImages,
  idKey: "imageId",
  idPrefix: "MIM_",
  texts: (row) => [row.imageName, row.description, row.categoryLabel],
  build: (input, previous, id) => ({
    imageId: id,
    domainId: DOMAIN_ID,
    imageName: nullableText(input.imageName, previous?.imageName ?? null),
    imagePath: nullableText(input.imagePath, previous?.imagePath ?? null),
    imageFileName: nullableText(
      input.imageFileName,
      previous?.imageFileName ?? null,
    ),
    linkUrl: nullableText(input.linkUrl, previous?.linkUrl ?? null),
    categoryLabel: nullableText(
      input.categoryLabel,
      previous?.categoryLabel ?? null,
    ),
    description: nullableText(input.description, previous?.description ?? null),
    activeYn: stringField(input.activeYn, previous?.activeYn ?? "Y"),
    createdBy: previous?.createdBy ?? DEMO_AUTHOR,
    createdAt: previous?.createdAt ?? new Date().toISOString(),
    domainName: DOMAIN_NAME,
  }),
};

const assetLabel = (objectKey: string): string => {
  const fileName = objectKey.split("/").pop() ?? objectKey;
  return (
    fileName
      .replace(/^\d+-/, "")
      .replace(/\.[a-z0-9]+$/i, "")
      .replace(/[-_]+/g, " ")
      .trim() || "IdolGlow"
  );
};

const siteAsset = (request: DemoRequest): Response => {
  const objectKey = (request.query.get("objectKey") ?? "").trim();
  if (!objectKey)
    return demoError(400, "INVALID_INPUT", "objectKey 는 필수입니다.");
  const svg = decodeURIComponent(
    demoImage(assetLabel(objectKey), objectKey.length)
      .split(",")
      .slice(1)
      .join(","),
  );
  return new Response(svg, {
    status: 200,
    headers: {
      "Content-Type": "image/svg+xml",
      "Cache-Control": "public, max-age=3600",
    },
  });
};

export const siteContentRoutes: readonly DemoRoute[] = [
  { method: "GET", path: "/site-content/home", handle: homeContent },
  { method: "GET", path: "/site-content/assets", handle: siteAsset },
  ...collectionRoutes("/admin/bnr", "banners", bannerCollection),
  ...collectionRoutes("/admin/pup", "popups", popupCollection),
  ...collectionRoutes("/admin/mim", "main-images", mainImageCollection),
];
