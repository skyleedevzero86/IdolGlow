import { demoIso } from "../../demoClock";
import {
  type DemoRequest,
  type DemoRoute,
  demoJson,
  demoNoContent,
  demoNotFound,
  queryNumber,
  readJsonBody,
} from "../../demoHttp";
import { demoImage } from "../../demoImages";
import { nextDemoId, readDemoState, writeDemoState } from "../../demoStore";
import {
  STATE_PREFIX,
  adminOnly,
  demoUpload,
  oneBasedPage,
  stringField,
  stringList,
} from "./adminContentCommon";

type Newsletter = {
  readonly id: number;
  readonly slug: string;
  readonly title: string;
  readonly categoryLabel: string;
  readonly publishedAt: string;
  readonly imageUrl: string;
  readonly tags: readonly string[];
  readonly summary: string;
  readonly paragraphs: readonly string[];
};

const NEWSLETTERS = `${STATE_PREFIX}newsletters`;

const SEEDS: readonly (readonly [string, string, string, readonly string[]])[] =
  [
    ["autumn-kculture", "가을에 떠나는 K-컬처 산책", "여행", ["여행", "가을"]],
    [
      "dance-class-guide",
      "처음 듣는 K-팝 댄스 클래스 안내",
      "K-POP",
      ["댄스", "클래스"],
    ],
    [
      "beauty-route",
      "하루 만에 도는 뷰티 체험 코스",
      "K-뷰티",
      ["뷰티", "코스"],
    ],
    [
      "concert-season",
      "연말 공연 시즌 준비 가이드",
      "공연",
      ["공연", "응원봉"],
    ],
    [
      "subway-tips",
      "공연장까지 지하철로 가는 법",
      "생활 정보",
      ["지하철", "교통"],
    ],
    ["exchange-tips", "여행 전 환전 체크리스트", "생활 정보", ["환전"]],
    ["hanbok-photo", "한복 사진 잘 찍는 골목 5곳", "여행", ["한복", "사진"]],
    ["winter-popup", "겨울 성수 팝업스토어 모음", "K-POP", ["팝업", "성수"]],
    ["personal-color", "퍼스널 컬러 진단 전 알아 둘 것", "K-뷰티", ["퍼스널컬러"]],
    ["airport-arrival", "공항 도착 후 첫 한 시간 가이드", "생활 정보", ["공항", "교통"]],
    ["fan-cafe", "팬들이 모이는 카페 거리 소개", "여행", ["카페", "팬덤"]],
    ["cooking-class", "외국인을 위한 한식 쿠킹 클래스", "체험", ["한식", "클래스"]],
    ["night-view", "서울 야경 명소와 막차 시간", "여행", ["야경", "지하철"]],
    ["goods-shopping", "응원봉·굿즈 쇼핑 가이드", "K-POP", ["굿즈", "응원봉"]],
  ];

const seed = (): Newsletter[] =>
  SEEDS.map(([slug, title, categoryLabel, tags], index) => ({
    id: 10 + index,
    slug,
    title,
    categoryLabel,
    publishedAt: demoIso(-index * 6).slice(0, 10),
    imageUrl: demoImage(title, index + 2),
    tags,
    summary: "IdolGlow 에디터가 고른 이번 주 K-컬처 소식입니다.",
    paragraphs: [
      "이번 호에서는 여행자가 많이 찾는 장소와 체험을 골라 소개합니다.",
      "일정과 가격은 현장 사정에 따라 바뀔 수 있으니 방문 전에 꼭 확인해 주세요.",
      "마음에 드는 체험은 IdolGlow에서 바로 예약할 수 있습니다.",
    ],
  }));

const read = (): Newsletter[] => readDemoState(NEWSLETTERS, seed);
const save = (rows: Newsletter[]): void => writeDemoState(NEWSLETTERS, rows);

const summaryOf = ({ paragraphs: _paragraphs, ...summary }: Newsletter) =>
  summary;

const toSlug = (title: string, id: number): string => {
  const ascii = title
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, "-")
    .replace(/^-+|-+$/g, "");
  return ascii ? `${ascii}-${id}` : `newsletter-${id}`;
};

const build = (
  request: DemoRequest,
  previous: Newsletter | null,
): Newsletter => {
  const body = readJsonBody<Record<string, unknown>>(request);
  const id = previous?.id ?? nextDemoId(NEWSLETTERS, 100);
  const title = stringField(body.title, previous?.title ?? "");
  return {
    id,
    slug: previous?.slug ?? toSlug(title, id),
    title,
    categoryLabel: stringField(
      body.categoryLabel,
      previous?.categoryLabel ?? "",
    ),
    publishedAt: stringField(
      body.publishedAt,
      previous?.publishedAt ?? demoIso(0).slice(0, 10),
    ),
    imageUrl:
      stringField(body.imageUrl, previous?.imageUrl ?? "") ||
      demoImage(title || "Newsletter", id),
    tags: Array.isArray(body.tags)
      ? stringList(body.tags)
      : (previous?.tags ?? []),
    summary: stringField(body.summary, previous?.summary ?? ""),
    paragraphs: Array.isArray(body.paragraphs)
      ? stringList(body.paragraphs)
      : (previous?.paragraphs ?? []),
  };
};

const list = (request: DemoRequest): Response => {
  const page = oneBasedPage(
    read().map(summaryOf),
    queryNumber(request, "page", 1),
    queryNumber(request, "size", 10),
  );
  const { items, ...meta } = page;
  return demoJson({ newsletters: items, ...meta });
};

const findBySlug = (slug: string): Newsletter | null =>
  read().find((item) => item.slug === slug) ?? null;

export const newsletterRoutes: readonly DemoRoute[] = [
  { method: "GET", path: "/admin/newsletters", handle: adminOnly(list) },
  {
    method: "POST",
    path: "/admin/newsletters/uploads/images",
    handle: adminOnly(async (request) =>
      demoJson(await demoUpload(request, "newsletters")),
    ),
  },
  {
    method: "GET",
    path: "/admin/newsletters/:slug",
    handle: adminOnly((request) => {
      const found = findBySlug(request.params.slug);
      return found ? demoJson(found) : demoNotFound();
    }),
  },
  {
    method: "POST",
    path: "/admin/newsletters",
    handle: adminOnly((request) => {
      const created = build(request, null);
      save([created, ...read()]);
      return demoJson(created, 201);
    }),
  },
  {
    method: "PUT",
    path: "/admin/newsletters/:slug",
    handle: adminOnly((request) => {
      const previous = findBySlug(request.params.slug);
      if (!previous) return demoNotFound();
      const updated = build(request, previous);
      save(
        read().map((item) => (item.slug === previous.slug ? updated : item)),
      );
      return demoJson(updated);
    }),
  },
  {
    method: "DELETE",
    path: "/admin/newsletters/:slug",
    handle: adminOnly((request) => {
      save(read().filter((item) => item.slug !== request.params.slug));
      return demoNoContent();
    }),
  },
];
