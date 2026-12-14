import { imageUrlOf } from "../data/archiveItems";
import { DEMO_PRODUCTS, type DemoLocalizedText, type DemoProductSeed } from "./demoCatalog";
import { demoImage } from "./demoImages";

type EventSeedRow = readonly [
  id: number,
  tag: string,
  location: string,
  price: number,
  name: DemoLocalizedText,
  description: DemoLocalizedText,
];

const text = (ko: string, en: string, ja: string, zh: string): DemoLocalizedText => ({ ko, en, ja, zh });

const ROWS: readonly EventSeedRow[] = [
  [201, "케이팝", "서울 마포구 와우산로 21", 59000, text("홍대 K-팝 보컬 원데이 클래스", "Hongdae K-pop Vocal One-day Class", "弘大 K-POPボーカル ワンデークラス", "弘大 K-pop 声乐一日课"), text("현역 보컬 트레이너와 K-팝 한 곡을 처음부터 끝까지 불러 봅니다.", "Sing one K-pop song from start to finish with a working vocal coach.", "現役ボーカルトレーナーとK-POPを1曲まるごと歌います。", "与专业声乐教练一起完整唱一首 K-pop 歌曲。")],
  [202, "케이팝", "서울 성동구 성수이로 88", 129000, text("아이돌 뮤직비디오 촬영 체험", "Idol Music Video Shoot Experience", "アイドル ミュージックビデオ撮影体験", "偶像音乐视频拍摄体验"), text("세트장에서 아이돌처럼 짧은 뮤직비디오를 찍고 영상을 받아 갑니다.", "Shoot a short idol-style music video on set and take the clip home.", "セットでアイドルのように短いMVを撮影し、映像を持ち帰れます。", "在片场像偶像一样拍摄短 MV，并带走成片。")],
  [203, "케이팝", "서울 송파구 올림픽로 240", 35000, text("K-팝 응원봉 꾸미기 클래스", "K-pop Lightstick Decorating Class", "K-POP ペンライトデコ クラス", "K-pop 应援棒装饰课"), text("좋아하는 그룹의 응원봉을 나만의 스타일로 꾸밉니다.", "Decorate a lightstick for your favorite group in your own style.", "推しグループのペンライトを自分らしくデコします。", "用自己的风格装饰喜欢的团体应援棒。")],
  [204, "케이팝", "서울 강남구 논현로 508", 99000, text("아이돌 연습생 하루 체험", "Idol Trainee for a Day", "アイドル練習生 1日体験", "偶像练习生一日体验"), text("보컬, 댄스, 카메라 테스트까지 연습생의 하루를 따라 해 봅니다.", "Follow a trainee's day through vocal, dance and camera tests.", "ボーカル、ダンス、カメラテストまで練習生の1日を体験します。", "体验练习生的一天，包括声乐、舞蹈和镜头测试。")],
  [205, "피부과", "서울 강남구 강남대로 390", 89000, text("강남 피부과 수분 관리", "Gangnam Clinic Hydration Care", "江南 皮膚科 保湿ケア", "江南皮肤科补水护理"), text("건조한 여행 피부를 위한 수분 집중 관리입니다.", "Intensive hydration care for travel-dried skin.", "旅行で乾燥した肌のための集中保湿ケアです。", "针对旅行干燥肌肤的密集补水护理。")],
  [206, "피부과", "서울 강남구 압구정로 340", 110000, text("압구정 여드름 진정 관리", "Apgujeong Acne Calming Care", "狎鴎亭 ニキビ鎮静ケア", "狎鸥亭痘痘舒缓护理"), text("붉어진 피부를 진정시키는 여드름 맞춤 관리입니다.", "A tailored treatment that calms redness and acne.", "赤みを鎮めるニキビ向けのケアです。", "舒缓泛红的痘痘定制护理。")],
  [207, "피부과", "서울 강남구 도산대로 156", 150000, text("신사 미백 레이저 관리", "Sinsa Brightening Laser Care", "新沙 美白レーザーケア", "新沙美白激光护理"), text("톤을 맑게 정리하는 미백 레이저 관리입니다.", "A brightening laser treatment that evens skin tone.", "トーンを明るく整える美白レーザーケアです。", "提亮肤色的美白激光护理。")],
  [208, "피부과", "서울 강남구 청담동 89", 175000, text("청담 모공 관리 패키지", "Cheongdam Pore Care Package", "清潭 毛穴ケアパッケージ", "清潭毛孔护理套餐"), text("모공 세정과 탄력 관리를 함께 받는 패키지입니다.", "A package combining pore cleansing and firming care.", "毛穴洗浄とハリケアをセットで受けられます。", "毛孔清洁与紧致护理组合套餐。")],
  [209, "미용실", "서울 마포구 어울마당로 65", 78000, text("홍대 아이돌 헤어 스타일링", "Hongdae Idol Hair Styling", "弘大 アイドルヘアスタイリング", "弘大偶像发型造型"), text("무대 위 아이돌처럼 볼륨을 살린 스타일링입니다.", "Volume styling inspired by idols on stage.", "ステージのアイドルのようなボリュームスタイリングです。", "像舞台偶像一样的蓬松造型。")],
  [210, "미용실", "서울 성동구 연무장길 33", 65000, text("성수 레이어드 컷", "Seongsu Layered Cut", "聖水 レイヤードカット", "圣水层次剪发"), text("얼굴형에 맞춘 레이어드 컷과 스타일링을 해 드립니다.", "A layered cut and styling matched to your face shape.", "顔型に合わせたレイヤードカットとスタイリングです。", "根据脸型打造层次剪发和造型。")],
  [211, "미용실", "서울 마포구 연남로 18", 140000, text("연남 컬러 펌", "Yeonnam Color Perm", "延南 カラーパーマ", "延南染烫"), text("컬러와 펌을 한 번에 받는 코스입니다.", "Color and perm together in one visit.", "カラーとパーマを一度に受けられるコースです。", "一次完成染发与烫发。")],
  [212, "미용실", "서울 강남구 선릉로 157", 85000, text("압구정 두피 스파", "Apgujeong Scalp Spa", "狎鴎亭 ヘッドスパ", "狎鸥亭头皮 SPA"), text("두피 클렌징과 마사지로 여행 피로를 풀어 줍니다.", "Scalp cleansing and massage to relieve travel fatigue.", "頭皮クレンジングとマッサージで旅の疲れを癒します。", "头皮清洁和按摩，缓解旅途疲劳。")],
  [213, "뷰티 메이크업", "서울 강남구 학동로 211", 98000, text("아이돌 무대 메이크업", "Idol Stage Makeup", "アイドル ステージメイク", "偶像舞台妆"), text("조명 아래에서도 선명한 무대 메이크업을 받습니다.", "Bold stage makeup that holds up under the lights.", "照明の下でも映えるステージメイクです。", "在灯光下依然清晰的舞台妆。")],
  [214, "뷰티 메이크업", "서울 마포구 양화로 160", 85000, text("프로필 촬영 메이크업", "Profile Photo Makeup", "プロフィール撮影メイク", "形象照妆容"), text("사진에 잘 나오는 프로필 촬영용 메이크업입니다.", "Makeup designed to look great in profile photos.", "写真映えするプロフィール撮影用メイクです。", "适合拍摄形象照的上镜妆容。")],
  [215, "뷰티 메이크업", "서울 중구 명동길 52", 55000, text("데일리 K-뷰티 메이크업 레슨", "Daily K-beauty Makeup Lesson", "デイリー Kビューティーメイクレッスン", "日常 K-beauty 化妆课"), text("집에서도 따라 할 수 있는 데일리 메이크업을 배웁니다.", "Learn an everyday look you can recreate at home.", "家でも真似できるデイリーメイクを学びます。", "学习在家也能复刻的日常妆。")],
  [216, "뷰티 메이크업", "서울 종로구 삼청로 42", 160000, text("한옥 웨딩 스냅 메이크업", "Hanok Wedding Snap Makeup", "韓屋 ウェディングスナップメイク", "韩屋婚纱旅拍妆"), text("한옥 스냅 촬영에 어울리는 웨딩 메이크업입니다.", "Wedding makeup suited to a hanok snap shoot.", "韓屋スナップ撮影に合うウェディングメイクです。", "适合韩屋旅拍的婚礼妆容。")],
  [217, "색상 분석", "서울 중구 명동8길 27", 75000, text("명동 퍼스널 컬러 진단", "Myeongdong Personal Color Analysis", "明洞 パーソナルカラー診断", "明洞个人色彩诊断"), text("드레이핑으로 나에게 어울리는 계절 컬러를 찾습니다.", "Find your seasonal colors through draping.", "ドレーピングで似合う季節カラーを見つけます。", "通过色布找到适合自己的季节色彩。")],
  [218, "색상 분석", "서울 성동구 왕십리로 115", 95000, text("성수 퍼스널 컬러 + 드레이핑", "Seongsu Personal Color + Draping", "聖水 パーソナルカラー + ドレーピング", "圣水个人色彩 + 色布测试"), text("120장 드레이핑으로 세밀하게 진단합니다.", "A detailed analysis with 120 draping cloths.", "120枚のドレープで細かく診断します。", "使用 120 块色布进行细致诊断。")],
  [219, "색상 분석", "서울 강남구 테헤란로 152", 120000, text("강남 퍼스널 컬러 + 헤어 컬러 상담", "Gangnam Personal Color + Hair Color Consult", "江南 パーソナルカラー + ヘアカラー相談", "江南个人色彩 + 发色咨询"), text("진단 결과에 맞는 헤어 컬러까지 상담해 드립니다.", "Includes a hair color consultation based on your results.", "診断結果に合うヘアカラーまで相談できます。", "根据诊断结果提供发色咨询。")],
  [220, "색상 분석", "서울 마포구 홍익로 10", 140000, text("홍대 퍼스널 컬러 2인 진단", "Hongdae Personal Color for Two", "弘大 パーソナルカラー 2名診断", "弘大双人个人色彩诊断"), text("친구와 함께 받는 2인 퍼스널 컬러 진단입니다.", "A personal color analysis for you and a friend.", "友達と一緒に受ける2名のパーソナルカラー診断です。", "与朋友一起进行的双人个人色彩诊断。")],
  [221, "프라이빗 스크럽", "서울 용산구 이태원로 177", 70000, text("여성 전용 프라이빗 스크럽", "Women-only Private Scrub", "女性専用 プライベートスクラブ", "女性专属私人搓澡"), text("1인실에서 받는 여성 전용 바디 스크럽입니다.", "A women-only body scrub in a private room.", "個室で受ける女性専用ボディスクラブです。", "在单人间进行的女性专属身体去角质。")],
  [222, "프라이빗 스크럽", "서울 종로구 북촌로 31", 98000, text("한방 입욕 + 스크럽", "Herbal Bath + Scrub", "韓方入浴 + スクラブ", "韩方药浴 + 搓澡"), text("한방 입욕으로 몸을 데운 뒤 스크럽을 받습니다.", "Warm up in an herbal bath, then enjoy a scrub.", "韓方入浴で体を温めてからスクラブを受けます。", "先泡韩方药浴暖身，再进行搓澡。")],
  [223, "프라이빗 스크럽", "서울 강남구 봉은사로 524", 180000, text("커플 프라이빗 스파 스크럽", "Couple Private Spa Scrub", "カップル プライベートスパスクラブ", "情侣私人 SPA 搓澡"), text("두 사람이 함께 쓰는 프라이빗 스파 스크럽입니다.", "A private spa scrub for two in one room.", "2人で一緒に使えるプライベートスパスクラブです。", "两人共用的私人 SPA 搓澡。")],
  [224, "프라이빗 스크럽", "서울 마포구 월드컵북로 4", 65000, text("소금 스크럽 바디 케어", "Salt Scrub Body Care", "ソルトスクラブ ボディケア", "盐浴去角质身体护理"), text("소금 스크럽으로 매끈한 피부를 만들어 줍니다.", "A salt scrub that leaves skin smooth.", "ソルトスクラブでなめらかな肌に整えます。", "用盐浴去角质让肌肤更光滑。")],
];

