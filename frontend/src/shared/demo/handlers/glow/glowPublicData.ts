import { demoDate, demoIso } from "../../demoClock";
import {
  type DemoRequest,
  type DemoRoute,
  demoJson,
  demoNotFound,
  demoUnauthorized,
  readJsonBody,
} from "../../demoHttp";
import { nextDemoId } from "../../demoStore";

type WeatherRegion = {
  readonly id: string;
  readonly name: string;
  readonly areaLabel: string;
  readonly latitude: number;
  readonly longitude: number;
  readonly baseTemp: number;
};

const WEATHER_REGIONS: readonly WeatherRegion[] = [
  {
    id: "seoul",
    name: "서울",
    areaLabel: "수도권",
    latitude: 37.5665,
    longitude: 126.978,
    baseTemp: 4,
  },
  {
    id: "incheon",
    name: "인천",
    areaLabel: "수도권",
    latitude: 37.4563,
    longitude: 126.7052,
    baseTemp: 4,
  },
  {
    id: "suwon",
    name: "수원",
    areaLabel: "수도권",
    latitude: 37.2636,
    longitude: 127.0286,
    baseTemp: 5,
  },
  {
    id: "chuncheon",
    name: "춘천",
    areaLabel: "강원 영서",
    latitude: 37.8813,
    longitude: 127.7298,
    baseTemp: 1,
  },
  {
    id: "gangneung",
    name: "강릉",
    areaLabel: "강원 영동",
    latitude: 37.7519,
    longitude: 128.8761,
    baseTemp: 6,
  },
  {
    id: "daejeon",
    name: "대전",
    areaLabel: "충남",
    latitude: 36.3504,
    longitude: 127.3845,
    baseTemp: 5,
  },
  {
    id: "cheongju",
    name: "청주",
    areaLabel: "충북",
    latitude: 36.6424,
    longitude: 127.489,
    baseTemp: 4,
  },
  {
    id: "jeonju",
    name: "전주",
    areaLabel: "전북",
    latitude: 35.8242,
    longitude: 127.148,
    baseTemp: 6,
  },
  {
    id: "gwangju",
    name: "광주",
    areaLabel: "전남",
    latitude: 35.1595,
    longitude: 126.8526,
    baseTemp: 7,
  },
  {
    id: "daegu",
    name: "대구",
    areaLabel: "경북",
    latitude: 35.8714,
    longitude: 128.6014,
    baseTemp: 7,
  },
  {
    id: "busan",
    name: "부산",
    areaLabel: "경남",
    latitude: 35.1796,
    longitude: 129.0756,
    baseTemp: 10,
  },
  {
    id: "ulsan",
    name: "울산",
    areaLabel: "경남",
    latitude: 35.5384,
    longitude: 129.3114,
    baseTemp: 9,
  },
  {
    id: "jeju",
    name: "제주",
    areaLabel: "제주",
    latitude: 33.4996,
    longitude: 126.5312,
    baseTemp: 12,
  },
  {
    id: "seogwipo",
    name: "서귀포",
    areaLabel: "제주",
    latitude: 33.2541,
    longitude: 126.5601,
    baseTemp: 13,
  },
];

const DAY_LABELS: readonly string[] = [
  "일",
  "월",
  "화",
  "수",
  "목",
  "금",
  "토",
];
const FORECAST_PATTERN: readonly (readonly [string, string, number])[] = [
  ["sun", "맑음", 10],
  ["partly", "구름 조금", 20],
  ["cloud", "흐림", 40],
  ["rain", "비", 70],
  ["sun", "맑음", 10],
  ["partly", "구름 조금", 30],
  ["snow", "눈", 60],
];

const forecastDay = (region: WeatherRegion, offset: number) => {
  const [icon, summary, chance] =
    FORECAST_PATTERN[offset % FORECAST_PATTERN.length];
  const date = demoDate(offset);
  const parsed = new Date(`${date}T00:00:00`);
  return {
    regionName: region.name,
    date,
    dateLabel: `${parsed.getMonth() + 1}/${parsed.getDate()}`,
    dayLabel: offset === 0 ? "오늘" : DAY_LABELS[parsed.getDay()],
    summary,
    icon,
    minTempC: region.baseTemp - 4 + (offset % 3),
    maxTempC: region.baseTemp + 4 + (offset % 3),
    precipitationChance: chance,
    windDirectionDegrees: 290,
    windDirectionLabel: "서북서",
    windSpeedMps: 2.5 + offset * 0.3,
    source: "KMA",
  };
};

