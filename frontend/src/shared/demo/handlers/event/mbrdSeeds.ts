import { demoIso } from "../../demoClock";
import type { DemoLang } from "../../demoHttp";
import { demoImage } from "../../demoImages";

export type DemoMbrdStatus = "published" | "draft";

export type DemoMbrdDocument = {
  readonly documentId: string;
  readonly title: string;
  readonly author: string;
  readonly markdown: string;
  readonly tags: readonly string[];
  readonly urlSlug: string | null;
  readonly introduction: string | null;
  readonly thumbnailImageUrl: string | null;
  readonly status: DemoMbrdStatus;
  readonly updatedAt: string;
  readonly viewCount: number;
};

export type DemoDocTranslation = {
  readonly title: string;
  readonly introduction: string;
  readonly body: string;
};

type LocalizedDoc = Readonly<Record<DemoLang, DemoDocTranslation>>;

type DocSeed = {
  readonly documentId: string;
  readonly board: "event-board" | "notice-board";
  readonly tags: readonly string[];
  readonly daysAgo: number;
  readonly viewCount: number;
  readonly status: DemoMbrdStatus;
  readonly text: LocalizedDoc;
  readonly withImage: boolean;
};

const doc = (
  title: string,
  introduction: string,
  body: string,
): DemoDocTranslation => ({ title, introduction, body });

const EVENT_START = "event-start:";
const EVENT_END = "event-end:";

