import type { DemoRoute } from "./demoHttp";
import { adminContentRoutes } from "./handlers/adminContentHandlers";
import { adminOpsRoutes } from "./handlers/adminOpsHandlers";
import { authRoutes } from "./handlers/authHandlers";
import { eventRoutes } from "./handlers/eventHandlers";
import { glowRoutes } from "./handlers/glowHandlers";
import { memberRoutes } from "./handlers/memberHandlers";

const PRIMARY_ROUTES: readonly DemoRoute[] = [
  ...authRoutes,
  ...memberRoutes,
  ...eventRoutes,
  ...glowRoutes,
  ...adminOpsRoutes,
  ...adminContentRoutes,
];

const PATH_ALIASES: readonly (readonly [string, readonly string[]])[] = [
  ["/api/admin/", ["/admin/"]],
  ["/admin/", ["/api/admin/"]],
  ["/mypage/airport-crowd/", ["/api/airport-crowd/"]],
  ["/mypage/subway/", ["/api/subway/"]],
  [
    "/mypage/exchange/branches",
    ["/exchange/branches", "/api/exchange/branches"],
  ],
  ["/mypage/exchange-alerts", ["/exchange-alerts", "/api/exchange-alerts"]],
  ["/api/glow-alerts", ["/glow-alerts", "/mypage/glow-alerts"]],
  [
    "/products/:productId/tour-attractions",
    ["/products/:productId/tourist-attractions"],
  ],
  ["/mypage/payments", ["/my/payments"]],
];

const routeKey = (route: DemoRoute): string => `${route.method} ${route.path}`;

const aliasesOf = (route: DemoRoute): DemoRoute[] =>
  PATH_ALIASES.filter(([from]) => route.path.startsWith(from)).flatMap(
    ([from, targets]) =>
      targets.map((target) => ({
        ...route,
        path: `${target}${route.path.slice(from.length)}`,
      })),
  );

const withAliases = (routes: readonly DemoRoute[]): DemoRoute[] => {
  const seen = new Set<string>(routes.map(routeKey));
  const extra: DemoRoute[] = [];
  for (const alias of routes.flatMap(aliasesOf)) {
    if (seen.has(routeKey(alias))) continue;
    seen.add(routeKey(alias));
    extra.push(alias);
  }
  return [...routes, ...extra];
};

export const DEMO_ROUTES: readonly DemoRoute[] = withAliases(PRIMARY_ROUTES);
