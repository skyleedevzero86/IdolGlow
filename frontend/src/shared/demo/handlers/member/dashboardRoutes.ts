import type { MemberDashboard } from "../../../data/dashboardApi";
import { type DemoRoute, demoJson, demoNoContent } from "../../demoHttp";
import { withAccount } from "./memberSupport";

const MEMBER_DASHBOARD: MemberDashboard = { reportCount: 2, visitDays: 23 };

export const memberDashboardRoutes: readonly DemoRoute[] = [
  { method: "POST", path: "/visits", handle: () => demoNoContent() },
  {
    method: "GET",
    path: "/me/dashboard",
    handle: (request) => withAccount(request, () => demoJson(MEMBER_DASHBOARD)),
  },
];