const weatherDashboard = (request: DemoRequest): Response => {
  if (!request.account) return demoUnauthorized();
  const region =
    WEATHER_REGIONS.find((item) => item.id === request.query.get("regionId")) ??
    WEATHER_REGIONS[0];
  return demoJson({
    selectedRegionId: region.id,
    regions: WEATHER_REGIONS.map(({ id, name, areaLabel }) => ({
      id,
      name,
      areaLabel,
    })),
    region: {
      id: region.id,
      name: region.name,
      areaLabel: region.areaLabel,
      latitude: region.latitude,
      longitude: region.longitude,
    },
    current: {
      regionName: region.name,
      observedAt: demoIso(0, new Date().getHours()),
      temperatureC: region.baseTemp,
      humidity: 55,
      skyLabel: "맑음",
      precipitationLabel: "강수 없음",
      windDirectionDegrees: 290,
      windDirectionLabel: "서북서",
      windSpeedMps: 2.8,
    },
    monthlySummary: {
      monthLabel: `${new Date().getMonth() + 1}월`,
      averageTemperatureC: region.baseTemp + 1,
      rainyDays: 6,
      basedOn: "최근 30년 평년값",
    },
    outlookSummary: `${region.name}은 이번 주 대체로 맑고 주 후반에 비 소식이 있어요.`,
    forecast: Array.from({ length: 7 }, (_, offset) =>
      forecastDay(region, offset),
    ),
    recommendations: [
      {
        id: "layer",
        icon: "shirt",
        tone: "mint",
        title: "겹쳐 입기",
        subtitle: "아침저녁 쌀쌀",
        description: "얇은 니트와 코트를 함께 챙기세요.",
      },
      {
        id: "umbrella",
        icon: "rain",
        tone: "rain",
        title: "우산 챙기기",
        subtitle: "주 후반 비",
        description: "공연장 이동 전 접이식 우산을 준비하세요.",
      },
      {
        id: "outdoor",
        icon: "sun",
        tone: "sunny",
        title: "야외 일정 추천",
        subtitle: "오늘 맑음",
        description: "한복 산책이나 궁궐 투어를 오늘 해 보세요.",
      },
    ],
    windGuide: {
      directionDegrees: 290,
      directionLabel: "서북서",
      speedMps: 2.8,
      message: "바람이 약해 야외 촬영하기 좋아요.",
      referencePoints: [
        { label: "N", degrees: 0 },
        { label: "E", degrees: 90 },
        { label: "S", degrees: 180 },
        { label: "W", degrees: 270 },
      ],
      windFromClimateStatistics: false,
      climateStatisticsMonth: null,
    },
    forecastFromApi: false,
    currentFromApi: false,
    generatedAt: new Date().toISOString(),
  });
};

const EXCHANGE_RATES: readonly (readonly [string, string, number])[] = [
  ["USD", "미국 달러", 1385.5],
  ["JPY(100)", "일본 옌", 921.3],
  ["CNH", "위안화", 191.2],
  ["EUR", "유로", 1498.7],
  ["GBP", "영국 파운드", 1752.4],
  ["HKD", "홍콩 달러", 177.9],
  ["THB", "태국 바트", 39.8],
  ["SGD", "싱가포르 달러", 1031.6],
];

const formatRate = (value: number): string =>
  value.toLocaleString("en-US", {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  });

const dailyRates = (request: DemoRequest): Response => {
  if (!request.account) return demoUnauthorized();
  const drift = Number((request.query.get("searchDate") ?? "0").slice(-1)) || 0;
  return demoJson(
    EXCHANGE_RATES.map(([curUnit, curNm, base]) => {
      const deal = base * (1 + drift / 1000);
      return {
        curUnit,
        curNm,
        ttb: formatRate(deal * 0.99),
        tts: formatRate(deal * 1.01),
        dealBasR: formatRate(deal),
        bkpr: formatRate(Math.floor(deal)),
      };
    }),
  );
};

