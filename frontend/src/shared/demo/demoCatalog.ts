import { imageUrlOf } from "../data/archiveItems";
import type { DemoLang } from "./demoHttp";
import { demoImage } from "./demoImages";

export type DemoLocalizedText = Readonly<Record<DemoLang, string>>;

const PRODUCT_PHOTOS: Readonly<Record<number, string>> = {
  1: "1568557412756-7d219873dd11",
  2: "1596704017254-9b121068fb31",
  3: "1716471330475-f0669db8947a",
  4: "1728734720006-b0c018bfbdef",
  5: "1647004692483-c5d942fe1137",
  6: "1556911261-6bd341186b2f",
  7: "1755670556314-7b067746eb10",
  8: "1514701041007-014cfeef450e",
};

export type DemoProductSeed = {
  readonly id: number;
  readonly name: DemoLocalizedText;
  readonly description: DemoLocalizedText;
  readonly category: string;
  readonly categoryLabel: string;
  readonly price: number;
  readonly durationMinutes: number;
  readonly location: string;
  readonly tags: readonly string[];
  readonly rating: number;
  readonly reviewCount: number;
  readonly wishCount: number;
  readonly imageUrl: string;
};

const product = (
  id: number,
  name: DemoLocalizedText,
  description: DemoLocalizedText,
  category: string,
  categoryLabel: string,
  price: number,
  location: string,
  tags: readonly string[],
): DemoProductSeed => ({
  id,
  name,
  description,
  category,
  categoryLabel,
  price,
  durationMinutes: 60 + (id % 3) * 30,
  location,
  tags,
  rating: 4.2 + (id % 7) / 10,
  reviewCount: 12 + id * 3,
  wishCount: 40 + id * 7,
  imageUrl:
    id in PRODUCT_PHOTOS
      ? imageUrlOf(PRODUCT_PHOTOS[id])
      : demoImage(name.en, id),
});

export const DEMO_PRODUCT_PRECAUTIONS: Readonly<Record<number, DemoLocalizedText>> = {
  1: {
    ko: "수업 시작 10분 전까지 도착해 주세요.\n움직이기 편한 옷과 실내용 운동화를 준비해 주세요.\n촬영본은 수업 다음 날 받을 수 있습니다.",
    en: "Please arrive 10 minutes before class starts.\nBring comfortable clothes and indoor sneakers.\nVideos are delivered the day after class.",
    ja: "授業開始の10分前までにお越しください。\n動きやすい服装と室内用スニーカーをご用意ください。\n撮影データは授業の翌日にお受け取りいただけます。",
    zh: "请在课程开始前10分钟到达。\n请穿着便于活动的衣服并携带室内运动鞋。\n拍摄视频将在课程次日提供。",
  },
  2: {
    ko: "예약 시간보다 늦으면 진행 시간이 줄어들 수 있습니다.\n피부 질환이 있으면 미리 알려 주세요.",
    en: "If you arrive late, your session may be shortened.\nPlease let us know in advance about any skin conditions.",
    ja: "予約時間に遅れると施術時間が短くなる場合があります。\n肌の疾患がある場合は事前にお知らせください。",
    zh: "迟到可能会缩短服务时间。\n如有皮肤疾病请提前告知。",
  },
  3: {
    ko: "우천 시 일정이 바뀔 수 있으며 전날 문자로 안내합니다.",
    en: "In case of rain the schedule may change; we will notify you by text the day before.",
    ja: "雨天の場合は日程が変更になることがあり、前日にSMSでお知らせします。",
    zh: "如遇下雨行程可能变更，我们会在前一天短信通知。",
  },
};

