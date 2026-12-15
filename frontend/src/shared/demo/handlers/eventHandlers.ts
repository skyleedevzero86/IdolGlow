import type { DemoRoute } from "../demoHttp";
import { eventAdminRoutes } from "./event/eventAdminRoutes";
import { festivalRoutes } from "./event/festivalRoutes";
import { mbrdRoutes } from "./event/mbrdRoutes";
import { translationRoutes } from "./event/translationRoutes";

export const eventRoutes: readonly DemoRoute[] = [
  ...festivalRoutes,
  ...mbrdRoutes,
  ...translationRoutes,
  ...eventAdminRoutes,
];