const BRANCHES: readonly (readonly [
  string,
  number,
  number,
  boolean,
  number | null,
])[] = [
  ["인천공항 T1 환전소", 37.4492, 126.4508, true, 0],
  ["명동 환전 거리 1호점", 37.5636, 126.9851, false, 70],
  ["홍대입구 환전소", 37.5572, 126.9245, false, 60],
  ["서울역 환전 센터", 37.5547, 126.9707, false, 50],
];

const exchangeBranches = (request: DemoRequest): Response => {
  if (!request.account) return demoUnauthorized();
  const currency = (request.query.get("currency") ?? "USD").toUpperCase();
  const base =
    EXCHANGE_RATES.find(([unit]) => unit.startsWith(currency))?.[2] ?? 1385.5;
  return demoJson(
    BRANCHES.map(([name, lat, lng, airportHub, duration], index) => ({
      branchId: index + 1,
      name,
      rate: Number((base * (1 - index * 0.002)).toFixed(2)),
      currency,
      lat,
      lng,
      airportHub,
      durationMinutesFromAirport: duration,
    })),
  );
};

const createExchangeAlert = (request: DemoRequest): Response => {
  if (!request.account) return demoUnauthorized();
  readJsonBody<{ targetRate: number }>(request);
  return demoJson({ id: nextDemoId("glow-exchange-alert", 10) }, 201);
};

type SubwayLineSeed = {
  readonly id: string;
  readonly name: string;
  readonly colorHex: string;
  readonly stations: readonly (readonly [string, string, string])[];
};

const SUBWAY_LINES: readonly SubwayLineSeed[] = [
  {
    id: "2",
    name: "2호선",
    colorHex: "#00A84D",
    stations: [
      ["0239", "홍대입구", "239"],
      ["0240", "신촌", "240"],
      ["0241", "이대", "241"],
      ["0211", "성수", "211"],
      ["0222", "강남", "222"],
      ["0216", "잠실", "216"],
    ],
  },
  {
    id: "4",
    name: "4호선",
    colorHex: "#00A5DE",
    stations: [
      ["0424", "명동", "424"],
      ["0425", "회현", "425"],
      ["0426", "서울역", "426"],
      ["0427", "숙대입구", "427"],
    ],
  },
  {
    id: "A",
    name: "공항철도",
    colorHex: "#0090D2",
    stations: [
      ["A01", "서울역", "A01"],
      ["A04", "홍대입구", "A04"],
      ["A10", "인천공항1터미널", "A10"],
      ["A11", "인천공항2터미널", "A11"],
    ],
  },
];

const SUBWAY_STATION_COORDS: Readonly<Record<string, readonly [number, number]>> = {
  "명동": [37.560989, 126.986325],
  "회현": [37.558514, 126.978246],
  "서울역": [37.554648, 126.972559],
  "숙대입구": [37.544564, 126.972106],
  "홍대입구": [37.557192, 126.925381],
  "강남": [37.497958, 127.027539],
  "시청": [37.564718, 126.977108],
  "을지로입구": [37.566014, 126.982618],
  "잠실": [37.513305, 127.100129],
  "성수": [37.544581, 127.055961],
  "합정": [37.549463, 126.913739],
  "이대": [37.556733, 126.946013],
  "신촌": [37.555134, 126.936893],
};

const stationCoords = (name: string) => {
  const found = SUBWAY_STATION_COORDS[name];
  return { latitude: found?.[0] ?? null, longitude: found?.[1] ?? null };
};

const stationRef = (line: SubwayLineSeed, index: number) => {
  const [stationCd, name, frCode] = line.stations[index];
  return { lineId: line.id, lineName: line.name, stationCd, name, frCode };
};

const subwayLines = (request: DemoRequest): Response =>
  request.account
    ? demoJson(
        SUBWAY_LINES.map(({ id, name, colorHex }) => ({ id, name, colorHex })),
      )
    : demoUnauthorized();

const subwayStations = (request: DemoRequest): Response => {
  if (!request.account) return demoUnauthorized();
  const line = SUBWAY_LINES.find((item) => item.id === request.params.lineId);
  if (!line) return demoNotFound();
  return demoJson(line.stations.map((_, index) => stationRef(line, index)));
};

