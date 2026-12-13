import { translateNow } from "../ui/i18n/I18nProvider";

export const ADMIN_SESSION_WALL_MS = 2 * 60 * 60 * 1000;

export const ADMIN_SESSION_UNTIL_KEY = "idolglow_admin_session_until";

export function readAdminSessionDeadlineMs(): number | null {
  const raw = sessionStorage.getItem(ADMIN_SESSION_UNTIL_KEY);
  if (raw == null) {
    return null;
  }
  const until = Number(raw);
  return Number.isFinite(until) ? until : null;
}

export function writeAdminSessionDeadlineMs(untilMs: number): void {
  sessionStorage.setItem(ADMIN_SESSION_UNTIL_KEY, String(untilMs));
}

export function clearAdminSessionDeadline(): void {
  sessionStorage.removeItem(ADMIN_SESSION_UNTIL_KEY);
}

export function formatAdminSessionRemaining(deadlineMs: number, nowMs: number): string {
  const sec = Math.max(0, Math.ceil((deadlineMs - nowMs) / 1000));
  if (sec <= 0) {
    return translateNow("adminShell.remaining.soon");
  }
  const h = Math.floor(sec / 3600);
  const m = Math.floor((sec % 3600) / 60);
  const s = sec % 60;
  if (h > 0) {
    return translateNow("adminShell.remaining.hoursMinutes", { h, m });
  }
  if (m > 0) {
    return translateNow("adminShell.remaining.minutesSeconds", { m, s });
  }
  return translateNow("adminShell.remaining.seconds", { s });
}