const SEEDS: readonly DocSeed[] = [
  {
    documentId: "event-1",
    board: "event-board",
    tags: ["K-POP", "응원", "ai-recommend"],
    daysAgo: 1,
    viewCount: 1320,
    status: "published",
    withImage: true,
    text: {
      ko: doc(
        "첫 예약 고객 응원봉 키링 증정 이벤트",
        "기간 안에 첫 예약을 마치면 IdolGlow 한정 응원봉 키링을 드립니다.",
        "## 이벤트 안내\n\n- 대상: 첫 예약을 완료한 회원\n- 혜택: IdolGlow 한정 응원봉 키링\n- 수령: 체험 당일 현장에서 예약 내역을 보여 주세요.",
      ),
      en: doc(
        "Lightstick Keyring Gift for First Bookings",
        "Finish your first booking during the period to get an IdolGlow limited lightstick keyring.",
        "## Event details\n\n- Who: members completing their first booking\n- Reward: IdolGlow limited lightstick keyring\n- Pickup: show your booking on the day of the experience.",
      ),
      ja: doc(
        "初回予約のお客様にペンライトキーリングをプレゼント",
        "期間中に初回予約を済ませるとIdolGlow限定ペンライトキーリングを差し上げます。",
        "## イベント案内\n\n- 対象: 初回予約を完了した会員\n- 特典: IdolGlow限定ペンライトキーリング\n- 受け取り: 体験当日に現地で予約内容をご提示ください。",
      ),
      zh: doc(
        "首次预约赠送应援棒钥匙扣活动",
        "活动期间完成首次预约即可获得 IdolGlow 限定应援棒钥匙扣。",
        "## 活动说明\n\n- 对象：完成首次预约的会员\n- 福利：IdolGlow 限定应援棒钥匙扣\n- 领取：体验当天在现场出示预约记录即可。",
      ),
    },
  },
  {
    documentId: "event-2",
    board: "event-board",
    tags: ["뷰티", "mcp-recommend"],
    daysAgo: 3,
    viewCount: 980,
    status: "published",
    withImage: true,
    text: {
      ko: doc(
        "K-뷰티 체험 후기 남기고 쿠폰 받기",
        "뷰티 체험 상품 후기를 남기면 다음 예약 할인 쿠폰을 드립니다.",
        "## 참여 방법\n\n1. 뷰티 상품 예약\n2. 체험 후 후기 작성\n3. 마이페이지에서 쿠폰 자동 지급",
      ),
      en: doc(
        "Review a K-beauty Experience, Get a Coupon",
        "Leave a review for a beauty experience and get a discount coupon for your next booking.",
        "## How to join\n\n1. Book a beauty product\n2. Write a review after the experience\n3. The coupon appears automatically in My Page",
      ),
      ja: doc(
        "K-ビューティー体験レビューでクーポンをもらおう",
        "ビューティー体験のレビューを書くと次回予約の割引クーポンを差し上げます。",
        "## 参加方法\n\n1. ビューティー商品を予約\n2. 体験後にレビューを作成\n3. マイページにクーポンが自動で付与されます",
      ),
      zh: doc(
        "留下 K-美妆体验评价领取优惠券",
        "留下美妆体验评价即可获得下次预约的折扣券。",
        "## 参与方式\n\n1. 预约美妆商品\n2. 体验后撰写评价\n3. 优惠券将自动发放到个人中心",
      ),
    },
  },
  {
    documentId: "event-3",
    board: "event-board",
    tags: ["여행", "한복"],
    daysAgo: 6,
    viewCount: 640,
    status: "published",
    withImage: true,
    text: {
      ko: doc(
        "한복 산책 2인 예약 시 사진 인화 무료",
        "두 명이 함께 예약하면 산책 중 찍은 사진을 무료로 인화해 드립니다.",
        "## 혜택\n\n- 사진 2장 인화\n- 2인 이상 같은 회차 예약 시 자동 적용",
      ),
      en: doc(
        "Free Photo Prints for Hanbok Walk Pair Bookings",
        "Book together as two and we print photos from your walk for free.",
        "## Benefit\n\n- Two printed photos\n- Applied automatically when two or more book the same session",
      ),
      ja: doc(
        "韓服散策を2名で予約すると写真プリント無料",
        "2名で一緒に予約すると散策中に撮った写真を無料でプリントします。",
        "## 特典\n\n- 写真2枚プリント\n- 同じ回に2名以上で予約すると自動適用",
      ),
      zh: doc(
        "双人预约韩服漫步免费冲印照片",
        "两人一起预约即可免费冲印漫步途中拍摄的照片。",
        "## 福利\n\n- 冲印 2 张照片\n- 两人及以上预约同一场次自动适用",
      ),
    },
  },
  {
    documentId: "event-4",
    board: "event-board",
    tags: ["공연"],
    daysAgo: 12,
    viewCount: 210,
    status: "draft",
    withImage: false,
    text: {
      ko: doc(
        "연말 콘서트 응원 이벤트 (작성 중)",
        "관리자 화면에서만 보이는 임시 저장 글입니다.",
        "연말 콘서트 시즌 응원 이벤트 본문을 작성하고 있습니다.",
      ),
      en: doc(
        "Year-end Concert Cheer Event (draft)",
        "A draft visible only on admin screens.",
        "Drafting the body of the year-end concert season cheer event.",
      ),
      ja: doc(
        "年末コンサート応援イベント(作成中)",
        "管理画面にのみ表示される下書きです。",
        "年末コンサートシーズンの応援イベント本文を作成中です。",
      ),
      zh: doc(
        "年末演唱会应援活动（草稿）",
        "仅在管理页面显示的草稿。",
        "正在撰写年末演唱会季应援活动正文。",
      ),
    },
  },
  {
    documentId: "notice-1",
    board: "notice-board",
    tags: ["안내"],
    daysAgo: 0,
    viewCount: 2210,
    status: "published",
    withImage: false,
    text: {
      ko: doc(
        "IdolGlow 서비스 이용 안내",
        "예약부터 결제, 후기까지 IdolGlow 이용 방법을 정리했습니다.",
        "## 이용 안내\n\n- 상품을 고르고 원하는 회차를 선택해 예약하세요.\n- 결제가 끝나면 마이페이지에서 예약 내역을 볼 수 있습니다.\n- 체험 후 후기를 남기면 다른 여행자에게 큰 도움이 됩니다.",
      ),
      en: doc(
        "How to Use IdolGlow",
        "A quick guide from booking to payment and reviews.",
        "## Guide\n\n- Pick a product and choose a session to book.\n- After payment, find your booking in My Page.\n- Reviews after your experience help other travelers a lot.",
      ),
      ja: doc(
        "IdolGlow ご利用案内",
        "予約から決済、レビューまでの使い方をまとめました。",
        "## ご利用案内\n\n- 商品を選び、希望の回を選んで予約してください。\n- 決済後はマイページで予約内容を確認できます。\n- 体験後のレビューは他の旅行者の大きな助けになります。",
      ),
      zh: doc(
        "IdolGlow 使用指南",
        "从预约到支付、评价的使用方法汇总。",
        "## 使用指南\n\n- 选择商品和场次后即可预约。\n- 支付完成后可在个人中心查看预约记录。\n- 体验后留下评价能为其他旅行者提供很大帮助。",
      ),
    },
  },
  {
    documentId: "notice-2",
    board: "notice-board",
    tags: ["점검"],
    daysAgo: 2,
    viewCount: 830,
    status: "published",
    withImage: false,
    text: {
      ko: doc(
        "정기 점검 일정 안내",
        "[notice-files] 점검안내.pdf::data:application/pdf;base64,JVBERi0xLjQKJSVFT0Y=",
        "서비스 안정화를 위한 정기 점검이 예정되어 있습니다. 점검 중에는 예약이 잠시 멈춥니다.",
      ),
      en: doc(
        "Scheduled Maintenance Notice",
        "Regular maintenance is scheduled.",
        "Regular maintenance is scheduled to keep the service stable. Bookings pause during maintenance.",
      ),
      ja: doc(
        "定期メンテナンスのお知らせ",
        "定期メンテナンスを予定しています。",
        "サービス安定化のための定期メンテナンスを予定しています。メンテナンス中は予約が一時停止します。",
      ),
      zh: doc(
        "定期维护通知",
        "计划进行定期维护。",
        "为保障服务稳定，计划进行定期维护，维护期间预约将暂停。",
      ),
    },
  },
  {
    documentId: "notice-3",
    board: "notice-board",
    tags: ["다국어"],
    daysAgo: 5,
    viewCount: 540,
    status: "published",
    withImage: false,
    text: {
      ko: doc(
        "4개 언어 지원 시작",
        "한국어·영어·일본어·중국어로 화면을 볼 수 있습니다.",
        "상단 언어 버튼을 눌러 언어를 바꿔 보세요. 저장된 콘텐츠도 번역본으로 바뀝니다.",
      ),
      en: doc(
        "Now Available in 4 Languages",
        "View screens in Korean, English, Japanese, and Chinese.",
        "Press the language button at the top. Stored content switches to translations too.",
      ),
      ja: doc(
        "4言語対応を開始",
        "韓国語・英語・日本語・中国語で画面をご覧いただけます。",
        "上部の言語ボタンを押してみてください。保存されたコンテンツも翻訳に切り替わります。",
      ),
      zh: doc(
        "开始支持 4 种语言",
        "可用韩语、英语、日语、中文浏览页面。",
        "请点击顶部的语言按钮，已保存的内容也会切换为译文。",
      ),
    },
  },
  {
    documentId: "notice-4",
    board: "notice-board",
    tags: ["결제"],
    daysAgo: 9,
    viewCount: 310,
    status: "published",
    withImage: false,
    text: {
      ko: doc(
        "결제 수단 안내",
        "카드 결제와 간편 결제를 지원합니다.",
        "결제는 Toss Payments를 통해 안전하게 처리됩니다. 정기 결제는 마이페이지에서 관리할 수 있습니다.",
      ),
      en: doc(
        "Payment Methods",
        "Card and easy payments are supported.",
        "Payments are processed securely through Toss Payments. Manage recurring billing in My Page.",
      ),
      ja: doc(
        "決済手段のご案内",
        "カード決済と簡単決済に対応しています。",
        "決済はToss Paymentsを通じて安全に処理されます。定期決済はマイページで管理できます。",
      ),
      zh: doc(
        "支付方式说明",
        "支持银行卡支付和快捷支付。",
        "支付通过 Toss Payments 安全处理，定期付款可在个人中心管理。",
      ),
    },
  },
];