const subwaySearch = (request: DemoRequest): Response => {
  if (!request.account) return demoUnauthorized();
  const keyword = (request.query.get("q") ?? "").trim();
  return demoJson(
    SUBWAY_LINES.flatMap((line) =>
      line.stations
        .map((_, index) => stationRef(line, index))
        .filter((station) => keyword && station.name.includes(keyword)),
    ),
  );
};

const subwayPage = (request: DemoRequest): Response => {
  if (!request.account) return demoUnauthorized();
  const line = SUBWAY_LINES.find((item) => item.id === request.params.lineId);
  const index =
    line?.stations.findIndex(([code]) => code === request.params.stationCd) ??
    -1;
  if (!line || index < 0) return demoNotFound();
  const count = line.stations.length;
  const station = stationRef(line, index);
  return demoJson({
    line: { id: line.id, name: line.name, colorHex: line.colorHex },
    station: { ...station, ...stationCoords(station.name) },
    prevStation: stationRef(line, (index - 1 + count) % count),
    nextStation: stationRef(line, (index + 1) % count),
    summary: {
      title: `${station.name}역 주변 즐길 거리`,
      bullets: [
        `${station.name}역 근처에 K-팝 굿즈 숍이 있어요.`,
        "출구 앞 카페 거리는 저녁에 붐벼요.",
        "실제 출구 번호와 시설은 현장에서 확인해 주세요.",
      ],
      learnMoreLabel: "GLOW에서 더 보기",
      learnMoreUrl: "/glow",
    },
    nearby: {
      radiusMeters: 500,
      count: 12 + index,
      label: `반경 500m 안 장소 ${12 + index}곳`,
    },
  });
};

type CrowdLevel = "smooth" | "moderate" | "busy" | "heavy";

const LEVEL_LABELS: Readonly<Record<CrowdLevel, string>> = {
  smooth: "원활",
  moderate: "보통",
  busy: "혼잡",
  heavy: "매우혼잡",
};

const LEVEL_COLORS: Readonly<Record<CrowdLevel, string>> = {
  smooth: "#22c55e",
  moderate: "#eab308",
  busy: "#f97316",
  heavy: "#ef4444",
};

const levelFor = (
  value: number,
  limits: readonly [number, number, number],
): CrowdLevel => {
  if (value < limits[0]) return "smooth";
  if (value < limits[1]) return "moderate";
  if (value < limits[2]) return "busy";
  return "heavy";
};

const departureCongestion = (request: DemoRequest): Response => {
  if (!request.account) return demoUnauthorized();
  const terminal = request.query.get("terminalId");
  const gates = [
    ["P01", "T1", 8, 40],
    ["P02", "T1", 17, 95],
    ["P03", "T1", 28, 160],
    ["P04", "T1", 5, 20],
    ["P01", "T2", 12, 70],
    ["P02", "T2", 34, 210],
  ] as const;
  return demoJson(
    gates
      .filter(([, terminalId]) => !terminal || terminalId === terminal)
      .map(([gateId, terminalId, wait, length]) => {
        const level = levelFor(wait, [10, 20, 30]);
        return {
          gateId,
          terminalId,
          waitTimeMinutes: wait,
          waitLength: length,
          occurredAt: demoIso(0, new Date().getHours()),
          operatingTime: "05:30~22:00",
          level,
          levelLabel: LEVEL_LABELS[level],
        };
      }),
  );
};

const forecastSlots = (dayOffset: number) =>
  Array.from({ length: 24 }, (_, hour) => {
    const base =
      400 +
      Math.round(900 * Math.sin((Math.PI * Math.max(0, hour - 4)) / 20) ** 2);
    const t1 = base + dayOffset * 50;
    const t2 = Math.round(base * 0.7);
    const level = levelFor(t1 + t2, [900, 1400, 1800]);
    return {
      date: demoDate(dayOffset),
      timeSlot: `${String(hour).padStart(2, "0")}_${String(hour + 1).padStart(2, "0")}`,
      terminal1DepartureTotal: t1,
      terminal2DepartureTotal: t2,
      terminal1ArrivalTotal: Math.round(t1 * 0.9),
      terminal2ArrivalTotal: Math.round(t2 * 0.9),
      totalDeparture: t1 + t2,
      level,
      levelLabel: LEVEL_LABELS[level],
    };
  });

