import type { DemoLang } from "../../demoHttp";
import { readDemoState, writeDemoState } from "../../demoStore";
import { demoSeoulToday } from "./productEventDemo";

export type DemoText = Readonly<Record<DemoLang, string>>;

export type StoredWinner = {
  readonly userId: number;
  readonly nickname: string;
  readonly winnerOrder: number;
};

export type StoredDraw = {
  readonly id: number;
  readonly title: DemoText;
  readonly prizeName: DemoText;
  readonly prizeDescription: DemoText;
  readonly winnerCount: number;
  readonly entryStartsAt: string;
  readonly entryEndsAt: string;
  readonly drawAt: string;
  readonly drawnAt: string | null;
  readonly drawSeed: number | null;
  readonly winners: readonly StoredWinner[];
};

export type StoredEntry = {
  readonly drawId: number;
  readonly userId: number;
  readonly entryDate: string;
};

const DRAWS = "lucky-draws";
const ENTRIES = "lucky-draw-entries";
const DAY_MS = 86_400_000;

export const DEMO_ENTRANTS: Readonly<Record<number, string>> = {
  2001: "seoulmate",
  2002: "kpoplover",
  2003: "hanriver",
  2004: "glowup",
  2005: "mina",
  2006: "dancequeen",
  2007: "jiwoo",
  2008: "travelkim",
  2009: "yuki",
  2010: "lin",
};

export function seoulDay(offset: number): string {
  const base = new Date(`${demoSeoulToday()}T00:00:00Z`).getTime();
  return new Date(base + offset * DAY_MS).toISOString().slice(0, 10);
}

export function seoulAt(offset: number, hour: number, minute = 0): string {
  const pad = (value: number): string => String(value).padStart(2, "0");
  return `${seoulDay(offset)}T${pad(hour)}:${pad(minute)}:00`;
}

const SEOUL_NOW = new Intl.DateTimeFormat("sv-SE", {
  timeZone: "Asia/Seoul",
  year: "numeric",
  month: "2-digit",
  day: "2-digit",
  hour: "2-digit",
  minute: "2-digit",
  second: "2-digit",
  hourCycle: "h23",
});

export function seoulNow(): string {
  return SEOUL_NOW.format(new Date()).replace(" ", "T");
}

const same = (text: string): DemoText => ({
  ko: text,
  en: text,
  ja: text,
  zh: text,
});

export const plainText = same;

const seedDraws = (): StoredDraw[] => [
  {
    id: 1,
    title: {
      ko: "가을 GLOW 응모 이벤트",
      en: "Autumn GLOW Lucky Draw",
      ja: "秋のGLOW抽選イベント",
      zh: "秋季 GLOW 抽奖活动",
    },
    prizeName: {
      ko: "K-뷰티 스킨케어 세트",
      en: "K-beauty skincare set",
      ja: "Kビューティー スキンケアセット",
      zh: "韩国美妆护肤套装",
    },
    prizeDescription: {
      ko: "성수 뷰티 클래스에서 쓰는 스킨케어 6종 세트를 드립니다.",
      en: "A 6-piece skincare set used in our Seongsu beauty class.",
      ja: "聖水ビューティークラスで使うスキンケア6点セットを差し上げます。",
      zh: "赠送圣水美妆课程使用的护肤 6 件套。",
    },
    winnerCount: 3,
    entryStartsAt: seoulAt(-20, 0),
    entryEndsAt: seoulAt(-10, 0),
    drawAt: seoulAt(-9, 12),
    drawnAt: seoulAt(-9, 12),
    drawSeed: 20261117,
    winners: [
      { userId: 2002, nickname: "kpoplover", winnerOrder: 1 },
      { userId: 2005, nickname: "mina", winnerOrder: 2 },
      { userId: 2008, nickname: "travelkim", winnerOrder: 3 },
    ],
  },
  {
    id: 2,
    title: {
      ko: "이번 주 이벤트데이 응모",
      en: "This Week's Event Day Lucky Draw",
      ja: "今週のイベントデー抽選",
      zh: "本周活动日抽奖",
    },
    prizeName: {
      ko: "K-팝 콘서트 VIP 관람권 2매",
      en: "2 VIP K-pop concert tickets",
      ja: "K-POPコンサート VIP観覧券 2枚",
      zh: "K-pop 演唱会 VIP 门票 2 张",
    },
    prizeDescription: {
      ko: "서울 공연장의 VIP 좌석 관람권 2매와 공연장 왕복 교통비를 드립니다.",
      en: "Two VIP seats at a Seoul concert hall, plus round-trip transport to the venue.",
      ja: "ソウルの公演会場VIP席の観覧券2枚と、会場までの往復交通費を差し上げます。",
      zh: "赠送首尔演出场馆 VIP 座位门票 2 张，以及往返场馆的交通费。",
    },
    winnerCount: 2,
    entryStartsAt: seoulAt(-2, 0),
    entryEndsAt: seoulAt(5, 0),
    drawAt: seoulAt(5, 12),
    drawnAt: null,
    drawSeed: null,
    winners: [],
  },
  {
    id: 3,
    title: {
      ko: "겨울 한정 응모 이벤트",
      en: "Winter Limited Lucky Draw",
      ja: "冬限定の抽選イベント",
      zh: "冬季限定抽奖活动",
    },
    prizeName: {
      ko: "한복 체험과 고궁 투어",
      en: "Hanbok experience and palace tour",
      ja: "韓服体験と古宮ツアー",
      zh: "韩服体验与古宫游览",
    },
    prizeDescription: {
      ko: "경복궁 앞 한복 대여와 해설사 고궁 투어를 2인 기준으로 드립니다.",
      en: "Hanbok rental near Gyeongbokgung and a guided palace tour for two.",
      ja: "景福宮前での韓服レンタルと解説付き古宮ツアーを2名様分差し上げます。",
      zh: "赠送景福宫前韩服租赁与讲解员古宫游览，2 人份。",
    },
    winnerCount: 5,
    entryStartsAt: seoulAt(8, 0),
    entryEndsAt: seoulAt(15, 0),
    drawAt: seoulAt(15, 12),
    drawnAt: null,
    drawSeed: null,
    winners: [],
  },
];

const seedEntries = (): StoredEntry[] => {
  const userIds = Object.keys(DEMO_ENTRANTS).map(Number);
  const past = userIds.flatMap((userId, index) =>
    Array.from({ length: 1 + (index % 4) }, (_, day) => ({
      drawId: 1,
      userId,
      entryDate: seoulDay(-19 + day),
    })),
  );
  const open = userIds.slice(0, 7).flatMap((userId, index) =>
    Array.from({ length: 1 + (index % 3) }, (_, day) => ({
      drawId: 2,
      userId,
      entryDate: seoulDay(-2 + day),
    })),
  );
  return [...past, ...open];
};

export const readDraws = (): StoredDraw[] => readDemoState(DRAWS, seedDraws);
export const writeDraws = (items: StoredDraw[]): void =>
  writeDemoState(DRAWS, items);
export const readEntries = (): StoredEntry[] =>
  readDemoState(ENTRIES, seedEntries);
export const writeEntries = (items: StoredEntry[]): void =>
  writeDemoState(ENTRIES, items);
