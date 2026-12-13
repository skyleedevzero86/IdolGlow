import react from "@vitejs/plugin-react";
import { defineConfig, loadEnv, type Plugin } from "vite";

declare const process: {
  cwd(): string;
};

const BACKEND_AUTH_PROXY_PREFIXES = [
  "/auth/login",
  "/auth/reissue",
  "/auth/logout",
  "/auth/signup",
  "/auth/password",
  "/auth/account",
  "/auth/test",
] as const;

const BACKEND_PROXY_PREFIXES = [
  ...BACKEND_AUTH_PROXY_PREFIXES,
  "/oauth2",
  "/login/oauth2",
  "/site-content",
  "/search-keywords",
  "/api",
  "/graphql",
  "^/mypage/(?!userInfo(?:$|[/?]))",
  "/admin",
  "/products",
  "/lucky-draws",
  "/options",
  "/surveys",
  "/survey-forms",
  "/survey-auto-pick",
  "/reservations/",
  "/my/",
  "/me/recommendation-mail",
  "/me/dashboard",
  "/visits",
  "/recommendation-mail",
  "/users",
  "/schedules",
  "/notifications",
  "/wishes",
  "/wish-categories",
  "/payments",
  "/uploads",
  "/health",
  "/platform",
  "/glow-alerts",
  "/ws-mbrd",
] as const;

function resolveBackendTarget(env: Record<string, string>): string {
  const rawBase = env.VITE_API_BASE_URL?.trim();
  if (rawBase) {
    return rawBase.replace(/\/$/, "");
  }
  const port = env.VITE_API_PORT?.trim();
  if (port && /^\d+$/.test(port)) {
    return `http://localhost:${port}`;
  }
  return "http://localhost:8080";
}

function bypassSpaNavigation(req: {
  method?: string;
  headers: Record<string, string | string[] | undefined>;
}): string | undefined {
  const accept = String(req.headers?.accept ?? "");
  const method = (req.method ?? "GET").toUpperCase();
  if (method === "GET" && accept.includes("text/html")) {
    return "/index.html";
  }
  return undefined;
}

const DEMO_BASE = "/demo/idolglow/";

const PUBLIC_ASSET_LITERAL =
  /(["'`(])\/((?!\/)[\w\-/.]+\.(?:png|svg|jpe?g|webp|gif|ico))(?=["'`)])/g;

function demoPublicAssetBase(base: string): Plugin {
  return {
    name: "idolglow-demo-public-asset-base",
    enforce: "pre",
    transform(code: string, id: string) {
      if (!/[\/]src[\/].*\.(tsx?|css)$/.test(id)) return null;
      const next = code.replace(PUBLIC_ASSET_LITERAL, `$1${base}$2`);
      return next === code ? null : { code: next, map: null };
    },
  };
}

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), "");
  const demo = mode === "demo";
  const backendTarget = resolveBackendTarget(env);
  const proxy = Object.fromEntries(
    BACKEND_PROXY_PREFIXES.map((prefix) => [
      prefix,
      { target: backendTarget, changeOrigin: true, bypass: bypassSpaNavigation },
    ]),
  );

  return {
    base: demo ? DEMO_BASE : "/",
    plugins: demo ? [react(), demoPublicAssetBase(DEMO_BASE)] : [react()],
    esbuild: demo ? { legalComments: "none" as const } : undefined,
    server: {
      port: 3000,
      host: true,
      proxy,
    },
  };
});
