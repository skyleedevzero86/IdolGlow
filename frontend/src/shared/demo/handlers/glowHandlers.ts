import type { DemoRoute } from "../demoHttp";
import { glowAlertRoutes } from "./glow/glowAlerts";
import { glowCommentRoutes } from "./glow/glowComments";
import { glowCommunityRoutes } from "./glow/glowCommunity";
import { glowFeedRoutes } from "./glow/glowFeed";
import { glowIssueRoutes } from "./glow/glowIssues";
import { glowLikeRoutes } from "./glow/glowLikes";
import { glowPublicDataRoutes } from "./glow/glowPublicData";

export const glowRoutes: readonly DemoRoute[] = [
  ...glowIssueRoutes,
  ...glowFeedRoutes,
  ...glowCommunityRoutes,
  ...glowCommentRoutes,
  ...glowLikeRoutes,
  ...glowAlertRoutes,
  ...glowPublicDataRoutes,
];