const arrivalsCongestion = (request: DemoRequest): Response => {
  if (!request.account) return demoUnauthorized();
  const terminal = request.query.get("terno") ?? "T1";
  const flights = [
    ["NRT", "DM101", 180, 30],
    ["PVG", "DM202", 240, 20],
    ["BKK", "DM303", 120, 40],
    ["LAX", "DM404", 320, 60],
  ] as const;
  return demoJson(
    flights.map(([airport, flightId, foreigner, korean], index) => {
      const total = foreigner + korean;
      const level = levelFor(total, [150, 250, 350]);
      return {
        terminal,
        airport,
        entryGate: `${index + 1}`,
        gateNumber: `${20 + index * 3}`,
        flightId,
        korean,
        foreigner,
        totalFlow: total,
        scheduleTime: `${String(14 + index).padStart(2, "0")}:00`,
        estimatedTime: `${String(14 + index).padStart(2, "0")}:${index % 2 === 0 ? "10" : "25"}`,
        level,
        levelLabel: LEVEL_LABELS[level],
      };
    }),
  );
};

const parkingCongestion = (request: DemoRequest): Response => {
  if (!request.account) return demoUnauthorized();
  const terminal = request.query.get("terno") ?? "T1";
  const floors = [
    ["단기 지상층", 820, 1000],
    ["단기 지하 1층", 640, 1200],
    ["장기 P1", 2100, 3000],
    ["장기 P2", 2850, 3000],
  ] as const;
  return demoJson(
    floors.map(([floor, parking, area]) => {
      const rate = Math.round((parking / area) * 100);
      const level = levelFor(rate, [50, 75, 90]);
      return {
        terminal,
        floor,
        parking,
        parkingArea: area,
        available: area - parking,
        occupancyRate: rate,
        observedAt: demoIso(0, new Date().getHours()),
        level,
        levelLabel: LEVEL_LABELS[level],
      };
    }),
  );
};

const crowdCriteria = (request: DemoRequest): Response => {
  if (!request.account) return demoUnauthorized();
  const zone = request.query.get("zone") ?? "departure";
  const unit =
    zone === "parking"
      ? "점유율"
      : zone === "arrival"
        ? "입국 인원"
        : "대기 시간";
  return demoJson(
    (["smooth", "moderate", "busy", "heavy"] as const).map((level, index) => ({
      level,
      levelLabel: LEVEL_LABELS[level],
      title: `${LEVEL_LABELS[level]}`,
      description: `${unit} 기준 ${index + 1}단계입니다.`,
      color: LEVEL_COLORS[level],
    })),
  );
};

export const glowPublicDataRoutes: readonly DemoRoute[] = [
  {
    method: "GET",
    path: "/mypage/glow-weather/dashboard",
    handle: weatherDashboard,
  },
  { method: "GET", path: "/mypage/exchange-rates/daily", handle: dailyRates },
  {
    method: "GET",
    path: "/mypage/exchange/branches",
    handle: exchangeBranches,
  },
  {
    method: "POST",
    path: "/mypage/exchange-alerts",
    handle: createExchangeAlert,
  },
  { method: "GET", path: "/mypage/subway/lines", handle: subwayLines },
  {
    method: "GET",
    path: "/mypage/subway/lines/:lineId/stations",
    handle: subwayStations,
  },
  {
    method: "GET",
    path: "/mypage/subway/stations/search",
    handle: subwaySearch,
  },
  {
    method: "GET",
    path: "/mypage/subway/lines/:lineId/stations/:stationCd/page",
    handle: subwayPage,
  },
  {
    method: "GET",
    path: "/mypage/airport-crowd/departure-congestion",
    handle: departureCongestion,
  },
  {
    method: "GET",
    path: "/mypage/airport-crowd/passenger-forecast",
    handle: (request) =>
      request.account
        ? demoJson({ today: forecastSlots(0), tomorrow: forecastSlots(1) })
        : demoUnauthorized(),
  },
  {
    method: "GET",
    path: "/mypage/airport-crowd/arrivals-congestion",
    handle: arrivalsCongestion,
  },
  {
    method: "GET",
    path: "/mypage/airport-crowd/parking-congestion",
    handle: parkingCongestion,
  },
  {
    method: "GET",
    path: "/mypage/airport-crowd/criteria",
    handle: crowdCriteria,
  },
];
