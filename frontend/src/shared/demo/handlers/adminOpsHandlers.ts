import type { DemoRoute } from "../demoHttp";
import { adminBillingRoutes } from "./adminOps/adminBillingRoutes";
import { adminBookingRoutes } from "./adminOps/adminBookingRoutes";
import { adminCatalogRoutes } from "./adminOps/adminCatalogRoutes";
import { adminDashboardRoutes } from "./adminOps/adminDashboardRoutes";
import { adminSystemRoutes } from "./adminOps/adminSystemRoutes";
import { eventMatchRoutes } from "./adminOps/eventMatchDemo";
import { luckyDrawRoutes } from "./adminOps/luckyDrawRoutes";
import { productImageRoutes } from "./adminOps/productImageRoutes";
import { productQnaRoutes } from "./adminOps/productQnaDemo";
import { wishCategoryRoutes } from "./adminOps/wishCategoryDemo";

export const adminOpsRoutes: readonly DemoRoute[] = [
  ...productImageRoutes,
  ...adminCatalogRoutes,
  ...adminBookingRoutes,
  ...adminBillingRoutes,
  ...adminSystemRoutes,
  ...adminDashboardRoutes,
  ...luckyDrawRoutes,
  ...wishCategoryRoutes,
  ...productQnaRoutes,
  ...eventMatchRoutes,
];