const EVENT_PHOTOS: Readonly<Record<number, string>> = {
  201: "1453738773917-9c3eff1db985",
  202: "1632187981988-40f3cbaeef5e",
  203: "1508367369424-25a357dc2743",
  204: "1555489401-79c274997434",
  205: "1713085085470-fba013d67e65",
  206: "1616394584738-fc6e612e71b9",
  207: "1761718209708-9ab9ba1c7252",
  208: "1683408640631-2c99fff964d7",
  209: "1724986481863-b858bf683243",
  210: "1761839256840-7780a45b85dc",
  211: "1560869713-7d0a29430803",
  212: "1600948836101-f9ffda59d250",
  213: "1596462502278-27bfdc403348",
  214: "1551723454-7565a1f5b161",
  215: "1516975080664-ed2fc6a32937",
  216: "1764333746348-1df13b3a4aae",
  217: "1716471330459-063b3baf247e",
  218: "1581079289196-67865ea83118",
  219: "1705416113910-673e66db67e9",
  220: "1642346889531-ef40d0073071",
  221: "1706795033855-eee02f726868",
  222: "1742762212843-3179bb580be1",
  223: "1786359410347-dad43954f642",
  224: "1550623685-2227f7bbef18",
};

export const DEMO_EVENT_PRODUCTS: readonly DemoProductSeed[] = ROWS.map(
  ([id, tag, location, price, name, description]) => ({
    id,
    name,
    description,
    category: "EVENT",
    categoryLabel: tag,
    price,
    durationMinutes: 60 + (id % 3) * 30,
    location,
    tags: [tag],
    rating: 4.3 + (id % 6) / 10,
    reviewCount: 8 + (id % 20),
    wishCount: 30 + (id % 40),
    imageUrl: id in EVENT_PHOTOS ? imageUrlOf(EVENT_PHOTOS[id]) : demoImage(tag, id),
  }),
);

export const ALL_DEMO_PRODUCT_SEEDS: readonly DemoProductSeed[] = [...DEMO_PRODUCTS, ...DEMO_EVENT_PRODUCTS];

export function findDemoProductSeed(id: number): DemoProductSeed | undefined {
  return ALL_DEMO_PRODUCT_SEEDS.find((item) => item.id === id);
}
