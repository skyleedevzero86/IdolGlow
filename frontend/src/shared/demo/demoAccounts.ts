import { readDemoState, writeDemoState } from "./demoStore";

export type DemoAccountKey = "member" | "admin";

export type DemoAccount = {
  readonly key: DemoAccountKey;
  readonly id: number;
  readonly email: string;
  readonly nickname: string;
  readonly name: string;
  readonly role: "USER" | "ADMIN";
};

export const DEMO_ACCOUNTS: Readonly<Record<DemoAccountKey, DemoAccount>> = {
  member: {
    key: "member",
    id: 101,
    email: "guest@example.com",
    nickname: "guest",
    name: "Guest",
    role: "USER",
  },
  admin: {
    key: "admin",
    id: 1,
    email: "admin@example.com",
    nickname: "admin",
    name: "Admin",
    role: "ADMIN",
  },
};

type DemoSession = {
  readonly key: DemoAccountKey;
  readonly loginId: string;
};

const SESSION_KEY = "session";
const TOKEN_PREFIX = "ig-access.";
const CSRF_COOKIE = "refreshCsrfToken";
const SOCIAL_LOGIN_ID = "guest";

const loginIdOf = (raw: string): string =>
  raw.trim().toLowerCase() || SOCIAL_LOGIN_ID;

const emailOf = (loginId: string): string =>
  loginId.includes("@") ? loginId : `${loginId}@example.com`;

const nicknameOf = (loginId: string): string => {
  const local = loginId.split("@")[0] ?? loginId;
  return local.slice(0, 20) || SOCIAL_LOGIN_ID;
};

const accountOf = (session: DemoSession): DemoAccount => {
  const base = DEMO_ACCOUNTS[session.key];
  if (session.loginId === base.nickname) return base;
  return {
    ...base,
    email: emailOf(session.loginId),
    nickname: nicknameOf(session.loginId),
    name: nicknameOf(session.loginId),
  };
};

const isSession = (value: unknown): value is DemoSession =>
  typeof value === "object" &&
  value !== null &&
  ((value as DemoSession).key === "member" ||
    (value as DemoSession).key === "admin") &&
  typeof (value as DemoSession).loginId === "string";

export function demoTokenFor(account: DemoAccount): string {
  return `${TOKEN_PREFIX}${account.key}.${encodeURIComponent(account.nickname === DEMO_ACCOUNTS[account.key].nickname ? account.nickname : account.email)}`;
}

export function demoAccountFromToken(token: string | null): DemoAccount | null {
  if (!token?.startsWith(TOKEN_PREFIX)) return null;
  const rest = token.slice(TOKEN_PREFIX.length);
  const separator = rest.indexOf(".");
  const key = separator < 0 ? rest : rest.slice(0, separator);
  if (key !== "member" && key !== "admin") return null;
  const encodedId = separator < 0 ? "" : rest.slice(separator + 1);
  return accountOf({ key, loginId: loginIdOf(decodeURIComponent(encodedId)) });
}

export function demoSessionKeyFor(
  loginId: string,
  password: string,
): DemoAccountKey {
  return loginIdOf(loginId) === "admin" && password === "admin"
    ? "admin"
    : "member";
}

export function readDemoSession(): DemoAccount | null {
  const stored = readDemoState<unknown>(SESSION_KEY, () => null);
  return isSession(stored) ? accountOf(stored) : null;
}

const writeSessionCookie = (): void => {
  document.cookie = `${CSRF_COOKIE}=ig-refresh; path=/; max-age=2592000; SameSite=Lax`;
};

export function startDemoSession(
  key: DemoAccountKey,
  loginId: string = DEMO_ACCOUNTS[key].nickname,
): DemoAccount {
  const session: DemoSession = { key, loginId: loginIdOf(loginId) };
  writeDemoState<DemoSession | null>(SESSION_KEY, session);
  writeSessionCookie();
  return accountOf(session);
}

export function syncDemoSessionCookie(): void {
  if (readDemoSession()) writeSessionCookie();
}

export function endDemoSession(): void {
  writeDemoState<DemoSession | null>(SESSION_KEY, null);
  document.cookie = `${CSRF_COOKIE}=; path=/; max-age=0`;
}

export function demoOAuthLoginUrl(): string {
  return `${window.location.pathname}${window.location.search}#/auth/callback?social_login=1`;
}

export function consumeDemoLoginHash(): void {
  if (!/[?&]social_login=1/.test(window.location.hash)) return;
  if (!readDemoSession()) startDemoSession("member", SOCIAL_LOGIN_ID);
}
