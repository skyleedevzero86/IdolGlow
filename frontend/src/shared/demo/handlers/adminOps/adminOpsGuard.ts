import {
  type DemoRequest,
  type DemoRoute,
  demoForbidden,
  demoUnauthorized,
} from "../../demoHttp";

type DemoHandler = DemoRoute["handle"];

export function adminOnly(handle: DemoHandler): DemoHandler {
  return (request: DemoRequest) => {
    if (!request.account) return demoUnauthorized();
    if (request.account.role !== "ADMIN") return demoForbidden();
    return handle(request);
  };
}

export function idParam(request: DemoRequest, name: string): number {
  return Number(request.params[name]);
}

export function textOr(value: unknown, fallback: string): string {
  return typeof value === "string" && value.trim() ? value.trim() : fallback;
}

export function numberOr(value: unknown, fallback: number): number {
  const parsed = typeof value === "number" ? value : Number(value);
  return Number.isFinite(parsed) ? parsed : fallback;
}
