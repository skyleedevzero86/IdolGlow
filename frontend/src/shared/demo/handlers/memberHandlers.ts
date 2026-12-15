import type { DemoRoute } from "../demoHttp";
import { billingMainRoutes } from "./member/billingMainRoutes";
import { billingPlanChangeRoutes } from "./member/billingPlanChangeRoutes";
import { billingRoutes } from "./member/billingRoutes";
import { bookingRoutes } from "./member/bookingRoutes";
import { catalogRoutes } from "./member/catalogRoutes";
import { wishRoutes } from "./member/wishRoutes";
import { wishTargetRoutes } from "./member/wishTargetRoutes";
import { memberDashboardRoutes } from "./member/dashboardRoutes";
import { notificationRoutes } from "./member/notificationRoutes";
import { personalRecommendationRoutes } from "./member/personalRecommendationRoutes";
import { surveyRoutes } from "./member/surveyRoutes";

export const memberRoutes: readonly DemoRoute[] = [
  ...billingMainRoutes,
  ...personalRecommendationRoutes,
  ...bookingRoutes,
  ...billingPlanChangeRoutes,
  ...billingRoutes,
  ...wishTargetRoutes,
  ...wishRoutes,
  ...catalogRoutes,
  ...surveyRoutes,
  ...notificationRoutes,
  ...memberDashboardRoutes,
];