export const DEMO_PRODUCTS: readonly DemoProductSeed[] = [
  product(
    1,
    {
      ko: "성수 K-팝 댄스 원데이 클래스",
      en: "Seongsu K-pop Dance One-day Class",
      ja: "聖水 K-POPダンス ワンデークラス",
      zh: "圣水 K-pop 舞蹈一日课",
    },
    {
      ko: "현역 댄서 출신 강사와 함께 요즘 인기 안무 한 곡을 처음부터 끝까지 배우는 원데이 클래스입니다.",
      en: "Learn one trending choreography from start to finish with a professional dancer-turned-coach.",
      ja: "現役ダンサー出身の講師と、人気の振り付けを1曲まるごと学ぶワンデークラスです。",
      zh: "跟随专业舞者出身的讲师，完整学会一首热门舞蹈的一日课程。",
    },
    "KPOP",
    "K-POP",
    55000,
    "서울 성동구 연무장길 41",
    ["댄스", "원데이"],
  ),
  product(
    2,
    {
      ko: "홍대 아이돌 메이크업 체험",
      en: "Hongdae Idol Makeup Experience",
      ja: "弘大 アイドルメイク体験",
      zh: "弘大 偶像妆容体验",
    },
    {
      ko: "아이돌 무대 메이크업을 받고 스튜디오에서 프로필 사진까지 남기는 체험입니다.",
      en: "Get an idol-style stage makeup look and finish with a studio profile photo shoot.",
      ja: "アイドルのステージメイクを体験し、スタジオでプロフィール写真まで撮影できます。",
      zh: "体验偶像舞台妆容，并在摄影棚拍摄个人形象照。",
    },
    "BEAUTY",
    "K-뷰티",
    79000,
    "서울 마포구 와우산로 94",
    ["메이크업", "사진"],
  ),
  product(
    3,
    {
      ko: "한남 퍼스널 컬러 진단",
      en: "Hannam Personal Color Analysis",
      ja: "漢南 パーソナルカラー診断",
      zh: "汉南 个人色彩诊断",
    },
    {
      ko: "전문 컨설턴트가 드레이핑 진단으로 나에게 어울리는 컬러 팔레트를 찾아 드립니다.",
      en: "A certified consultant uses fabric draping to find the color palette that suits you best.",
      ja: "専門コンサルタントがドレーピング診断で似合うカラーパレットを見つけます。",
      zh: "专业顾问通过布料比对，为您找到最适合的色彩搭配。",
    },
    "BEAUTY",
    "K-뷰티",
    65000,
    "서울 용산구 이태원로 245",
    ["퍼스널컬러"],
  ),
  product(
    4,
    {
      ko: "북촌 한복 산책과 사진",
      en: "Bukchon Hanbok Walk & Photos",
      ja: "北村 韓服散策と写真",
      zh: "北村 韩服漫步与拍照",
    },
    {
      ko: "고운 한복을 입고 북촌 한옥 골목을 걸으며 스냅 사진을 남기는 산책 투어입니다.",
      en: "Stroll through Bukchon's hanok alleys in a beautiful hanbok while a photographer captures snapshots.",
      ja: "韓服を着て北村の韓屋路地を歩き、スナップ写真を残す散策ツアーです。",
      zh: "身穿韩服漫步北村韩屋小巷，并拍摄纪念快照的散步行程。",
    },
    "TRAVEL",
    "여행",
    42000,
    "서울 종로구 북촌로 37",
    ["한복", "투어"],
  ),
  product(
    5,
    {
      ko: "강남 피부 관리 스파",
      en: "Gangnam Skin Care Spa",
      ja: "江南 スキンケアスパ",
      zh: "江南 皮肤护理水疗",
    },
    {
      ko: "여행으로 지친 피부를 위한 진정·보습 집중 관리 코스입니다.",
      en: "A calming and hydrating facial course for skin tired from travel.",
      ja: "旅の疲れが出た肌のための鎮静・保湿集中ケアコースです。",
      zh: "为旅途疲惫的肌肤提供舒缓与保湿的集中护理疗程。",
    },
    "BEAUTY",
    "K-뷰티",
    98000,
    "서울 강남구 압구정로 152",
    ["스킨케어"],
  ),
  product(
    6,
    {
      ko: "망원 한식 쿠킹 클래스",
      en: "Mangwon Korean Cooking Class",
      ja: "望遠 韓国料理クッキングクラス",
      zh: "望远 韩食烹饪课",
    },
    {
      ko: "시장 장보기부터 떡볶이와 김밥 만들기까지 함께하는 한식 쿠킹 클래스입니다.",
      en: "From a local market visit to making tteokbokki and gimbap together.",
      ja: "市場での買い出しからトッポッキとキンパ作りまで体験できる韓国料理クラスです。",
      zh: "从市场采购到亲手制作炒年糕和紫菜包饭的韩食烹饪课。",
    },
    "FOOD",
    "음식",
    48000,
    "서울 마포구 포은로 88",
    ["쿠킹"],
  ),
  product(
    7,
    {
      ko: "을지로 레트로 굿즈 투어",
      en: "Euljiro Retro Goods Tour",
      ja: "乙支路 レトログッズツアー",
      zh: "乙支路 复古周边之旅",
    },
    {
      ko: "을지로의 앨범 가게와 굿즈 숍을 가이드와 함께 둘러보는 레트로 투어입니다.",
      en: "A guided retro tour of Euljiro's album stores and merch shops.",
      ja: "乙支路のアルバム店やグッズショップをガイドと巡るレトロツアーです。",
      zh: "由向导带领逛遍乙支路唱片店与周边店的复古之旅。",
    },
    "KPOP",
    "K-POP",
    35000,
    "서울 중구 을지로 157",
    ["굿즈", "투어"],
  ),
  product(
    8,
    {
      ko: "잠실 콘서트 응원봉 꾸미기",
      en: "Jamsil Lightstick Decorating",
      ja: "蚕室 ペンライトデコ体験",
      zh: "蚕室 应援棒装饰体验",
    },
    {
      ko: "콘서트 전 나만의 응원봉 케이스와 스티커를 꾸미는 DIY 체험입니다.",
      en: "A DIY workshop to customize your lightstick case and stickers before the concert.",
      ja: "コンサート前に自分だけのペンライトケースやステッカーを飾るDIY体験です。",
      zh: "演唱会前亲手装饰专属应援棒外壳与贴纸的 DIY 体验。",
    },
    "KPOP",
    "K-POP",
    25000,
    "서울 송파구 올림픽로 25",
    ["공연", "DIY"],
  ),
];

export function demoProductById(id: number): DemoProductSeed {
  return DEMO_PRODUCTS.find((item) => item.id === id) ?? DEMO_PRODUCTS[0];
}

export function pickLang(text: DemoLocalizedText, lang: DemoLang): string {
  return text[lang] ?? text.ko;
}
