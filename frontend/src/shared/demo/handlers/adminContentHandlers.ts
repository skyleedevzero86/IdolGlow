import type { DemoRoute } from "../demoHttp";
import { issueRoutes } from "./adminContent/issueHandlers";
import { newsletterRoutes } from "./adminContent/newsletterHandlers";
import { siteContentRoutes } from "./adminContent/siteContentHandlers";
import { subscriptionRoutes } from "./adminContent/subscriptionHandlers";
import { surveyFormRoutes } from "./adminContent/surveyFormHandlers";

export const adminContentRoutes: readonly DemoRoute[] = [
  ...siteContentRoutes,
  ...subscriptionRoutes,
  ...newsletterRoutes,
  ...issueRoutes,
  ...surveyFormRoutes,
];
