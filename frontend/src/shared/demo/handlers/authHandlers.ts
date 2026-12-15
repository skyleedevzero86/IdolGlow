import {
  type DemoAccount,
  demoSessionKeyFor,
  demoTokenFor,
  endDemoSession,
  readDemoSession,
  startDemoSession,
} from "../demoAccounts";
import { demoIso } from "../demoClock";
import {
  type DemoRequest,
  type DemoRoute,
  demoError,
  demoJson,
  demoNoContent,
  demoUnauthorized,
  readJsonBody,
} from "../demoHttp";
import { demoAvatar } from "../demoImages";
import { readDemoState, writeDemoState } from "../demoStore";

type DemoProfile = {
  readonly nickname: string;
  readonly picture: string | null;
};

const profileKey = (account: DemoAccount): string =>
  `profile-${account.key}-${account.email}`;

const readProfile = (account: DemoAccount): DemoProfile =>
  readDemoState<DemoProfile>(profileKey(account), () => ({
    nickname: account.nickname,
    picture: demoAvatar(account.nickname.slice(0, 1), account.id),
  }));

export function demoLoginUser(account: DemoAccount) {
  const profile = readProfile(account);
  return {
    id: account.id,
    email: account.email,
    nickname: profile.nickname,
    name: account.name,
    picture: profile.picture,
    oauthLinked: false,
    oauthProviders: [],
    linkedProviders: [],
    authProvider: "LOCAL",
    provider: "LOCAL",
    loginProvider: "LOCAL",
    signupProvider: "LOCAL",
    hasPassword: true,
    role: account.role,
    lastLoginAt: demoIso(0, 9),
  };
}

const tokenJson = (account: DemoAccount) => ({
  grantType: "Bearer",
  accessToken: demoTokenFor(account),
  accessTokenExpiresIn: Date.now() + 6 * 60 * 60 * 1000,
  requirePasswordChange: false,
});

const login = (request: DemoRequest): Response => {
  const body = readJsonBody<{ email: string; password: string }>(request);
  const loginId = (body.email ?? "").trim();
  const password = body.password ?? "";
  if (!loginId || !password) {
    return demoError(
      400,
      "INVALID_CREDENTIALS",
      "아이디와 비밀번호를 입력해 주세요.",
    );
  }
  return demoJson(
    tokenJson(startDemoSession(demoSessionKeyFor(loginId, password), loginId)),
  );
};

const reissue = (): Response => {
  const account = readDemoSession();
  return account ? demoJson(tokenJson(account)) : demoUnauthorized();
};

const currentUser = (request: DemoRequest): Response =>
  request.account
    ? demoJson(demoLoginUser(request.account))
    : demoUnauthorized();

const updateProfile = (request: DemoRequest): Response => {
  const account = request.account;
  if (!account) return demoUnauthorized();
  const body = readJsonBody<{ nickname: string; profileImageUrl: string }>(
    request,
  );
  const current = readProfile(account);
  writeDemoState<DemoProfile>(profileKey(account), {
    nickname: body.nickname?.trim() || current.nickname,
    picture: body.profileImageUrl ?? current.picture,
  });
  return demoJson(demoLoginUser(account));
};

const uploadProfileImage = async (request: DemoRequest): Promise<Response> => {
  const account = request.account;
  if (!account) return demoUnauthorized();
  const file = request.formData?.get("file");
  const picture =
    file instanceof File && file.size < 400_000
      ? await readAsDataUrl(file)
      : demoAvatar("NEW", account.id + 3);
  writeDemoState<DemoProfile>(profileKey(account), {
    ...readProfile(account),
    picture,
  });
  return demoJson(demoLoginUser(account));
};

const readAsDataUrl = (file: File): Promise<string> =>
  new Promise((resolve) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result));
    reader.onerror = () => resolve(demoAvatar("IMG", 2));
    reader.readAsDataURL(file);
  });

const signup = (request: DemoRequest): Response => {
  const body = readJsonBody<{ email: string }>(request);
  return demoJson(
    tokenJson(startDemoSession("member", body.email?.trim() || "guest")),
    201,
  );
};

const requestDone = (): Response =>
  demoJson({
    sent: true,
    message: "입력한 이메일로 안내 메일을 보냈습니다.",
  });

export const authRoutes: readonly DemoRoute[] = [
  { method: "POST", path: "/auth/password/login", handle: login },
  { method: "POST", path: "/auth/login", handle: login },
  { method: "POST", path: "/auth/reissue", handle: reissue },
  {
    method: "POST",
    path: "/auth/logout",
    handle: () => {
      endDemoSession();
      return demoNoContent();
    },
  },
  { method: "POST", path: "/auth/signup", handle: signup },
  {
    method: "GET",
    path: "/auth/signup/check-email",
    handle: () => demoJson({ available: true, code: null }),
  },
  {
    method: "GET",
    path: "/auth/signup/check-nickname",
    handle: () => demoJson({ available: true, code: null }),
  },
  {
    method: "POST",
    path: "/auth/signup/email-verification/request",
    handle: () => demoJson({ sent: true, expiresInSeconds: 600 }),
  },
  {
    method: "POST",
    path: "/auth/signup/email-verification/confirm",
    handle: () => demoJson({ verified: true }),
  },
  { method: "POST", path: "/auth/password/temporary", handle: requestDone },
  { method: "POST", path: "/auth/account/find-id", handle: requestDone },
  {
    method: "GET",
    path: "/auth/test",
    handle: (request) =>
      demoJson({ ok: true, user: request.account?.email ?? null }),
  },
  { method: "GET", path: "/mypage/user", handle: currentUser },
  { method: "PATCH", path: "/users", handle: updateProfile },
  { method: "PATCH", path: "/users/password", handle: () => demoNoContent() },
  { method: "POST", path: "/users/profile-image", handle: uploadProfileImage },
  {
    method: "GET",
    path: "/users/me",
    handle: currentUser,
  },
  {
    method: "GET",
    path: "/auth/signup/account-confirm",
    handle: () =>
      new Response("계정 확인이 완료되었습니다.", {
        status: 200,
        headers: { "Content-Type": "text/plain;charset=UTF-8" },
      }),
  },
  {
    method: "GET",
    path: "/auth/signup/email-verification/confirm",
    handle: () =>
      new Response(
        "이메일 인증이 완료되었습니다. 5분 이내 회원가입을 완료해 주세요.",
        {
          status: 200,
          headers: { "Content-Type": "text/plain;charset=UTF-8" },
        },
      ),
  },
];