const datedTags = (seed: DocSeed): readonly string[] => {
  if (seed.board === "notice-board") return [...seed.tags, seed.board];
  const start = demoIso(-seed.daysAgo).slice(0, 10);
  const end = demoIso(30 - seed.daysAgo).slice(0, 10);
  return [
    ...seed.tags,
    seed.board,
    `${EVENT_START}${start}`,
    `${EVENT_END}${end}`,
  ];
};

export function seedMbrdDocuments(): DemoMbrdDocument[] {
  return SEEDS.map((seed, index) => ({
    documentId: seed.documentId,
    title: seed.text.ko.title,
    author: "IdolGlow 운영팀",
    markdown: seed.text.ko.body,
    tags: datedTags(seed),
    urlSlug: seed.documentId,
    introduction: seed.text.ko.introduction,
    thumbnailImageUrl: seed.withImage
      ? demoImage(seed.text.en.title, index + 2)
      : null,
    status: seed.status,
    updatedAt: demoIso(-seed.daysAgo, 9 + index),
    viewCount: seed.viewCount,
  }));
}

export function seedDocTranslation(
  documentId: string,
  lang: DemoLang,
): DemoDocTranslation | null {
  const seed = SEEDS.find((item) => item.documentId === documentId);
  return seed ? seed.text[lang] : null;
}
