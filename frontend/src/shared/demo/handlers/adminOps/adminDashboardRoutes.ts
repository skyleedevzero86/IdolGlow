import type {
  AdminDashboardRecentMember,
  AdminDashboardSummary,
  AdminServerMetricPoint,
  AdminServerMetrics,
} from "../../../data/dashboardApi";
import { demoDate } from "../../demoClock";
import { type DemoRequest, type DemoRoute, demoJson, queryNumber } from "../../demoHttp";
import { adminOnly } from "./adminOpsGuard";

const FIVE_MINUTES_MS = 5 * 60 * 1000;
const DOWN_INDEXES: ReadonlySet<number> = new Set([97, 213]);
const BILLING_MONTHLY_PRICE = 9_900;
const ACTIVE_BILLING_COUNT = 312;
const THIS_MONTH_NET_AMOUNT = 18_420_000;

const DAILY_VISITORS: readonly (readonly [number, number])[] = [
  [1184, 362],
  [1297, 401],
  [1052, 318],
  [1436, 455],
  [1528, 472],
  [1611, 509],
  [1342, 396],
];

const RECENT_MEMBERS: readonly (readonly [string, number])[] = [
  ["하늘빛유나", 12],
  ["서울여행자", 47],
  ["Mina_K", 95],
  ["콘서트덕후", 180],
  ["달빛라떼", 320],
  ["Haru_Tokyo", 610],
  ["부산갈매기", 1_050],
  ["小雨", 1_720],
];

const pad = (value: number): string => String(value).padStart(2, "0");

function localDateTime(time: number): string {
  const value = new Date(time);
  return `${value.getFullYear()}-${pad(value.getMonth() + 1)}-${pad(value.getDate())}T${pad(value.getHours())}:${pad(value.getMinutes())}:00`;
}

const wave = (index: number, seed: number): number =>
  (Math.sin(index * 12.9898 + seed * 78.233) * 43758.5453) % 1;

const jitter = (index: number, seed: number): number => Math.abs(wave(index, seed));

function metricPoint(index: number, measuredAt: number): AdminServerMetricPoint {
  const hour = new Date(measuredAt).getHours();
  const busy = hour >= 10 && hour <= 22 ? 1 : 0.45;
  const requests = Math.round((60 + jitter(index, 1) * 120) * busy);
  if (DOWN_INDEXES.has(index)) {
    return {
      measuredAt: localDateTime(measuredAt),
      overallStatus: "DOWN",
      dbResponseMs: null,
      minioResponseMs: null,
      httpRequestCount: requests,
      httpErrorCount: Math.round(requests * 0.35),
    };
  }
  return {
    measuredAt: localDateTime(measuredAt),
    overallStatus: "UP",
    dbResponseMs: Math.round(8 + jitter(index, 2) * 14 + busy * 6),
    minioResponseMs: Math.round(18 + jitter(index, 3) * 30 + busy * 10),
    httpRequestCount: requests,
    httpErrorCount: jitter(index, 4) > 0.93 ? 1 + Math.round(jitter(index, 5) * 2) : 0,
  };
}

function metricPoints(hours: number): readonly AdminServerMetricPoint[] {
  const count = Math.max(1, Math.round((hours * 60) / 5));
  const end = Math.floor(Date.now() / FIVE_MINUTES_MS) * FIVE_MINUTES_MS;
  return Array.from({ length: count }, (_, index) =>
    metricPoint(index, end - (count - 1 - index) * FIVE_MINUTES_MS),
  );
}

const roundOne = (value: number): number => Math.round(value * 10) / 10;

function serverMetrics(request: DemoRequest): AdminServerMetrics {
  const hours = Math.min(168, Math.max(1, queryNumber(request, "hours", 24)));
  const points = metricPoints(hours);
  const upCount = points.filter((point) => point.overallStatus === "UP").length;
  const requests = points.reduce((sum, point) => sum + point.httpRequestCount, 0);
  const errors = points.reduce((sum, point) => sum + point.httpErrorCount, 0);
  const responses = points.flatMap((point) => (point.dbResponseMs === null ? [] : [point.dbResponseMs]));
  return {
    hours,
    availabilityPercent: roundOne((upCount / points.length) * 100),
    successRatePercent: requests > 0 ? roundOne(((requests - errors) / requests) * 100) : null,
    averageResponseMs:
      responses.length > 0 ? roundOne(responses.reduce((sum, value) => sum + value, 0) / responses.length) : null,
    points,
  };
}

function summary(): AdminDashboardSummary {
  const daily = DAILY_VISITORS.map(([visitors, newVisitors], index) => ({
    date: demoDate(index - (DAILY_VISITORS.length - 1)),
    visitors,
    newVisitors,
  }));
  const today = daily[daily.length - 1];
  const billingMonthlyAmount = ACTIVE_BILLING_COUNT * BILLING_MONTHLY_PRICE;
  return {
    members: { total: 12_840, joinedToday: 37, joinedLast7Days: 214 },
    visitors: { today: today.visitors, newToday: today.newVisitors, daily },
    revenue: {
      thisMonthNetAmount: THIS_MONTH_NET_AMOUNT,
      billingMonthlyAmount,
      expectedMonthlyAmount: THIS_MONTH_NET_AMOUNT + billingMonthlyAmount,
      activeBillingCount: ACTIVE_BILLING_COUNT,
    },
  };
}

function recentMembers(request: DemoRequest): readonly AdminDashboardRecentMember[] {
  const limit = Math.min(RECENT_MEMBERS.length, Math.max(1, queryNumber(request, "limit", 8)));
  return RECENT_MEMBERS.slice(0, limit).map(([nickname, minutesAgo], index) => ({
    userId: 9_000 - index,
    nickname,
    profileImageUrl: null,
    joinedAt: localDateTime(Date.now() - minutesAgo * 60 * 1000),
  }));
}

export const adminDashboardRoutes: readonly DemoRoute[] = [
  {
    method: "GET",
    path: "/admin/dashboard/summary",
    handle: adminOnly(() => demoJson(summary())),
  },
  {
    method: "GET",
    path: "/admin/dashboard/recent-members",
    handle: adminOnly((request) => demoJson(recentMembers(request))),
  },
  {
    method: "GET",
    path: "/admin/dashboard/server-metrics",
    handle: adminOnly((request) => demoJson(serverMetrics(request))),
  },
];
